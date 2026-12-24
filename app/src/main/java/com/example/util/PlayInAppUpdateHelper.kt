package com.example.util

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.example.data.remote.AppReleaseInfo
import com.google.android.play.core.appupdate.AppUpdateInfo
import com.google.android.play.core.appupdate.AppUpdateManagerFactory
import com.google.android.play.core.appupdate.AppUpdateOptions
import com.google.android.play.core.install.model.AppUpdateType
import com.google.android.play.core.install.model.UpdateAvailability

/**
 * Integrasi resmi Google Play In-App Update.
 * Tidak menggunakan sideload APK sehingga aman dan patuh kebijakan Google Play Store.
 */
object PlayInAppUpdateHelper {
    const val REQUEST_CODE_IN_APP_UPDATE = 4912

    fun checkUpdateAvailability(
        context: Context,
        onUpdateAvailable: (availableVersionCode: Int, isImmediateRecommended: Boolean) -> Unit,
        onNoUpdateOrUnavailable: () -> Unit = {}
    ) {
        val manager = runCatching { AppUpdateManagerFactory.create(context.applicationContext) }.getOrNull()
        if (manager == null) {
            onNoUpdateOrUnavailable()
            return
        }
        runCatching {
            manager.appUpdateInfo.addOnSuccessListener { info ->
                if (info.updateAvailability() == UpdateAvailability.UPDATE_AVAILABLE) {
                    val immediate = info.updatePriority() >= 4 || (info.clientVersionStalenessDays() ?: 0) >= 14
                    onUpdateAvailable(info.availableVersionCode(), immediate)
                } else {
                    onNoUpdateOrUnavailable()
                }
            }.addOnFailureListener {
                onNoUpdateOrUnavailable()
            }
        }.onFailure {
            onNoUpdateOrUnavailable()
        }
    }

    fun checkAndStartUpdate(
        activity: Activity,
        currentVersionCode: Int,
        releaseInfo: AppReleaseInfo? = null,
        openStoreFallbackIfUnavailable: Boolean = false,
        onStatus: ((String) -> Unit)? = null
    ) {
        val manager = runCatching { AppUpdateManagerFactory.create(activity) }.getOrNull()
        if (manager == null) {
            onStatus?.invoke("Layanan Google Play tidak tersedia di perangkat ini.")
            if (openStoreFallbackIfUnavailable) {
                openPlayStoreListing(
                    activity,
                    releaseInfo?.playStoreUrl ?: AppReleaseInfo.DEFAULT_PLAY_STORE_URL
                )
            }
            return
        }

        val forceImmediate = releaseInfo != null && (
            releaseInfo.updatePriority >= 4 ||
                currentVersionCode < releaseInfo.minSupportedVersionCode
            )

        runCatching {
            manager.appUpdateInfo.addOnSuccessListener { info ->
                handleAppUpdateInfo(
                    manager = manager,
                    activity = activity,
                    info = info,
                    forceImmediate = forceImmediate,
                    releaseInfo = releaseInfo,
                    openStoreFallbackIfUnavailable = openStoreFallbackIfUnavailable,
                    onStatus = onStatus
                )
            }.addOnFailureListener {
                if (openStoreFallbackIfUnavailable) {
                    openPlayStoreListing(
                        activity,
                        releaseInfo?.playStoreUrl ?: AppReleaseInfo.DEFAULT_PLAY_STORE_URL
                    )
                }
                onStatus?.invoke("Pembaruan otomatis aktif saat aplikasi dipasang dari Google Play Store.")
            }
        }.onFailure {
            if (openStoreFallbackIfUnavailable) {
                openPlayStoreListing(
                    activity,
                    releaseInfo?.playStoreUrl ?: AppReleaseInfo.DEFAULT_PLAY_STORE_URL
                )
            }
            onStatus?.invoke("Gagal memeriksa pembaruan Google Play.")
        }
    }

    private fun handleAppUpdateInfo(
        manager: com.google.android.play.core.appupdate.AppUpdateManager,
        activity: Activity,
        info: AppUpdateInfo,
        forceImmediate: Boolean,
        releaseInfo: AppReleaseInfo?,
        openStoreFallbackIfUnavailable: Boolean,
        onStatus: ((String) -> Unit)?
    ) {
        val availability = info.updateAvailability()
        if (availability == UpdateAvailability.UPDATE_AVAILABLE) {
            val updateType = when {
                forceImmediate && info.isUpdateTypeAllowed(AppUpdateType.IMMEDIATE) -> AppUpdateType.IMMEDIATE
                info.isUpdateTypeAllowed(AppUpdateType.FLEXIBLE) -> AppUpdateType.FLEXIBLE
                info.isUpdateTypeAllowed(AppUpdateType.IMMEDIATE) -> AppUpdateType.IMMEDIATE
                else -> null
            }
            if (updateType != null) {
                val started = runCatching {
                    manager.startUpdateFlowForResult(
                        info,
                        activity,
                        AppUpdateOptions.newBuilder(updateType).build(),
                        REQUEST_CODE_IN_APP_UPDATE
                    )
                }.getOrDefault(false)
                if (started) {
                    onStatus?.invoke("Pembaruan aplikasi dari Google Play sedang dibuka.")
                } else if (openStoreFallbackIfUnavailable) {
                    openPlayStoreListing(
                        activity,
                        releaseInfo?.playStoreUrl ?: AppReleaseInfo.DEFAULT_PLAY_STORE_URL
                    )
                }
            } else {
                if (openStoreFallbackIfUnavailable) {
                    openPlayStoreListing(
                        activity,
                        releaseInfo?.playStoreUrl ?: AppReleaseInfo.DEFAULT_PLAY_STORE_URL
                    )
                }
                onStatus?.invoke("Pembaruan tersedia di Google Play Store.")
            }
        } else if (availability == UpdateAvailability.DEVELOPER_TRIGGERED_UPDATE_IN_PROGRESS) {
            runCatching {
                manager.startUpdateFlowForResult(
                    info,
                    activity,
                    AppUpdateOptions.newBuilder(AppUpdateType.IMMEDIATE).build(),
                    REQUEST_CODE_IN_APP_UPDATE
                )
            }
        } else if (availability == UpdateAvailability.UPDATE_NOT_AVAILABLE) {
            if (openStoreFallbackIfUnavailable) {
                openPlayStoreListing(
                    activity,
                    releaseInfo?.playStoreUrl ?: AppReleaseInfo.DEFAULT_PLAY_STORE_URL
                )
            }
            onStatus?.invoke("Aplikasi sudah menggunakan versi terbaru di Google Play.")
        } else {
            onStatus?.invoke("Status pembaruan sedang dicek melalui Google Play Store.")
        }
    }

    fun openPlayStoreListing(
        context: Context,
        playStoreUrl: String = AppReleaseInfo.DEFAULT_PLAY_STORE_URL
    ) {
        val safeHttpsUrl = playStoreUrl.takeIf { it.startsWith("https://play.google.com/") }
            ?: "https://play.google.com/store/apps/details?id=${context.packageName}"
        val openedMarket = runCatching {
            val marketUri = Uri.parse("market://details?id=${context.packageName}")
            val marketIntent = Intent(Intent.ACTION_VIEW, marketUri).apply {
                setPackage("com.android.vending")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(marketIntent)
            true
        }.getOrDefault(false)

        if (!openedMarket) {
            runCatching {
                val webIntent = Intent(Intent.ACTION_VIEW, Uri.parse(safeHttpsUrl)).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(webIntent)
            }
        }
    }
}
