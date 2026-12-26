package com.example.ui.components

import android.Manifest
import android.content.pm.PackageManager
import android.os.SystemClock
import android.view.MotionEvent
import android.view.ViewGroup
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.Loop
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.domain.model.ScannerSettings
import com.example.ui.theme.DangerRed
import com.example.ui.theme.OnBrandWhite
import com.example.ui.theme.PrimaryBlue
import com.example.ui.theme.PrimaryBlueContainer
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SlateSurfaceVariant
import com.example.ui.theme.SlateTextSecondary
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.SuccessGreenContainer
import com.example.ui.theme.WarningAmber
import com.example.ui.theme.WarningAmberContainer
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.common.InputImage
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * Real CameraX + ML Kit Barcode/QR Scanner Dialog with Torch, Continuous Mode, Tap-to-Focus, Beep & Vibration
 */
@Composable
fun CameraBarcodeScannerDialog(
    onDismiss: () -> Unit,
    scannerSettings: ScannerSettings = ScannerSettings(),
    allowContinuous: Boolean = false,
    lastScanStatus: ScannerFeedbackBanner? = null,
    suppressInternalSuccessSound: Boolean = false,
    onContinuousCodeDetected: ((String) -> Unit)? = null,
    onCodeDetected: (String) -> Unit
) {
    KeepScreenOnDuringTransaction()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var hasPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var manualCode by remember { mutableStateOf("") }
    var alreadyScanned by remember { mutableStateOf(false) }
    var torchEnabled by remember { mutableStateOf(false) }
    var continuousMode by remember(scannerSettings.continuousScan, allowContinuous) {
        mutableStateOf(allowContinuous && scannerSettings.continuousScan)
    }
    var scannedCount by remember { mutableIntStateOf(0) }
    var lastScannedCode by remember { mutableStateOf("") }
    var lastScannedAtMs by remember { mutableLongStateOf(0L) }
    var localBanner by remember { mutableStateOf<ScannerFeedbackBanner?>(null) }
    var borderFlashActive by remember { mutableStateOf(false) }
    var cameraRef by remember { mutableStateOf<Camera?>(null) }

    val activeBanner = lastScanStatus ?: localBanner

    LaunchedEffect(activeBanner?.id) {
        if (activeBanner != null) {
            borderFlashActive = true
            kotlinx.coroutines.delay(900L)
            borderFlashActive = false
        }
    }

    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasPermission = granted
    }

    LaunchedEffect(Unit) {
        if (!hasPermission) {
            launcher.launch(Manifest.permission.CAMERA)
        }
    }

    LaunchedEffect(torchEnabled, cameraRef) {
        runCatching {
            cameraRef?.cameraControl?.enableTorch(torchEnabled)
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        SyncDialogKeepScreenOn()
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = PureWhite),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.QrCodeScanner, contentDescription = null, tint = PrimaryBlue)
                        Spacer(Modifier.width(8.dp))
                        Text("Scan QR / Barcode", style = MaterialTheme.typography.titleMedium)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (hasPermission && cameraRef?.cameraInfo?.hasFlashUnit() == true) {
                            IconButton(
                                onClick = { torchEnabled = !torchEnabled },
                                modifier = Modifier.testTag("scanner_torch_button")
                            ) {
                                Icon(
                                    imageVector = if (torchEnabled) Icons.Default.FlashOn else Icons.Default.FlashOff,
                                    contentDescription = if (torchEnabled) "Matikan Senter" else "Nyalakan Senter",
                                    tint = if (torchEnabled) WarningAmber else SlateTextSecondary
                                )
                            }
                        }
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Default.Close, contentDescription = "Tutup scanner")
                        }
                    }
                }

                if (allowContinuous) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FilterChip(
                            selected = continuousMode,
                            onClick = {
                                continuousMode = !continuousMode
                                alreadyScanned = false
                            },
                            leadingIcon = {
                                Icon(Icons.Default.Loop, contentDescription = null, modifier = Modifier.size(16.dp))
                            },
                            label = {
                                Text(
                                    text = if (continuousMode && scannedCount > 0) "Scan Cepat ($scannedCount)" else "Scan Cepat",
                                    maxLines = 1
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = PrimaryBlueContainer,
                                selectedLabelColor = PrimaryBlue
                            ),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("scanner_continuous_chip")
                        )
                        if (lastScannedCode.isNotBlank()) {
                            Surface(
                                color = if (activeBanner?.isSuccess == false) WarningAmberContainer else SuccessGreenContainer,
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(
                                    text = if (activeBanner != null) activeBanner.title else "Terbaca: $lastScannedCode",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (activeBanner?.isSuccess == false) WarningAmber else SuccessGreen,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))

                if (hasPermission) {
                    val cameraExecutor = remember { Executors.newSingleThreadExecutor() }
                    val scanner = remember { BarcodeScanning.getClient() }
                    DisposableEffect(Unit) {
                        onDispose {
                            runCatching { cameraRef?.cameraControl?.enableTorch(false) }
                            cameraExecutor.shutdown()
                            scanner.close()
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(250.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color.Black)
                    ) {
                        AndroidView(
                            factory = { ctx ->
                                val previewView = PreviewView(ctx).apply {
                                    layoutParams = ViewGroup.LayoutParams(
                                        ViewGroup.LayoutParams.MATCH_PARENT,
                                        ViewGroup.LayoutParams.MATCH_PARENT
                                    )
                                }
                                val cameraProviderFuture = ProcessCameraProvider.getInstance(ctx)
                                cameraProviderFuture.addListener({
                                    val cameraProvider = cameraProviderFuture.get()
                                    val preview = Preview.Builder().build().also {
                                        it.setSurfaceProvider(previewView.surfaceProvider)
                                    }
                                    val analysis = ImageAnalysis.Builder()
                                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                                        .build()

                                    analysis.setAnalyzer(cameraExecutor) { imageProxy ->
                                        @Suppress("UnsafeOptInUsageError")
                                        val mediaImage = imageProxy.image
                                        if (mediaImage != null && (!alreadyScanned || continuousMode)) {
                                            val inputImage = InputImage.fromMediaImage(
                                                mediaImage,
                                                imageProxy.imageInfo.rotationDegrees
                                            )
                                            scanner.process(inputImage)
                                                .addOnSuccessListener { barcodes ->
                                                    val code = barcodes.firstOrNull()?.rawValue?.trim()
                                                    if (!code.isNullOrBlank()) {
                                                        val now = SystemClock.elapsedRealtime()
                                                        if (continuousMode) {
                                                            val cooldownOk = code != lastScannedCode || (now - lastScannedAtMs) > 1000L
                                                            if (cooldownOk) {
                                                                lastScannedCode = code
                                                                lastScannedAtMs = now
                                                                scannedCount += 1
                                                                localBanner = ScannerFeedbackBanner(
                                                                    id = now,
                                                                    title = "Terdeteksi: $code",
                                                                    isSuccess = true
                                                                )
                                                                if (!suppressInternalSuccessSound) {
                                                                    playBarcodeFeedback(ctx, scannerSettings)
                                                                }
                                                                if (onContinuousCodeDetected != null) {
                                                                    onContinuousCodeDetected(code)
                                                                } else {
                                                                    onCodeDetected(code)
                                                                }
                                                            }
                                                        } else if (!alreadyScanned) {
                                                            alreadyScanned = true
                                                            lastScannedCode = code
                                                            scannedCount += 1
                                                            localBanner = ScannerFeedbackBanner(
                                                                id = now,
                                                                title = "Terdeteksi: $code",
                                                                isSuccess = true
                                                            )
                                                            if (!suppressInternalSuccessSound) {
                                                                playBarcodeFeedback(ctx, scannerSettings)
                                                            }
                                                            onCodeDetected(code)
                                                            onDismiss()
                                                        }
                                                    }
                                                }
                                                .addOnCompleteListener { imageProxy.close() }
                                        } else {
                                            imageProxy.close()
                                        }
                                    }

                                    runCatching {
                                        cameraProvider.unbindAll()
                                        val boundCam = cameraProvider.bindToLifecycle(
                                            lifecycleOwner,
                                            CameraSelector.DEFAULT_BACK_CAMERA,
                                            preview,
                                            analysis
                                        )
                                        cameraRef = boundCam
                                        previewView.setOnTouchListener { v, event ->
                                            if (event.action == MotionEvent.ACTION_UP) {
                                                val factory = previewView.meteringPointFactory
                                                val point = factory.createPoint(event.x, event.y)
                                                val action = FocusMeteringAction.Builder(point, FocusMeteringAction.FLAG_AF)
                                                    .setAutoCancelDuration(3, TimeUnit.SECONDS)
                                                    .build()
                                                boundCam.cameraControl.startFocusAndMetering(action)
                                                v.performClick()
                                            }
                                            true
                                        }
                                    }
                                }, ContextCompat.getMainExecutor(ctx))
                                previewView
                            },
                            modifier = Modifier.fillMaxSize()
                        )
                        val frameBorderColor by animateColorAsState(
                            targetValue = when {
                                borderFlashActive && activeBanner?.isSuccess == false -> WarningAmber
                                borderFlashActive && activeBanner?.isWarning == true -> WarningAmber
                                borderFlashActive -> SuccessGreen
                                else -> PrimaryBlue
                            },
                            animationSpec = tween(durationMillis = 160),
                            label = "qr_frame_border"
                        )
                        val frameBorderWidth = if (borderFlashActive) 3.5.dp else 2.dp
                        Box(
                            modifier = Modifier
                                .align(Alignment.Center)
                                .size(174.dp)
                                .border(frameBorderWidth, frameBorderColor, RoundedCornerShape(14.dp))
                        )

                        // Notifikasi jelas tepat di atas/dekat kotak QR agar mata kasir tidak perlu berpindah
                        androidx.compose.animation.AnimatedVisibility(
                            visible = activeBanner != null,
                            enter = fadeIn(tween(120)),
                            exit = fadeOut(tween(200)),
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .padding(horizontal = 10.dp, vertical = 10.dp)
                                .testTag("scanner_near_qr_notification")
                        ) {
                            activeBanner?.let { banner ->
                                val bgColor = when {
                                    !banner.isSuccess -> DangerRed
                                    banner.isWarning -> WarningAmber
                                    else -> SuccessGreen
                                }
                                Surface(
                                    color = bgColor.copy(alpha = 0.95f),
                                    shape = RoundedCornerShape(12.dp),
                                    shadowElevation = 6.dp
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (banner.isSuccess && !banner.isWarning) {
                                                Icons.Default.CheckCircle
                                            } else {
                                                Icons.Default.Warning
                                            },
                                            contentDescription = null,
                                            tint = OnBrandWhite,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Column {
                                            Text(
                                                text = banner.title,
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = OnBrandWhite,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            if (banner.subtitle.isNotBlank()) {
                                                Text(
                                                    text = banner.subtitle,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = OnBrandWhite.copy(alpha = 0.92f),
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        Text(
                            text = if (continuousMode) "Scan Cepat aktif • Arahkan ke QR/Barcode" else "Ketuk layar untuk fokus kamera",
                            style = MaterialTheme.typography.labelSmall,
                            color = OnBrandWhite.copy(alpha = 0.92f),
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = 8.dp)
                                .background(Color.Black.copy(alpha = 0.52f), RoundedCornerShape(6.dp))
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                } else {
                    Surface(
                        color = SlateSurfaceVariant,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                "Izin kamera diperlukan untuk memindai barcode/QR secara langsung.",
                                style = MaterialTheme.typography.bodySmall,
                                textAlign = TextAlign.Center
                            )
                            Spacer(Modifier.height(8.dp))
                            Button(onClick = { launcher.launch(Manifest.permission.CAMERA) }) {
                                Text("Izinkan Kamera")
                            }
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = manualCode,
                    onValueChange = { manualCode = it },
                    label = { Text("Atau ketik / scan barcode HID manual") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            if (manualCode.isNotBlank()) {
                                val code = manualCode.trim()
                                localBanner = ScannerFeedbackBanner(
                                    id = SystemClock.elapsedRealtime(),
                                    title = "Terdeteksi: $code",
                                    isSuccess = true
                                )
                                if (!suppressInternalSuccessSound) {
                                    playBarcodeFeedback(context, scannerSettings)
                                }
                                if (continuousMode && onContinuousCodeDetected != null) {
                                    scannedCount += 1
                                    lastScannedCode = code
                                    manualCode = ""
                                    onContinuousCodeDetected(code)
                                } else {
                                    onCodeDetected(code)
                                    if (!continuousMode) {
                                        onDismiss()
                                    } else {
                                        scannedCount += 1
                                        lastScannedCode = code
                                        manualCode = ""
                                    }
                                }
                            }
                        },
                        modifier = Modifier.weight(1f).height(48.dp),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Cari Kode Produk", maxLines = 1)
                    }
                    if (continuousMode) {
                        OutlinedButton(
                            onClick = onDismiss,
                            modifier = Modifier.height(48.dp).testTag("scanner_done_button"),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.2.dp, PrimaryBlue)
                        ) {
                            Text(
                                text = if (scannedCount > 0) "Selesai ($scannedCount)" else "Selesai",
                                color = PrimaryBlue,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}
