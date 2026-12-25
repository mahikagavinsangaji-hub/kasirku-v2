package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.graphics.Brush
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.AssignmentReturn
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.AddCard
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.LocalOffer
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.LockClock
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.SupportAgent
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.model.DashboardQuickMenu
import com.example.domain.model.RollConnectionStatus
import com.example.domain.model.RollServerConfig
import android.Manifest
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import com.example.sync.SyncNotificationHelper
import com.example.ui.components.CashFlowBottomSheet
import com.example.ui.components.CustomerServiceDrawerBannerButton
import com.example.ui.components.LowRollWarningDialog
import com.example.ui.components.OfflineModeBanner
import com.example.ui.components.PostLoginProfileSummaryDialog
import com.example.ui.components.PrivacyAndTermsFullDialog
import com.example.ui.components.ProfileCompletionPopupDialog
import com.example.ui.components.RollAccountExpiredDialog
import com.example.ui.components.RollAuthDialog
import com.example.ui.components.RollInsufficientBalanceDialog
import com.example.ui.components.RollMaintenanceHeaderBadge
import com.example.ui.components.ServiceAndPrivacyNoticeDialog
import com.example.ui.components.SyncStatusPill
import com.example.ui.components.ThemeSelectorDialog
import com.example.ui.components.TopBarRollBalanceChip
import com.example.ui.components.TopNotificationSnackbarHost
import com.example.ui.components.UserAvatar
import com.example.ui.components.WelcomeTopPopupBanner
import com.example.ui.theme.DangerRed
import com.example.ui.theme.PrimaryBlue
import com.example.ui.theme.PrimaryBlueContainer
import com.example.ui.theme.PureWhite
import com.example.ui.theme.ResponsivePageFrame
import com.example.ui.theme.SlateBackground
import com.example.ui.theme.SlateBorder
import com.example.ui.theme.SlateTextMuted
import com.example.ui.theme.SlateTextPrimary
import com.example.ui.theme.SlateTextSecondary
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.rememberResponsiveSpec
import com.example.ui.viewmodel.KasirViewModel
import com.example.util.Formatters
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

private enum class KasirPage(val label: String, val shortLabel: String = label) {
    DASHBOARD("Dashboard"),
    POS("Transaksi"),
    PRODUK("Produk"),
    DISKON("Pengaturan Diskon", "Diskon"),
    PESANAN("Daftar Pesanan", "Pesanan"),
    RIWAYAT("Riwayat"),
    KAS("Arus Kas", "Kas"),
    GUDANG("Gudang"),
    PELANGGAN("Pelanggan"),
    RETUR("Retur Penjualan", "Retur"),
    QR_CODE("QR Code"),
    SCANNER("Scanner")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KasirMainScreen(
    viewModel: KasirViewModel,
    onOpenRoleSelect: () -> Unit = {},
    onLogout: () -> Unit
) {
    val session by viewModel.sessionState.collectAsStateWithLifecycle()
    val currentUser by viewModel.currentUser.collectAsStateWithLifecycle()
    val storeSettings by viewModel.storeSettings.collectAsStateWithLifecycle()
    val syncStatus by viewModel.syncStatus.collectAsStateWithLifecycle()
    val pendingSyncCount by viewModel.pendingSyncCount.collectAsStateWithLifecycle()
    val isOnline by viewModel.isOnline.collectAsStateWithLifecycle()
    val profileSetupCompleted by viewModel.profileSetupCompleted.collectAsStateWithLifecycle()
    val savedOwnerProfile by viewModel.savedOwnerProfile.collectAsStateWithLifecycle()
    val localDailyUsed by viewModel.localDailyTransactionCount.collectAsStateWithLifecycle()
    val welcomeTopPopup by viewModel.welcomeTopPopup.collectAsStateWithLifecycle()
    val isDarkTheme by viewModel.isDarkTheme.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val rollState by viewModel.rollState.collectAsStateWithLifecycle()
    val showRollAuthModal by viewModel.showRollAuthModal.collectAsStateWithLifecycle()
    val rollAuthInitialTab by viewModel.rollAuthInitialTab.collectAsStateWithLifecycle()
    val rollAuthError by viewModel.rollAuthError.collectAsStateWithLifecycle()
    val rollAuthLoading by viewModel.rollAuthLoading.collectAsStateWithLifecycle()
    val showRollInsufficientModal by viewModel.showRollInsufficientModal.collectAsStateWithLifecycle()
    val rollInsufficientMessage by viewModel.rollInsufficientMessage.collectAsStateWithLifecycle()
    val showRollExpiredAccountModal by viewModel.showRollExpiredAccountModal.collectAsStateWithLifecycle()
    val rollExpiredAccountMessage by viewModel.rollExpiredAccountMessage.collectAsStateWithLifecycle()
    val showLowRollWarningModal by viewModel.showLowRollWarningModal.collectAsStateWithLifecycle()
    val lowRollWarningRemaining by viewModel.lowRollWarningRemaining.collectAsStateWithLifecycle()
    val rollSyncLoading by viewModel.rollSyncLoading.collectAsStateWithLifecycle()
    val showPostLoginProfileDialog by viewModel.showPostLoginProfileDialog.collectAsStateWithLifecycle()
    val showServicePrivacyNoticeDialog by viewModel.showServicePrivacyNoticeDialog.collectAsStateWithLifecycle()
    val privacyPolicyUrl by viewModel.privacyPolicyUrl.collectAsStateWithLifecycle()
    val accountDeletionUrl by viewModel.accountDeletionUrl.collectAsStateWithLifecycle()
    val inAppOrderPopup by com.example.sync.OrderNotificationHelper.inAppPopup.collectAsStateWithLifecycle()
    val pendingOpenPesanan by com.example.sync.OrderNotificationHelper.pendingOpenPesanan.collectAsStateWithLifecycle()
    val unreadOrderCount by com.example.sync.OrderNotificationHelper.unreadOrderCount.collectAsStateWithLifecycle()
    val queueDao = remember(context) { com.example.data.local.KasirDatabase.getInstance(context).queueV2Dao() }
    val allQueueOrders by queueDao.observeAllQueueOrders().collectAsStateWithLifecycle(initialValue = emptyList())
    var focusedQueueOrderId by remember { mutableStateOf<String?>(null) }

    val snackbarHostState = remember { SnackbarHostState() }
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    var selectedPage by remember { mutableStateOf(KasirPage.DASHBOARD) }
    var isCheckoutOpen by remember { mutableStateOf(false) }

    LaunchedEffect(allQueueOrders) {
        com.example.sync.OrderNotificationHelper.syncUnreadFromOrders(context, allQueueOrders)
    }

    LaunchedEffect(pendingOpenPesanan) {
        if (pendingOpenPesanan) {
            focusedQueueOrderId = com.example.sync.OrderNotificationHelper.consumeOpenPesanan()
            isCheckoutOpen = false
            selectedPage = KasirPage.PESANAN
        }
    }
    var showTutupKasirDialog by remember { mutableStateOf(false) }
    var showThemeSelectorDialog by remember { mutableStateOf(false) }
    var showOfflineOutboxLogoutConfirm by remember { mutableStateOf(false) }
    var showFullPrivacyPolicyDialog by remember { mutableStateOf(false) }

    val triggerSafeLogout = {
        if (rollState.outbox.isNotEmpty() && (!isOnline || rollState.maintenanceMode)) {
            showOfflineOutboxLogoutConfirm = true
        } else {
            viewModel.logout(onLogout)
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ -> }

    LaunchedEffect(
        profileSetupCompleted,
        showPostLoginProfileDialog,
        showServicePrivacyNoticeDialog
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            profileSetupCompleted &&
            !showPostLoginProfileDialog &&
            !showServicePrivacyNoticeDialog &&
            !SyncNotificationHelper.hasNotificationPermission(context)
        ) {
            val permPrefs = context.getSharedPreferences("kasir_runtime_permission_prefs", Context.MODE_PRIVATE)
            if (!permPrefs.getBoolean("post_notifications_prompted", false)) {
                permPrefs.edit().putBoolean("post_notifications_prompted", true).apply()
                runCatching {
                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            }
        }
    }

    LaunchedEffect(viewModel) {
        viewModel.events.collectLatest { message ->
            if (message.isNotBlank()) {
                snackbarHostState.currentSnackbarData?.dismiss()
                snackbarHostState.showSnackbar(
                    message = message,
                    duration = SnackbarDuration.Long
                )
            }
        }
    }

    BackHandler(enabled = drawerState.isOpen || isCheckoutOpen || selectedPage != KasirPage.DASHBOARD) {
        when {
            drawerState.isOpen -> scope.launch { drawerState.close() }
            isCheckoutOpen -> isCheckoutOpen = false
            selectedPage != KasirPage.DASHBOARD -> selectedPage = KasirPage.DASHBOARD
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
    ModalNavigationDrawer(
        drawerState = drawerState,
        gesturesEnabled = !isCheckoutOpen,
        drawerContent = {
            ModalDrawerSheet(
                drawerContainerColor = PureWhite,
                modifier = Modifier
                    .width(290.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    PrimaryBlueContainer.copy(alpha = 0.62f),
                                    PrimaryBlueContainer.copy(alpha = 0.22f)
                                )
                            )
                        )
                        .statusBarsPadding()
                        .padding(20.dp)
                ) {
                    UserAvatar(
                        fotoUrl = currentUser?.fotoUrl.orEmpty(),
                        name = currentUser?.nama ?: "Karyawan",
                        sizeDp = 56
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = currentUser?.nama ?: "Karyawan",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = SlateTextPrimary
                    )
                    Text(
                        text = storeSettings.namaWarung,
                        style = MaterialTheme.typography.labelMedium,
                        color = PrimaryBlue
                    )
                }

                HorizontalDivider(color = SlateBorder)
                Spacer(Modifier.height(8.dp))

                CustomerServiceDrawerBannerButton(
                    onClick = {
                        scope.launch { drawerState.close() }
                        viewModel.openCustomerServiceWhatsapp(context)
                    },
                    modifier = Modifier
                        .padding(horizontal = 12.dp, vertical = 4.dp)
                        .testTag("kasir_drawer_customer_service")
                )
                HorizontalDivider(
                    color = SlateBorder.copy(alpha = 0.7f),
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                )

                val drawerItems = listOf(
                    Triple(KasirPage.DASHBOARD, Icons.Default.Dashboard, "kasir_drawer_dashboard"),
                    Triple(KasirPage.POS, Icons.Default.PointOfSale, "kasir_drawer_pos"),
                    Triple(KasirPage.PRODUK, Icons.Default.Inventory2, "kasir_drawer_produk"),
                    Triple(KasirPage.DISKON, Icons.Default.LocalOffer, "kasir_drawer_diskon"),
                    Triple(KasirPage.PESANAN, Icons.AutoMirrored.Filled.ReceiptLong, "kasir_drawer_pesanan"),
                    Triple(KasirPage.RIWAYAT, Icons.Default.History, "kasir_drawer_riwayat"),
                    Triple(KasirPage.KAS, Icons.Default.AccountBalanceWallet, "kasir_drawer_kas"),
                    Triple(KasirPage.GUDANG, Icons.Default.LocalShipping, "kasir_drawer_gudang"),
                    Triple(KasirPage.PELANGGAN, Icons.Default.People, "kasir_drawer_pelanggan"),
                    Triple(KasirPage.RETUR, Icons.AutoMirrored.Filled.AssignmentReturn, "kasir_drawer_retur"),
                    Triple(KasirPage.QR_CODE, Icons.Default.QrCode2, "kasir_drawer_qr_code"),
                    Triple(KasirPage.SCANNER, Icons.Default.QrCodeScanner, "kasir_drawer_scanner")
                )

                drawerItems.forEach { (page, icon, tag) ->
                    NavigationDrawerItem(
                        label = { Text(page.label) },
                        badge = if (page == KasirPage.PESANAN && unreadOrderCount > 0) {
                            {
                                Badge(
                                    containerColor = DangerRed,
                                    contentColor = PureWhite,
                                    modifier = Modifier.testTag("kasir_drawer_pesanan_badge")
                                ) {
                                    Text(if (unreadOrderCount > 99) "99+" else unreadOrderCount.toString())
                                }
                            }
                        } else {
                            null
                        },
                        selected = !isCheckoutOpen && selectedPage == page,
                        onClick = {
                            isCheckoutOpen = false
                            selectedPage = page
                            scope.launch { drawerState.close() }
                        },
                        icon = { Icon(icon, contentDescription = null) },
                        colors = NavigationDrawerItemDefaults.colors(
                            selectedContainerColor = PrimaryBlueContainer,
                            selectedIconColor = PrimaryBlue,
                            selectedTextColor = PrimaryBlue
                        ),
                        modifier = Modifier
                            .padding(horizontal = 12.dp, vertical = 2.dp)
                            .testTag(tag)
                    )
                }

                Spacer(Modifier.height(4.dp))
                NavigationDrawerItem(
                    label = { Text("Tema") },
                    badge = {
                        Text(
                            text = if (isDarkTheme) "Gelap" else "Terang",
                            style = MaterialTheme.typography.labelSmall,
                            color = PrimaryBlue,
                            fontWeight = FontWeight.SemiBold
                        )
                    },
                    selected = showThemeSelectorDialog,
                    onClick = {
                        scope.launch { drawerState.close() }
                        showThemeSelectorDialog = true
                    },
                    icon = { Icon(Icons.Default.Palette, contentDescription = "Tema Tampilan") },
                    colors = NavigationDrawerItemDefaults.colors(
                        selectedContainerColor = PrimaryBlueContainer,
                        selectedIconColor = PrimaryBlue,
                        selectedTextColor = PrimaryBlue
                    ),
                    modifier = Modifier
                        .padding(horizontal = 12.dp, vertical = 2.dp)
                        .testTag("kasir_drawer_tema")
                )

                Spacer(Modifier.height(12.dp))
                HorizontalDivider(color = SlateBorder)
                NavigationDrawerItem(
                    label = { Text("Tutup Kasir (Shift)", color = PrimaryBlue, fontWeight = FontWeight.SemiBold) },
                    selected = false,
                    onClick = {
                        scope.launch { drawerState.close() }
                        showTutupKasirDialog = true
                    },
                    icon = { Icon(Icons.Default.LockClock, contentDescription = null, tint = PrimaryBlue) },
                    modifier = Modifier
                        .padding(horizontal = 12.dp, vertical = 4.dp)
                        .testTag("kasir_drawer_tutup_kasir")
                )
                HorizontalDivider(color = SlateBorder)
                NavigationDrawerItem(
                    label = { Text("Logout", color = DangerRed) },
                    selected = false,
                    onClick = {
                        scope.launch { drawerState.close() }
                        triggerSafeLogout()
                    },
                    icon = { Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, tint = DangerRed) },
                    modifier = Modifier.padding(12.dp)
                )
            }
        }
    ) {
        val responsiveSpec = rememberResponsiveSpec()
        val useRail = responsiveSpec.useNavigationRail
        val navItems = listOf(
            Triple(KasirPage.DASHBOARD, Icons.Default.Dashboard, "kasir_tab_dashboard"),
            Triple(KasirPage.POS, Icons.Default.PointOfSale, "kasir_tab_pos"),
            Triple(KasirPage.PRODUK, Icons.Default.Inventory2, "kasir_tab_produk"),
            Triple(KasirPage.PESANAN, Icons.AutoMirrored.Filled.ReceiptLong, "kasir_tab_pesanan"),
            Triple(KasirPage.RIWAYAT, Icons.Default.History, "kasir_tab_riwayat")
        )
        Scaffold(
            containerColor = SlateBackground,
            topBar = {
                Surface(
                    color = PureWhite,
                    shadowElevation = 2.dp
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        val showCenterRollChip = rollState.isLoggedIn() ||
                            rollState.connectionStatus() == RollConnectionStatus.ACCOUNT_EXPIRED_OR_DELETED
                        val balanceSideRows = showCenterRollChip && !responsiveSpec.isSmallPhone
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .statusBarsPadding()
                                .heightIn(min = 56.dp)
                                .padding(horizontal = 4.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (isCheckoutOpen) {
                                    IconButton(onClick = { isCheckoutOpen = false }) {
                                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali ke Transaksi")
                                    }
                                } else {
                                    IconButton(
                                        onClick = {
                                            scope.launch {
                                                if (drawerState.isOpen) drawerState.close() else drawerState.open()
                                            }
                                        },
                                        modifier = Modifier.testTag("kasir_hamburger_button")
                                    ) {
                                        if (unreadOrderCount > 0) {
                                            BadgedBox(
                                                badge = {
                                                    Badge(containerColor = DangerRed, contentColor = PureWhite) {
                                                        Text(if (unreadOrderCount > 99) "99+" else unreadOrderCount.toString())
                                                    }
                                                }
                                            ) {
                                                Icon(Icons.Default.Menu, contentDescription = "Menu Karyawan")
                                            }
                                        } else {
                                            Icon(Icons.Default.Menu, contentDescription = "Menu Karyawan")
                                        }
                                    }
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (isCheckoutOpen) "Pembayaran" else selectedPage.label,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = SlateTextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = currentUser?.nama ?: "Karyawan",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = SlateTextSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            if (showCenterRollChip) {
                                Box(
                                    modifier = Modifier.padding(horizontal = 4.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    TopBarRollBalanceChip(
                                        rollState = rollState,
                                        isSyncing = rollSyncLoading,
                                        onSyncClick = { viewModel.syncRollBalance(force = true) },
                                        onOpenAuthModal = { initialTab -> viewModel.openRollAuthModal(initialTab) },
                                        onContactCustomerService = { viewModel.openCustomerServiceWhatsapp(context) },
                                        onNotify = { msg -> viewModel.emitMessage(msg) }
                                    )
                                }
                            }

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(2.dp, Alignment.End),
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = if (balanceSideRows) Modifier.weight(1f) else Modifier
                            ) {
                                SyncStatusPill(
                                    syncStatus = syncStatus,
                                    pendingCount = pendingSyncCount,
                                    isCloudConnected = session.isCloudDatabase,
                                    onClick = {
                                        if (session.isCloudDatabase) {
                                            viewModel.syncDatabase()
                                        } else {
                                            viewModel.emitMessage("Mode lokal aktif. Masuk dengan akun cloud untuk sinkronisasi.")
                                        }
                                    }
                                )
                                IconButton(
                                    onClick = { triggerSafeLogout() },
                                    modifier = Modifier.testTag("kasir_logout_button")
                                ) {
                                    Icon(
                                        Icons.AutoMirrored.Filled.Logout,
                                        contentDescription = "Logout",
                                        tint = DangerRed
                                    )
                                }
                            }
                        }
                    }
                }
            },
            bottomBar = {
                if (!isCheckoutOpen && !useRail) {
                    Column {
                        HorizontalDivider(color = SlateBorder.copy(alpha = 0.7f))
                        NavigationBar(containerColor = PureWhite, tonalElevation = 0.dp) {
                            navItems.forEach { (tab, icon, tag) ->
                                NavigationBarItem(
                                    selected = selectedPage == tab,
                                    onClick = { selectedPage = tab },
                                    icon = {
                                        if (tab == KasirPage.PESANAN && unreadOrderCount > 0) {
                                            BadgedBox(
                                                badge = {
                                                    Badge(containerColor = DangerRed, contentColor = PureWhite) {
                                                        Text(if (unreadOrderCount > 99) "99+" else unreadOrderCount.toString())
                                                    }
                                                }
                                            ) {
                                                Icon(icon, contentDescription = tab.label)
                                            }
                                        } else {
                                            Icon(icon, contentDescription = tab.label)
                                        }
                                    },
                                    label = { Text(tab.shortLabel, maxLines = 1, softWrap = false) },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = PrimaryBlue,
                                        selectedTextColor = PrimaryBlue,
                                        indicatorColor = PrimaryBlueContainer
                                    ),
                                    modifier = Modifier.testTag(tag)
                                )
                            }
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (!isCheckoutOpen && useRail) {
                    NavigationRail(
                        containerColor = PureWhite,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        Spacer(Modifier.height(6.dp))
                        navItems.forEach { (tab, icon, tag) ->
                            NavigationRailItem(
                                selected = selectedPage == tab,
                                onClick = { selectedPage = tab },
                                icon = {
                                    if (tab == KasirPage.PESANAN && unreadOrderCount > 0) {
                                        BadgedBox(
                                            badge = {
                                                Badge(containerColor = DangerRed, contentColor = PureWhite) {
                                                    Text(if (unreadOrderCount > 99) "99+" else unreadOrderCount.toString())
                                                }
                                            }
                                        ) {
                                            Icon(icon, contentDescription = tab.label)
                                        }
                                    } else {
                                        Icon(icon, contentDescription = tab.label)
                                    }
                                },
                                label = { Text(tab.shortLabel, maxLines = 1, softWrap = false) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = PrimaryBlue,
                                    selectedTextColor = PrimaryBlue,
                                    indicatorColor = PrimaryBlueContainer
                                ),
                                modifier = Modifier.testTag(tag)
                            )
                        }
                    }
                    VerticalDivider(thickness = 1.dp, color = SlateBorder.copy(alpha = 0.7f))
                }
                Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    OfflineModeBanner(
                        isOnline = isOnline,
                        pendingCount = pendingSyncCount,
                        isLocalLimitedMode = session.isLocalLimitedMode,
                        localDailyUsed = localDailyUsed
                    )
                    RollMaintenanceHeaderBadge(rollState = rollState)
                    HorizontalDivider(color = SlateBorder.copy(alpha = 0.65f))
                    AnimatedContent(
                        targetState = isCheckoutOpen to selectedPage,
                        transitionSpec = {
                            val easing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
                            (fadeIn(tween(220, easing = easing)) +
                                scaleIn(tween(220, easing = easing), initialScale = 0.988f))
                                .togetherWith(fadeOut(tween(160, easing = easing)))
                        },
                        label = "kasir_page_transition",
                        modifier = Modifier.weight(1f).fillMaxWidth()
                    ) { (checkoutOpen, page) ->
                        val isFullBleedPage = !checkoutOpen && (page == KasirPage.DASHBOARD || page == KasirPage.POS)
                        ResponsivePageFrame(fullBleed = isFullBleedPage) {
                    if (checkoutOpen) {
                        CheckoutScreen(
                            viewModel = viewModel,
                            onBack = { isCheckoutOpen = false },
                            onOrderCompleted = { isCheckoutOpen = false }
                        )
                    } else {
                        when (page) {
                            KasirPage.DASHBOARD -> DashboardScreen(
                                viewModel = viewModel,
                                onOpenQuickMenu = { menu ->
                                    when (menu) {
                                        DashboardQuickMenu.POS -> selectedPage = KasirPage.POS
                                        DashboardQuickMenu.PRODUK -> selectedPage = KasirPage.PRODUK
                                        DashboardQuickMenu.GUDANG -> selectedPage = KasirPage.GUDANG
                                        DashboardQuickMenu.DISKON -> selectedPage = KasirPage.DISKON
                                        DashboardQuickMenu.PESANAN -> selectedPage = KasirPage.PESANAN
                                        DashboardQuickMenu.RIWAYAT -> selectedPage = KasirPage.RIWAYAT
                                        DashboardQuickMenu.PELANGGAN -> selectedPage = KasirPage.PELANGGAN
                                        DashboardQuickMenu.GENERATE_BARCODE -> selectedPage = KasirPage.QR_CODE
                                        DashboardQuickMenu.RETUR_PENJUALAN -> selectedPage = KasirPage.RETUR
                                        else -> selectedPage = KasirPage.DASHBOARD
                                    }
                                }
                            )
                            KasirPage.POS -> PosScreen(
                                viewModel = viewModel,
                                onNavigateToCheckout = { isCheckoutOpen = true }
                            )
                            KasirPage.PRODUK -> ProductManagementScreen(
                                viewModel = viewModel,
                                readOnly = false
                            )
                            KasirPage.DISKON -> DiscountManagementScreen(viewModel = viewModel)
                            KasirPage.PESANAN -> PendingOrdersScreen(
                                viewModel = viewModel,
                                focusOrderId = focusedQueueOrderId,
                                onClearFocus = { focusedQueueOrderId = null }
                            )
                            KasirPage.RIWAYAT -> TransactionHistoryScreen(viewModel = viewModel)
                            KasirPage.KAS -> KasirCashFlowScreen(viewModel = viewModel)
                            KasirPage.GUDANG -> WarehouseScreen(viewModel = viewModel)
                            KasirPage.PELANGGAN -> CustomerManagementScreen(viewModel = viewModel)
                            KasirPage.RETUR -> SalesReturnScreen(viewModel = viewModel)
                            KasirPage.QR_CODE -> BarcodeGeneratorScreen(viewModel = viewModel)
                            KasirPage.SCANNER -> ScannerConfigAndTesterView(viewModel = viewModel)
                        }
                    }
                    }
                }
                }
            }
        }
    }

        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .statusBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            TopNotificationSnackbarHost(
                hostState = snackbarHostState,
                applyStatusBarsPadding = false
            )
            WelcomeTopPopupBanner(
                message = welcomeTopPopup,
                onDismiss = { viewModel.dismissWelcomeTopPopup() },
                applyStatusBarsPadding = false
            )
            com.example.ui.components.InAppOrderPopupBanner(
                alert = inAppOrderPopup,
                onOpenOrder = { alert ->
                    com.example.sync.OrderNotificationHelper.dismissInAppPopup()
                    isCheckoutOpen = false
                    focusedQueueOrderId = alert.orderId.takeIf { it.isNotBlank() }
                    selectedPage = KasirPage.PESANAN
                },
                onDismiss = { com.example.sync.OrderNotificationHelper.dismissInAppPopup() }
            )
        }
    } // end root Box

    if (showTutupKasirDialog) {
        TutupKasirDialog(
            viewModel = viewModel,
            onDismiss = { showTutupKasirDialog = false }
        )
    }

    if (!profileSetupCompleted && currentUser?.isOwner == true) {
        ProfileCompletionPopupDialog(
            initialOwnerName = savedOwnerProfile.first.ifBlank {
                com.example.domain.model.sanitizeDefaultOwnerName(currentUser?.nama.orEmpty())
            },
            initialStoreSettings = storeSettings,
            onSave = { ownerName, storeName, address, phone, receiptNote ->
                viewModel.completeOwnerAndStoreProfilePopup(
                    ownerName = ownerName,
                    storeName = storeName,
                    address = address,
                    phone = phone,
                    receiptNote = receiptNote
                )
            }
        )
    } else if (showPostLoginProfileDialog && currentUser != null) {
        PostLoginProfileSummaryDialog(
            user = currentUser!!,
            savedOwnerName = savedOwnerProfile.first,
            savedOwnerPhotoUrl = savedOwnerProfile.second,
            storeSettings = storeSettings,
            rollState = rollState,
            onContinue = { viewModel.proceedFromPostLoginProfileToPolicyNotice() }
        )
    }

    if (showServicePrivacyNoticeDialog && !showPostLoginProfileDialog && (profileSetupCompleted || currentUser?.isOwner != true)) {
        ServiceAndPrivacyNoticeDialog(
            onOpenFullPolicy = { showFullPrivacyPolicyDialog = true },
            onAgreeAndContinue = { viewModel.acceptServiceAndPrivacyPolicy() }
        )
    }

    if (showFullPrivacyPolicyDialog) {
        PrivacyAndTermsFullDialog(
            privacyPolicyUrl = privacyPolicyUrl,
            accountDeletionUrl = accountDeletionUrl,
            onOpenWebPolicy = {
                runCatching {
                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(privacyPolicyUrl))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    context.startActivity(intent)
                }.onFailure {
                    viewModel.emitMessage("Silakan buka $privacyPolicyUrl di browser Anda.")
                }
            },
            onOpenDeleteAccountWeb = {
                runCatching {
                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(accountDeletionUrl))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    context.startActivity(intent)
                }.onFailure {
                    viewModel.emitMessage("Silakan buka $accountDeletionUrl di browser Anda.")
                }
            },
            onDismiss = { showFullPrivacyPolicyDialog = false }
        )
    }

    if (showThemeSelectorDialog) {
        ThemeSelectorDialog(
            isDarkTheme = isDarkTheme,
            onSelectTheme = { viewModel.setDarkTheme(it) },
            onDismiss = { showThemeSelectorDialog = false }
        )
    }

    if (showRollAuthModal) {
        RollAuthDialog(
            initialTab = rollAuthInitialTab,
            errorMessage = rollAuthError,
            isLoading = rollAuthLoading,
            onLogin = { email, password, cashierCode ->
                viewModel.loginRollServer(email, password, cashierCode)
            },
            onRegister = { storeName, whatsapp, email, password ->
                viewModel.registerRollStore(storeName, whatsapp, email, password)
            },
            onDismiss = { viewModel.dismissRollAuthModal() }
        )
    }

    if (showRollExpiredAccountModal) {
        RollAccountExpiredDialog(
            message = rollExpiredAccountMessage,
            onLoginAgain = { viewModel.openRollAuthModal(initialTab = 0) },
            onRegisterNew = { viewModel.openRollAuthModal(initialTab = 1) },
            onContactCustomerService = {
                viewModel.dismissRollExpiredAccountModal()
                viewModel.openCustomerServiceWhatsapp(context)
            },
            onDismiss = { viewModel.dismissRollExpiredAccountModal() }
        )
    }

    if (showOfflineOutboxLogoutConfirm) {
        AlertDialog(
            onDismissRequest = { showOfflineOutboxLogoutConfirm = false },
            title = { Text("Transaksi Offline Belum Terkirim") },
            text = {
                Text(
                    "Masih ada ${rollState.outbox.size} transaksi Rol di antrean offline yang belum dikirim ke Roll Server. Hubungkan internet terlebih dahulu agar antrean tersinkron sebelum keluar, atau lanjutkan keluar?"
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showOfflineOutboxLogoutConfirm = false
                        viewModel.logout(onLogout)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = DangerRed),
                    modifier = Modifier.testTag("kasir_confirm_logout_with_outbox_button")
                ) {
                    Text("Tetap Keluar")
                }
            },
            dismissButton = {
                TextButton(onClick = { showOfflineOutboxLogoutConfirm = false }) {
                    Text("Batal")
                }
            }
        )
    }

    if (showRollInsufficientModal) {
        RollInsufficientBalanceDialog(
            rollState = rollState,
            message = rollInsufficientMessage,
            isSyncing = rollSyncLoading,
            onRecheckBalance = {
                viewModel.syncRollBalance(force = true, fromInsufficientDialog = true)
            },
            onContactCustomerService = {
                viewModel.dismissRollInsufficientModal()
                viewModel.openCustomerServiceWhatsapp(context)
            },
            onNotify = { msg -> viewModel.emitMessage(msg) },
            onDismiss = { viewModel.dismissRollInsufficientModal() }
        )
    }

    if (showLowRollWarningModal) {
        LowRollWarningDialog(
            remainingRolls = lowRollWarningRemaining,
            onContactCustomerService = {
                viewModel.dismissLowRollWarningModal()
                viewModel.openCustomerServiceWhatsapp(context)
            },
            onDismiss = { viewModel.dismissLowRollWarningModal() }
        )
    }
}

@Composable
private fun KasirCashFlowScreen(viewModel: KasirViewModel) {
    val cashFlows by viewModel.cashFlows.collectAsStateWithLifecycle()
    var showSheet by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(SlateBackground)
    ) {
        Surface(color = PureWhite, shadowElevation = 2.dp) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("Kas Masuk & Keluar", style = MaterialTheme.typography.titleMedium)
                    Text("Operasional harian karyawan", style = MaterialTheme.typography.bodySmall, color = SlateTextSecondary)
                }
                Button(
                    onClick = { showSheet = true },
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = SuccessGreen),
                    modifier = Modifier.height(48.dp).testTag("kasir_add_cashflow_button")
                ) {
                    Icon(Icons.Default.AddCard, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Catat Kas")
                }
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (cashFlows.isEmpty()) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = PureWhite),
                        border = BorderStroke(1.dp, SlateBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Belum ada riwayat kas masuk atau kas keluar.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = SlateTextMuted,
                            modifier = Modifier.padding(20.dp)
                        )
                    }
                }
            } else {
                items(cashFlows, key = { it.idKas }) { kas ->
                    val isMasuk = kas.jenisTransaksi.equals("Masuk", true)
                    Card(
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = PureWhite),
                        border = BorderStroke(1.dp, SlateBorder)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(kas.keterangan, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "${kas.tanggal} ${kas.waktu} • ${kas.metode} • ${kas.inputOleh}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SlateTextSecondary
                                )
                            }
                            Text(
                                text = "${if (isMasuk) "+" else "-"}${Formatters.rupiah(kas.nominal)}",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (isMasuk) SuccessGreen else DangerRed
                            )
                        }
                    }
                }
            }
        }
    }

    if (showSheet) {
        CashFlowBottomSheet(
            onDismiss = { showSheet = false },
            onSave = { metode, nominal, jenis, tanggal, waktu, keterangan ->
                viewModel.addCashFlow(metode, nominal, jenis, tanggal, waktu, keterangan) {
                    showSheet = false
                }
            }
        )
    }
}
