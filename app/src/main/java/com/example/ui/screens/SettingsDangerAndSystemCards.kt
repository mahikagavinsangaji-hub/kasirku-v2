package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.model.KeepScreenOnMode
import com.example.ui.theme.DangerRed
import com.example.ui.theme.DangerRedContainer
import com.example.ui.theme.OnDangerRedContainer
import com.example.ui.theme.PrimaryBlue
import com.example.ui.theme.PrimaryBlueContainer
import com.example.ui.theme.SlateBackground
import com.example.ui.theme.SlateBorder
import com.example.ui.theme.SlateTextPrimary
import com.example.ui.theme.SlateTextSecondary

@Composable
internal fun ResetSaldoSettingsCard(onOpenResetSaldo: () -> Unit) {
    SettingsCard(title = "Reset Saldo Toko", icon = Icons.Default.Warning) {
        Text(
            text = "Menghapus seluruh riwayat transaksi dan arus kas agar saldo toko kembali ke Rp 0. Membutuhkan verifikasi username & sandi Owner.",
            style = MaterialTheme.typography.bodySmall,
            color = SlateTextSecondary
        )
        OutlinedButton(
            onClick = onOpenResetSaldo,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("settings_reset_saldo_button"),
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.5.dp, DangerRed),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = DangerRed)
        ) {
            Icon(Icons.Default.DeleteForever, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("Reset Saldo", fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
internal fun ResetAccountSettingsCard(
    registeredEmail: String,
    registeredPhoneDisplay: String,
    onOpenResetAccount: () -> Unit
) {
    SettingsCard(title = "Hapus / Reset Akun", icon = Icons.Default.DeleteForever) {
        Surface(
            color = DangerRedContainer,
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = "Mereset ulang email, nomor HP terikat, akun Owner/Kasir, serta menghapus seluruh data toko secara permanen agar Anda dapat mendaftar ulang dari awal.",
                    style = MaterialTheme.typography.bodySmall,
                    color = OnDangerRedContainer
                )
                Text(
                    text = "Email terdaftar: ${registeredEmail.ifBlank { "Belum diisi" }}\nNomor HP terikat: ${registeredPhoneDisplay.ifBlank { "Belum diisi" }}",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = OnDangerRedContainer
                )
            }
        }
        Text(
            text = "Untuk menjaga keamanan akun, proses reset akun mewajibkan verifikasi kode OTP 6 digit yang dikirim ke email terdaftar.",
            style = MaterialTheme.typography.bodySmall,
            color = SlateTextSecondary
        )
        Button(
            onClick = onOpenResetAccount,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("settings_reset_account_button"),
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(containerColor = DangerRed)
        ) {
            Icon(Icons.Default.Email, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Reset Akun (Verifikasi OTP Email)", fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
internal fun LocalRetentionSettingsCard(
    retentionDays: Int,
    onSelectDays: (Int) -> Unit
) {
    SettingsCard(title = "Retensi Riwayat Lokal (90–180 Hari)", icon = Icons.Default.History) {
        Text(
            text = "Transaksi yang sudah tersinkron ke cloud lebih lama dari batas hari pilihan akan otomatis dibersihkan dari penyimpanan lokal untuk menjaga performa aplikasi. Pesanan Pending/Hutang tetap dipertahankan.",
            style = MaterialTheme.typography.bodySmall,
            color = SlateTextSecondary
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf(90, 120, 150, 180).forEach { days ->
                FilterChip(
                    selected = retentionDays == days,
                    onClick = { onSelectDays(days) },
                    label = { Text("$days Hari") },
                    modifier = Modifier.testTag("settings_retention_${days}"),
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = PrimaryBlueContainer,
                        selectedLabelColor = PrimaryBlue
                    )
                )
            }
        }
    }
}

@Composable
internal fun KeepScreenOnSettingsCard(
    keepScreenOnMode: KeepScreenOnMode,
    onSelectMode: (KeepScreenOnMode) -> Unit
) {
    SettingsCard(
        title = stringResource(R.string.settings_keep_screen_on_title),
        icon = Icons.Default.PhoneAndroid
    ) {
        Text(
            text = stringResource(R.string.settings_keep_screen_on_subtitle),
            style = MaterialTheme.typography.bodySmall,
            color = SlateTextSecondary
        )
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            KeepScreenOnMode.entries.forEach { mode ->
                val isSelected = keepScreenOnMode == mode
                Surface(
                    onClick = { onSelectMode(mode) },
                    shape = RoundedCornerShape(12.dp),
                    color = if (isSelected) PrimaryBlueContainer else SlateBackground,
                    border = BorderStroke(1.dp, if (isSelected) PrimaryBlue else SlateBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("settings_keep_screen_on_${mode.name.lowercase()}")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = isSelected,
                            onClick = null,
                            colors = RadioButtonDefaults.colors(selectedColor = PrimaryBlue)
                        )
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = mode.label,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = if (isSelected) PrimaryBlue else SlateTextPrimary
                            )
                            Text(
                                text = mode.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = SlateTextSecondary
                            )
                        }
                    }
                }
            }
        }
    }
}
