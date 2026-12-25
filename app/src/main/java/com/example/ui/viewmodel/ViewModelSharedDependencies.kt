package com.example.ui.viewmodel

import android.app.Application
import android.content.Context
import android.os.Build
import com.example.BuildConfig
import com.example.data.local.KasirDatabase
import com.example.data.local.LocalPosExtrasStore
import com.example.data.local.SessionPreferences
import com.example.data.local.StoreProfileBackup
import com.example.data.remote.KasirRepository
import com.example.data.remote.PrivateApiClient
import com.example.domain.model.ActivityLog
import com.example.domain.model.CashFlowRecord
import com.example.domain.model.CashierDeviceRecord
import com.example.domain.model.CustomItemHistory
import com.example.domain.model.Customer
import com.example.domain.model.DashboardQuickMenu
import com.example.domain.model.DeviceAuditLogRecord
import com.example.domain.model.DeviceBindingUiStatus
import com.example.domain.model.DeviceTransferRequestRecord
import com.example.domain.model.FriendlyDeviceAuthError
import com.example.domain.model.KeepScreenOnMode
import com.example.domain.model.LoyaltyConfig
import com.example.domain.model.Product
import com.example.domain.model.ProductDiscount
import com.example.domain.model.PromoVoucher
import com.example.domain.model.RollServerConfig
import com.example.domain.model.SalesReturnRecord
import com.example.domain.model.ScannerSettings
import com.example.domain.model.ServerKeepAliveStatus
import com.example.domain.model.SessionState
import com.example.domain.model.ShiftClosingRecord
import com.example.domain.model.StockMovement
import com.example.domain.model.StockOpnameRecord
import com.example.domain.model.StoreSettings
import com.example.domain.model.Supplier
import com.example.domain.model.TransactionRecord
import com.example.domain.model.UserAccount
import com.example.sync.SyncCoordinator
import com.example.sync.SyncStatus
import com.example.util.Formatters
import com.example.util.NetworkConnectivityMonitor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

sealed interface ServerConnectionStatus {
    data object NotConfigured : ServerConnectionStatus
    data class Checking(val url: String) : ServerConnectionStatus
    data class ValidConnected(val url: String, val checkedAt: String) : ServerConnectionStatus
    data class Disconnected(
        val url: String,
        val reason: String,
        val hasSavedCredentials: Boolean
    ) : ServerConnectionStatus
}

internal data class Quad<A, B, C, D>(
    val first: A,
    val second: B,
    val third: C,
    val fourth: D
)

/**
 * Shared coordinator that provides reactive application state, repository access,
 * and cross-domain event/busy signaling for modular domain ViewModels.
 */
class KasirUiCoordinator(
    val application: Application,
    val scope: CoroutineScope
) {
    val context: Context = application.applicationContext
    val sessionPrefs = SessionPreferences(context)
    val db: KasirDatabase = KasirDatabase.getInstance(context)
    val networkMonitor = NetworkConnectivityMonitor(context)
    val repository = KasirRepository(
        context = context,
        dao = db.kasirDao(),
        sessionPrefs = sessionPrefs,
        networkMonitor = networkMonitor
    )

    val isOnline: StateFlow<Boolean> = networkMonitor.isOnline

    val sessionState: StateFlow<SessionState> = repository.sessionFlow
        .stateIn(scope, SharingStarted.Eagerly, SessionState())

    val deviceBindingStatus: StateFlow<DeviceBindingUiStatus> = repository.deviceBindingStatusFlow
        .stateIn(scope, SharingStarted.Eagerly, DeviceBindingUiStatus())

    val cashierDevices: StateFlow<List<CashierDeviceRecord>> = repository.cashierDevicesFlow
        .stateIn(scope, SharingStarted.Eagerly, emptyList())

    val deviceTransferRequests: StateFlow<List<DeviceTransferRequestRecord>> = repository.deviceTransferRequestsFlow
        .stateIn(scope, SharingStarted.Eagerly, emptyList())

    val deviceAuditLogs: StateFlow<List<DeviceAuditLogRecord>> = repository.deviceAuditLogsFlow
        .stateIn(scope, SharingStarted.Eagerly, emptyList())

    val _deviceAuthError = MutableStateFlow<FriendlyDeviceAuthError?>(null)
    val deviceAuthError: StateFlow<FriendlyDeviceAuthError?> = _deviceAuthError.asStateFlow()

    val users: StateFlow<List<UserAccount>> = repository.usersFlow
        .stateIn(scope, SharingStarted.Eagerly, emptyList())

    val customers: StateFlow<List<Customer>> = repository.customersFlow
        .stateIn(scope, SharingStarted.Eagerly, emptyList())

    val products: StateFlow<List<Product>> = repository.productsFlow
        .stateIn(scope, SharingStarted.Eagerly, emptyList())

    val transactions: StateFlow<List<TransactionRecord>> = repository.transactionsFlow
        .stateIn(scope, SharingStarted.Eagerly, emptyList())

    val cashFlows: StateFlow<List<CashFlowRecord>> = repository.cashFlowsFlow
        .stateIn(scope, SharingStarted.Eagerly, emptyList())

    val suppliers: StateFlow<List<Supplier>> = repository.suppliersFlow
        .stateIn(scope, SharingStarted.Eagerly, emptyList())

    val stockMovements: StateFlow<List<StockMovement>> = repository.stockMovementsFlow
        .stateIn(scope, SharingStarted.Eagerly, emptyList())

    val stockOpnames: StateFlow<List<StockOpnameRecord>> = repository.stockOpnamesFlow
        .stateIn(scope, SharingStarted.Eagerly, emptyList())

    val productDiscounts: StateFlow<List<ProductDiscount>> = repository.productDiscountsFlow
        .stateIn(scope, SharingStarted.Eagerly, emptyList())

    val activityLogs: StateFlow<List<ActivityLog>> = repository.activityLogsFlow
        .stateIn(scope, SharingStarted.Eagerly, emptyList())

    val tutupKasirRecords: StateFlow<List<ShiftClosingRecord>> = repository.tutupKasirFlow
        .stateIn(scope, SharingStarted.Eagerly, emptyList())

    val promoVouchers: StateFlow<List<PromoVoucher>> = repository.promoVouchersFlow
        .stateIn(scope, SharingStarted.Eagerly, emptyList())

    val salesReturns: StateFlow<List<SalesReturnRecord>> = repository.salesReturnsFlow
        .stateIn(scope, SharingStarted.Eagerly, emptyList())

    val customItemsHistory: StateFlow<List<CustomItemHistory>> = repository.customItemsHistoryFlow
        .stateIn(scope, SharingStarted.Eagerly, emptyList())

    val loyaltyConfig: StateFlow<LoyaltyConfig> = repository.loyaltyConfigFlow
        .stateIn(scope, SharingStarted.Eagerly, LoyaltyConfig())

    val keepAliveStatus: StateFlow<ServerKeepAliveStatus> = sessionPrefs.keepAliveStatusFlow
        .stateIn(scope, SharingStarted.Eagerly, ServerKeepAliveStatus())

    val scannerSettings: StateFlow<ScannerSettings> = sessionPrefs.scannerSettingsFlow
        .stateIn(scope, SharingStarted.Eagerly, ScannerSettings())

    val profileSetupCompleted: StateFlow<Boolean> = sessionPrefs.profileSetupCompletedFlow
        .stateIn(scope, SharingStarted.Eagerly, true)

    val savedOwnerProfile: StateFlow<Pair<String, String>> = sessionPrefs.savedOwnerProfileFlow
        .stateIn(scope, SharingStarted.Eagerly, "" to "")

    val savedStoreProfileBackup: StateFlow<StoreProfileBackup> = sessionPrefs.savedStoreProfileBackupFlow
        .stateIn(scope, SharingStarted.Eagerly, StoreProfileBackup())

    val quickAccessMenuIds: StateFlow<List<String>> = sessionPrefs.quickAccessMenusFlow
        .stateIn(scope, SharingStarted.Eagerly, DashboardQuickMenu.DEFAULT_IDS)

    val webAppUrl: StateFlow<String> = sessionPrefs.webAppUrlFlow
        .stateIn(scope, SharingStarted.Eagerly, SessionPreferences.DEFAULT_WEB_APP_URL)

    val localDailyTransactionCount: StateFlow<Int> = sessionPrefs.localDailyTransactionCountFlow
        .stateIn(scope, SharingStarted.Eagerly, 0)

    val pendingSyncCount: StateFlow<Int> = repository.pendingSyncCountFlow
        .stateIn(scope, SharingStarted.Eagerly, 0)

    val syncStatus: StateFlow<SyncStatus> = SyncCoordinator.syncStatus

    val apiBaseUrl: StateFlow<String> = sessionPrefs.apiBaseUrlFlow
        .stateIn(scope, SharingStarted.Eagerly, PrivateApiClient.resolveDefaultBaseUrl())

    val hostingStoreIdFromToken: StateFlow<String> = sessionPrefs.apiAuthTokenFlow
        .map { token ->
            val fromToken = LocalPosExtrasStore.extractStoreIdFromJwt(token)
            if (fromToken.isNotBlank() && LocalPosExtrasStore.getHostingStoreId(context).isBlank()) {
                LocalPosExtrasStore.saveHostingStoreId(context, fromToken)
            }
            fromToken
        }
        .stateIn(scope, SharingStarted.Eagerly, LocalPosExtrasStore.getHostingStoreId(context))

    val apiClientKey: StateFlow<String> = sessionPrefs.apiClientKeyFlow
        .map { saved ->
            PrivateApiClient.sanitizeClientKey(saved)
                .ifBlank { PrivateApiClient.sanitizeClientKey(BuildConfig.API_CLIENT_KEY) }
        }
        .stateIn(
            scope,
            SharingStarted.Eagerly,
            PrivateApiClient.sanitizeClientKey(BuildConfig.API_CLIENT_KEY)
        )

    val _serverConnectionStatus = MutableStateFlow<ServerConnectionStatus>(ServerConnectionStatus.NotConfigured)
    val serverConnectionStatus: StateFlow<ServerConnectionStatus> = _serverConnectionStatus.asStateFlow()

    val isDarkTheme: StateFlow<Boolean> = sessionPrefs.isDarkThemeFlow
        .stateIn(scope, SharingStarted.Eagerly, false)

    val keepScreenOnMode: StateFlow<KeepScreenOnMode> = sessionPrefs.keepScreenOnModeFlow
        .stateIn(scope, SharingStarted.Eagerly, KeepScreenOnMode.TRANSACTION_ONLY)

    val storeSettings: StateFlow<StoreSettings> = repository.storeSettingsFlow
        .stateIn(scope, SharingStarted.Eagerly, StoreSettings())

    val currentUser: StateFlow<UserAccount?> = combine(sessionState, users) { sess, list ->
        list.firstOrNull { it.id == sess.loggedInUserId }
    }.stateIn(scope, SharingStarted.Eagerly, null)

    val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    val _busyMessage = MutableStateFlow("")
    val busyMessage: StateFlow<String> = _busyMessage.asStateFlow()

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val events: SharedFlow<String> = _events.asSharedFlow()

    val _welcomeTopPopup = MutableStateFlow<String?>(null)
    val welcomeTopPopup: StateFlow<String?> = _welcomeTopPopup.asStateFlow()

    val _accountPurgedNotice = MutableStateFlow<String?>(null)
    val accountPurgedNotice: StateFlow<String?> = _accountPurgedNotice.asStateFlow()

    val transactionRetentionDays: StateFlow<Int> = sessionPrefs.transactionRetentionDaysFlow
        .stateIn(scope, SharingStarted.Eagerly, SessionPreferences.DEFAULT_RETENTION_DAYS)

    val selectedUserRole: StateFlow<String> = sessionPrefs.selectedUserRoleFlow
        .stateIn(scope, SharingStarted.Eagerly, "")

    val privacyPolicyAccepted: StateFlow<Boolean> = sessionPrefs.privacyPolicyAcceptedFlow
        .stateIn(scope, SharingStarted.Eagerly, false)

    val developerModeEnabled: StateFlow<Boolean> = sessionPrefs.developerModeEnabledFlow
        .stateIn(scope, SharingStarted.Eagerly, false)

    val privacyPolicyUrl: StateFlow<String> = sessionPrefs.privacyPolicyUrlFlow
        .stateIn(scope, SharingStarted.Eagerly, RollServerConfig.PRIVACY_POLICY_URL)

    val accountDeletionUrl: StateFlow<String> = sessionPrefs.accountDeletionUrlFlow
        .stateIn(scope, SharingStarted.Eagerly, RollServerConfig.ACCOUNT_DELETION_URL)

    private var welcomePopupAutoDismissJob: Job? = null

    fun emitMessage(msg: String) {
        val clean = msg.trim()
        if (clean.isBlank()) return
        _events.tryEmit(clean)
    }

    fun showWelcomeTopPopup(user: UserAccount) {
        welcomePopupAutoDismissJob?.cancel()
        val displayName = user.nama.trim().ifBlank {
            user.username.trim().ifBlank { user.role.ifBlank { "Pengguna" } }
        }
        val displayRole = user.role.ifBlank { "Kasir" }
        _welcomeTopPopup.value = "Selamat datang, $displayName ($displayRole)"
        welcomePopupAutoDismissJob = scope.launch {
            delay(4_500L)
            _welcomeTopPopup.value = null
        }
    }

    fun dismissWelcomeTopPopup() {
        welcomePopupAutoDismissJob?.cancel()
        _welcomeTopPopup.value = null
    }

    fun logActivity(
        category: String,
        actionTitle: String,
        description: String,
        actor: UserAccount? = currentUser.value
    ) {
        val user = actor ?: return
        scope.launch {
            repository.recordActivityLog(
                ActivityLog(
                    id = Formatters.generateId("LOG"),
                    userId = user.id,
                    userName = user.nama,
                    userRole = user.role,
                    category = category,
                    actionTitle = actionTitle,
                    description = description,
                    tanggal = Formatters.todayDate(),
                    waktu = Formatters.currentTime(),
                    createdAtMs = System.currentTimeMillis()
                )
            )
        }
    }

    fun buildRollDeviceLabel(): String =
        "${Build.MANUFACTURER} ${Build.MODEL}".trim().ifBlank { "Kasir KU Android" }

    fun resolveActiveCashierNameAndRole(): Pair<String, String> {
        val activeUser = currentUser.value
        val sessionRole = sessionState.value.loggedInUserRole
        val isAdmin = activeUser?.isOwner == true ||
            sessionRole.equals("Admin", ignoreCase = true) ||
            sessionRole.equals("Owner", ignoreCase = true)
        val roleLabel = if (isAdmin) "Admin" else "Karyawan"
        val name = activeUser?.nama?.trim()?.takeIf { it.isNotBlank() }
            ?: activeUser?.username?.trim()?.takeIf { it.isNotBlank() }
            ?: roleLabel
        return name to roleLabel
    }

    fun dispose() {
        welcomePopupAutoDismissJob?.cancel()
        networkMonitor.unregister()
    }
}
