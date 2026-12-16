package com.example.ui.components

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.Window
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.DialogWindowProvider
import com.example.domain.model.KeepScreenOnMode

/**
 * Reference-counted tracker for active transaction & scanner screens (POS, Checkout, Scanner)
 * so nested composables (e.g., POS opening CameraBarcodeScannerDialog) never prematurely clear
 * FLAG_KEEP_SCREEN_ON when only the inner dialog is dismissed.
 */
class KeepScreenOnRegistry {
    private var activeSurfaceCount by mutableIntStateOf(0)

    val hasActiveTransactionSurface: Boolean
        get() = activeSurfaceCount > 0

    fun acquire() {
        activeSurfaceCount += 1
    }

    fun release() {
        if (activeSurfaceCount > 0) {
            activeSurfaceCount -= 1
        }
    }
}

val LocalKeepScreenOnRegistry = staticCompositionLocalOf<KeepScreenOnRegistry?> { null }
val LocalKeepScreenOnActive = compositionLocalOf { false }

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

private fun applyKeepScreenOnFlag(window: Window?, keepOn: Boolean) {
    window ?: return
    if (keepOn) {
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    } else {
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }
}

@Composable
fun ProvideKeepScreenOnPolicy(
    mode: KeepScreenOnMode,
    content: @Composable () -> Unit
) {
    val registry = remember { KeepScreenOnRegistry() }
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val shouldKeepScreenOn = when (mode) {
        KeepScreenOnMode.ALWAYS -> true
        KeepScreenOnMode.TRANSACTION_ONLY -> registry.hasActiveTransactionSurface
        KeepScreenOnMode.OFF -> false
    }

    SideEffect {
        applyKeepScreenOnFlag(activity?.window, shouldKeepScreenOn)
    }

    DisposableEffect(activity) {
        onDispose {
            applyKeepScreenOnFlag(activity?.window, false)
        }
    }

    CompositionLocalProvider(
        LocalKeepScreenOnRegistry provides registry,
        LocalKeepScreenOnActive provides shouldKeepScreenOn,
        content = content
    )
}

/**
 * Marks the current composable as an active transaction or scanner surface so
 * [KeepScreenOnMode.TRANSACTION_ONLY] keeps the screen awake only while it is active.
 */
@Composable
fun KeepScreenOnDuringTransaction(enabled: Boolean = true) {
    val registry = LocalKeepScreenOnRegistry.current
    DisposableEffect(registry, enabled) {
        if (registry != null && enabled) {
            registry.acquire()
            onDispose { registry.release() }
        } else {
            onDispose { }
        }
    }
}

/**
 * Syncs [WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON] onto a Compose [Dialog]'s window
 * while active, respecting the global [KeepScreenOnMode] policy.
 */
@Composable
fun SyncDialogKeepScreenOn() {
    val view = LocalView.current
    val keepOn = LocalKeepScreenOnActive.current
    SideEffect {
        val dialogWindow = (view.parent as? DialogWindowProvider)?.window
        applyKeepScreenOnFlag(dialogWindow, keepOn)
    }
}
