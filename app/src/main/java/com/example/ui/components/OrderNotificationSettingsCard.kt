package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.SessionPreferences
import com.example.sync.OrderNotifTone
import com.example.sync.OrderNotificationHelper
import com.example.sync.PendingWebSyncStore
import com.example.ui.theme.PrimaryBlue
import com.example.ui.theme.PrimaryBlueContainer
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SlateBorder
import com.example.ui.theme.SlateTextPrimary
import com.example.ui.theme.SlateTextSecondary
import kotlinx.coroutines.launch

/**
 * Kartu modular untuk pengaturan nada, volume, getar, dan estimasi waktu siap
 * pesanan online (disinkronkan lewat antrean offline PendingWebSyncStore).
 */
@Composable
fun OrderNotificationSettingsCard(
    onStatusMessage: (String) -> Unit
) {
    val context = LocalContext.current
    var orderNotifSettings by remember {
        mutableStateOf(OrderNotificationHelper.getOrderNotifSettings(context))
    }
    var draftOrderVol by remember(orderNotifSettings.volume) {
        mutableFloatStateOf(orderNotifSettings.volume.toFloat())
    }
    val orderPrefs = remember(context) { SessionPreferences(context) }
    val orderNotifScope = rememberCoroutineScope()

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = PureWhite),
        border = BorderStroke(1.dp, SlateBorder)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.VolumeUp,
                    contentDescription = null,
                    tint = PrimaryBlue,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = "Notifikasi & Estimasi Pesanan Online",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = SlateTextPrimary
                )
            }
            Text(
                text = "Atur nada dan volume khusus saat ada pesanan online masuk (cukup 1× per pesanan) serta estimasi waktu siap yang tampil di Menu Web.",
                style = MaterialTheme.typography.bodySmall,
                color = SlateTextSecondary
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Suara Notifikasi Pesanan Baru",
                    style = MaterialTheme.typography.bodyMedium,
                    color = SlateTextPrimary,
                    modifier = Modifier.weight(1f)
                )
                Switch(
                    checked = orderNotifSettings.soundEnabled,
                    onCheckedChange = { enabled ->
                        val updated = orderNotifSettings.copy(soundEnabled = enabled)
                        orderNotifSettings = updated
                        OrderNotificationHelper.saveOrderNotifSettings(context, updated)
                    }
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Getar Saat Pesanan Masuk",
                    style = MaterialTheme.typography.bodyMedium,
                    color = SlateTextPrimary,
                    modifier = Modifier.weight(1f)
                )
                Switch(
                    checked = orderNotifSettings.vibrateEnabled,
                    onCheckedChange = { enabled ->
                        val updated = orderNotifSettings.copy(vibrateEnabled = enabled)
                        orderNotifSettings = updated
                        OrderNotificationHelper.saveOrderNotifSettings(context, updated)
                    }
                )
            }

            HorizontalDivider(color = SlateBorder)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Volume Notifikasi Pesanan", style = MaterialTheme.typography.titleSmall, color = SlateTextPrimary)
                Text(
                    text = "${draftOrderVol.toInt()}%",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = PrimaryBlue
                )
            }
            Slider(
                value = draftOrderVol,
                onValueChange = { draftOrderVol = it },
                onValueChangeFinished = {
                    val updated = orderNotifSettings.copy(volume = draftOrderVol.toInt().coerceIn(10, 100))
                    orderNotifSettings = updated
                    OrderNotificationHelper.saveOrderNotifSettings(context, updated)
                },
                valueRange = 10f..100f,
                enabled = orderNotifSettings.soundEnabled,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_order_notif_volume_slider")
            )

            Text("Pilih Nada Pesanan Baru", style = MaterialTheme.typography.titleSmall, color = SlateTextSecondary)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                OrderNotifTone.entries.chunked(2).forEach { pair ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        pair.forEach { tone ->
                            FilterChip(
                                selected = orderNotifSettings.tone == tone,
                                enabled = orderNotifSettings.soundEnabled,
                                onClick = {
                                    val updated = orderNotifSettings.copy(
                                        tone = tone,
                                        volume = draftOrderVol.toInt().coerceIn(10, 100)
                                    )
                                    orderNotifSettings = updated
                                    OrderNotificationHelper.saveOrderNotifSettings(context, updated)
                                    OrderNotificationHelper.playOrderNotificationFeedback(context, updated)
                                },
                                label = { Text(tone.label, maxLines = 1) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = PrimaryBlueContainer,
                                    selectedLabelColor = PrimaryBlue
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("settings_order_tone_${tone.name.lowercase()}")
                            )
                        }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }

            OutlinedButton(
                onClick = {
                    val preview = orderNotifSettings.copy(
                        soundEnabled = true,
                        volume = draftOrderVol.toInt().coerceIn(10, 100)
                    )
                    OrderNotificationHelper.playOrderNotificationFeedback(context, preview)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("settings_order_test_sound_button"),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Default.VolumeUp, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Uji Suara Pesanan Baru (${draftOrderVol.toInt()}%)", fontWeight = FontWeight.SemiBold)
            }

            HorizontalDivider(color = SlateBorder)
            Text(
                text = "Estimasi Waktu Siap (Tampil di Menu Web)",
                style = MaterialTheme.typography.titleSmall,
                color = SlateTextSecondary
            )
            val prepOptions = listOf(5, 10, 15, 20, 30)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                prepOptions.forEach { mins ->
                    FilterChip(
                        selected = orderNotifSettings.estimatedPrepMinutes == mins,
                        onClick = {
                            val updated = orderNotifSettings.copy(estimatedPrepMinutes = mins)
                            orderNotifSettings = updated
                            OrderNotificationHelper.saveOrderNotifSettings(context, updated)
                            PendingWebSyncStore.enqueuePrepMinutes(context, mins)
                            orderNotifScope.launch {
                                val tok = orderPrefs.getAuthToken()
                                if (tok.isNotBlank()) {
                                    val ok = PendingWebSyncStore.flushPending(context)
                                    if (ok) {
                                        onStatusMessage("Estimasi siap ~$mins menit disinkronkan ke Menu Web.")
                                    } else {
                                        onStatusMessage("Estimasi ~$mins menit disimpan lokal & akan otomatis dikirim ulang saat online.")
                                    }
                                } else {
                                    onStatusMessage("Estimasi siap ~$mins menit disimpan lokal (otomatis sinkron saat login).")
                                }
                            }
                        },
                        label = { Text("$mins mnt", maxLines = 1) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = PrimaryBlueContainer,
                            selectedLabelColor = PrimaryBlue
                        ),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("settings_prep_time_${mins}")
                    )
                }
            }
        }
    }
}
