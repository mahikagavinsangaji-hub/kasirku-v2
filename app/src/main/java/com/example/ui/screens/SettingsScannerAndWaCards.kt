package com.example.ui.screens

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.domain.model.ScannerBeepTone
import com.example.domain.model.ScannerSettings
import com.example.ui.components.playBarcodeFeedback
import com.example.ui.theme.PrimaryBlue
import com.example.ui.theme.PrimaryBlueContainer
import com.example.ui.theme.SlateBorder
import com.example.ui.theme.SlateTextPrimary
import com.example.ui.theme.SlateTextSecondary
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.SuccessGreenContainer
import com.example.ui.theme.WarningAmber
import com.example.ui.theme.WarningAmberContainer
import com.example.util.WhatsAppInstallStatus

@Composable
internal fun ScannerSettingsCard(
    context: Context,
    scannerSettings: ScannerSettings,
    onSaveScannerSettings: (ScannerSettings) -> Unit
) {
    SettingsCard(title = "Bunyi & Pengaturan Scanner QR", icon = Icons.Default.QrCodeScanner) {
        var draftVolume by remember(scannerSettings.beepVolume) {
            mutableStateOf(scannerSettings.beepVolume.toFloat())
        }
        Text(
            text = "Atur suara notifikasi keras saat barcode/QR terdeteksi pada mode Scan Cepat maupun normal.",
            style = MaterialTheme.typography.bodySmall,
            color = SlateTextSecondary
        )
        SwitchRow("Bunyi Notifikasi Scan (Keras)", scannerSettings.beepSound) { enabled ->
            onSaveScannerSettings(scannerSettings.copy(beepSound = enabled))
        }
        SwitchRow("Getaran Haptik Saat Terbaca", scannerSettings.vibrateFeedback) { enabled ->
            onSaveScannerSettings(scannerSettings.copy(vibrateFeedback = enabled))
        }
        SwitchRow("Default Mode Scan Cepat (Beruntun)", scannerSettings.continuousScan) { enabled ->
            onSaveScannerSettings(scannerSettings.copy(continuousScan = enabled))
        }
        HorizontalDivider(color = SlateBorder)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Volume Bunyi Scan",
                style = MaterialTheme.typography.titleSmall,
                color = SlateTextPrimary
            )
            Text(
                text = "${draftVolume.toInt()}%",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = PrimaryBlue
            )
        }
        Slider(
            value = draftVolume,
            onValueChange = { draftVolume = it },
            onValueChangeFinished = {
                onSaveScannerSettings(
                    scannerSettings.copy(beepVolume = draftVolume.toInt().coerceIn(0, 100))
                )
            },
            valueRange = 0f..100f,
            enabled = scannerSettings.beepSound,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("settings_scanner_volume_slider")
        )
        Text(
            text = "Jenis Bunyi Notifikasi",
            style = MaterialTheme.typography.titleSmall,
            color = SlateTextSecondary
        )
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            ScannerBeepTone.entries.chunked(2).forEach { pair ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    pair.forEach { tone ->
                        FilterChip(
                            selected = scannerSettings.beepTone == tone,
                            enabled = scannerSettings.beepSound,
                            onClick = {
                                val updated = scannerSettings.copy(
                                    beepTone = tone,
                                    beepVolume = draftVolume.toInt().coerceIn(0, 100)
                                )
                                onSaveScannerSettings(updated)
                                playBarcodeFeedback(context, updated)
                            },
                            label = { Text(tone.label, maxLines = 1) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = PrimaryBlueContainer,
                                selectedLabelColor = PrimaryBlue
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("settings_scanner_tone_${tone.name.lowercase()}")
                        )
                    }
                    if (pair.size == 1) {
                        Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
        OutlinedButton(
            onClick = {
                val previewSettings = scannerSettings.copy(
                    beepSound = true,
                    beepVolume = draftVolume.toInt().coerceIn(0, 100)
                )
                playBarcodeFeedback(context, previewSettings)
            },
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("settings_scanner_test_sound_button"),
            shape = RoundedCornerShape(12.dp)
        ) {
            Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("Tes Bunyi Scan (${draftVolume.toInt()}%)", fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
internal fun WhatsAppSettingsCard(
    waInstallStatus: WhatsAppInstallStatus,
    waStoreNumber: String,
    waPreferBusiness: Boolean,
    onWaStoreNumberChange: (String) -> Unit,
    onWaPreferBusinessChange: (Boolean) -> Unit,
    onTestWhatsApp: () -> Unit,
    onSaveWhatsApp: () -> Unit
) {
    SettingsCard(title = "Koneksi WhatsApp (Struk Digital)", icon = Icons.AutoMirrored.Filled.Chat) {
        Surface(
            color = if (waInstallStatus.isConnected) SuccessGreenContainer else WarningAmberContainer,
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = "Status: ${waInstallStatus.summaryLabel}",
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
                color = if (waInstallStatus.isConnected) SuccessGreen else WarningAmber,
                modifier = Modifier.padding(10.dp)
            )
        }

        OutlinedTextField(
            value = waStoreNumber,
            onValueChange = { onWaStoreNumberChange(it.filter { ch -> ch.isDigit() || ch == '+' }) },
            label = { Text("Nomor WhatsApp Toko / Admin") },
            placeholder = { Text("081234567890") },
            leadingIcon = { Icon(Icons.Default.Phone, contentDescription = null) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("settings_wa_number_input"),
            shape = RoundedCornerShape(12.dp)
        )

        Text("Aplikasi WhatsApp Utama", style = MaterialTheme.typography.titleSmall, color = SlateTextSecondary)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            FilterChip(
                selected = !waPreferBusiness,
                onClick = { onWaPreferBusinessChange(false) },
                label = { Text("WhatsApp") },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = PrimaryBlueContainer,
                    selectedLabelColor = PrimaryBlue
                )
            )
            FilterChip(
                selected = waPreferBusiness,
                onClick = { onWaPreferBusinessChange(true) },
                label = { Text("WA Business") },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = PrimaryBlueContainer,
                    selectedLabelColor = PrimaryBlue
                )
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(
                onClick = onTestWhatsApp,
                modifier = Modifier.weight(1f).height(48.dp).testTag("settings_test_wa_button"),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Tes Kirim WA")
            }
            Button(
                onClick = onSaveWhatsApp,
                modifier = Modifier.weight(1f).height(48.dp).testTag("settings_save_wa_button"),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = SuccessGreen)
            ) {
                Text("Hubungkan WA")
            }
        }
    }
}
