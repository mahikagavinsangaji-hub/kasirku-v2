package com.example.ui.viewmodel

import com.example.BuildConfig
import com.example.data.remote.AuthApiResult
import com.example.data.remote.PrivateApiClient
import com.example.data.remote.PrivateApiException
import com.example.data.remote.StartupDestination
import com.example.domain.model.DeviceBindingErrorMapper
import com.example.domain.model.EmailNormalizer
import com.example.domain.model.PhoneNormalizer
import com.example.domain.model.RollServerConfig
import com.example.domain.model.UserAccount
import com.example.domain.model.sanitizeDefaultOwnerName
import com.example.sync.SyncCoordinator
import com.example.util.Formatters
import com.example.util.PasswordHasher
import androidx.lifecycle.ViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Domain ViewModel responsible for authentication, registration & email OTP flows,
 * device binding, server connection config, developer mode toggle, and cashier management.
 */
class AuthViewModel(
    private val coordinator: KasirUiCoordinator,
    private val rollViewModel: RollViewModel,
    private val onClearPosSessionState: () -> Unit = {},
    private val scope: CoroutineScope = coordinator.scope
) : ViewModel() {

    private val context = coordinator.context
    private val sessionPrefs = coordinator.sessionPrefs
    private val db = coordinator.db
    private val networkMonitor = coordinator.networkMonitor
    private val repository = coordinator.repository

    private val _showPostLoginProfileDialog = MutableStateFlow(false)
    val showPostLoginProfileDialog: StateFlow<Boolean> = _showPostLoginProfileDialog.asStateFlow()

    private val _showServicePrivacyNoticeDialog = MutableStateFlow(false)
    val showServicePrivacyNoticeDialog: StateFlow<Boolean> = _showServicePrivacyNoticeDialog.asStateFlow()

    private val _pendingPolicyNoticeAfterProfile = MutableStateFlow(false)

    private var previousOnlineState: Boolean? = null
    private var syncMonitorInitialized = false

    fun initializeSyncMonitors() {
        if (syncMonitorInitialized) return
        syncMonitorInitialized = true
        scope.launch {
            SyncCoordinator.accountPurgedEvents.collect { msg ->
                repository.purgeAllAccountDataLocally()
                coordinator._accountPurgedNotice.value = msg
            }
        }
        scope.launch {
            combine(coordinator.sessionState, coordinator.isOnline) { sess, online ->
                sess.isCloudDatabase to online
            }.distinctUntilChanged().collect { (isConnected, online) ->
                val wasOnline = previousOnlineState
                previousOnlineState = online
                if (online && isConnected) {
                    if (wasOnline == false) {
                        SyncCoordinator.onNetworkReconnected(context)
                    } else if (wasOnline == null) {
                        val hasPending = repository.hasRetryablePendingLocalChanges(
                            SyncCoordinator.unavailableOptionalTables.value
                        )
                        val hasPastFailures = sessionPrefs.getConsecutiveSyncFailures() > 0
                        if (hasPending || hasPastFailures) {
                            SyncCoordinator.triggerBackgroundSync(context)
                        }
                    }
                }
            }
        }
    }

    fun dismissDeviceAuthError() {
        coordinator._deviceAuthError.value = null
    }

    fun dismissAccountPurgedNotice() {
        coordinator._accountPurgedNotice.value = null
    }

    fun setDeveloperModeEnabled(enabled: Boolean) {
        scope.launch {
            sessionPrefs.setDeveloperModeEnabled(enabled)
            coordinator.emitMessage(
                if (enabled) "Mode Pengembang diaktifkan."
                else "Mode Pengembang dinonaktifkan."
            )
        }
    }

    fun saveLegalWebUrls(
        privacyPolicyUrl: String,
        accountDeletionUrl: String,
        onDone: () -> Unit = {}
    ) {
        scope.launch {
            sessionPrefs.saveLegalWebUrls(privacyPolicyUrl, accountDeletionUrl)
            coordinator.emitMessage("Tautan Kebijakan Privasi & Hapus Akun tersimpan.")
            onDone()
        }
    }

    private fun triggerPostLoginProfileAndPolicyFlow(
        isOwner: Boolean,
        profileCompleted: Boolean
    ) {
        _pendingPolicyNoticeAfterProfile.value = true
        _showServicePrivacyNoticeDialog.value = false
        if (isOwner && !profileCompleted) {
            _showPostLoginProfileDialog.value = false
        } else {
            _showPostLoginProfileDialog.value = true
        }
    }

    fun proceedFromPostLoginProfileToPolicyNotice() {
        _showPostLoginProfileDialog.value = false
        _pendingPolicyNoticeAfterProfile.value = false
        _showServicePrivacyNoticeDialog.value = true
    }

    fun acceptServiceAndPrivacyPolicy() {
        _showServicePrivacyNoticeDialog.value = false
        _pendingPolicyNoticeAfterProfile.value = false
        scope.launch {
            sessionPrefs.setPrivacyPolicyAccepted(true)
        }
    }

    fun requestForgotCredentials(
        email: String,
        onSuccess: (String) -> Unit,
        onError: (String) -> Unit
    ) {
        val normEmail = EmailNormalizer.normalizeStrict(email)
        if (normEmail.isBlank()) {
            val msg = "Masukkan alamat email terdaftar yang valid."
            coordinator.emitMessage(msg)
            onError(msg)
            return
        }
        if (!networkMonitor.isCurrentlyOnline()) {
            val msg = "Kirim informasi akun membutuhkan koneksi internet aktif."
            coordinator.emitMessage(msg)
            onError(msg)
            return
        }
        scope.launch {
            coordinator._isBusy.value = true
            coordinator._busyMessage.value = "Mengirim nomor HP dan kata sandi akun ke email..."
            val res = repository.forgotCredentials(normEmail)
            coordinator._isBusy.value = false
            res.onSuccess { msg ->
                val info = msg.ifBlank {
                    "Nomor HP dan kata sandi akun telah dikirim ke $normEmail."
                }
                coordinator.emitMessage(info)
                onSuccess(info)
            }.onFailure { err ->
                val msg = PrivateApiClient.extractReadableError(err)
                coordinator.emitMessage(msg)
                onError(msg)
            }
        }
    }

    fun verifyServerConnection(silent: Boolean = false) {
        scope.launch {
            val sess = coordinator.sessionState.value
            val savedUrl = PrivateApiClient.normalizeBaseUrl(
                sessionPrefs.getApiBaseUrl().ifBlank { sess.apiBaseUrl }
            )
            val savedToken = sessionPrefs.getAuthToken()
            val clientKey = PrivateApiClient.sanitizeClientKey(sessionPrefs.getApiClientKey())
                .ifBlank { PrivateApiClient.sanitizeClientKey(BuildConfig.API_CLIENT_KEY) }

            coordinator._serverConnectionStatus.value = ServerConnectionStatus.Checking(savedUrl)
            val testResult = withContext(Dispatchers.IO) {
                runCatching { PrivateApiClient.testConnection(savedUrl, savedToken, clientKey) }
            }
            testResult.onSuccess {
                coordinator._serverConnectionStatus.value = ServerConnectionStatus.ValidConnected(
                    url = savedUrl,
                    checkedAt = Formatters.currentTime()
                )
                if (!silent) {
                    coordinator.emitMessage("Valid: Server hosting $savedUrl terhubung dan siap digunakan!")
                }
            }.onFailure { err ->
                val readable = PrivateApiClient.extractReadableError(err)
                coordinator._serverConnectionStatus.value = ServerConnectionStatus.Disconnected(
                    url = savedUrl,
                    reason = readable,
                    hasSavedCredentials = savedToken.isNotBlank()
                )
                if (!silent) {
                    coordinator.emitMessage("Koneksi server terputus: $readable")
                }
            }
        }
    }

    fun saveHostingServerSettings(
        baseUrl: String,
        clientKey: String,
        onDone: () -> Unit = {}
    ) {
        scope.launch {
            repository.saveServerConnectionSettings(baseUrl, clientKey)
            val normalized = PrivateApiClient.normalizeBaseUrl(baseUrl)
            coordinator.emitMessage("Pengaturan Server ($normalized) disimpan.")
            onDone()
        }
    }

    fun testServerConnectionInline(
        serverUrl: String,
        clientKey: String,
        onSuccess: (latencyMs: Long, normalizedUrl: String) -> Unit,
        onError: (String) -> Unit
    ) {
        scope.launch {
            val normalized = PrivateApiClient.normalizeBaseUrl(serverUrl)
            val cleanKey = PrivateApiClient.sanitizeClientKey(clientKey)
            repository.saveServerConnectionSettings(normalized, cleanKey)
            if (!networkMonitor.isCurrentlyOnline()) {
                val msg = SyncCoordinator.NETWORK_CHECK_INFO_MESSAGE
                coordinator._serverConnectionStatus.value = ServerConnectionStatus.Disconnected(
                    url = normalized,
                    reason = msg,
                    hasSavedCredentials = sessionPrefs.getAuthToken().isNotBlank()
                )
                onError(msg)
                return@launch
            }
            coordinator._serverConnectionStatus.value = ServerConnectionStatus.Checking(normalized)
            val res = repository.testHostingServerConnection(normalized, cleanKey)
            res.onSuccess { latency ->
                coordinator._serverConnectionStatus.value = ServerConnectionStatus.ValidConnected(
                    url = normalized,
                    checkedAt = Formatters.currentTime()
                )
                onSuccess(latency, normalized)
            }.onFailure { err ->
                val readable = PrivateApiClient.extractReadableError(err)
                coordinator._serverConnectionStatus.value = ServerConnectionStatus.Disconnected(
                    url = normalized,
                    reason = readable,
                    hasSavedCredentials = sessionPrefs.getAuthToken().isNotBlank()
                )
                onError(readable)
            }
        }
    }

    fun connectHostingServer(
        rawBaseUrl: String = PrivateApiClient.resolveDefaultBaseUrl(),
        onSuccess: () -> Unit = {}
    ) {
        scope.launch {
            coordinator._isBusy.value = true
            coordinator._busyMessage.value = "Menghubungkan ke server hosting..."
            val res = repository.connectPrivateHosting(
                rawBaseUrl = rawBaseUrl,
                connectionLabel = coordinator.currentUser.value?.email.orEmpty().ifBlank { "owner@kasirku.app" }
            ) { step ->
                coordinator._busyMessage.value = step
            }
            coordinator._isBusy.value = false
            res.onSuccess { sess ->
                val resolvedUrl = sess.apiBaseUrl.ifBlank { PrivateApiClient.normalizeBaseUrl(rawBaseUrl) }
                SyncCoordinator.ensurePeriodicBackgroundSync(context)
                SyncCoordinator.ensureDailyKeepAlivePing(context)
                coordinator._serverConnectionStatus.value = ServerConnectionStatus.ValidConnected(
                    url = resolvedUrl,
                    checkedAt = Formatters.currentTime()
                )
                coordinator.emitMessage("Berhasil terhubung ke server hosting ($resolvedUrl)!")
                onSuccess()
            }.onFailure { err ->
                val readable = PrivateApiClient.extractReadableError(err)
                coordinator._serverConnectionStatus.value = ServerConnectionStatus.Disconnected(
                    url = PrivateApiClient.normalizeBaseUrl(rawBaseUrl),
                    reason = readable,
                    hasSavedCredentials = sessionPrefs.getAuthToken().isNotBlank()
                )
                coordinator.emitMessage("Gagal menghubungkan ke server hosting: $readable")
            }
        }
    }

    fun syncDatabase() {
        if (!coordinator.sessionState.value.isCloudDatabase) {
            coordinator.emitMessage("Login atau hubungkan ke server hosting terlebih dahulu.")
            return
        }
        scope.launch {
            coordinator._isBusy.value = true
            coordinator._busyMessage.value = "Menyinkronkan data dengan server hosting..."
            SyncCoordinator.clearUnavailableOptionalTablesCache()
            val res = SyncCoordinator.runSyncInternal(context, forceFullReconcile = true)
            coordinator._isBusy.value = false
            res.onSuccess { synced ->
                val msg = if (synced > 0) {
                    "Sinkronisasi server berhasil (${Formatters.number(synced)} perubahan diperbarui)."
                } else {
                    "Data sudah sinkron dengan server hosting."
                }
                coordinator.emitMessage(msg)
            }.onFailure { err ->
                if (PrivateApiClient.isAccountPurgedError(err)) {
                    coordinator._accountPurgedNotice.value = PrivateApiClient.extractReadableError(err)
                }
            }
        }
    }

    fun syncPendingOfflineData() {
        if (!coordinator.sessionState.value.isCloudDatabase) {
            coordinator.emitMessage("Login atau hubungkan ke server hosting terlebih dahulu.")
            return
        }
        scope.launch {
            coordinator._isBusy.value = true
            coordinator._busyMessage.value = "Mengunggah data offline ke server hosting..."
            SyncCoordinator.clearUnavailableOptionalTablesCache()
            val res = SyncCoordinator.runSyncInternal(context)
            coordinator._isBusy.value = false
            res.onSuccess { count ->
                if (count > 0) {
                    coordinator.emitMessage("${Formatters.number(count)} perubahan offline berhasil disinkronkan ke server hosting.")
                } else {
                    coordinator.emitMessage("Semua data sudah sinkron dengan server hosting.")
                }
            }.onFailure { err ->
                if (PrivateApiClient.isAccountPurgedError(err)) {
                    coordinator._accountPurgedNotice.value = PrivateApiClient.extractReadableError(err)
                }
            }
        }
    }

    suspend fun resolveStartupDestination(): StartupDestination =
        repository.resolveStartupDestination()

    fun selectOwnerRole(onReady: (needsProfile: Boolean) -> Unit = {}) {
        scope.launch {
            sessionPrefs.setSelectedUserRole("OWNER")
            onReady(!sessionPrefs.isProfileSetupCompleted())
        }
    }

    fun selectKaryawanRole(onReady: () -> Unit = {}) {
        scope.launch {
            sessionPrefs.setSelectedUserRole("KARYAWAN")
            onReady()
        }
    }

    fun resetRoleSelection(onReady: () -> Unit = {}) {
        scope.launch {
            sessionPrefs.setSelectedUserRole("")
            onReady()
        }
    }

    fun enterLocalLimitedDatabase(onReady: (StartupDestination) -> Unit) {
        scope.launch {
            coordinator._isBusy.value = true
            coordinator._busyMessage.value = "Menyiapkan Kasir KU..."
            onClearPosSessionState()
            val res = repository.startLocalLimitedDatabase()
            coordinator._isBusy.value = false
            res.onSuccess { destination ->
                verifyServerConnection(silent = true)
                onReady(destination)
            }.onFailure { err ->
                coordinator.emitMessage("Gagal menyiapkan aplikasi: ${err.message}")
            }
        }
    }

    fun login(
        username: String,
        password: String,
        onVerificationRequired: (email: String) -> Unit = {},
        onSuccess: (UserAccount) -> Unit
    ) {
        scope.launch {
            val cleanUser = username.trim()
            if (cleanUser.isBlank() || password.isBlank()) {
                coordinator.emitMessage("Username dan kata sandi wajib diisi.")
                return@launch
            }

            if (RollServerConfig.isDemoCredentials(cleanUser, password)) {
                coordinator._isBusy.value = true
                coordinator._busyMessage.value = "Menyiapkan akun demo (1.000 Rol)..."
                val demoUser = repository.ensureDemoAccountSeeded()
                sessionPrefs.setLoggedInUserId(demoUser.id, demoUser.role)
                sessionPrefs.setSelectedUserRole("OWNER")
                sessionPrefs.setProfileSetupCompleted(true)
                rollViewModel.resetWarningTrackingForDemo()
                val demoRollState = rollViewModel.rollClient.activateDemoAccount("Toko Demo Kasir KU")
                coordinator._isBusy.value = false
                rollViewModel.evaluateLowRollWarning(demoRollState)
                coordinator.logActivity(
                    category = "Login",
                    actionTitle = "Masuk Akun Demo",
                    description = "${demoUser.email} login dengan ${Formatters.number(demoRollState.rollBalance)} Rol",
                    actor = demoUser
                )
                coordinator.showWelcomeTopPopup(demoUser)
                triggerPostLoginProfileAndPolicyFlow(isOwner = true, profileCompleted = true)
                coordinator.emitMessage("Akun Demo aktif dengan ${Formatters.number(demoRollState.rollBalance)} Rol.")
                onSuccess(demoUser)
                return@launch
            }

            var matched: UserAccount? = null
            var explicitServerAuthError: String? = null
            var unverifiedEmail: String? = null

            if (networkMonitor.isCurrentlyOnline()) {
                coordinator._isBusy.value = true
                coordinator._busyMessage.value = "Memverifikasi akun di server hosting..."
                val serverRes = repository.loginOnServer(cleanUser, password)
                coordinator._isBusy.value = false
                serverRes.onSuccess { authRes ->
                    matched = authRes.user
                }.onFailure { err ->
                    val apiErr = err as? PrivateApiException
                    if (apiErr != null && apiErr.statusCode in listOf(400, 401, 403, 410, 422)) {
                        explicitServerAuthError = PrivateApiClient.extractReadableError(err)
                        if (PrivateApiClient.isVerificationRequiredError(err)) {
                            unverifiedEmail = PrivateApiClient.extractVerificationEmail(err)
                                .ifBlank { if ("@" in cleanUser) cleanUser else "" }
                        }
                    }
                }
            }

            if (explicitServerAuthError != null) {
                coordinator.emitMessage(explicitServerAuthError)
                unverifiedEmail?.takeIf { it.isNotBlank() }?.let { onVerificationRequired(it) }
                return@launch
            }

            if (matched == null) {
                var localUsers = coordinator.users.value.ifEmpty {
                    withContext(Dispatchers.IO) {
                        db.kasirDao().getUsersOnce().map { it.toDomain() }
                    }
                }
                if (localUsers.isEmpty() && !coordinator.sessionState.value.isCloudDatabase) {
                    repository.ensureActiveDatabaseSessionForAuth(seedDefaultOwnerIfEmpty = true)
                    localUsers = withContext(Dispatchers.IO) {
                        db.kasirDao().getUsersOnce().map { it.toDomain() }
                    }
                }
                val cleanPhone = PhoneNormalizer.normalize628(cleanUser)
                val normEmailInput = EmailNormalizer.normalizeStrict(cleanUser)
                matched = localUsers.firstOrNull { u ->
                    val matchesIdentifier = u.username.trim().equals(cleanUser, ignoreCase = true) ||
                        (u.email.isNotBlank() && (
                            u.email.trim().equals(cleanUser, ignoreCase = true) ||
                                (normEmailInput.isNotBlank() && EmailNormalizer.normalizeStrict(u.email) == normEmailInput)
                            )) ||
                        (cleanPhone.isNotBlank() && (
                            PhoneNormalizer.normalize628(u.noTelepon) == cleanPhone ||
                                PhoneNormalizer.normalize628(u.activeDevicePhone) == cleanPhone
                            ))
                    matchesIdentifier && u.password.isNotBlank() && PasswordHasher.verify(password, u.password)
                }
            }

            val authedUser = matched
            if (authedUser != null) {
                repository.ensureActiveDatabaseSessionForAuth(
                    defaultLabel = authedUser.nama.ifBlank { "Kasir KU" },
                    seedDefaultOwnerIfEmpty = false
                )
                sessionPrefs.setLoggedInUserId(authedUser.id, authedUser.role)
                sessionPrefs.setSelectedUserRole(if (authedUser.isOwner) "OWNER" else "KARYAWAN")
                if (!authedUser.isOwner) {
                    sessionPrefs.setProfileSetupCompleted(true)
                }
                coordinator.logActivity(
                    category = "Login",
                    actionTitle = "Masuk Aplikasi",
                    description = "${authedUser.nama} (${authedUser.role}) login ke kasir",
                    actor = authedUser
                )
                if (coordinator.sessionState.value.isCloudDatabase) {
                    SyncCoordinator.ensurePeriodicBackgroundSync(context)
                    SyncCoordinator.ensureDailyKeepAlivePing(context)
                    SyncCoordinator.triggerBackgroundSync(coordinator.application)
                }
                rollViewModel.syncRollAfterKasirLogin(
                    email = authedUser.email.ifBlank { if ("@" in cleanUser) cleanUser else "" },
                    password = password,
                    cashierCode = authedUser.tokenKasir,
                    username = authedUser.username,
                    isOwner = authedUser.isOwner,
                    storeNameHint = coordinator.storeSettings.value.namaWarung.ifBlank { authedUser.nama },
                    ownerPhoneHint = coordinator.storeSettings.value.noTelepon.ifBlank { authedUser.noTelepon }
                )
                val resolvedProfileCompleted = if (!authedUser.isOwner) {
                    true
                } else {
                    sessionPrefs.isProfileSetupCompleted()
                }
                coordinator.showWelcomeTopPopup(authedUser)
                triggerPostLoginProfileAndPolicyFlow(
                    isOwner = authedUser.isOwner,
                    profileCompleted = resolvedProfileCompleted
                )
                onSuccess(authedUser)
            } else {
                coordinator.emitMessage("Username, email, atau kata sandi tidak sesuai.")
            }
        }
    }

    fun logout(onDone: () -> Unit) {
        scope.launch {
            rollViewModel.rollClient.ensureInitialized()
            if (rollViewModel.rollClient.state.value.outbox.isNotEmpty() && networkMonitor.isCurrentlyOnline()) {
                withTimeoutOrNull(4_000L) {
                    runCatching { rollViewModel.rollClient.flushOutbox() }
                }
            }
            val remainingOutbox = rollViewModel.rollClient.state.value.outbox.size
            onClearPosSessionState()
            coordinator._deviceAuthError.value = null
            coordinator.dismissWelcomeTopPopup()
            rollViewModel.rollClient.logout()
            rollViewModel.resetModalStatesOnLogout()
            _showPostLoginProfileDialog.value = false
            _showServicePrivacyNoticeDialog.value = false
            _pendingPolicyNoticeAfterProfile.value = false
            runCatching { com.example.sync.QueueV2SyncManager.deactivateFcmOnLogout(context) }
            repository.logoutDeviceSession()
            sessionPrefs.clearUserSession()
            if (remainingOutbox > 0) {
                coordinator.emitMessage("Peringatan: ${Formatters.number(remainingOutbox)} transaksi Rol offline belum terkirim saat logout.")
            }
            onDone()
        }
    }

    fun disconnectDatabase(onDone: () -> Unit = {}) {
        scope.launch {
            coordinator._isBusy.value = true
            coordinator._busyMessage.value = "Memutuskan koneksi server cloud..."
            onClearPosSessionState()
            val res = repository.disconnectDatabase()
            if (res.isSuccess) {
                repository.startLocalLimitedDatabase()
            }
            coordinator._isBusy.value = false
            res.onSuccess {
                verifyServerConnection(silent = true)
                coordinator.emitMessage("Koneksi server cloud diputuskan.")
                onDone()
            }.onFailure { err ->
                coordinator.emitMessage("Gagal memutuskan koneksi server: ${err.message}")
            }
        }
    }

    fun saveCashier(
        existingId: String?,
        nama: String,
        username: String,
        password: String,
        confirmPassword: String = password,
        noTelepon: String = "",
        fotoUrl: String,
        email: String = "",
        onSavedWithToken: (String) -> Unit
    ) {
        val existingUser = if (existingId != null) coordinator.users.value.firstOrNull { it.id == existingId } else null
        val isNewEmployee = existingId == null
        val cleanPass = password
        val cleanConfirm = confirmPassword

        if (nama.isBlank() || username.isBlank()) {
            coordinator.emitMessage("Nama dan username wajib diisi.")
            return
        }
        if (isNewEmployee && cleanPass.isBlank()) {
            coordinator.emitMessage("Kata sandi karyawan wajib diisi.")
            return
        }
        if ((isNewEmployee || cleanPass.isNotBlank() || cleanConfirm.isNotBlank()) && cleanPass != cleanConfirm) {
            coordinator.emitMessage("Kata sandi dan konfirmasi kata sandi karyawan tidak sama.")
            return
        }
        val resolvedPassword = if (!isNewEmployee && cleanPass.isBlank() && cleanConfirm.isBlank()) {
            existingUser?.password.orEmpty()
        } else {
            cleanPass
        }
        if (resolvedPassword.isBlank()) {
            coordinator.emitMessage("Kata sandi karyawan wajib diisi.")
            return
        }
        val cleanUsername = username.trim()
        val duplicateUsername = coordinator.users.value.any {
            it.username.trim().equals(cleanUsername, ignoreCase = true) && it.id != existingId
        }
        if (duplicateUsername) {
            coordinator.emitMessage("Username '$cleanUsername' sudah dipakai oleh akun lain. Silakan buat username lain.")
            return
        }

        if (coordinator._isBusy.value) return
        scope.launch {
            coordinator._isBusy.value = true
            coordinator._busyMessage.value = "Memverifikasi data karyawan..."
            try {
                val conflictMsg = repository.findEmployeeDuplicateConflict(
                    username = cleanUsername,
                    normalizedEmail = "",
                    normalizedPhone628 = "",
                    excludeUserId = existingId
                )
                if (conflictMsg != null) {
                    coordinator.emitMessage(conflictMsg)
                    return@launch
                }
                coordinator._busyMessage.value = "Menyimpan data karyawan..."
                val generatedToken = existingUser?.tokenKasir?.takeIf { !it.isBlank() }
                    ?: ("KASIR-" + (100000..999999).random())
                val user = UserAccount(
                    id = existingId ?: Formatters.generateId("USR"),
                    nama = nama.trim(),
                    username = cleanUsername,
                    password = resolvedPassword,
                    role = "Kasir",
                    email = "",
                    fotoUrl = fotoUrl,
                    noTelepon = "",
                    tokenKasir = generatedToken,
                    statusAkun = existingUser?.statusAkun?.ifBlank { "ACTIVE" } ?: "ACTIVE",
                    activeDevicePhone = "",
                    sessionToken = existingUser?.sessionToken.orEmpty()
                )
                val res = repository.upsertUser(user)
                res.onSuccess {
                    var rollSyncSuffix = ""
                    val rollPasswordToSend = if (!PasswordHasher.isHashed(resolvedPassword)) resolvedPassword else ""
                    if (networkMonitor.isCurrentlyOnline()) {
                        coordinator._busyMessage.value = "Mendaftarkan akun kasir ke server Roll..."
                        val cashierRollRes = withTimeoutOrNull(18_000L) {
                            rollViewModel.rollClient.registerCashierAccount(
                                cashierName = user.nama,
                                username = user.username,
                                password = rollPasswordToSend,
                                cashierCode = generatedToken,
                                storeName = coordinator.storeSettings.value.namaWarung.ifBlank { user.nama },
                                ownerPhone = PhoneNormalizer.normalize628(coordinator.storeSettings.value.noTelepon)
                                    .ifBlank { "628000000000" },
                                email = user.email
                            )
                        }
                        cashierRollRes?.onSuccess { autoRes ->
                            if (autoRes.connected) {
                                rollSyncSuffix = " & terdaftar ke server Roll"
                            }
                        }
                    }
                    if (isNewEmployee) {
                        coordinator.logActivity("Karyawan", "Tambah Karyawan", "${user.nama} (@${user.username}) ditambahkan")
                        coordinator.emitMessage("Karyawan '${user.nama}' tersimpan$rollSyncSuffix! Token: $generatedToken")
                    } else {
                        coordinator.emitMessage("Akun karyawan '${user.nama}' tersimpan!")
                    }
                    onSavedWithToken(generatedToken)
                }.onFailure {
                    coordinator.emitMessage("Gagal menyimpan karyawan: ${PrivateApiClient.extractReadableError(it)}")
                }
            } finally {
                coordinator._isBusy.value = false
            }
        }
    }

    fun loginByCashierToken(token: String, onSuccess: (UserAccount) -> Unit) {
        scope.launch {
            val clean = token.trim()
            if (clean.isBlank()) {
                coordinator.emitMessage("Kode Token Kasir wajib diisi.")
                return@launch
            }
            var matched: UserAccount? = null
            var serverErr: Throwable? = null
            if (networkMonitor.isCurrentlyOnline()) {
                coordinator._isBusy.value = true
                coordinator._busyMessage.value = "Memverifikasi token kasir di server hosting..."
                val serverRes = withTimeoutOrNull(8_000L) {
                    repository.loginByCashierTokenOnServer(clean)
                }
                coordinator._isBusy.value = false
                if (serverRes != null && serverRes.isSuccess) {
                    matched = serverRes.getOrNull()?.user
                } else if (serverRes != null) {
                    serverErr = serverRes.exceptionOrNull()
                }
            }
            if (matched == null) {
                val localUsers = coordinator.users.value.ifEmpty {
                    withContext(Dispatchers.IO) { db.kasirDao().getUsersOnce().map { it.toDomain() } }
                }
                matched = localUsers.firstOrNull {
                    it.tokenKasir.isNotBlank() && it.tokenKasir.equals(clean, ignoreCase = true)
                }
                if (matched == null && coordinator.sessionState.value.isCloudDatabase && networkMonitor.isCurrentlyOnline()) {
                    coordinator._isBusy.value = true
                    coordinator._busyMessage.value = "Menyinkronkan daftar kasir..."
                    withTimeoutOrNull(5_000L) {
                        runCatching { repository.syncUsersOnly() }
                    }
                    val refreshedUsers = withContext(Dispatchers.IO) {
                        db.kasirDao().getUsersOnce().map { it.toDomain() }
                    }
                    matched = refreshedUsers.firstOrNull {
                        it.tokenKasir.isNotBlank() && it.tokenKasir.equals(clean, ignoreCase = true)
                    }
                    coordinator._isBusy.value = false
                }
            }
            if (matched != null) {
                repository.ensureActiveDatabaseSessionForAuth(
                    defaultLabel = matched.nama.ifBlank { "Kasir KU" },
                    seedDefaultOwnerIfEmpty = false
                )
                sessionPrefs.setLoggedInUserId(matched.id, matched.role)
                sessionPrefs.setSelectedUserRole("KARYAWAN")
                sessionPrefs.setProfileSetupCompleted(true)
                SyncCoordinator.onAppForeground(context, force = true)
                rollViewModel.syncRollAfterKasirLogin(
                    email = matched.email,
                    password = "",
                    cashierCode = matched.tokenKasir.ifBlank { clean },
                    username = matched.username,
                    isOwner = matched.isOwner,
                    storeNameHint = coordinator.storeSettings.value.namaWarung.ifBlank { matched.nama },
                    ownerPhoneHint = coordinator.storeSettings.value.noTelepon.ifBlank { matched.noTelepon }
                )
                coordinator.showWelcomeTopPopup(matched)
                triggerPostLoginProfileAndPolicyFlow(isOwner = matched.isOwner, profileCompleted = true)
                onSuccess(matched)
            } else {
                val detail = serverErr?.let { PrivateApiClient.extractReadableError(it) }
                    ?.takeIf { it.isNotBlank() }
                    ?: "Kode Token Kasir tidak valid atau tidak ditemukan."
                coordinator.emitMessage(detail)
            }
        }
    }

    fun loginByCashierCredentials(
        username: String,
        password: String,
        token: String,
        onSuccess: (UserAccount) -> Unit,
        cashierEmail: String = "",
        devicePhone: String = "",
        deviceLabel: String = "Perangkat Kasir"
    ) {
        scope.launch {
            coordinator._deviceAuthError.value = null
            val cleanUser = username.trim()
            val cleanToken = token.trim()
            val normEmail = if (cashierEmail.isNotBlank()) EmailNormalizer.normalizeStrict(cashierEmail) else ""
            val normPhone = if (devicePhone.isNotBlank()) PhoneNormalizer.normalize628(devicePhone) else ""

            if (cleanUser.isBlank() || password.isBlank() || cleanToken.isBlank()) {
                coordinator.emitMessage("Username, kata sandi, dan token kasir dari admin wajib diisi.")
                return@launch
            }

            var matched: UserAccount? = null
            var explicitServerError: String? = null
            if (networkMonitor.isCurrentlyOnline()) {
                coordinator._isBusy.value = true
                coordinator._busyMessage.value = "Memverifikasi username, sandi & token kasir..."
                val serverRes = withTimeoutOrNull(10_000L) {
                    repository.loginByCashierCredentialsOnServer(
                        username = cleanUser,
                        password = password,
                        tokenKasir = cleanToken,
                        cashierEmail = normEmail,
                        devicePhone = normPhone,
                        deviceLabel = deviceLabel
                    )
                }
                coordinator._isBusy.value = false
                if (serverRes != null && serverRes.isSuccess) {
                    matched = serverRes.getOrNull()?.user
                } else if (serverRes != null) {
                    val err = serverRes.exceptionOrNull()
                    val apiErr = err as? PrivateApiException
                    if (apiErr != null && apiErr.statusCode in listOf(400, 401, 403, 409, 410, 422)) {
                        val readable = PrivateApiClient.extractReadableError(err)
                        explicitServerError = readable
                        if (apiErr.errorCode.isNotBlank() || apiErr.statusCode in listOf(403, 409)) {
                            coordinator._deviceAuthError.value = DeviceBindingErrorMapper.map(apiErr.errorCode, readable)
                        }
                    }
                }
            }
            if (explicitServerError != null) {
                coordinator.emitMessage(explicitServerError)
                return@launch
            }
            if (matched == null) {
                val localUsers = coordinator.users.value.ifEmpty {
                    withContext(Dispatchers.IO) { db.kasirDao().getUsersOnce().map { it.toDomain() } }
                }
                val candidate = localUsers.firstOrNull {
                    it.username.trim().equals(cleanUser, ignoreCase = true) &&
                        PasswordHasher.verify(password, it.password) &&
                        it.tokenKasir.isNotBlank() &&
                        it.tokenKasir.equals(cleanToken, ignoreCase = true)
                }
                if (candidate != null && !candidate.statusAkun.equals("ACTIVE", ignoreCase = true)) {
                    val friendly = DeviceBindingErrorMapper.map("ACCOUNT_BLOCKED", "Akun kasir Anda sedang diblokir oleh Admin.")
                    coordinator._deviceAuthError.value = friendly
                    coordinator.emitMessage(friendly.message)
                    return@launch
                }
                matched = candidate
            }
            if (matched != null) {
                coordinator._deviceAuthError.value = null
                repository.ensureActiveDatabaseSessionForAuth(
                    defaultLabel = matched.nama.ifBlank { "Kasir KU" },
                    seedDefaultOwnerIfEmpty = false
                )
                sessionPrefs.setLoggedInUserId(matched.id, matched.role)
                sessionPrefs.setSelectedUserRole("KARYAWAN")
                sessionPrefs.setProfileSetupCompleted(true)
                if (coordinator.sessionState.value.isCloudDatabase) {
                    SyncCoordinator.ensurePeriodicBackgroundSync(context)
                    SyncCoordinator.ensureDailyKeepAlivePing(context)
                    SyncCoordinator.onAppForeground(context, force = true)
                }
                rollViewModel.syncRollAfterKasirLogin(
                    email = matched.email.ifBlank { normEmail },
                    password = password,
                    cashierCode = matched.tokenKasir.ifBlank { cleanToken },
                    username = matched.username.ifBlank { cleanUser },
                    isOwner = matched.isOwner,
                    storeNameHint = coordinator.storeSettings.value.namaWarung.ifBlank { matched.nama },
                    ownerPhoneHint = coordinator.storeSettings.value.noTelepon.ifBlank { matched.noTelepon }
                )
                coordinator.showWelcomeTopPopup(matched)
                triggerPostLoginProfileAndPolicyFlow(isOwner = matched.isOwner, profileCompleted = true)
                onSuccess(matched)
            } else {
                coordinator.emitMessage("Username, kata sandi, atau token kasir tidak sesuai.")
            }
        }
    }

    fun requestPhoneChangeOtp(
        email: String,
        newPhone: String,
        reason: String = "Ganti nomor HP akun",
        deviceLabel: String = "Bebas Device",
        onOtpSent: (String) -> Unit = {},
        onError: (String) -> Unit = {}
    ) {
        scope.launch {
            coordinator._isBusy.value = true
            coordinator._busyMessage.value = "Mengirim kode OTP ganti nomor HP ke email..."
            val res = repository.requestPhoneChangeOtp(
                email = email,
                newPhone = newPhone,
                reason = reason,
                deviceLabel = deviceLabel
            )
            coordinator._isBusy.value = false
            res.onSuccess { msg ->
                val enriched = RollServerConfig.appendOtpRollInfo(msg)
                coordinator.logActivity("Akun", "Kirim OTP Ganti No HP", "$email -> $newPhone")
                coordinator.emitMessage(enriched)
                onOtpSent(enriched)
            }.onFailure { err ->
                val msg = PrivateApiClient.extractReadableError(err)
                coordinator.emitMessage(msg)
                onError(msg)
            }
        }
    }

    fun requestAccountResetOtp(
        email: String,
        onOtpSent: (String) -> Unit = {},
        onError: (String) -> Unit = {}
    ) {
        scope.launch {
            val activeUser = coordinator.currentUser.value
            if (activeUser != null && !activeUser.isOwner) {
                val err = "Hanya Owner / Admin toko yang dapat mereset akun."
                coordinator.emitMessage(err)
                onError(err)
                return@launch
            }
            coordinator._isBusy.value = true
            coordinator._busyMessage.value = "Mengirim kode OTP reset akun ke email..."
            val res = repository.requestAccountResetOtp(email = email)
            coordinator._isBusy.value = false
            res.onSuccess { msg ->
                val enriched = RollServerConfig.appendOtpRollInfo(msg)
                coordinator.logActivity("Akun", "Kirim OTP Reset Akun", EmailNormalizer.normalizeStrict(email))
                coordinator.emitMessage(enriched)
                onOtpSent(enriched)
            }.onFailure { err ->
                val msg = PrivateApiClient.extractReadableError(err)
                coordinator.emitMessage(msg)
                onError(msg)
            }
        }
    }

    fun verifyAccountResetOtpAndResetAccount(
        email: String,
        otpCode: String,
        onSuccess: () -> Unit = {},
        onError: (String) -> Unit = {}
    ) {
        scope.launch {
            val activeUser = coordinator.currentUser.value
            if (activeUser != null && !activeUser.isOwner) {
                val err = "Hanya Owner / Admin toko yang dapat mereset akun."
                coordinator.emitMessage(err)
                onError(err)
                return@launch
            }
            coordinator._isBusy.value = true
            coordinator._busyMessage.value = "Memverifikasi OTP & menghapus seluruh data akun..."
            val res = repository.verifyAccountResetOtpAndPurge(
                email = email,
                otpCode = otpCode
            )
            coordinator._isBusy.value = false
            res.onSuccess { msg ->
                onClearPosSessionState()
                coordinator._deviceAuthError.value = null
                coordinator.dismissWelcomeTopPopup()
                coordinator._accountPurgedNotice.value = msg.ifBlank {
                    "Akun, email, nomor HP, dan seluruh data toko berhasil direset. Silakan daftar akun baru."
                }
                onSuccess()
            }.onFailure { err ->
                val msg = PrivateApiClient.extractReadableError(err)
                coordinator.emitMessage(msg)
                onError(msg)
            }
        }
    }

    fun verifyPhoneChangeOtp(
        email: String,
        newPhone: String,
        otpCode: String,
        deviceLabel: String = "Bebas Device",
        onSuccess: (AuthApiResult) -> Unit = {},
        onError: (String) -> Unit = {}
    ) {
        scope.launch {
            coordinator._isBusy.value = true
            coordinator._busyMessage.value = "Memverifikasi OTP email & memperbarui nomor HP..."
            val res = repository.verifyPhoneChangeOtpAndApply(
                email = email,
                newPhone = newPhone,
                otpCode = otpCode,
                deviceLabel = deviceLabel,
                actor = "OTP:${EmailNormalizer.normalizeStrict(email)}"
            )
            coordinator._isBusy.value = false
            res.onSuccess { authRes ->
                coordinator._deviceAuthError.value = null
                val normNew628 = PhoneNormalizer.normalize628(newPhone)
                coordinator.logActivity("Akun", "Ganti Nomor HP (OTP Email)", "${EmailNormalizer.normalizeStrict(email)} -> $normNew628")
                coordinator.emitMessage(authRes.message.ifBlank { "Nomor HP berhasil diganti ke $normNew628." })
                onSuccess(authRes)
            }.onFailure { err ->
                val msg = PrivateApiClient.extractReadableError(err)
                coordinator.emitMessage(msg)
                onError(msg)
            }
        }
    }

    fun submitDeviceTransferRequest(
        cashierEmail: String,
        requestedDevicePhone: String,
        deviceLabel: String,
        reason: String,
        @Suppress("UNUSED_PARAMETER") sendOtp: Boolean = true,
        onDone: (String) -> Unit = {},
        onError: (String) -> Unit = {}
    ) {
        requestPhoneChangeOtp(
            email = cashierEmail,
            newPhone = requestedDevicePhone,
            reason = reason.ifBlank { "Ganti nomor HP via OTP email" },
            deviceLabel = deviceLabel.ifBlank { "Bebas Device" },
            onOtpSent = onDone,
            onError = onError
        )
    }

    fun confirmDeviceTransferOtp(
        cashierEmail: String,
        newDevicePhone: String,
        deviceLabel: String,
        otpCode: String,
        onDone: (String) -> Unit = {},
        onError: (String) -> Unit = {}
    ) {
        verifyPhoneChangeOtp(
            email = cashierEmail,
            newPhone = newDevicePhone,
            otpCode = otpCode,
            deviceLabel = deviceLabel.ifBlank { "Bebas Device" },
            onSuccess = { authRes ->
                onDone(authRes.message.ifBlank { "Nomor HP berhasil diganti ke ${PhoneNormalizer.normalize628(newDevicePhone)}." })
            },
            onError = onError
        )
    }

    fun refreshAdminDeviceOverview() {
        scope.launch {
            repository.refreshAdminDeviceOverview()
        }
    }

    fun adminUnbindCashierDevice(cashierEmail: String, devicePhone: String) {
        scope.launch {
            coordinator._isBusy.value = true
            coordinator._busyMessage.value = "Melepas ikatan perangkat kasir..."
            val actor = coordinator.currentUser.value?.username?.ifBlank { "Admin" } ?: "Admin"
            val res = repository.unbindCashierDevice(cashierEmail, devicePhone, actor)
            coordinator._isBusy.value = false
            res.onSuccess { msg ->
                coordinator.logActivity("Perangkat", "Unbind Device", "Unbind $cashierEmail ($devicePhone)")
                coordinator.emitMessage(msg)
            }.onFailure { err ->
                coordinator.emitMessage("Gagal unbind perangkat: ${PrivateApiClient.extractReadableError(err)}")
            }
        }
    }

    fun adminTransferCashierDevice(
        cashierEmail: String,
        newDevicePhone: String,
        newDeviceLabel: String,
        otpCode: String = "",
        onDone: () -> Unit = {},
        onError: (String) -> Unit = {}
    ) {
        scope.launch {
            coordinator._isBusy.value = true
            coordinator._busyMessage.value = "Memperbarui nomor HP kasir..."
            val actor = coordinator.currentUser.value?.username?.ifBlank { "Admin" } ?: "Admin"
            val res = repository.transferCashierDevice(
                cashierEmail = cashierEmail,
                newDevicePhone = newDevicePhone,
                newDeviceLabel = newDeviceLabel,
                actor = actor,
                otpCode = otpCode
            )
            coordinator._isBusy.value = false
            res.onSuccess { msg ->
                coordinator.logActivity("Perangkat", "Ganti No HP Kasir", "$cashierEmail -> $newDevicePhone")
                coordinator.emitMessage(msg)
                onDone()
            }.onFailure { err ->
                val readable = PrivateApiClient.extractReadableError(err)
                coordinator.emitMessage("Gagal mengganti nomor HP kasir: $readable")
                onError(readable)
            }
        }
    }

    fun adminSetCashierOrDeviceBlocked(
        cashierEmail: String = "",
        devicePhone: String = "",
        blocked: Boolean,
        userId: String = ""
    ) {
        scope.launch {
            coordinator._isBusy.value = true
            coordinator._busyMessage.value = if (blocked) "Memblokir akun karyawan..." else "Membuka blokir akun karyawan..."
            val actor = coordinator.currentUser.value?.username?.ifBlank { "Admin" } ?: "Admin"
            val res = repository.setCashierOrDeviceBlocked(
                cashierEmail = cashierEmail,
                devicePhone = devicePhone,
                blocked = blocked,
                actor = actor,
                userId = userId
            )
            coordinator._isBusy.value = false
            res.onSuccess { msg ->
                coordinator.logActivity("Karyawan", if (blocked) "Blokir Karyawan" else "Aktifkan Karyawan", userId.ifBlank { cashierEmail }.ifBlank { devicePhone })
                coordinator.emitMessage(msg)
            }.onFailure { err ->
                coordinator.emitMessage("Gagal memperbarui blokir: ${PrivateApiClient.extractReadableError(err)}")
            }
        }
    }

    fun registerAndSendEmailOtp(
        email: String,
        storeName: String,
        phone: String,
        password: String,
        serverUrl: String? = null,
        clientKey: String? = null,
        onOtpSent: (email: String, infoMessage: String) -> Unit,
        onAutoVerified: (UserAccount) -> Unit,
        onError: (String) -> Unit = {}
    ) {
        val cleanEmail = email.trim()
        val cleanStore = storeName.trim()
        val normPhone628 = PhoneNormalizer.normalize628(phone)
        val normPhone08 = PhoneNormalizer.normalize08OrNull(phone).orEmpty()
        if (cleanStore.isBlank()) {
            val msg = "Nama toko / usaha wajib diisi."
            coordinator.emitMessage(msg)
            onError(msg)
            return
        }
        if (cleanEmail.isBlank() || !cleanEmail.contains("@")) {
            val msg = "Masukkan format email yang valid."
            coordinator.emitMessage(msg)
            onError(msg)
            return
        }
        if (normPhone628.isBlank() || normPhone08.isBlank()) {
            val msg = "Nomor HP / WhatsApp wajib diisi dengan format valid (08... atau 628..., 10-14 digit)."
            coordinator.emitMessage(msg)
            onError(msg)
            return
        }
        if (password.length < 6) {
            val msg = "Kata sandi minimal 6 karakter."
            coordinator.emitMessage(msg)
            onError(msg)
            return
        }
        if (!networkMonitor.isCurrentlyOnline()) {
            val msg = "Registrasi akun baru membutuhkan koneksi internet aktif ke server hosting."
            coordinator.emitMessage(msg)
            onError(msg)
            return
        }
        scope.launch {
            coordinator._isBusy.value = true
            coordinator._busyMessage.value = "Mendaftarkan akun & mengirim kode OTP 6 digit ke email..."
            if (serverUrl != null || clientKey != null) {
                repository.saveServerConnectionSettings(
                    baseUrl = (serverUrl ?: coordinator.apiBaseUrl.value).trim(),
                    clientKey = (clientKey ?: coordinator.apiClientKey.value).trim()
                )
            }
            val res = repository.registerAccountOnServer(
                name = "",
                storeName = cleanStore,
                email = cleanEmail,
                phone = normPhone628,
                password = password,
                otpCode = ""
            )
            res.onSuccess { authRes ->
                if (authRes.token.isNotBlank() && !authRes.requiresVerification) {
                    finalizeRegisteredAdminSession(
                        authRes = authRes,
                        emailHint = cleanEmail,
                        cleanStore = cleanStore,
                        normPhone628 = normPhone628,
                        normPhone08 = normPhone08,
                        password = password,
                        onSuccess = onAutoVerified
                    )
                    coordinator._isBusy.value = false
                } else {
                    coordinator._isBusy.value = false
                    val baseInfo = authRes.message.ifBlank {
                        "Kode OTP 6 digit telah dikirim ke $cleanEmail (berlaku 10 menit). Periksa Kotak Masuk (Inbox) atau folder Spam."
                    }
                    val info = RollServerConfig.appendOtpRollInfo(baseInfo)
                    coordinator.emitMessage(info)
                    onOtpSent(cleanEmail, info)
                }
            }.onFailure { err ->
                coordinator._isBusy.value = false
                val msg = "Gagal mendaftar / mengirim OTP: ${PrivateApiClient.extractReadableError(err)}"
                coordinator.emitMessage(msg)
                onError(msg)
            }
        }
    }

    fun verifyEmailRegistrationOtp(
        email: String,
        otpCode: String,
        storeName: String = "",
        phone: String = "",
        password: String = "",
        serverUrl: String? = null,
        clientKey: String? = null,
        onSuccess: (UserAccount) -> Unit,
        onError: (String) -> Unit = {}
    ) {
        val cleanEmail = email.trim()
        val cleanOtp = otpCode.filter(Char::isDigit).take(6)
        if (cleanEmail.isBlank() || !cleanEmail.contains("@")) {
            val msg = "Alamat email tidak valid."
            coordinator.emitMessage(msg)
            onError(msg)
            return
        }
        if (cleanOtp.length != 6) {
            val msg = "Masukkan 6 digit kode OTP yang dikirim ke email Anda."
            coordinator.emitMessage(msg)
            onError(msg)
            return
        }
        if (!networkMonitor.isCurrentlyOnline()) {
            val msg = "Verifikasi OTP membutuhkan koneksi internet aktif."
            coordinator.emitMessage(msg)
            onError(msg)
            return
        }
        scope.launch {
            coordinator._isBusy.value = true
            coordinator._busyMessage.value = "Memverifikasi kode OTP 6 digit..."
            try {
                if (serverUrl != null || clientKey != null) {
                    repository.saveServerConnectionSettings(
                        baseUrl = (serverUrl ?: coordinator.apiBaseUrl.value).trim(),
                        clientKey = (clientKey ?: coordinator.apiClientKey.value).trim()
                    )
                }
                val res = repository.verifyRegistrationOtpOnServer(cleanEmail, cleanOtp, password = password)
                res.onSuccess { authRes ->
                    val resolvedStore = storeName.trim().ifBlank {
                        authRes.storeSettings?.namaWarung?.ifBlank { authRes.user.nama } ?: authRes.user.nama
                    }
                    val rawPhone = phone.ifBlank { authRes.user.noTelepon }
                    val norm628 = PhoneNormalizer.normalize628(rawPhone)
                    val norm08 = PhoneNormalizer.normalize08OrNull(rawPhone).orEmpty()
                    finalizeRegisteredAdminSession(
                        authRes = authRes,
                        emailHint = cleanEmail,
                        cleanStore = resolvedStore,
                        normPhone628 = norm628,
                        normPhone08 = norm08,
                        password = password,
                        onSuccess = onSuccess
                    )
                }.onFailure { err ->
                    val msg = PrivateApiClient.extractReadableError(err)
                    coordinator.emitMessage(msg)
                    onError(msg)
                }
            } finally {
                coordinator._isBusy.value = false
            }
        }
    }

    fun resendEmailRegistrationOtp(
        email: String,
        phone: String = "",
        serverUrl: String? = null,
        clientKey: String? = null,
        onSent: (String) -> Unit,
        onError: (String) -> Unit = {}
    ) {
        val cleanEmail = email.trim()
        if (cleanEmail.isBlank() || !cleanEmail.contains("@")) {
            val msg = "Masukkan alamat email yang valid."
            coordinator.emitMessage(msg)
            onError(msg)
            return
        }
        if (!networkMonitor.isCurrentlyOnline()) {
            val msg = "Tidak ada koneksi internet aktif untuk mengirim ulang OTP."
            coordinator.emitMessage(msg)
            onError(msg)
            return
        }
        scope.launch {
            coordinator._isBusy.value = true
            coordinator._busyMessage.value = "Mengirim ulang kode OTP 6 digit ke email..."
            if (serverUrl != null || clientKey != null) {
                repository.saveServerConnectionSettings(
                    baseUrl = (serverUrl ?: coordinator.apiBaseUrl.value).trim(),
                    clientKey = (clientKey ?: coordinator.apiClientKey.value).trim()
                )
            }
            val res = repository.resendRegistrationOtp(cleanEmail, PhoneNormalizer.normalize628(phone))
            coordinator._isBusy.value = false
            res.onSuccess { msg ->
                val baseResolved = msg.ifBlank {
                    "Kode OTP 6 digit baru telah dikirim ke $cleanEmail. Periksa Kotak Masuk (Inbox) atau folder Spam."
                }
                val resolved = RollServerConfig.appendOtpRollInfo(baseResolved)
                coordinator.emitMessage(resolved)
                onSent(resolved)
            }.onFailure { err ->
                val msg = "Gagal mengirim ulang OTP: ${PrivateApiClient.extractReadableError(err)}"
                coordinator.emitMessage(msg)
                onError(msg)
            }
        }
    }

    private suspend fun finalizeRegisteredAdminSession(
        authRes: AuthApiResult,
        emailHint: String = "",
        cleanStore: String,
        normPhone628: String,
        normPhone08: String,
        password: String,
        onSuccess: (UserAccount) -> Unit
    ) {
        val sanitizedOwnerNama = sanitizeDefaultOwnerName(authRes.user.nama)
        val resolvedEmail = authRes.user.email.trim().ifBlank { emailHint.trim() }
        val registeredUser = authRes.user.copy(
            nama = sanitizedOwnerNama,
            email = resolvedEmail,
            noTelepon = authRes.user.noTelepon.ifBlank { normPhone628 },
            password = ""
        )
        val updatedStore = (authRes.storeSettings ?: coordinator.storeSettings.value).copy(
            namaWarung = cleanStore.ifBlank { (authRes.storeSettings ?: coordinator.storeSettings.value).namaWarung },
            noTelepon = normPhone08.ifBlank { (authRes.storeSettings ?: coordinator.storeSettings.value).noTelepon }
        )
        repository.saveStoreSettings(updatedStore)
        sessionPrefs.saveStoreProfileBackup(
            updatedStore.namaWarung,
            updatedStore.alamat,
            updatedStore.noTelepon,
            updatedStore.catatanStruk,
            updatedStore.logoUrl
        )
        sessionPrefs.saveOwnerProfileBackup(registeredUser.nama, registeredUser.fotoUrl)
        sessionPrefs.setLoggedInUserId(registeredUser.id, registeredUser.role)
        sessionPrefs.setSelectedUserRole("OWNER")
        sessionPrefs.setProfileSetupCompleted(true)
        SyncCoordinator.onAppForeground(context, force = true)

        val regEmail = registeredUser.email.trim().lowercase().ifBlank {
            emailHint.trim().lowercase().ifBlank {
                coordinator.sessionState.value.connectionLabel.trim().lowercase()
            }
        }
        val regPass = password.takeIf { it.isNotBlank() && !PasswordHasher.isHashed(it) }.orEmpty()
        if (regEmail.isNotBlank() && regPass.length >= 6 && networkMonitor.isCurrentlyOnline()) {
            coordinator._busyMessage.value = "Mendaftarkan toko ke server Roll..."
            val resolvedStoreName = updatedStore.namaWarung.ifBlank { cleanStore }
            val resolvedWa = normPhone628.ifBlank { registeredUser.noTelepon }.ifBlank { "628000000000" }
            val rollRegRes = withTimeoutOrNull(25_000L) {
                rollViewModel.rollClient.registerAndAutoConnect(
                    storeName = resolvedStoreName,
                    ownerPhone = resolvedWa,
                    email = regEmail,
                    password = regPass,
                    ownerName = registeredUser.nama.ifBlank { resolvedStoreName },
                    deviceInfo = coordinator.buildRollDeviceLabel()
                )
            }
            if (rollRegRes != null) {
                rollRegRes.onSuccess {
                    rollViewModel.clearExpiredModalForAutoConnect()
                    coordinator.emitMessage("Toko terdaftar & terhubung otomatis ke Roll Server!")
                }.onFailure { err ->
                    coordinator.emitMessage("Akun Kasir KU aktif. Sinkronisasi Roll Server: ${err.message ?: "akan disinkronkan ulang saat online."}")
                }
            } else {
                coordinator.emitMessage("Akun Kasir KU aktif. Sinkronisasi Roll Server tertunda karena jaringan.")
            }
        }

        coordinator.showWelcomeTopPopup(registeredUser)
        triggerPostLoginProfileAndPolicyFlow(isOwner = true, profileCompleted = true)
        onSuccess(registeredUser)
    }

    fun sendAdminRegistrationOtp(
        email: String,
        phone: String,
        serverUrl: String? = null,
        clientKey: String? = null,
        onCodeSent: () -> Unit,
        onError: (String) -> Unit = {}
    ) {
        val cleanEmail = email.trim()
        val normPhone628 = PhoneNormalizer.normalize628(phone)
        if (cleanEmail.isBlank() || !cleanEmail.contains("@")) {
            val msg = "Masukkan email admin yang valid."
            coordinator.emitMessage(msg)
            onError(msg)
            return
        }
        if (normPhone628.isBlank() || PhoneNormalizer.normalize08OrNull(phone).isNullOrBlank()) {
            val msg = "Masukkan Nomor HP / WhatsApp yang valid (contoh: 08123456789 atau +62812...)."
            coordinator.emitMessage(msg)
            onError(msg)
            return
        }
        if (!networkMonitor.isCurrentlyOnline()) {
            val msg = "Tidak ada koneksi internet aktif. Sambungkan internet untuk mengirim OTP ke server."
            coordinator.emitMessage(msg)
            onError(msg)
            return
        }
        scope.launch {
            coordinator._isBusy.value = true
            coordinator._busyMessage.value = "Mengirim kode OTP verifikasi ke server..."
            if (serverUrl != null || clientKey != null) {
                repository.saveServerConnectionSettings(
                    baseUrl = (serverUrl ?: coordinator.apiBaseUrl.value).trim(),
                    clientKey = (clientKey ?: coordinator.apiClientKey.value).trim()
                )
            }
            val res = repository.sendRegistrationOtp(cleanEmail, normPhone628)
            coordinator._isBusy.value = false
            res.onSuccess { msg ->
                val baseResolved = msg.ifBlank {
                    "Kode verifikasi OTP telah dikirim ke $cleanEmail & $normPhone628. Periksa Kotak Masuk (Inbox) atau folder Spam."
                }
                coordinator.emitMessage(RollServerConfig.appendOtpRollInfo(baseResolved))
                onCodeSent()
            }.onFailure { err ->
                val msg = "Gagal mengirim OTP: ${PrivateApiClient.extractReadableError(err)}"
                coordinator.emitMessage(msg)
                onError(msg)
            }
        }
    }

    fun registerAdmin(
        email: String,
        storeName: String,
        phone: String,
        password: String,
        otpCode: String,
        serverUrl: String? = null,
        clientKey: String? = null,
        onSuccess: (UserAccount) -> Unit,
        onError: (String) -> Unit = {}
    ) {
        val cleanEmail = email.trim()
        val cleanStore = storeName.trim()
        val normPhone628 = PhoneNormalizer.normalize628(phone)
        val normPhone08 = PhoneNormalizer.normalize08OrNull(phone).orEmpty()
        if (cleanEmail.isBlank() || !cleanEmail.contains("@")) {
            val msg = "Masukkan format email yang valid."
            coordinator.emitMessage(msg)
            onError(msg)
            return
        }
        if (cleanStore.isBlank()) {
            val msg = "Nama toko / usaha wajib diisi."
            coordinator.emitMessage(msg)
            onError(msg)
            return
        }
        if (password.length < 6) {
            val msg = "Kata sandi minimal 6 karakter."
            coordinator.emitMessage(msg)
            onError(msg)
            return
        }
        if (otpCode.isBlank()) {
            val msg = "Kode verifikasi (OTP) wajib diisi."
            coordinator.emitMessage(msg)
            onError(msg)
            return
        }
        if (normPhone628.isBlank() || normPhone08.isBlank()) {
            val msg = "Nomor HP / WhatsApp wajib diisi dengan format valid (08... atau 628..., 10-14 digit)."
            coordinator.emitMessage(msg)
            onError(msg)
            return
        }
        if (!networkMonitor.isCurrentlyOnline()) {
            val msg = "Registrasi akun baru membutuhkan koneksi internet aktif ke server hosting."
            coordinator.emitMessage(msg)
            onError(msg)
            return
        }
        scope.launch {
            coordinator._isBusy.value = true
            coordinator._busyMessage.value = "Mendaftarkan akun & menyinkronkan Nomor HP ke server..."
            try {
                if (serverUrl != null || clientKey != null) {
                    repository.saveServerConnectionSettings(
                        baseUrl = (serverUrl ?: coordinator.apiBaseUrl.value).trim(),
                        clientKey = (clientKey ?: coordinator.apiClientKey.value).trim()
                    )
                }
                val res = repository.registerAccountOnServer(
                    name = "",
                    storeName = cleanStore,
                    email = cleanEmail,
                    phone = normPhone628,
                    password = password,
                    otpCode = otpCode.trim()
                )
                res.onSuccess { authRes ->
                    finalizeRegisteredAdminSession(
                        authRes = authRes,
                        emailHint = cleanEmail,
                        cleanStore = cleanStore,
                        normPhone628 = normPhone628,
                        normPhone08 = normPhone08,
                        password = password,
                        onSuccess = onSuccess
                    )
                }.onFailure { err ->
                    val msg = "Gagal mendaftarkan akun: ${PrivateApiClient.extractReadableError(err)}"
                    coordinator.emitMessage(msg)
                    onError(msg)
                }
            } finally {
                coordinator._isBusy.value = false
            }
        }
    }

    fun resetCashierToken(userId: String, onTokenReset: (String) -> Unit) {
        scope.launch {
            val target = coordinator.users.value.firstOrNull { it.id == userId } ?: return@launch
            val newToken = "KASIR-" + (100000..999999).random()
            val updated = target.copy(tokenKasir = newToken)
            repository.upsertUser(updated).onSuccess {
                if (networkMonitor.isCurrentlyOnline()) {
                    val rollPass = if (!PasswordHasher.isHashed(target.password)) target.password else ""
                    withTimeoutOrNull(12_000L) {
                        rollViewModel.rollClient.registerCashierAccount(
                            cashierName = target.nama,
                            username = target.username,
                            password = rollPass,
                            cashierCode = newToken,
                            storeName = coordinator.storeSettings.value.namaWarung.ifBlank { target.nama },
                            ownerPhone = PhoneNormalizer.normalize628(coordinator.storeSettings.value.noTelepon)
                                .ifBlank { "628000000000" },
                            email = target.email
                        )
                    }
                }
                coordinator.emitMessage("Token kasir berhasil direset.")
                onTokenReset(newToken)
            }
        }
    }

    fun deleteCashier(user: UserAccount) {
        if (user.isOwner) return
        scope.launch {
            coordinator._isBusy.value = true
            coordinator._busyMessage.value = "Menghapus akun karyawan..."
            val res = repository.deleteUser(user.id)
            coordinator._isBusy.value = false
            res.onSuccess { coordinator.emitMessage("Karyawan '${user.nama}' dihapus.") }
                .onFailure { coordinator.emitMessage("Gagal menghapus karyawan: ${PrivateApiClient.extractReadableError(it)}") }
        }
    }

    fun updateOwnerProfile(nama: String, fotoUrl: String, onDone: () -> Unit) {
        val owner = coordinator.currentUser.value ?: return
        val cleanName = nama.trim()
        scope.launch {
            coordinator._isBusy.value = true
            coordinator._busyMessage.value = "Memperbarui profil Owner..."
            val res = repository.upsertUser(owner.copy(nama = cleanName, fotoUrl = fotoUrl))
            sessionPrefs.saveOwnerProfileBackup(cleanName, fotoUrl, clearIfBlank = true)
            coordinator._isBusy.value = false
            res.onSuccess {
                coordinator.emitMessage("Profil Owner berhasil diperbarui!")
                onDone()
            }.onFailure {
                coordinator.emitMessage("Gagal memperbarui profil: ${PrivateApiClient.extractReadableError(it)}")
            }
        }
    }

    fun changeOwnerPassword(oldPass: String, newPass: String, onDone: () -> Unit) {
        val owner = coordinator.currentUser.value ?: return
        if (newPass.length < 4) {
            coordinator.emitMessage("Kata sandi baru minimal 4 karakter.")
            return
        }
        scope.launch {
            coordinator._isBusy.value = true
            coordinator._busyMessage.value = "Memverifikasi & mengubah kata sandi Owner..."
            val hasLocalNonBcryptHash = owner.password.isNotBlank() && !owner.password.startsWith("$2")
            val oldMatches = if (hasLocalNonBcryptHash) {
                PasswordHasher.verify(oldPass, owner.password)
            } else if (networkMonitor.isCurrentlyOnline()) {
                val identifier = owner.email.ifBlank { owner.username }
                repository.loginOnServer(identifier, oldPass).isSuccess
            } else {
                false
            }
            if (!oldMatches) {
                coordinator._isBusy.value = false
                coordinator.emitMessage("Kata sandi lama tidak sesuai.")
                return@launch
            }
            val hashedNewPass = PasswordHasher.hashIfNeeded(newPass)
            val res = repository.upsertUser(owner.copy(password = hashedNewPass))
            coordinator._isBusy.value = false
            res.onSuccess {
                coordinator.emitMessage("Kata sandi berhasil diubah!")
                onDone()
            }.onFailure {
                coordinator.emitMessage("Gagal mengubah kata sandi: ${PrivateApiClient.extractReadableError(it)}")
            }
        }
    }

    fun completeOwnerAndStoreProfilePopup(
        ownerName: String,
        storeName: String,
        address: String,
        phone: String,
        receiptNote: String,
        onDone: () -> Unit = {}
    ) {
        val cleanOwner = ownerName.trim()
        val cleanStore = storeName.trim()
        val norm628 = PhoneNormalizer.normalize628(phone)
        val phone08 = PhoneNormalizer.normalize08OrNull(phone).orEmpty()
        if (cleanOwner.isBlank() || cleanStore.isBlank()) {
            coordinator.emitMessage("Nama Owner dan Nama Warung / Toko wajib diisi.")
            return
        }
        if (norm628.isBlank() || phone08.isBlank()) {
            coordinator.emitMessage("Nomor Telepon / WhatsApp wajib diisi dalam format 08... atau 628... (10-14 digit).")
            return
        }
        scope.launch {
            val activeOwnerId = coordinator.currentUser.value?.takeIf { it.isOwner }?.id
                ?: coordinator.users.value.firstOrNull { it.isOwner }?.id
                ?: "USR-OWNER"
            if (repository.isPhoneUsedByOtherAccount(
                    normalized628 = norm628,
                    excludeUserId = activeOwnerId,
                    excludeOwnerAccounts = true
                )
            ) {
                coordinator.emitMessage("Nomor HP sudah terdaftar pada akun lain.")
                return@launch
            }
            coordinator._isBusy.value = true
            coordinator._busyMessage.value = "Menyimpan profil Owner & toko..."
            val ownerAccount = coordinator.users.value.firstOrNull {
                it.id == "USR-OWNER" || it.isOwner
            } ?: UserAccount(
                id = "USR-OWNER",
                nama = cleanOwner,
                username = "owner",
                password = PasswordHasher.hashIfNeeded("owner123"),
                role = "Owner",
                email = coordinator.sessionState.value.connectionLabel
            )
            val updatedOwner = ownerAccount.copy(nama = cleanOwner, noTelepon = norm628)
            val ownerRes = repository.upsertUser(updatedOwner)
            if (ownerRes.isFailure) {
                coordinator._isBusy.value = false
                coordinator.emitMessage(ownerRes.exceptionOrNull()?.message ?: "Gagal menyimpan profil Owner.")
                return@launch
            }
            sessionPrefs.saveOwnerProfileBackup(cleanOwner, updatedOwner.fotoUrl)

            val updatedStore = coordinator.storeSettings.value.copy(
                namaWarung = cleanStore,
                alamat = address.trim(),
                noTelepon = phone08,
                catatanStruk = receiptNote.trim().ifBlank { coordinator.storeSettings.value.catatanStruk }
            )
            val storeRes = repository.saveStoreSettings(updatedStore)
            sessionPrefs.saveStoreProfileBackup(
                updatedStore.namaWarung,
                updatedStore.alamat,
                updatedStore.noTelepon,
                updatedStore.catatanStruk,
                updatedStore.logoUrl
            )
            sessionPrefs.setProfileSetupCompleted(true)
            coordinator._isBusy.value = false
            if (_pendingPolicyNoticeAfterProfile.value) {
                _pendingPolicyNoticeAfterProfile.value = false
                _showServicePrivacyNoticeDialog.value = true
            }
            storeRes.onSuccess {
                coordinator.emitMessage("Profil toko tersimpan!")
                onDone()
            }.onFailure { err ->
                coordinator.emitMessage("Profil tersimpan (${PrivateApiClient.extractReadableError(err)}).")
                onDone()
            }
        }
    }
}
