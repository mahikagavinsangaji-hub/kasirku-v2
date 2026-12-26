package com.example.ui.components

import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.domain.model.ScannerBeepTone
import com.example.domain.model.ScannerSettings
import com.example.ui.theme.PrimaryBlue
import com.example.ui.theme.SlateBorder
import com.example.ui.theme.SlateSurfaceVariant
import com.example.ui.theme.SlateTextPrimary
import com.example.ui.theme.SlateTextSecondary
import com.example.ui.theme.WarningAmber

data class ScannerFeedbackBanner(
    val id: Long = SystemClock.elapsedRealtime(),
    val title: String,
    val subtitle: String = "",
    val isSuccess: Boolean = true,
    val isWarning: Boolean = false
)

private val scannerToneHandler by lazy { Handler(Looper.getMainLooper()) }

private fun triggerLoudTone(
    volume: Int,
    toneType: Int,
    durationMs: Int,
    delayMs: Long = 0L
) {
    val safeVol = volume.coerceIn(0, 100)
    if (safeVol <= 0) return
    val play = Runnable {
        runCatching {
            val tone = ToneGenerator(AudioManager.STREAM_ALARM, safeVol)
            tone.startTone(toneType, durationMs)
            scannerToneHandler.postDelayed({
                runCatching { tone.release() }
            }, durationMs + 140L)
        }.onFailure {
            runCatching {
                val fallback = ToneGenerator(AudioManager.STREAM_MUSIC, safeVol)
                fallback.startTone(toneType, durationMs)
                scannerToneHandler.postDelayed({
                    runCatching { fallback.release() }
                }, durationMs + 140L)
            }
        }
    }
    if (delayMs > 0L) {
        scannerToneHandler.postDelayed(play, delayMs)
    } else {
        play.run()
    }
}

private fun triggerScanVibration(context: Context, durationMs: Long = 65L) {
    runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            vm?.defaultVibrator?.vibrate(
                VibrationEffect.createOneShot(durationMs, VibrationEffect.DEFAULT_AMPLITUDE)
            )
        } else {
            @Suppress("DEPRECATION")
            val vibrator = context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator?.vibrate(VibrationEffect.createOneShot(durationMs, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                @Suppress("DEPRECATION")
                vibrator?.vibrate(durationMs)
            }
        }
    }
}

fun playBarcodeFeedback(context: Context, settings: ScannerSettings) {
    if (settings.beepSound) {
        val vol = settings.beepVolume.coerceIn(0, 100)
        when (settings.beepTone) {
            ScannerBeepTone.BEEP_LOUD -> {
                triggerLoudTone(vol, ToneGenerator.TONE_PROP_BEEP2, 170)
            }
            ScannerBeepTone.DOUBLE_BEEP -> {
                triggerLoudTone(vol, ToneGenerator.TONE_PROP_BEEP, 110, 0L)
                triggerLoudTone(vol, ToneGenerator.TONE_PROP_BEEP2, 120, 155L)
            }
            ScannerBeepTone.HIGH_PING -> {
                triggerLoudTone(vol, ToneGenerator.TONE_SUP_PIP, 200)
            }
            ScannerBeepTone.CHIME_CASHIER -> {
                triggerLoudTone(vol, ToneGenerator.TONE_PROP_ACK, 110, 0L)
                triggerLoudTone(vol, ToneGenerator.TONE_PROP_BEEP2, 150, 130L)
            }
        }
    }
    if (settings.vibrateFeedback) {
        triggerScanVibration(context, 70L)
    }
}

fun playBarcodeNotFoundFeedback(context: Context, settings: ScannerSettings) {
    if (settings.beepSound) {
        val vol = settings.beepVolume.coerceIn(0, 100)
        triggerLoudTone(vol, ToneGenerator.TONE_PROP_NACK, 240)
    }
    if (settings.vibrateFeedback) {
        triggerScanVibration(context, 140L)
    }
}

@Composable
fun ScannedProductNotFoundDialog(
    barcode: String,
    onDismiss: () -> Unit,
    onSaveProduct: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Default.QrCodeScanner,
                contentDescription = null,
                tint = WarningAmber,
                modifier = Modifier.size(30.dp)
            )
        },
        title = {
            Text(
                text = "Produk Tidak Ditemukan",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Kode berikut belum terdaftar di katalog produk:",
                    style = MaterialTheme.typography.bodyMedium,
                    color = SlateTextSecondary
                )
                Surface(
                    color = SlateSurfaceVariant,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, SlateBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = barcode,
                        style = MaterialTheme.typography.titleSmall,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        color = SlateTextPrimary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                    )
                }
                Text(
                    text = "Apakah Anda ingin menyimpan produk baru dengan kode ini?",
                    style = MaterialTheme.typography.bodyMedium,
                    color = SlateTextPrimary
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onSaveProduct,
                colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("scan_not_found_save_button")
            ) {
                Text("Simpan Produk", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("scan_not_found_dismiss_button")
            ) {
                Text("Tidak")
            }
        }
    )
}

fun Modifier.hardwareBarcodeScanner(
    enabled: Boolean,
    autoSubmitEnterTab: Boolean = true,
    onBarcodeScanned: (String) -> Unit
): Modifier = composed {
    if (!enabled) return@composed this
    val buffer = remember { StringBuilder() }
    var lastKeyMs by remember { mutableLongStateOf(0L) }

    onPreviewKeyEvent { keyEvent ->
        if (keyEvent.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
        val now = SystemClock.elapsedRealtime()
        if (now - lastKeyMs > 600L) {
            buffer.clear()
        }
        lastKeyMs = now

        val isSubmitKey = keyEvent.key == Key.Enter ||
            keyEvent.key == Key.NumPadEnter ||
            (autoSubmitEnterTab && keyEvent.key == Key.Tab)

        if (isSubmitKey) {
            val code = buffer.toString().trim()
            buffer.clear()
            if (code.length >= 3) {
                onBarcodeScanned(code)
                return@onPreviewKeyEvent true
            }
            return@onPreviewKeyEvent false
        }

        val unicodeChar = keyEvent.nativeKeyEvent.unicodeChar
        if (unicodeChar > 31 && !keyEvent.nativeKeyEvent.isCtrlPressed && !keyEvent.nativeKeyEvent.isAltPressed) {
            buffer.append(unicodeChar.toChar())
        }
        false
    }
}
