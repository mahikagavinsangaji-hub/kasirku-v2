package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.graphics.Brush
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.DashboardCustomize
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SupportAgent
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import com.example.ui.theme.SlateTextPrimary
import com.example.ui.theme.SlateTextSecondary
import com.example.ui.theme.rememberResponsiveSpec
import com.example.ui.viewmodel.KasirViewModel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

enum class OwnerPage(val title: String, val isDrawerRoot: Boolean) {
    DASHBOARD("Dashboard", true),
    POS("Transaksi (POS)", true),
    PRODUK("Produk", true),
    PESANAN("Daftar Pesanan", true),
    RIWAYAT("Riwayat Penjualan", true),
    PELANGGAN("Pelanggan", true),
    MANAJEMEN_KASIR("Daftar Karyawan", true),
    LAPORAN("Laporan", true),
    TAMBAHAN("Tambahan", true),
    ATUR_AKSES_CEPAT("Atur Akses Cepat", true),
    PENGATURAN("Pengaturan", true),
    CHECKOUT("Pembayaran", false)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OwnerMainScreen(
    viewModel: KasirViewModel,
    onOpenRoleSelect: () -> Unit = {},
    onLogout: () -> Unit
) {
    val currentUser by viewModel.currentUser.collectAsStateWithLifecycle()
    val session by viewModel.sessionState.collectAsStateWithLifecycle()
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

    val snackbarHostState = remember { SnackbarHostState() }
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    var currentPage by remember { mutableStateOf(OwnerPage.DASHBOARD) }
    var showThemeSelectorDialog by remember { mutableStateOf(false) }
    var showOfflineOutboxLogoutConfirm by remember { mutableStateOf(false) }
    var showFullPrivacyPolicyDialog by remember { mutableStateOf(false) }
    val inAppOrderPopup by com.example.sync.OrderNotificationHelper.inAppPopup.collectAsStateWithLifecycle()
    val pendingOpenPesanan by com.example.sync.OrderNotificationHelper.pendingOpenPesanan.collectAsStateWithLifecycle()
    val unreadOrderCount by com.example.sync.OrderNotificationHelper.unreadOrderCount.collectAsStateWithLifecycle()
    val queueDao = remember(context) { com.example.data.local.KasirDatabase.getInstance(context).queueV2Dao() }
    val allQueueOrders by queueDao.observeAllQueueOrders().collectAsStateWithLifecycle(initialValue = emptyList())
    var focusedQueueOrderId by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(allQueueOrders) {
        com.example.sync.OrderNotificationHelper.syncUnreadFromOrders(context, allQueueOrders)
    }

    LaunchedEffect(pendingOpenPesanan) {
        if (pendingOpenPesanan) {
            focusedQueueOrderId = com.example.sync.OrderNotificationHelper.consumeOpenPesanan()
            currentPage = OwnerPage.PESANAN
        }
    }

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

    var produkInitialSubPage by remember { mutableStateOf(ProdukSubPage.MENU) }
    var produkNavNonce by remember { mutableIntStateOf(0) }
    var laporanInitialSubPage by remember { mutableStateOf(LaporanSubPage.MENU) }
    var laporanNavNonce by remember { mutableIntStateOf(0) }
    var tambahanInitialSubPage by remember { mutableStateOf(TambahanSubPage.MENU) }
    var tambahanNavNonce by remember { mutableIntStateOf(0) }

    BackHandler(enabled = currentPage != OwnerPage.DASHBOARD || drawerState.isOpen) {
        when {
            drawerState.isOpen -> scope.launch { drawerState.close() }
            currentPage == OwnerPage.CHECKOUT -> currentPage = OwnerPage.POS
            currentPage != OwnerPage.DASHBOARD -> currentPage = OwnerPage.DASHBOARD
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet(
                drawerContainerColor = PureWhite,
                modifier = Modifier
                    .width(300.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                // 1. Profil Header Owner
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
                    val resolvedOwnerName = currentUser?.nama.orEmpty().ifBlank { savedOwnerProfile.first }
                    UserAvatar(
                        fotoUrl = currentUser?.fotoUrl.orEmpty().ifBlank { savedOwnerProfile.second },
                        name = resolvedOwnerName.ifBlank { "?" },
                        sizeDp = 62
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = resolvedOwnerName.ifBlank { "Nama Belum Diatur" },
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = SlateTextPrimary
                    )
                    Text(
                        text = if (session.isCloudDatabase) {
                            session.connectionLabel.ifBlank { currentUser?.email.orEmpty() }
                        } else {
                            currentUser?.role ?: "Owner"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = SlateTextSecondary
                    )
                    Spacer(Modifier.height(4.dp))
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
                        .testTag("drawer_customer_service")
                )
                HorizontalDivider(
                    color = SlateBorder.copy(alpha = 0.7f),
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                )

                val drawerItems = listOf(
                    Triple(OwnerPage.DASHBOARD, Icons.Default.Dashboard, "drawer_dashboard"),
                    Triple(OwnerPage.POS, Icons.Default.PointOfSale, "drawer_pos"),
                    Triple(OwnerPage.PRODUK, Icons.Default.Inventory2, "drawer_produk"),
                    Triple(OwnerPage.PESANAN, Icons.AutoMirrored.Filled.ReceiptLong, "drawer_pesanan"),
                    Triple(OwnerPage.RIWAYAT, Icons.Default.History, "drawer_riwayat"),
                    Triple(OwnerPage.PELANGGAN, Icons.Default.People, "drawer_pelanggan"),
                    Triple(OwnerPage.MANAJEMEN_KASIR, Icons.Default.Group, "drawer_manajemen_kasir"),
                    Triple(OwnerPage.LAPORAN, Icons.Default.Assessment, "drawer_laporan"),
                    Triple(OwnerPage.TAMBAHAN, Icons.Default.Apps, "drawer_tambahan"),
                    Triple(OwnerPage.ATUR_AKSES_CEPAT, Icons.Default.DashboardCustomize, "drawer_atur_akses_cepat"),
                    Triple(OwnerPage.PENGATURAN, Icons.Default.Settings, "drawer_pengaturan")
                )

                drawerItems.forEach { (page, icon, tag) ->
                    NavigationDrawerItem(
                        label = { Text(page.title) },
                        badge = if (page == OwnerPage.PESANAN && unreadOrderCount > 0) {
                            {
                                Badge(
                                    containerColor = DangerRed,
                                    contentColor = PureWhite,
                                    modifier = Modifier.testTag("drawer_pesanan_badge")
                                ) {
                                    Text(if (unreadOrderCount > 99) "99+" else unreadOrderCount.toString())
                                }
                            }
                        } else {
                            null
                        },
                        selected = currentPage == page,
                        onClick = {
                            when (page) {
                                OwnerPage.PRODUK -> {
                                    produkInitialSubPage = ProdukSubPage.MENU
                                    produkNavNonce++
                                }
                                OwnerPage.LAPORAN -> {
                                    laporanInitialSubPage = LaporanSubPage.MENU
                                    laporanNavNonce++
                                }
                                OwnerPage.TAMBAHAN -> {
                                    tambahanInitialSubPage = TambahanSubPage.MENU
                                    tambahanNavNonce++
                                }
                                else -> Unit
                            }
                            currentPage = page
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
                        .testTag("drawer_tema")
                )

                Spacer(Modifier.height(12.dp))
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
        Scaffold(
            containerColor = SlateBackground,
            topBar = {
                Surface(
                    color = PureWhite,
                    shadowElevation = 2.dp
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        val responsiveSpec = rememberResponsiveSpec()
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
                                if (currentPage.isDrawerRoot) {
                                    IconButton(
                                        onClick = {
                                            scope.launch {
                                                if (drawerState.isOpen) drawerState.close() else drawerState.open()
                                            }
                                        },
                                        modifier = Modifier.testTag("owner_hamburger_button")
                                    ) {
                                        if (unreadOrderCount > 0) {
                                            BadgedBox(
                                                badge = {
                                                    Badge(containerColor = DangerRed, contentColor = PureWhite) {
                                                        Text(if (unreadOrderCount > 99) "99+" else unreadOrderCount.toString())
                                                    }
                                                }
                                            ) {
                                                Icon(Icons.Default.Menu, contentDescription = "Menu Sidebar")
                                            }
                                        } else {
                                            Icon(Icons.Default.Menu, contentDescription = "Menu Sidebar")
                                        }
                                    }
                                } else {
                                    IconButton(
                                        onClick = {
                                            currentPage = if (currentPage == OwnerPage.CHECKOUT) OwnerPage.POS else OwnerPage.DASHBOARD
                                        },
                                        modifier = Modifier.testTag("owner_back_button")
                                    ) {
                                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali")
                                    }
                                }
                                Text(
                                    text = currentPage.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = SlateTextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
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
                                horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.End),
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = if (balanceSideRows) {
                                    Modifier.weight(1f).padding(end = 4.dp)
                                } else {
                                    Modifier.padding(end = 4.dp)
                                }
                            ) {
                                SyncStatusPill(
                                    syncStatus = syncStatus,
                                    pendingCount = pendingSyncCount,
                                    isCloudConnected = session.isCloudDatabase,
                                    onClick = {
                                        if (session.isCloudDatabase) {
                                            viewModel.syncDatabase()
                                        } else {
                                            currentPage = OwnerPage.PENGATURAN
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
            }
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = innerPadding.calculateTopPadding())
            ) {
                HorizontalDivider(color = SlateBorder.copy(alpha = 0.65f))
                OfflineModeBanner(
                    isOnline = isOnline,
                    pendingCount = pendingSyncCount,
                    isLocalLimitedMode = session.isLocalLimitedMode,
                    localDailyUsed = localDailyUsed
                )
                RollMaintenanceHeaderBadge(rollState = rollState)
                AnimatedContent(
                    targetState = currentPage,
                    transitionSpec = {
                        val easing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
                        (fadeIn(tween(220, easing = easing)) +
                            scaleIn(tween(220, easing = easing), initialScale = 0.988f))
                            .togetherWith(fadeOut(tween(160, easing = easing)))
                    },
                    label = "owner_page_transition",
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) { page ->
                    val isFullBleedPage = page == OwnerPage.DASHBOARD || page == OwnerPage.POS
                    val customMaxWidth = if (page == OwnerPage.TAMBAHAN || page == OwnerPage.LAPORAN || page == OwnerPage.PRODUK) 1040.dp else null
                    ResponsivePageFrame(fullBleed = isFullBleedPage, maxWidth = customMaxWidth) {
                    when (page) {
                        OwnerPage.DASHBOARD -> DashboardScreen(
                            viewModel = viewModel,
                            onOpenQuickMenu = { menu ->
                                when (menu) {
                                    DashboardQuickMenu.POS -> currentPage = OwnerPage.POS
                                    DashboardQuickMenu.PRODUK -> {
                                        produkInitialSubPage = ProdukSubPage.DAFTAR_PRODUK
                                        produkNavNonce++
                                        currentPage = OwnerPage.PRODUK
                                    }
                                    DashboardQuickMenu.GUDANG -> {
                                        produkInitialSubPage = ProdukSubPage.GUDANG
                                        produkNavNonce++
                                        currentPage = OwnerPage.PRODUK
                                    }
                                    DashboardQuickMenu.DISKON -> {
                                        produkInitialSubPage = ProdukSubPage.DISKON
                                        produkNavNonce++
                                        currentPage = OwnerPage.PRODUK
                                    }
                                    DashboardQuickMenu.PESANAN -> currentPage = OwnerPage.PESANAN
                                    DashboardQuickMenu.RIWAYAT -> currentPage = OwnerPage.RIWAYAT
                                    DashboardQuickMenu.PELANGGAN -> currentPage = OwnerPage.PELANGGAN
                                    DashboardQuickMenu.MANAJEMEN_KASIR -> currentPage = OwnerPage.MANAJEMEN_KASIR
                                    DashboardQuickMenu.LAPORAN_KEUANGAN -> {
                                        laporanInitialSubPage = LaporanSubPage.MENU
                                        laporanNavNonce++
                                        currentPage = OwnerPage.LAPORAN
                                    }
                                    DashboardQuickMenu.LAYANAN -> {
                                        tambahanInitialSubPage = TambahanSubPage.LAYANAN
                                        tambahanNavNonce++
                                        currentPage = OwnerPage.TAMBAHAN
                                    }
                                    DashboardQuickMenu.LOG_AKTIVITAS -> {
                                        tambahanInitialSubPage = TambahanSubPage.LOG_AKTIVITAS
                                        tambahanNavNonce++
                                        currentPage = OwnerPage.TAMBAHAN
                                    }
                                    DashboardQuickMenu.GENERATE_BARCODE -> {
                                        tambahanInitialSubPage = TambahanSubPage.QR_CODE
                                        tambahanNavNonce++
                                        currentPage = OwnerPage.TAMBAHAN
                                    }
                                    DashboardQuickMenu.RETUR_PENJUALAN -> {
                                        tambahanInitialSubPage = TambahanSubPage.RETUR_PENJUALAN
                                        tambahanNavNonce++
                                        currentPage = OwnerPage.TAMBAHAN
                                    }
                                    DashboardQuickMenu.LOYALTY_VOUCHER -> {
                                        tambahanInitialSubPage = TambahanSubPage.LOYALTY_VOUCHER
                                        tambahanNavNonce++
                                        currentPage = OwnerPage.TAMBAHAN
                                    }
                                }
                            }
                        )
                        OwnerPage.POS -> PosScreen(
                            viewModel = viewModel,
                            onNavigateToCheckout = { currentPage = OwnerPage.CHECKOUT }
                        )
                        OwnerPage.CHECKOUT -> CheckoutScreen(
                            viewModel = viewModel,
                            onBack = { currentPage = OwnerPage.POS },
                            onOrderCompleted = { currentPage = OwnerPage.POS }
                        )
                        OwnerPage.PRODUK -> ProdukHubScreen(
                            viewModel = viewModel,
                            requestedSubPage = produkInitialSubPage,
                            navigationNonce = produkNavNonce
                        )
                        OwnerPage.PESANAN -> PendingOrdersScreen(
                            viewModel = viewModel,
                            focusOrderId = focusedQueueOrderId,
                            onClearFocus = { focusedQueueOrderId = null }
                        )
                        OwnerPage.RIWAYAT -> TransactionHistoryScreen(viewModel = viewModel)
                        OwnerPage.PELANGGAN -> CustomerManagementScreen(viewModel = viewModel)
                        OwnerPage.MANAJEMEN_KASIR -> CashierManagementScreen(viewModel = viewModel)
                        OwnerPage.LAPORAN -> LaporanHubScreen(
                            viewModel = viewModel,
                            requestedSubPage = laporanInitialSubPage,
                            navigationNonce = laporanNavNonce
                        )
                        OwnerPage.TAMBAHAN -> TambahanHubScreen(
                            viewModel = viewModel,
                            requestedSubPage = tambahanInitialSubPage,
                            navigationNonce = tambahanNavNonce
                        )
                        OwnerPage.ATUR_AKSES_CEPAT -> AturAksesCepatScreen(viewModel = viewModel)
                        OwnerPage.PENGATURAN -> SettingsScreen(
                            viewModel = viewModel,
                            onLogout = { triggerSafeLogout() }
                        )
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
                    focusedQueueOrderId = alert.orderId.takeIf { it.isNotBlank() }
                    currentPage = OwnerPage.PESANAN
                },
                onDismiss = { com.example.sync.OrderNotificationHelper.dismissInAppPopup() }
            )
        }
    } // end root Box

    if (!profileSetupCompleted && currentUser != null) {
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

    if (showServicePrivacyNoticeDialog && profileSetupCompleted && !showPostLoginProfileDialog) {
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
                    modifier = Modifier.testTag("confirm_logout_with_outbox_button")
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
