package com.example.ui.components

import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Image
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TimePicker
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.sync.SyncStatus
import com.example.ui.theme.PrimaryBlue
import com.example.ui.theme.PrimaryBlueContainer
import com.example.ui.theme.PrimaryBlueDark
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SlateBorder
import com.example.ui.theme.SlateSurfaceVariant
import com.example.ui.theme.SlateTextMuted
import com.example.ui.theme.SlateTextPrimary
import com.example.ui.theme.SlateTextSecondary
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.WarningAmber
import com.example.ui.theme.WarningAmberContainer
import com.example.util.Formatters
import java.io.File

@Composable
fun BusyOverlayDialog(isBusy: Boolean, message: String) {
    if (!isBusy) return
    Dialog(onDismissRequest = {}) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = PureWhite,
            tonalElevation = 8.dp,
            shadowElevation = 12.dp,
            border = BorderStroke(1.dp, SlateBorder.copy(alpha = 0.85f)),
            modifier = Modifier.widthIn(min = 210.dp, max = 280.dp)
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 22.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Surface(
                    shape = CircleShape,
                    color = PrimaryBlueContainer.copy(alpha = 0.5f),
                    modifier = Modifier.size(60.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(
                            color = PrimaryBlue,
                            strokeWidth = 3.dp,
                            modifier = Modifier.size(32.dp)
                        )
                    }
                }
                Spacer(Modifier.height(14.dp))
                Text(
                    text = message.ifBlank { "Memproses..." },
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = SlateTextPrimary,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

@Composable
fun UserAvatar(
    fotoUrl: String,
    name: String,
    sizeDp: Int = 44
) {
    if (fotoUrl.isNotBlank()) {
        AsyncImage(
            model = fotoUrl,
            contentDescription = "Foto profil $name",
            modifier = Modifier
                .size(sizeDp.dp)
                .clip(CircleShape)
                .border(1.5.dp, SlateBorder, CircleShape),
            contentScale = ContentScale.Crop
        )
    } else {
        val initials = name.trim().split(" ")
            .mapNotNull { it.firstOrNull()?.uppercaseChar() }
            .take(2)
            .joinToString("")
            .ifEmpty { "K" }
        Box(
            modifier = Modifier
                .size(sizeDp.dp)
                .clip(CircleShape)
                .background(PrimaryBlueContainer),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = initials,
                color = PrimaryBlue,
                fontWeight = FontWeight.Bold,
                fontSize = (sizeDp * 0.36).sp
            )
        }
    }
}

private fun computeProductInitials(name: String): String {
    val words = name.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
    return when {
        words.isEmpty() -> "KU"
        words.size == 1 -> words[0].take(2).uppercase()
        else -> words.take(2).mapNotNull { it.firstOrNull()?.uppercaseChar() }.joinToString("")
    }.ifEmpty { "KU" }
}

@Composable
private fun ProductTextFallback(
    name: String,
    shape: RoundedCornerShape,
    modifier: Modifier = Modifier
) {
    val cleanName = name.trim().ifBlank { "Produk" }
    val initials = remember(cleanName) { computeProductInitials(cleanName) }

    BoxWithConstraints(
        modifier = modifier
            .clip(shape)
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        PrimaryBlueContainer.copy(alpha = 0.92f),
                        PureWhite
                    )
                )
            )
            .border(1.dp, SlateBorder.copy(alpha = 0.78f), shape),
        contentAlignment = Alignment.Center
    ) {
        val minDimDp = minOf(maxWidth.value, maxHeight.value)
        val widthDp = maxWidth.value
        val showFullName = (widthDp >= 72f && cleanName.length <= 24) ||
            (widthDp >= 52f && cleanName.length <= 12) ||
            (widthDp >= 44f && cleanName.length <= 7)

        if (showFullName) {
            val baseFont = when {
                cleanName.length <= 7 -> minDimDp * 0.21f
                cleanName.length <= 12 -> minDimDp * 0.165f
                cleanName.length <= 18 -> minDimDp * 0.145f
                else -> minDimDp * 0.125f
            }
            val fontSize = baseFont.coerceIn(9.5f, 15.5f).sp
            val lineHeight = (fontSize.value * 1.18f).sp
            Text(
                text = cleanName,
                color = PrimaryBlueDark,
                fontSize = fontSize,
                lineHeight = lineHeight,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                maxLines = if (minDimDp >= 64f) 3 else 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = if (widthDp >= 72f) 6.dp else 4.dp, vertical = 4.dp)
            )
        } else {
            val initialsFont = (minDimDp * 0.34f).coerceIn(13f, 32f).sp
            Text(
                text = initials,
                color = PrimaryBlueDark,
                fontSize = initialsFont,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 0.5.sp,
                textAlign = TextAlign.Center,
                maxLines = 1
            )
        }
    }
}

@Composable
fun ProductThumbnail(
    fotoUrl: String,
    name: String,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(12.dp)
    val cleanUrl = fotoUrl.trim()
    if (cleanUrl.isNotBlank()) {
        val dataUriBitmap = remember(cleanUrl) { decodeImageDataUriBitmap(cleanUrl) }
        if (dataUriBitmap != null) {
            Image(
                bitmap = dataUriBitmap,
                contentDescription = "Foto produk $name",
                modifier = modifier
                    .clip(shape)
                    .background(SlateSurfaceVariant)
                    .border(1.dp, SlateBorder.copy(alpha = 0.7f), shape),
                contentScale = ContentScale.Crop
            )
        } else {
            var imageFailed by remember(cleanUrl) { mutableStateOf(false) }
            if (imageFailed) {
                ProductTextFallback(name = name, shape = shape, modifier = modifier)
            } else {
                val modelData: Any = when {
                    cleanUrl.startsWith("/") -> File(cleanUrl)
                    cleanUrl.startsWith("file://", ignoreCase = true) -> {
                        Uri.parse(cleanUrl).path?.let { File(it) } ?: cleanUrl
                    }
                    else -> cleanUrl
                }
                AsyncImage(
                    model = ImageRequest.Builder(LocalContext.current)
                        .data(modelData)
                        .crossfade(true)
                        .build(),
                    contentDescription = "Foto produk $name",
                    onError = { imageFailed = true },
                    modifier = modifier
                        .clip(shape)
                        .background(SlateSurfaceVariant)
                        .border(1.dp, SlateBorder.copy(alpha = 0.7f), shape),
                    contentScale = ContentScale.Crop
                )
            }
        }
    } else {
        ProductTextFallback(name = name, shape = shape, modifier = modifier)
    }
}

/**
 * BottomSheet Pemasukan / Pengeluaran Kas dengan urutan input persis sesuai spesifikasi:
 * 1. Tunai / Non-Tunai
 * 2. Input Nominal (Rp)
 * 3. Pilih Kas Masuk / Kas Keluar
 * 4. DatePicker Tanggal
 * 5. TimePicker Waktu
 * 6. Keterangan
 * 7. Tombol Simpan
 */

@Composable
fun SyncStatusPill(
    syncStatus: SyncStatus,
    pendingCount: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isCloudConnected: Boolean = true
) {
    val iconSpec = when {
        !isCloudConnected -> SyncIconSpec(
            fg = SlateTextMuted,
            icon = Icons.Default.CloudOff,
            description = "Cloud Belum Terhubung"
        )
        syncStatus is SyncStatus.Syncing -> SyncIconSpec(
            fg = PrimaryBlue,
            icon = Icons.Default.CloudSync,
            description = "Sedang sinkronisasi"
        )
        pendingCount > 0 || syncStatus is SyncStatus.OfflinePending || syncStatus is SyncStatus.Error -> SyncIconSpec(
            fg = WarningAmber,
            icon = Icons.Default.CloudOff,
            description = if (pendingCount > 0) {
                "Menunggu sinkronisasi (${Formatters.number(pendingCount)} data)"
            } else {
                "Pastikan jaringan internet ada"
            }
        )
        syncStatus is SyncStatus.Synced -> SyncIconSpec(
            fg = SuccessGreen,
            icon = Icons.Default.CloudDone,
            description = "Cloud Terhubung (${syncStatus.timestampLabel})"
        )
        else -> SyncIconSpec(
            fg = SlateTextSecondary,
            icon = Icons.Default.CloudDone,
            description = "Cloud Siap"
        )
    }

    val animatedFg by animateColorAsState(
        targetValue = iconSpec.fg,
        animationSpec = tween(250),
        label = "sync_pill_fg"
    )
    val isSyncingNow = isCloudConnected && syncStatus is SyncStatus.Syncing

    IconButton(
        onClick = onClick,
        modifier = modifier
            .size(48.dp)
            .testTag("sync_status_pill")
    ) {
        if (isSyncingNow) {
            CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                strokeWidth = 2.dp,
                color = animatedFg
            )
        } else {
            Icon(
                imageVector = iconSpec.icon,
                contentDescription = iconSpec.description,
                tint = animatedFg,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

private data class SyncIconSpec(
    val fg: Color,
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
    val description: String
)

@Composable
fun OfflineModeBanner(
    isOnline: Boolean,
    pendingCount: Int,
    modifier: Modifier = Modifier,
    isLocalLimitedMode: Boolean = false,
    localDailyUsed: Int = 0,
    localDailyLimit: Int = 20
) {
    val showBanner = !isLocalLimitedMode && !isOnline
    AnimatedVisibility(
        visible = showBanner,
        enter = expandVertically(tween(240)) + fadeIn(tween(220)),
        exit = shrinkVertically(tween(200)) + fadeOut(tween(180)),
        modifier = modifier
    ) {
        Surface(
            color = WarningAmberContainer,
            border = BorderStroke(1.dp, WarningAmber.copy(alpha = 0.45f)),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("auto_offline_banner")
        ) {
            Row(
                modifier = Modifier
                    .padding(horizontal = 14.dp, vertical = 8.dp)
                    .animateContentSize(tween(200)),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.CloudOff,
                    contentDescription = "Mode Offline Otomatis",
                    tint = WarningAmber,
                    modifier = Modifier.size(18.dp)
                )
                    Text(
                        text = if (pendingCount > 0) {
                            "Pastikan jaringan internet ada • ${Formatters.number(pendingCount)} data tersimpan aman & akan sinkron otomatis saat koneksi stabil"
                        } else {
                            "Pastikan jaringan internet ada • Data tersimpan aman di perangkat & sinkron otomatis"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = SlateTextPrimary,
                        fontWeight = FontWeight.Medium
                    )
            }
        }
    }
}
