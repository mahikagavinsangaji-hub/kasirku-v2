package com.example.ui.viewmodel

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.StoreProfileBackup
import com.example.data.remote.AuthApiResult
import com.example.data.remote.KasirRepository
import com.example.data.remote.OpnameDraftEntry
import com.example.data.remote.PrivateApiClient
import com.example.data.remote.RollServerClient
import com.example.data.remote.StartupDestination
import com.example.domain.model.ActivityLog
import com.example.domain.model.CartItem
import com.example.domain.model.CashFlowRecord
import com.example.domain.model.CashierDeviceRecord
import com.example.domain.model.CustomItemHistory
import com.example.domain.model.Customer
import com.example.domain.model.DeviceAuditLogRecord
import com.example.domain.model.DeviceBindingUiStatus
import com.example.domain.model.DeviceTransferRequestRecord
import com.example.domain.model.FinancialSummary
import com.example.domain.model.FriendlyDeviceAuthError
import com.example.domain.model.KeepScreenOnMode
import com.example.domain.model.LoyaltyConfig
import com.example.domain.model.PaymentOrderMode
import com.example.domain.model.Product
import com.example.domain.model.ProductDiscount
import com.example.domain.model.PromoVoucher
import com.example.domain.model.ReturnResolutionMode
import com.example.domain.model.ReturnedLineItem
import com.example.domain.model.RollServerState
import com.example.domain.model.SalesReturnRecord
import com.example.domain.model.ScannerSettings
import com.example.domain.model.ServerKeepAliveStatus
import com.example.domain.model.SessionState
import com.example.domain.model.ShiftClosingRecord
import com.example.domain.model.SplitBillCalculationInput
import com.example.domain.model.SplitPaymentPart
import com.example.domain.model.StockMovement
import com.example.domain.model.StockOpnameRecord
import com.example.domain.model.StoreSettings
import com.example.domain.model.Supplier
import com.example.domain.model.TransactionRecord
import com.example.domain.model.UserAccount
import com.example.domain.model.WarehouseSummary
import com.example.sync.SyncStatus
import com.example.util.ReportExcelType
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/**
 * Facade coordinator uniting modular domain ViewModels ([AuthViewModel], [PosViewModel],
 * [InventoryViewModel], [ReportViewModel], [RollViewModel]) while preserving full backwards
 * compatibility across existing screens and tests.
 */
class KasirViewModel(application: Application) : AndroidViewModel(application) {

    private val coordinator = KasirUiCoordinator(application, viewModelScope)

    val rollViewModel = RollViewModel(coordinator = coordinator, scope = viewModelScope)
    val inventoryViewModel = InventoryViewModel(coordinator = coordinator, scope = viewModelScope)
    val posViewModel = PosViewModel(
        coordinator = coordinator,
        rollViewModel = rollViewModel,
        scope = viewModelScope
    )
    val authViewModel = AuthViewModel(
        coordinator = coordinator,
        rollViewModel = rollViewModel,
        onClearPosSessionState = { posViewModel.clearSessionState() },
        scope = viewModelScope
    )
    val reportViewModel = ReportViewModel(coordinator = coordinator, scope = viewModelScope)

    val repository: KasirRepository get() = coordinator.repository
    val rollClient: RollServerClient get() = rollViewModel.rollClient

    val isOnline: StateFlow<Boolean> get() = coordinator.isOnline
    val sessionState: StateFlow<SessionState> get() = coordinator.sessionState
    val deviceBindingStatus: StateFlow<DeviceBindingUiStatus> get() = coordinator.deviceBindingStatus
    val cashierDevices: StateFlow<List<CashierDeviceRecord>> get() = coordinator.cashierDevices
    val deviceTransferRequests: StateFlow<List<DeviceTransferRequestRecord>> get() = coordinator.deviceTransferRequests
    val deviceAuditLogs: StateFlow<List<DeviceAuditLogRecord>> get() = coordinator.deviceAuditLogs
    val deviceAuthError: StateFlow<FriendlyDeviceAuthError?> get() = coordinator.deviceAuthError

    val users: StateFlow<List<UserAccount>> get() = coordinator.users
    val customers: StateFlow<List<Customer>> get() = coordinator.customers
    val products: StateFlow<List<Product>> get() = coordinator.products
    val transactions: StateFlow<List<TransactionRecord>> get() = coordinator.transactions
    val cashFlows: StateFlow<List<CashFlowRecord>> get() = coordinator.cashFlows
    val suppliers: StateFlow<List<Supplier>> get() = coordinator.suppliers
    val stockMovements: StateFlow<List<StockMovement>> get() = coordinator.stockMovements
    val stockOpnames: StateFlow<List<StockOpnameRecord>> get() = coordinator.stockOpnames
    val productDiscounts: StateFlow<List<ProductDiscount>> get() = coordinator.productDiscounts
    val activityLogs: StateFlow<List<ActivityLog>> get() = coordinator.activityLogs
    val tutupKasirRecords: StateFlow<List<ShiftClosingRecord>> get() = coordinator.tutupKasirRecords
    val promoVouchers: StateFlow<List<PromoVoucher>> get() = coordinator.promoVouchers
    val salesReturns: StateFlow<List<SalesReturnRecord>> get() = coordinator.salesReturns
    val customItemsHistory: StateFlow<List<CustomItemHistory>> get() = coordinator.customItemsHistory
    val loyaltyConfig: StateFlow<LoyaltyConfig> get() = coordinator.loyaltyConfig

    val keepAliveStatus: StateFlow<ServerKeepAliveStatus> get() = coordinator.keepAliveStatus
    val scannerSettings: StateFlow<ScannerSettings> get() = coordinator.scannerSettings
    val profileSetupCompleted: StateFlow<Boolean> get() = coordinator.profileSetupCompleted
    val savedOwnerProfile: StateFlow<Pair<String, String>> get() = coordinator.savedOwnerProfile
    val savedStoreProfileBackup: StateFlow<StoreProfileBackup> get() = coordinator.savedStoreProfileBackup
    val quickAccessMenuIds: StateFlow<List<String>> get() = coordinator.quickAccessMenuIds
    val webAppUrl: StateFlow<String> get() = coordinator.webAppUrl
    val localDailyTransactionCount: StateFlow<Int> get() = coordinator.localDailyTransactionCount
    val warehouseSummary: StateFlow<WarehouseSummary> get() = inventoryViewModel.warehouseSummary
    val pendingSyncCount: StateFlow<Int> get() = coordinator.pendingSyncCount
    val syncStatus: StateFlow<SyncStatus> get() = coordinator.syncStatus
    val apiBaseUrl: StateFlow<String> get() = coordinator.apiBaseUrl
    val hostingStoreIdFromToken: StateFlow<String> get() = coordinator.hostingStoreIdFromToken
    val apiClientKey: StateFlow<String> get() = coordinator.apiClientKey
    val serverConnectionStatus: StateFlow<ServerConnectionStatus> get() = coordinator.serverConnectionStatus
    val isDarkTheme: StateFlow<Boolean> get() = coordinator.isDarkTheme
    val keepScreenOnMode: StateFlow<KeepScreenOnMode> get() = coordinator.keepScreenOnMode
    val storeSettings: StateFlow<StoreSettings> get() = coordinator.storeSettings
    val currentUser: StateFlow<UserAccount?> get() = coordinator.currentUser
    val financialSummary: StateFlow<FinancialSummary> get() = reportViewModel.financialSummary

    val cart: StateFlow<List<CartItem>> get() = posViewModel.cart
    val isBusy: StateFlow<Boolean> get() = coordinator.isBusy
    val busyMessage: StateFlow<String> get() = coordinator.busyMessage
    val lastCompletedTransaction: StateFlow<TransactionRecord?> get() = posViewModel.lastCompletedTransaction
    val events: SharedFlow<String> get() = coordinator.events
    val welcomeTopPopup: StateFlow<String?> get() = coordinator.welcomeTopPopup
    val accountPurgedNotice: StateFlow<String?> get() = coordinator.accountPurgedNotice
    val transactionRetentionDays: StateFlow<Int> get() = coordinator.transactionRetentionDays
    val selectedUserRole: StateFlow<String> get() = coordinator.selectedUserRole

    val rollState: StateFlow<RollServerState> get() = rollViewModel.rollState
    val customerServiceWhatsapp: StateFlow<String> get() = rollViewModel.customerServiceWhatsapp
    val showRollAuthModal: StateFlow<Boolean> get() = rollViewModel.showRollAuthModal
    val rollAuthInitialTab: StateFlow<Int> get() = rollViewModel.rollAuthInitialTab
    val rollAuthError: StateFlow<String?> get() = rollViewModel.rollAuthError
    val rollAuthLoading: StateFlow<Boolean> get() = rollViewModel.rollAuthLoading
    val showRollInsufficientModal: StateFlow<Boolean> get() = rollViewModel.showRollInsufficientModal
    val rollInsufficientMessage: StateFlow<String?> get() = rollViewModel.rollInsufficientMessage
    val showRollExpiredAccountModal: StateFlow<Boolean> get() = rollViewModel.showRollExpiredAccountModal
    val rollExpiredAccountMessage: StateFlow<String?> get() = rollViewModel.rollExpiredAccountMessage
    val showLowRollWarningModal: StateFlow<Boolean> get() = rollViewModel.showLowRollWarningModal
    val lowRollWarningRemaining: StateFlow<Int> get() = rollViewModel.lowRollWarningRemaining
    val rollSyncLoading: StateFlow<Boolean> get() = rollViewModel.rollSyncLoading

    val privacyPolicyAccepted: StateFlow<Boolean> get() = coordinator.privacyPolicyAccepted
    val showPostLoginProfileDialog: StateFlow<Boolean> get() = authViewModel.showPostLoginProfileDialog
    val showServicePrivacyNoticeDialog: StateFlow<Boolean> get() = authViewModel.showServicePrivacyNoticeDialog
    val developerModeEnabled: StateFlow<Boolean> get() = coordinator.developerModeEnabled
    val privacyPolicyUrl: StateFlow<String> get() = coordinator.privacyPolicyUrl
    val accountDeletionUrl: StateFlow<String> get() = coordinator.accountDeletionUrl

    init {
        rollViewModel.initialize()
        authViewModel.initializeSyncMonitors()
    }

    override fun onCleared() {
        rollViewModel.dispose()
        coordinator.dispose()
        super.onCleared()
    }

    // --- Roll Server Delegations ---

    fun onAppResumedForRollSync() = rollViewModel.onAppResumedForRollSync()
    fun onAppStoppedForRollSync() = rollViewModel.onAppStoppedForRollSync()
    fun openRollAuthModal(initialTab: Int = 0) = rollViewModel.openRollAuthModal(initialTab)
    fun dismissRollAuthModal() = rollViewModel.dismissRollAuthModal()
    fun dismissRollInsufficientModal() = rollViewModel.dismissRollInsufficientModal()
    fun dismissRollExpiredAccountModal() = rollViewModel.dismissRollExpiredAccountModal()
    fun dismissLowRollWarningModal() = rollViewModel.dismissLowRollWarningModal()
    internal fun evaluateLowRollWarning(state: RollServerState) = rollViewModel.evaluateLowRollWarning(state)
    fun openCustomerServiceWhatsapp(androidContext: Context) = rollViewModel.openCustomerServiceWhatsapp(androidContext)
    fun loginRollServer(email: String, password: String, cashierCode: String) =
        rollViewModel.loginRollServer(email, password, cashierCode)
    fun registerRollStore(storeName: String, whatsapp: String, email: String, password: String) =
        rollViewModel.registerRollStore(storeName, whatsapp, email, password)
    fun syncRollBalance(force: Boolean = true, fromInsufficientDialog: Boolean = false) =
        rollViewModel.syncRollBalance(force, fromInsufficientDialog)

    // --- Auth, Server, Profile, Developer Mode & Security Delegations ---

    fun dismissDeviceAuthError() = authViewModel.dismissDeviceAuthError()
    fun emitMessage(msg: String) = coordinator.emitMessage(msg)
    fun dismissWelcomeTopPopup() = coordinator.dismissWelcomeTopPopup()
    fun proceedFromPostLoginProfileToPolicyNotice() = authViewModel.proceedFromPostLoginProfileToPolicyNotice()
    fun acceptServiceAndPrivacyPolicy() = authViewModel.acceptServiceAndPrivacyPolicy()
    fun dismissAccountPurgedNotice() = authViewModel.dismissAccountPurgedNotice()
    fun setDeveloperModeEnabled(enabled: Boolean) = authViewModel.setDeveloperModeEnabled(enabled)
    fun saveLegalWebUrls(privacyPolicyUrl: String, accountDeletionUrl: String, onDone: () -> Unit = {}) =
        authViewModel.saveLegalWebUrls(privacyPolicyUrl, accountDeletionUrl, onDone)

    fun requestForgotCredentials(email: String, onSuccess: (String) -> Unit, onError: (String) -> Unit) =
        authViewModel.requestForgotCredentials(email, onSuccess, onError)
    fun verifyServerConnection(silent: Boolean = false) = authViewModel.verifyServerConnection(silent)
    fun saveHostingServerSettings(baseUrl: String, clientKey: String, onDone: () -> Unit = {}) =
        authViewModel.saveHostingServerSettings(baseUrl, clientKey, onDone)
    fun testServerConnectionInline(
        serverUrl: String,
        clientKey: String,
        onSuccess: (latencyMs: Long, normalizedUrl: String) -> Unit,
        onError: (String) -> Unit
    ) = authViewModel.testServerConnectionInline(serverUrl, clientKey, onSuccess, onError)
    fun connectHostingServer(rawBaseUrl: String = PrivateApiClient.resolveDefaultBaseUrl(), onSuccess: () -> Unit = {}) =
        authViewModel.connectHostingServer(rawBaseUrl, onSuccess)
    fun syncDatabase() = authViewModel.syncDatabase()
    fun syncPendingOfflineData() = authViewModel.syncPendingOfflineData()
    suspend fun resolveStartupDestination(): StartupDestination = authViewModel.resolveStartupDestination()
    fun selectOwnerRole(onReady: (needsProfile: Boolean) -> Unit = {}) = authViewModel.selectOwnerRole(onReady)
    fun selectKaryawanRole(onReady: () -> Unit = {}) = authViewModel.selectKaryawanRole(onReady)
    fun resetRoleSelection(onReady: () -> Unit = {}) = authViewModel.resetRoleSelection(onReady)
    fun enterLocalLimitedDatabase(onReady: (StartupDestination) -> Unit) = authViewModel.enterLocalLimitedDatabase(onReady)

    fun login(
        username: String,
        password: String,
        onVerificationRequired: (email: String) -> Unit = {},
        onSuccess: (UserAccount) -> Unit
    ) = authViewModel.login(username, password, onVerificationRequired, onSuccess)

    fun logout(onDone: () -> Unit) = authViewModel.logout(onDone)
    fun disconnectDatabase(onDone: () -> Unit = {}) = authViewModel.disconnectDatabase(onDone)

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
    ) = authViewModel.saveCashier(existingId, nama, username, password, confirmPassword, noTelepon, fotoUrl, email, onSavedWithToken)

    fun loginByCashierToken(token: String, onSuccess: (UserAccount) -> Unit) =
        authViewModel.loginByCashierToken(token, onSuccess)

    fun loginByCashierCredentials(
        username: String,
        password: String,
        token: String,
        onSuccess: (UserAccount) -> Unit,
        cashierEmail: String = "",
        devicePhone: String = "",
        deviceLabel: String = "Perangkat Kasir"
    ) = authViewModel.loginByCashierCredentials(username, password, token, onSuccess, cashierEmail, devicePhone, deviceLabel)

    fun requestPhoneChangeOtp(
        email: String,
        newPhone: String,
        reason: String = "Ganti nomor HP akun",
        deviceLabel: String = "Bebas Device",
        onOtpSent: (String) -> Unit = {},
        onError: (String) -> Unit = {}
    ) = authViewModel.requestPhoneChangeOtp(email, newPhone, reason, deviceLabel, onOtpSent, onError)

    fun requestAccountResetOtp(
        email: String,
        onOtpSent: (String) -> Unit = {},
        onError: (String) -> Unit = {}
    ) = authViewModel.requestAccountResetOtp(email, onOtpSent, onError)

    fun verifyAccountResetOtpAndResetAccount(
        email: String,
        otpCode: String,
        onSuccess: () -> Unit = {},
        onError: (String) -> Unit = {}
    ) = authViewModel.verifyAccountResetOtpAndResetAccount(email, otpCode, onSuccess, onError)

    fun verifyPhoneChangeOtp(
        email: String,
        newPhone: String,
        otpCode: String,
        deviceLabel: String = "Bebas Device",
        onSuccess: (AuthApiResult) -> Unit = {},
        onError: (String) -> Unit = {}
    ) = authViewModel.verifyPhoneChangeOtp(email, newPhone, otpCode, deviceLabel, onSuccess, onError)

    fun submitDeviceTransferRequest(
        cashierEmail: String,
        requestedDevicePhone: String,
        deviceLabel: String,
        reason: String,
        sendOtp: Boolean = true,
        onDone: (String) -> Unit = {},
        onError: (String) -> Unit = {}
    ) = authViewModel.submitDeviceTransferRequest(cashierEmail, requestedDevicePhone, deviceLabel, reason, sendOtp, onDone, onError)

    fun confirmDeviceTransferOtp(
        cashierEmail: String,
        newDevicePhone: String,
        deviceLabel: String,
        otpCode: String,
        onDone: (String) -> Unit = {},
        onError: (String) -> Unit = {}
    ) = authViewModel.confirmDeviceTransferOtp(cashierEmail, newDevicePhone, deviceLabel, otpCode, onDone, onError)

    fun refreshAdminDeviceOverview() = authViewModel.refreshAdminDeviceOverview()
    fun adminUnbindCashierDevice(cashierEmail: String, devicePhone: String) =
        authViewModel.adminUnbindCashierDevice(cashierEmail, devicePhone)
    fun adminTransferCashierDevice(
        cashierEmail: String,
        newDevicePhone: String,
        newDeviceLabel: String,
        otpCode: String = "",
        onDone: () -> Unit = {},
        onError: (String) -> Unit = {}
    ) = authViewModel.adminTransferCashierDevice(cashierEmail, newDevicePhone, newDeviceLabel, otpCode, onDone, onError)
    fun adminSetCashierOrDeviceBlocked(
        cashierEmail: String = "",
        devicePhone: String = "",
        blocked: Boolean,
        userId: String = ""
    ) = authViewModel.adminSetCashierOrDeviceBlocked(cashierEmail, devicePhone, blocked, userId)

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
    ) = authViewModel.registerAndSendEmailOtp(email, storeName, phone, password, serverUrl, clientKey, onOtpSent, onAutoVerified, onError)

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
    ) = authViewModel.verifyEmailRegistrationOtp(email, otpCode, storeName, phone, password, serverUrl, clientKey, onSuccess, onError)

    fun resendEmailRegistrationOtp(
        email: String,
        phone: String = "",
        serverUrl: String? = null,
        clientKey: String? = null,
        onSent: (String) -> Unit,
        onError: (String) -> Unit = {}
    ) = authViewModel.resendEmailRegistrationOtp(email, phone, serverUrl, clientKey, onSent, onError)

    fun sendAdminRegistrationOtp(
        email: String,
        phone: String,
        serverUrl: String? = null,
        clientKey: String? = null,
        onCodeSent: () -> Unit,
        onError: (String) -> Unit = {}
    ) = authViewModel.sendAdminRegistrationOtp(email, phone, serverUrl, clientKey, onCodeSent, onError)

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
    ) = authViewModel.registerAdmin(email, storeName, phone, password, otpCode, serverUrl, clientKey, onSuccess, onError)

    fun resetCashierToken(userId: String, onTokenReset: (String) -> Unit) =
        authViewModel.resetCashierToken(userId, onTokenReset)
    fun deleteCashier(user: UserAccount) = authViewModel.deleteCashier(user)
    fun updateOwnerProfile(nama: String, fotoUrl: String, onDone: () -> Unit) =
        authViewModel.updateOwnerProfile(nama, fotoUrl, onDone)
    fun changeOwnerPassword(oldPass: String, newPass: String, onDone: () -> Unit) =
        authViewModel.changeOwnerPassword(oldPass, newPass, onDone)
    fun completeOwnerAndStoreProfilePopup(
        ownerName: String,
        storeName: String,
        address: String,
        phone: String,
        receiptNote: String,
        onDone: () -> Unit = {}
    ) = authViewModel.completeOwnerAndStoreProfilePopup(ownerName, storeName, address, phone, receiptNote, onDone)

    // --- POS & Checkout Delegations ---

    fun effectiveDiscountedPrice(product: Product): Long = posViewModel.effectiveDiscountedPrice(product)
    fun findProductByBarcode(code: String): Product? = posViewModel.findProductByBarcode(code)
    fun addToCart(product: Product) = posViewModel.addToCart(product)
    fun addToCartWithQty(product: Product, qtyToAdd: Int) = posViewModel.addToCartWithQty(product, qtyToAdd)
    fun addToCartWithVariant(
        product: Product,
        qtyToAdd: Int,
        extraPricePerUnit: Long,
        variantSummary: String
    ) = posViewModel.addToCartWithVariant(product, qtyToAdd, extraPricePerUnit, variantSummary)
    fun incrementCartItem(productId: String) = posViewModel.incrementCartItem(productId)
    fun decrementCartItem(productId: String) = posViewModel.decrementCartItem(productId)
    fun removeCartItem(productId: String) = posViewModel.removeCartItem(productId)
    fun addCustomProductToCart(
        name: String,
        price: Long,
        qty: Int = 1,
        unit: String = "",
        subMenu: String = "",
        detailNote: String = ""
    ) = posViewModel.addCustomProductToCart(name, price, qty, unit, subMenu, detailNote)
    fun updateCartItem(productId: String, name: String, price: Long, qty: Int, unit: String) =
        posViewModel.updateCartItem(productId, name, price, qty, unit)
    fun clearCart() = posViewModel.clearCart()
    fun scanBarcodeAddToCart(code: String): Product? = posViewModel.scanBarcodeAddToCart(code)

    fun checkoutRevampedSplitBill(
        input: SplitBillCalculationInput,
        customerName: String,
        customerPhone: String,
        customerNote: String = "",
        onSuccess: (TransactionRecord) -> Unit
    ) = posViewModel.checkoutRevampedSplitBill(input, customerName, customerPhone, customerNote, onSuccess)

    fun checkoutItemSplitOrder(
        customerName: String,
        customerPhone: String,
        splitParts: List<SplitPaymentPart>,
        onSuccess: (TransactionRecord) -> Unit
    ) = posViewModel.checkoutItemSplitOrder(customerName, customerPhone, splitParts, onSuccess)

    fun checkoutOrder(
        mode: PaymentOrderMode,
        paymentMethod: String,
        paidAmount: Long,
        customerName: String,
        customerPhone: String = "",
        customerNote: String = "",
        saveNewCustomer: Boolean = false,
        mergeOrderIds: Set<String>,
        splitPayments: List<SplitPaymentPart> = emptyList(),
        specialPriceLabel: String = "",
        customCartItems: List<CartItem>? = null,
        specialSettlementStatus: String = "Selesai",
        voucherCode: String = "",
        useMemberTierDiscount: Boolean = true,
        pointsToRedeem: Int = 0,
        useCreditBalance: Boolean = false,
        dpAmount: Long = 0L,
        autoSettleFullDp: Boolean = false,
        onSuccess: (TransactionRecord) -> Unit
    ) = posViewModel.checkoutOrder(
        mode, paymentMethod, paidAmount, customerName, customerPhone, customerNote, saveNewCustomer,
        mergeOrderIds, splitPayments, specialPriceLabel, customCartItems, specialSettlementStatus,
        voucherCode, useMemberTierDiscount, pointsToRedeem, useCreditBalance, dpAmount, autoSettleFullDp, onSuccess
    )

    fun updatePendingOrder(updated: TransactionRecord, onDone: () -> Unit = {}) =
        posViewModel.updatePendingOrder(updated, onDone)
    fun deletePendingOrders(transactionIds: Set<String>, onDone: () -> Unit = {}) =
        posViewModel.deletePendingOrders(transactionIds, onDone)
    fun settlePendingOrder(
        order: TransactionRecord,
        paymentMethod: String,
        paidAmount: Long,
        splitPayments: List<SplitPaymentPart> = emptyList(),
        onSuccess: (TransactionRecord) -> Unit
    ) = posViewModel.settlePendingOrder(order, paymentMethod, paidAmount, splitPayments, onSuccess)
    fun mergePendingOrdersOnly(orderIds: Set<String>) = posViewModel.mergePendingOrdersOnly(orderIds)

    fun recordCompletedOnlineOrder(
        queueOrder: com.example.data.local.QueueOrderEntity,
        onDone: (TransactionRecord) -> Unit = {}
    ) {
        viewModelScope.launch {
            val kasirName = currentUser.value?.nama.orEmpty().ifBlank { "Online" }
            val record = queueOrder.toTransactionRecord(kasirName)
            // Stok sudah dikurangi di server saat pesanan online dibuat, jadi deductStock = false agar tidak terpotong ganda
            repository.saveTransaction(
                transaction = record,
                deductStock = false,
                saveNewCustomer = queueOrder.customerWhatsapp.isNotBlank()
            ).onSuccess {
                onDone(record)
            }
        }
    }

    fun submitSalesReturn(
        transactionId: String,
        returnedItems: List<ReturnedLineItem>,
        resolutionMode: ReturnResolutionMode,
        paymentMethod: String,
        exchangeItems: List<CartItem> = emptyList(),
        exchangeDifferenceSettlement: String = "Tunai",
        alasan: String,
        catatan: String,
        onSuccess: (SalesReturnRecord) -> Unit
    ) = posViewModel.submitSalesReturn(
        transactionId, returnedItems, resolutionMode, paymentMethod, exchangeItems,
        exchangeDifferenceSettlement, alasan, catatan, onSuccess
    )

    fun testPrint(settings: StoreSettings) = posViewModel.testPrint(settings)
    fun printTransactionReceipt(transaction: TransactionRecord) = posViewModel.printTransactionReceipt(transaction)
    fun printBarcodeLabels(products: List<Product>, isQrCode: Boolean, onDone: () -> Unit = {}) =
        posViewModel.printBarcodeLabels(products, isQrCode, onDone)
    fun sendReceiptViaWhatsApp(transaction: TransactionRecord, customerPhone: String, asImage: Boolean) =
        posViewModel.sendReceiptViaWhatsApp(transaction, customerPhone, asImage)

    // --- Inventory, Warehouse, Discounts, Customers & Loyalty Delegations ---

    fun saveProduct(
        existingId: String?,
        kodeBarcode: String,
        namaProduk: String,
        kategori: String,
        hargaBeli: Long,
        hargaJual: Long,
        stok: Int,
        satuan: String,
        fotoUrl: String,
        expiredDate: String = "",
        onSavedProductId: ((String) -> Unit)? = null,
        onDone: () -> Unit
    ) = inventoryViewModel.saveProduct(
        existingId, kodeBarcode, namaProduk, kategori, hargaBeli, hargaJual, stok, satuan, fotoUrl, expiredDate, onSavedProductId, onDone
    )

    fun saveProductsBatch(newProducts: List<Product>, onDone: () -> Unit) =
        inventoryViewModel.saveProductsBatch(newProducts, onDone)
    fun deleteProduct(product: Product) = inventoryViewModel.deleteProduct(product)
    fun deleteProductsBatch(productIds: Set<String>, onDone: () -> Unit = {}) =
        inventoryViewModel.deleteProductsBatch(productIds, onDone)
    fun importProductsFromExcelUri(uri: Uri) = inventoryViewModel.importProductsFromExcelUri(uri)
    fun uploadImage(uri: Uri, prefix: String, onUploaded: (String) -> Unit) =
        inventoryViewModel.uploadImage(uri, prefix, onUploaded)

    fun saveProductDiscount(
        product: Product,
        discountType: String,
        discountValue: Long,
        active: Boolean = true,
        onDone: () -> Unit = {}
    ) = inventoryViewModel.saveProductDiscount(product, discountType, discountValue, active, onDone)
    fun toggleProductDiscount(discount: ProductDiscount, active: Boolean) =
        inventoryViewModel.toggleProductDiscount(discount, active)
    fun deleteProductDiscount(discount: ProductDiscount) =
        inventoryViewModel.deleteProductDiscount(discount)

    fun saveSupplier(
        existingId: String?,
        nama: String,
        kontak: String,
        noTelepon: String,
        alamat: String,
        kategoriPasokan: String,
        catatan: String,
        onDone: () -> Unit = {}
    ) = inventoryViewModel.saveSupplier(existingId, nama, kontak, noTelepon, alamat, kategoriPasokan, catatan, onDone)
    fun deleteSupplier(supplier: Supplier) = inventoryViewModel.deleteSupplier(supplier)
    fun submitStockInbound(
        product: Product,
        qtyMasuk: Int,
        hargaBeliBaru: Long?,
        supplier: Supplier?,
        noReferensi: String,
        catatan: String,
        catatKasKeluar: Boolean,
        metodeKas: String = "Tunai",
        onDone: () -> Unit = {}
    ) = inventoryViewModel.submitStockInbound(
        product, qtyMasuk, hargaBeliBaru, supplier, noReferensi, catatan, catatKasKeluar, metodeKas, onDone
    )
    fun submitStockOutbound(
        product: Product,
        qtyKeluar: Int,
        alasan: String,
        catatan: String,
        onDone: () -> Unit = {}
    ) = inventoryViewModel.submitStockOutbound(product, qtyKeluar, alasan, catatan, onDone)
    fun submitStockOpname(entries: List<OpnameDraftEntry>, catatanUmum: String, onDone: () -> Unit = {}) =
        inventoryViewModel.submitStockOpname(entries, catatanUmum, onDone)
    fun adjustProductStockInline(product: Product, newStock: Int, reason: String, onDone: () -> Unit = {}) =
        inventoryViewModel.adjustProductStockInline(product, newStock, reason, onDone)

    fun saveCustomer(
        existingId: String?,
        nama: String,
        noTelepon: String,
        alamat: String = "",
        catatan: String = "",
        totalHutang: Long = 0L,
        onDone: () -> Unit = {}
    ) = inventoryViewModel.saveCustomer(existingId, nama, noTelepon, alamat, catatan, totalHutang, onDone)
    fun deleteCustomer(customer: Customer) = inventoryViewModel.deleteCustomer(customer)
    fun deleteCustomersBatch(customerIds: Set<String>, onDone: () -> Unit = {}) =
        inventoryViewModel.deleteCustomersBatch(customerIds, onDone)

    fun saveLoyaltyConfig(config: LoyaltyConfig, onDone: () -> Unit = {}) =
        inventoryViewModel.saveLoyaltyConfig(config, onDone)
    fun savePromoVoucher(voucher: PromoVoucher, onDone: () -> Unit = {}) =
        inventoryViewModel.savePromoVoucher(voucher, onDone)
    fun togglePromoVoucher(voucher: PromoVoucher) = inventoryViewModel.togglePromoVoucher(voucher)
    fun deletePromoVoucher(voucher: PromoVoucher) = inventoryViewModel.deletePromoVoucher(voucher)
    fun adjustCustomerLoyalty(
        customerId: String,
        pointsDelta: Int,
        creditDelta: Long,
        tierOverride: String? = null,
        reason: String = "Penyesuaian manual",
        onDone: () -> Unit = {}
    ) = inventoryViewModel.adjustCustomerLoyalty(customerId, pointsDelta, creditDelta, tierOverride, reason, onDone)

    // --- Reports, CashFlow, Settings & Preferences Delegations ---

    fun setDarkTheme(isDark: Boolean) = reportViewModel.setDarkTheme(isDark)
    fun setKeepScreenOnMode(mode: KeepScreenOnMode) = reportViewModel.setKeepScreenOnMode(mode)
    fun saveTransactionRetentionDays(days: Int) = reportViewModel.saveTransactionRetentionDays(days)
    fun saveWebAppUrl(url: String) = reportViewModel.saveWebAppUrl(url)
    fun addCashFlow(
        metode: String,
        nominal: Long,
        jenisTransaksi: String,
        tanggal: String,
        waktu: String,
        keterangan: String,
        onDone: () -> Unit
    ) = reportViewModel.addCashFlow(metode, nominal, jenisTransaksi, tanggal, waktu, keterangan, onDone)
    fun resetSaldoWithOwnerVerification(username: String, password: String, onSuccess: () -> Unit) =
        reportViewModel.resetSaldoWithOwnerVerification(username, password, onSuccess)
    fun updateTransactionOwnerOnly(updated: TransactionRecord, onDone: () -> Unit = {}) =
        reportViewModel.updateTransactionOwnerOnly(updated, onDone)
    fun deleteTransactionsOwnerOnly(transactionIds: Set<String>, onDone: () -> Unit = {}) =
        reportViewModel.deleteTransactionsOwnerOnly(transactionIds, onDone)
    fun updateCashFlowOwnerOnly(updated: CashFlowRecord, onDone: () -> Unit = {}) =
        reportViewModel.updateCashFlowOwnerOnly(updated, onDone)
    fun deleteHistoryEntriesOwnerOnly(transactionIds: Set<String>, cashFlowIds: Set<String>, onDone: () -> Unit = {}) =
        reportViewModel.deleteHistoryEntriesOwnerOnly(transactionIds, cashFlowIds, onDone)
    fun importReportFromUri(reportType: ReportExcelType, uri: Uri) =
        reportViewModel.importReportFromUri(reportType, uri)
    fun performTutupKasir(modalAwal: Long, kasFisik: Long, catatan: String = "", onDone: (ShiftClosingRecord) -> Unit = {}) =
        reportViewModel.performTutupKasir(modalAwal, kasFisik, catatan, onDone)
    fun saveStoreSettings(settings: StoreSettings, onDone: () -> Unit = {}) =
        reportViewModel.saveStoreSettings(settings, onDone)
    fun saveStoreProfileSettings(
        namaWarung: String,
        alamat: String,
        noTelepon: String,
        catatanStruk: String,
        logoUrl: String? = null,
        onDone: () -> Unit = {}
    ) = reportViewModel.saveStoreProfileSettings(namaWarung, alamat, noTelepon, catatanStruk, logoUrl, onDone)
    fun savePrinterSettings(
        printerModul: String,
        printerTipe: String,
        kertasUkuran: String,
        tampilLogo: Boolean,
        tampilAlamat: Boolean,
        tampilTelp: Boolean,
        printerAddress: String,
        printerName: String,
        onDone: () -> Unit = {}
    ) = reportViewModel.savePrinterSettings(
        printerModul, printerTipe, kertasUkuran, tampilLogo, tampilAlamat, tampilTelp, printerAddress, printerName, onDone
    )
    fun saveStoreLogoUrl(logoUrl: String, onDone: () -> Unit = {}) =
        reportViewModel.saveStoreLogoUrl(logoUrl, onDone)
    fun saveLayananSettings(
        serviceEnabled: Boolean,
        serviceName: String,
        serviceType: String,
        serviceValue: Long,
        taxEnabled: Boolean,
        taxName: String,
        taxPercent: Double,
        onDone: () -> Unit = {}
    ) = reportViewModel.saveLayananSettings(
        serviceEnabled, serviceName, serviceType, serviceValue, taxEnabled, taxName, taxPercent, onDone
    )
    fun saveQuickAccessMenus(menuIds: List<String>, onDone: () -> Unit = {}) =
        reportViewModel.saveQuickAccessMenus(menuIds, onDone)
    fun pingServerNow() = reportViewModel.pingServerNow()
    fun saveScannerSettings(settings: ScannerSettings) = reportViewModel.saveScannerSettings(settings)
    fun saveWhatsAppConfig(storeNumber: String, preferBusiness: Boolean) =
        reportViewModel.saveWhatsAppConfig(storeNumber, preferBusiness)
    fun testWhatsAppConnection(phone: String, preferBusiness: Boolean) =
        reportViewModel.testWhatsAppConnection(phone, preferBusiness)

    companion object {
        fun computeSummary(
            transactions: List<TransactionRecord>,
            cashFlows: List<CashFlowRecord>
        ): FinancialSummary = ReportViewModel.computeSummary(transactions, cashFlows)
    }
}
