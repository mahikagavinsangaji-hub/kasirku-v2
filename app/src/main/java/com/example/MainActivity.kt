package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import android.app.Activity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.sync.OrderNotificationHelper
import com.example.sync.QueueV2SyncManager
import com.example.sync.SyncCoordinator
import com.example.ui.components.BusyOverlayDialog
import com.example.ui.components.PlayUpdatePromptDialog
import com.example.ui.components.ProvideKeepScreenOnPolicy
import com.example.ui.screens.KasirMainScreen
import com.example.ui.screens.LoginScreen
import com.example.ui.screens.OwnerMainScreen
import com.example.ui.screens.SplashScreen
import com.example.ui.theme.KasirKuTheme
import com.example.ui.viewmodel.KasirViewModel
import com.example.BuildConfig
import com.example.util.PlayInAppUpdateHelper
import com.example.util.configureAppCheck

object KasirRoutes {
    const val ROUTE_SPLASH = "splash"
    const val ROUTE_LOGIN = "login"
    const val ROUTE_OWNER_MAIN = "owner_main"
    const val ROUTE_KASIR_MAIN = "kasir_main"
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configureAppCheck(this, intent)
        OrderNotificationHelper.handleLaunchIntent(intent)
        enableEdgeToEdge()
        setContent {
            val appViewModel: KasirViewModel = viewModel()
            val isDarkTheme by appViewModel.isDarkTheme.collectAsStateWithLifecycle()
            val keepScreenOnMode by appViewModel.keepScreenOnMode.collectAsStateWithLifecycle()
            KasirKuTheme(darkTheme = isDarkTheme) {
                ProvideKeepScreenOnPolicy(mode = keepScreenOnMode) {
                    KasirKuApp(viewModel = appViewModel)
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        configureAppCheck(this, intent)
        OrderNotificationHelper.handleLaunchIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        SyncCoordinator.onAppForeground(applicationContext)
        QueueV2SyncManager.startForegroundPolling(applicationContext)
    }

    override fun onStop() {
        super.onStop()
        QueueV2SyncManager.stopForegroundPolling()
        SyncCoordinator.onAppBackground(applicationContext)
    }
}

@Composable
fun KasirKuApp(viewModel: KasirViewModel = viewModel()) {
    val navController = rememberNavController()
    val context = LocalContext.current

    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
    val busyMessage by viewModel.busyMessage.collectAsStateWithLifecycle()
    val accountPurgedNotice by viewModel.accountPurgedNotice.collectAsStateWithLifecycle()
    val releaseInfo by QueueV2SyncManager.releaseInfo.collectAsStateWithLifecycle()

    var playAvailableVersionCode by remember { mutableIntStateOf(0) }
    var playForceImmediate by remember { mutableStateOf(false) }
    var dismissedUpdateVersionCode by remember { mutableIntStateOf(0) }

    val smoothEasing = remember { CubicBezierEasing(0.22f, 1f, 0.36f, 1f) }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.onAppResumedForRollSync()
    }

    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        viewModel.onAppStoppedForRollSync()
    }

    LaunchedEffect(Unit) {
        // Cek pembaruan resmi Google Play Store sekali saat aplikasi dibuka
        PlayInAppUpdateHelper.checkUpdateAvailability(
            context = context,
            onUpdateAvailable = { code, immediate ->
                playAvailableVersionCode = code
                playForceImmediate = immediate
            }
        )
        runCatching { QueueV2SyncManager.refreshReleaseInfo(context) }
    }

    LaunchedEffect(accountPurgedNotice) {
        if (!accountPurgedNotice.isNullOrBlank()) {
            val currentRoute = navController.currentBackStackEntry?.destination?.route
            if (currentRoute != KasirRoutes.ROUTE_LOGIN && currentRoute != KasirRoutes.ROUTE_SPLASH) {
                navController.navigate(KasirRoutes.ROUTE_LOGIN) {
                    popUpTo(0) { inclusive = true }
                }
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        NavHost(
            navController = navController,
            startDestination = KasirRoutes.ROUTE_SPLASH,
            enterTransition = {
                fadeIn(tween(260, easing = smoothEasing)) +
                    slideInHorizontally(tween(260, easing = smoothEasing)) { it / 16 } +
                    scaleIn(tween(260, easing = smoothEasing), initialScale = 0.985f)
            },
            exitTransition = {
                fadeOut(tween(200, easing = smoothEasing)) +
                    slideOutHorizontally(tween(220, easing = smoothEasing)) { -it / 24 }
            },
            popEnterTransition = {
                fadeIn(tween(260, easing = smoothEasing)) +
                    slideInHorizontally(tween(260, easing = smoothEasing)) { -it / 16 } +
                    scaleIn(tween(260, easing = smoothEasing), initialScale = 0.985f)
            },
            popExitTransition = {
                fadeOut(tween(200, easing = smoothEasing)) +
                    slideOutHorizontally(tween(220, easing = smoothEasing)) { it / 20 }
            }
        ) {
            composable(KasirRoutes.ROUTE_SPLASH) {
                SplashScreen(
                    onResolveDestination = { viewModel.resolveStartupDestination() },
                    onNavigateToLogin = {
                        navController.navigate(KasirRoutes.ROUTE_LOGIN) {
                            popUpTo(KasirRoutes.ROUTE_SPLASH) { inclusive = true }
                        }
                    },
                    onNavigateToOwnerMain = {
                        navController.navigate(KasirRoutes.ROUTE_OWNER_MAIN) {
                            popUpTo(KasirRoutes.ROUTE_SPLASH) { inclusive = true }
                        }
                    },
                    onNavigateToKasirMain = {
                        navController.navigate(KasirRoutes.ROUTE_KASIR_MAIN) {
                            popUpTo(KasirRoutes.ROUTE_SPLASH) { inclusive = true }
                        }
                    }
                )
            }

            composable(KasirRoutes.ROUTE_LOGIN) {
                LoginScreen(
                    viewModel = viewModel,
                    onLoginSuccess = { user ->
                        val target = if (user.isOwner) {
                            KasirRoutes.ROUTE_OWNER_MAIN
                        } else {
                            KasirRoutes.ROUTE_KASIR_MAIN
                        }
                        navController.navigate(target) {
                            popUpTo(KasirRoutes.ROUTE_LOGIN) { inclusive = true }
                        }
                    }
                )
            }

            composable(KasirRoutes.ROUTE_OWNER_MAIN) {
                OwnerMainScreen(
                    viewModel = viewModel,
                    onOpenRoleSelect = {
                        navController.navigate(KasirRoutes.ROUTE_LOGIN) {
                            popUpTo(0) { inclusive = true }
                        }
                    },
                    onLogout = {
                        navController.navigate(KasirRoutes.ROUTE_LOGIN) {
                            popUpTo(0) { inclusive = true }
                        }
                    }
                )
            }

            composable(KasirRoutes.ROUTE_KASIR_MAIN) {
                KasirMainScreen(
                    viewModel = viewModel,
                    onOpenRoleSelect = {
                        navController.navigate(KasirRoutes.ROUTE_LOGIN) {
                            popUpTo(0) { inclusive = true }
                        }
                    },
                    onLogout = {
                        navController.navigate(KasirRoutes.ROUTE_LOGIN) {
                            popUpTo(0) { inclusive = true }
                        }
                    }
                )
            }
        }

        BusyOverlayDialog(isBusy = isBusy, message = busyMessage)

        val rel = releaseInfo
        val serverNewer = rel != null && rel.latestVersionCode > BuildConfig.VERSION_CODE
        val playNewer = playAvailableVersionCode > BuildConfig.VERSION_CODE
        val effectiveLatestCode = maxOf(
            if (playNewer) playAvailableVersionCode else 0,
            if (serverNewer) rel.latestVersionCode else 0
        )
        val isForceUpdate = playForceImmediate || (
            rel != null && (
                rel.updatePriority >= 4 ||
                    BuildConfig.VERSION_CODE < rel.minSupportedVersionCode
                )
            )
        if (effectiveLatestCode > BuildConfig.VERSION_CODE &&
            (isForceUpdate || dismissedUpdateVersionCode != effectiveLatestCode)
        ) {
            PlayUpdatePromptDialog(
                currentVersionName = BuildConfig.VERSION_NAME,
                currentVersionCode = BuildConfig.VERSION_CODE,
                latestVersionName = releaseInfo?.latestVersionName.orEmpty(),
                latestVersionCode = effectiveLatestCode,
                changelog = releaseInfo?.changelogMd.orEmpty(),
                isForceUpdate = isForceUpdate,
                onUpdateNow = {
                    val activity = context as? Activity
                    if (activity != null) {
                        PlayInAppUpdateHelper.checkAndStartUpdate(
                            activity = activity,
                            currentVersionCode = BuildConfig.VERSION_CODE,
                            releaseInfo = releaseInfo,
                            openStoreFallbackIfUnavailable = true
                        )
                    } else {
                        PlayInAppUpdateHelper.openPlayStoreListing(
                            context = context,
                            playStoreUrl = releaseInfo?.playStoreUrl
                                ?: com.example.data.remote.AppReleaseInfo.DEFAULT_PLAY_STORE_URL
                        )
                    }
                },
                onDismiss = {
                    dismissedUpdateVersionCode = effectiveLatestCode
                }
            )
        }
    }
}

