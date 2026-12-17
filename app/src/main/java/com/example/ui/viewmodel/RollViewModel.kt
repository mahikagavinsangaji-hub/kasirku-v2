package com.example.ui.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import com.example.data.remote.RollServerClient
import com.example.domain.model.PhoneNormalizer
import com.example.domain.model.RollConsumeResult
import com.example.domain.model.RollError
import com.example.domain.model.RollServerConfig
import com.example.domain.model.RollServerState
import com.example.util.Formatters
import com.example.util.WhatsAppManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Domain ViewModel managing Roll quota balance, Roll Server sync, low-roll warnings,
 * Customer Service WhatsApp routing, and transaction roll consumption.
 */
class RollViewModel(
    private val coordinator: KasirUiCoordinator,
    val rollClient: RollServerClient = RollServerClient(coordinator.sessionPrefs),
    private val scope: CoroutineScope = coordinator.scope
) : ViewModel() {

    private val sessionPrefs = coordinator.sessionPrefs
    private val repository = coordinator.repository
    private val networkMonitor = coordinator.networkMonitor

    val rollState: StateFlow<RollServerState> = rollClient.state

    val customerServiceWhatsapp: StateFlow<String> = repository.customerServiceWhatsappFlow
        .stateIn(scope, SharingStarted.Eagerly, "")

    private val _showRollAuthModal = MutableStateFlow(false)
    val showRollAuthModal: StateFlow<Boolean> = _showRollAuthModal.asStateFlow()

    private val _rollAuthInitialTab = MutableStateFlow(0)
    val rollAuthInitialTab: StateFlow<Int> = _rollAuthInitialTab.asStateFlow()

    private val _rollAuthError = MutableStateFlow<String?>(null)
    val rollAuthError: StateFlow<String?> = _rollAuthError.asStateFlow()

    private val _rollAuthLoading = MutableStateFlow(false)
    val rollAuthLoading: StateFlow<Boolean> = _rollAuthLoading.asStateFlow()

    private val _showRollInsufficientModal = MutableStateFlow(false)
    val showRollInsufficientModal: StateFlow<Boolean> = _showRollInsufficientModal.asStateFlow()

    private val _rollInsufficientMessage = MutableStateFlow<String?>(null)
    val rollInsufficientMessage: StateFlow<String?> = _rollInsufficientMessage.asStateFlow()

    private val _showRollExpiredAccountModal = MutableStateFlow(false)
    val showRollExpiredAccountModal: StateFlow<Boolean> = _showRollExpiredAccountModal.asStateFlow()

    private val _rollExpiredAccountMessage = MutableStateFlow<String?>(null)
    val rollExpiredAccountMessage: StateFlow<String?> = _rollExpiredAccountMessage.asStateFlow()

    private val _showLowRollWarningModal = MutableStateFlow(false)
    val showLowRollWarningModal: StateFlow<Boolean> = _showLowRollWarningModal.asStateFlow()

    private val _lowRollWarningRemaining = MutableStateFlow(0)
    val lowRollWarningRemaining: StateFlow<Int> = _lowRollWarningRemaining.asStateFlow()

    private val _rollSyncLoading = MutableStateFlow(false)
    val rollSyncLoading: StateFlow<Boolean> = _rollSyncLoading.asStateFlow()

    @Volatile
    private var isAppForegroundForRoll: Boolean = true
    private var detachRollLifecycleListeners: (() -> Unit)? = null
    private var previousRollOnlineState: Boolean? = null
    private var isOpeningCustomerServiceWa = false
    private var prevObservedRemainingRolls: Int? = null
    private var lastLowRollSessionStoreKey: String? = null
    private var initialized = false

    fun initialize() {
        if (initialized) return
        initialized = true
        detachRollLifecycleListeners = rollClient.attachLifecycleListeners(scope) {
            isAppForegroundForRoll
        }
        scope.launch {
            rollClient.ensureInitialized()
            if (networkMonitor.isCurrentlyOnline()) {
                rollClient.syncDeltaIfLoggedInSilent()
                launch {
                    withTimeoutOrNull(4_000L) {
                        repository.refreshCustomerServiceWhatsapp()
                    }
                }
            }
        }
        scope.launch {
            rollClient.state
                .map { it.accountExpiredOrDeleted to it.authRequiredReason }
                .distinctUntilChanged()
                .collect { (expiredOrDeleted, reason) ->
                    if (expiredOrDeleted) {
                        _showRollInsufficientModal.value = false
                        _showRollAuthModal.value = false
                        _showLowRollWarningModal.value = false
                        _rollExpiredAccountMessage.value = reason?.takeIf { it.isNotBlank() }
                            ?: "Sesi Roll Server berakhir atau akun toko tidak ditemukan. Silakan login ulang atau daftar akun baru."
                        _showRollExpiredAccountModal.value = true
                    }
                }
        }
        scope.launch {
            rollClient.state.collect { st ->
                evaluateLowRollWarning(st)
            }
        }
        scope.launch {
            coordinator.isOnline.collect { online ->
                val prev = previousRollOnlineState
                previousRollOnlineState = online
                if (online && prev == false) {
                    rollClient.syncDeltaIfLoggedInSilent()
                }
            }
        }
    }

    fun dispose() {
        detachRollLifecycleListeners?.invoke()
        detachRollLifecycleListeners = null
    }

    override fun onCleared() {
        dispose()
        super.onCleared()
    }

    fun onAppResumedForRollSync() {
        isAppForegroundForRoll = true
        scope.launch {
            if (networkMonitor.isCurrentlyOnline()) {
                rollClient.syncDeltaIfLoggedInSilent()
            }
        }
    }

    fun onAppStoppedForRollSync() {
        isAppForegroundForRoll = false
    }

    fun openRollAuthModal(initialTab: Int = 0) {
        _rollAuthError.value = null
        _rollAuthInitialTab.value = initialTab.coerceIn(0, 1)
        _showRollExpiredAccountModal.value = false
        _showRollAuthModal.value = true
    }

    fun dismissRollAuthModal() {
        _showRollAuthModal.value = false
        _rollAuthError.value = null
    }

    fun dismissRollInsufficientModal() {
        _showRollInsufficientModal.value = false
        _rollInsufficientMessage.value = null
    }

    fun dismissRollExpiredAccountModal() {
        _showRollExpiredAccountModal.value = false
    }

    fun dismissLowRollWarningModal() {
        _showLowRollWarningModal.value = false
    }

    fun clearExpiredModalForAutoConnect() {
        _showRollExpiredAccountModal.value = false
        _rollExpiredAccountMessage.value = null
    }

    fun resetWarningTrackingForDemo() {
        lastLowRollSessionStoreKey = null
        prevObservedRemainingRolls = null
        _showRollExpiredAccountModal.value = false
        _rollExpiredAccountMessage.value = null
        _showRollInsufficientModal.value = false
        _rollInsufficientMessage.value = null
    }

    fun resetModalStatesOnLogout() {
        _showRollAuthModal.value = false
        _rollAuthError.value = null
        _showRollInsufficientModal.value = false
        _rollInsufficientMessage.value = null
        _showRollExpiredAccountModal.value = false
        _rollExpiredAccountMessage.value = null
        _showLowRollWarningModal.value = false
        _lowRollWarningRemaining.value = 0
        lastLowRollSessionStoreKey = null
        prevObservedRemainingRolls = null
    }

    internal fun evaluateLowRollWarning(state: RollServerState) {
        if (!state.isLoggedIn() || state.isUnlimitedValid()) {
            prevObservedRemainingRolls = null
            if (!state.isLoggedIn()) {
                lastLowRollSessionStoreKey = null
                _showLowRollWarningModal.value = false
            }
            return
        }
        val remaining = state.getEffectiveRemainingRolls()
        val prev = prevObservedRemainingRolls
        prevObservedRemainingRolls = remaining
        val storeKey = state.storeId?.takeIf { it.isNotBlank() }
            ?: state.storeCode?.takeIf { it.isNotBlank() }
            ?: state.token.orEmpty()

        if (remaining > RollServerConfig.LOW_ROLL_WARNING_THRESHOLD) {
            lastLowRollSessionStoreKey = null
            _showLowRollWarningModal.value = false
            return
        }
        if (remaining in 1..RollServerConfig.LOW_ROLL_WARNING_THRESHOLD) {
            val crossedThreshold = prev != null && prev > RollServerConfig.LOW_ROLL_WARNING_THRESHOLD
            val firstNoticeForSession = lastLowRollSessionStoreKey != storeKey
            if (crossedThreshold || firstNoticeForSession) {
                lastLowRollSessionStoreKey = storeKey
                _lowRollWarningRemaining.value = remaining
                _showLowRollWarningModal.value = true
            }
        } else {
            _showLowRollWarningModal.value = false
        }
    }

    fun openCustomerServiceWhatsapp(androidContext: Context) {
        if (isOpeningCustomerServiceWa) return
        scope.launch {
            isOpeningCustomerServiceWa = true
            try {
                val cached = repository.getCachedCustomerServiceWhatsapp()
                val live = if (networkMonitor.isCurrentlyOnline()) {
                    withTimeoutOrNull(3_500L) {
                        repository.refreshCustomerServiceWhatsapp().getOrNull()
                    }.orEmpty()
                } else {
                    ""
                }
                val targetPhone = live.ifBlank { cached }
                if (targetPhone.isBlank()) {
                    coordinator.emitMessage(
                        "Nomor WhatsApp Customer Service belum diatur di server hosting. Tambahkan field \"cs_whatsapp\" pada /api/health atau /api/support di hosting Anda."
                    )
                    return@launch
                }
                val storeName = coordinator.storeSettings.value.namaWarung.trim().ifBlank { "Kasir KU" }
                val message = "Halo Customer Service Kasir KU, saya membutuhkan bantuan untuk toko $storeName."
                WhatsAppManager.openDirectWhatsAppChat(
                    context = androidContext,
                    phone = targetPhone,
                    message = message,
                    preferBusiness = coordinator.storeSettings.value.waPreferBusiness
                ).onFailure { err ->
                    coordinator.emitMessage(err.message ?: "Gagal membuka WhatsApp Customer Service.")
                }
            } finally {
                isOpeningCustomerServiceWa = false
            }
        }
    }

    fun loginRollServer(email: String, password: String, cashierCode: String) {
        if (_rollAuthLoading.value) return
        scope.launch {
            _rollAuthLoading.value = true
            _rollAuthError.value = null
            val res = rollClient.login(
                email = email,
                password = password,
                cashierCode = cashierCode,
                deviceInfo = coordinator.buildRollDeviceLabel()
            )
            _rollAuthLoading.value = false
            res.onSuccess { updated ->
                _showRollAuthModal.value = false
                _showRollExpiredAccountModal.value = false
                _rollExpiredAccountMessage.value = null
                val storeLabel = updated.storeName?.takeIf { it.isNotBlank() } ?: updated.storeCode.orEmpty()
                coordinator.emitMessage("Roll Server terhubung ($storeLabel).")
            }.onFailure { err ->
                _rollAuthError.value = err.message ?: "Login Roll Server gagal."
            }
        }
    }

    fun registerRollStore(storeName: String, whatsapp: String, email: String, password: String) {
        if (_rollAuthLoading.value) return
        scope.launch {
            _rollAuthLoading.value = true
            _rollAuthError.value = null
            val res = rollClient.registerAndAutoConnect(
                storeName = storeName,
                ownerPhone = whatsapp.ifBlank { "628000000000" },
                email = email,
                password = password,
                deviceInfo = coordinator.buildRollDeviceLabel()
            )
            _rollAuthLoading.value = false
            res.onSuccess { autoRes ->
                _showRollAuthModal.value = false
                _showRollExpiredAccountModal.value = false
                _rollExpiredAccountMessage.value = null
                val storeTag = autoRes.state.storeCode?.takeIf { it.isNotBlank() }?.let { " ($it)" }.orEmpty()
                val msg = if (autoRes.newlyRegistered) {
                    "Toko terdaftar & terhubung ke Roll Server$storeTag!"
                } else {
                    "Toko terhubung otomatis ke Roll Server$storeTag."
                }
                coordinator.emitMessage(msg)
            }.onFailure { err ->
                _rollAuthError.value = err.message ?: "Registrasi toko Roll Server gagal."
            }
        }
    }

    fun syncRollBalance(force: Boolean = true, fromInsufficientDialog: Boolean = false) {
        if (_rollSyncLoading.value) return
        scope.launch {
            _rollSyncLoading.value = true
            val res = rollClient.syncDelta(force = force)
            _rollSyncLoading.value = false
            res.onSuccess { updated ->
                val remaining = updated.getEffectiveRemainingRolls()
                if (fromInsufficientDialog) {
                    if (remaining > 0) {
                        _showRollInsufficientModal.value = false
                        _rollInsufficientMessage.value = null
                        coordinator.emitMessage(
                            if (updated.isUnlimitedValid()) "Paket Unlimited aktif! Silakan lanjutkan transaksi."
                            else "Saldo rol diperbarui: ${Formatters.number(remaining)} rol tersedia."
                        )
                    } else {
                        _rollInsufficientMessage.value =
                            "Saldo rol masih habis. Silakan hubungi tim Layanan Pelanggan (Customer Service) kami untuk bantuan lebih lanjut."
                    }
                } else {
                    val balanceText = if (updated.isUnlimitedValid()) "UNLIMITED" else "${Formatters.number(remaining)} rol tersedia"
                    coordinator.emitMessage(
                        when {
                            updated.maintenanceMode -> "Server Maintenance · Antrean Lokal (${Formatters.number(updated.outbox.size)}) • $balanceText."
                            updated.isUnlimitedValid() -> "Saldo Rol: UNLIMITED AKTIF."
                            else -> "Saldo Rol tersinkron (${Formatters.number(remaining)} tersedia)."
                        }
                    )
                }
            }.onFailure { err ->
                val rollErr = err as? RollError
                when {
                    rollErr != null && rollClient.isExpiredOrDeletedStoreError(rollErr) -> {
                        _showRollInsufficientModal.value = false
                        _showRollAuthModal.value = false
                        _showLowRollWarningModal.value = false
                        _rollExpiredAccountMessage.value = rollErr.message
                        _showRollExpiredAccountModal.value = true
                    }
                    rollErr != null && (rollErr.httpStatus == 401 || rollErr.code == "NOT_AUTHENTICATED" || rollErr.code == "STORE_NOT_ACTIVE") -> {
                        _showRollInsufficientModal.value = false
                        _rollAuthError.value = rollErr.message
                        _rollAuthInitialTab.value = 0
                        _showRollAuthModal.value = true
                    }
                    else -> {
                        coordinator.emitMessage(err.message ?: "Gagal menyinkronkan saldo Rol.")
                    }
                }
            }
        }
    }

    fun logoutRollServer() {
        scope.launch {
            rollClient.ensureInitialized()
            if (rollClient.state.value.outbox.isNotEmpty() && networkMonitor.isCurrentlyOnline()) {
                withTimeoutOrNull(4_000L) {
                    runCatching { rollClient.flushOutbox() }
                }
            }
            val unsentOutbox = rollClient.state.value.outbox.size
            rollClient.logout()
            resetModalStatesOnLogout()
            if (unsentOutbox > 0) {
                coordinator.emitMessage("Akun Roll Server keluar. Peringatan: ${Formatters.number(unsentOutbox)} transaksi rol offline belum sempat terkirim.")
            } else {
                coordinator.emitMessage("Akun toko Roll Server keluar. Data kasir lokal tetap aman.")
            }
        }
    }

    suspend fun tryConsumeRollBeforeCompletion(
        trxId: String,
        note: String
    ): RollConsumeResult? {
        val res = rollClient.consumeRollForTransaction(
            referenceUuid = "kku-$trxId",
            note = note
        )
        res.onSuccess { consumeRes ->
            when (consumeRes) {
                is RollConsumeResult.Offline -> {
                    coordinator.emitMessage("Mode offline: transaksi dicatat di antrean rol (${Formatters.number(consumeRes.queuedCount)}).")
                }
                is RollConsumeResult.Maintenance -> {
                    coordinator.emitMessage("Server Maintenance · Antrean Lokal (${Formatters.number(consumeRes.queuedCount)}). Transaksi tetap diproses.")
                }
                is RollConsumeResult.Online -> Unit
            }
            return consumeRes
        }.onFailure { err ->
            coordinator._isBusy.value = false
            val rollErr = err as? RollError
            when {
                rollErr != null && rollClient.isExpiredOrDeletedStoreError(rollErr) -> {
                    _showRollInsufficientModal.value = false
                    _showRollAuthModal.value = false
                    _rollExpiredAccountMessage.value = rollErr.message
                    _showRollExpiredAccountModal.value = true
                }
                rollErr != null && (rollErr.code == "NOT_AUTHENTICATED" || rollErr.httpStatus == 401 || rollErr.code == "STORE_NOT_ACTIVE") -> {
                    _rollAuthError.value = rollErr.message
                    _rollAuthInitialTab.value = 0
                    _showRollAuthModal.value = true
                }
                rollErr != null && (rollErr.code == "INSUFFICIENT_ROLLS" || rollErr.httpStatus == 402 ||
                    rollErr.code == "OFFLINE_ALLOWANCE_EXPIRED" || rollErr.code == "OFFLINE_LIMIT_REACHED") -> {
                    _rollInsufficientMessage.value = rollErr.message
                    _showRollInsufficientModal.value = true
                }
                else -> {
                    coordinator.emitMessage(err.message ?: "Gagal memproses rol transaksi.")
                }
            }
        }
        return null
    }

    suspend fun syncRollAfterKasirLogin(
        email: String,
        password: String = "",
        cashierCode: String = "",
        username: String = "",
        isOwner: Boolean = true,
        storeNameHint: String = "",
        ownerPhoneHint: String = ""
    ) {
        if (!networkMonitor.isCurrentlyOnline()) return
        val cleanEmail = email.trim().lowercase()
        val cleanCashier = cashierCode.trim()
        val canSyncEmail = cleanEmail.isNotBlank() && password.length >= 6
        val canSyncCashier = !isOwner && cleanCashier.isNotBlank()
        if (!canSyncEmail && !canSyncCashier) return

        val resolvedStore = storeNameHint.trim().ifBlank {
            cleanEmail.substringBefore('@').ifBlank { username.ifBlank { "Toko Kasir KU" } }
        }
        val resolvedPhone = PhoneNormalizer.normalize628(ownerPhoneHint).ifBlank { "628000000000" }
        val syncResult = withTimeoutOrNull(22_000L) {
            rollClient.syncWithKasirKuLogin(
                email = if (canSyncEmail) cleanEmail else "",
                password = if (canSyncEmail || canSyncCashier) password else "",
                cashierCode = if (!canSyncEmail && canSyncCashier) cleanCashier else "",
                username = username.trim(),
                storeName = resolvedStore,
                ownerPhone = resolvedPhone,
                deviceInfo = coordinator.buildRollDeviceLabel()
            )
        }
        syncResult?.onSuccess { autoRes ->
            clearExpiredModalForAutoConnect()
            if (autoRes.autoRegistered) {
                coordinator.emitMessage("Roll Server terhubung otomatis.")
            }
        }?.onFailure { err ->
            val rollErr = err as? RollError
            if (rollErr != null && rollClient.isExpiredOrDeletedStoreError(rollErr)) {
                _rollExpiredAccountMessage.value = rollErr.message
                _showRollExpiredAccountModal.value = true
            }
        }
    }
}
