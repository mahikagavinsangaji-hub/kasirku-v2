package com.example.ui.screens

import android.Manifest
import android.content.Context
import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Usb
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.LocalPosExtrasStore
import com.example.data.local.ReceiptExtraSettings
import com.example.ui.theme.PrimaryBlue
import com.example.ui.theme.PrimaryBlueContainer
import com.example.ui.theme.SlateBackground
import com.example.ui.theme.SlateBorder
import com.example.ui.theme.SlateTextMuted
import com.example.ui.theme.SlateTextSecondary
import com.example.ui.theme.SuccessGreen
import com.example.util.EscPosPrinterManager
import com.example.util.PrinterDeviceInfo

@Composable
internal fun PrinterAndReceiptSettingsCard(
    context: Context,
    printerModul: String,
    printerTipe: String,
    kertasUkuran: String,
    tampilLogo: Boolean,
    tampilAlamat: Boolean,
    tampilTelp: Boolean,
    receiptExtra: ReceiptExtraSettings,
    devices: List<PrinterDeviceInfo>,
    selectedPrinterAddr: String,
    selectedPrinterName: String,
    onPrinterModulChange: (String) -> Unit,
    onPrinterTipeChange: (String) -> Unit,
    onKertasUkuranChange: (String) -> Unit,
    onTampilLogoChange: (Boolean) -> Unit,
    onTampilAlamatChange: (Boolean) -> Unit,
    onTampilTelpChange: (Boolean) -> Unit,
    onReceiptExtraChange: (ReceiptExtraSettings) -> Unit,
    onSelectDevice: (PrinterDeviceInfo) -> Unit,
    onRequestBtPermissions: (Array<String>) -> Unit,
    onRefreshPrinters: () -> Unit,
    onTestPrint: () -> Unit,
    onSavePrinter: () -> Unit
) {
    SettingsCard(title = "Pengaturan Struk & Printer", icon = Icons.Default.Print) {
        Text("Modul Printer ESC/POS", style = MaterialTheme.typography.titleSmall, color = SlateTextSecondary)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            listOf("v1" to "Modul v1 (Teks)", "v2" to "Modul v2 (Grafis)").forEach { (id, label) ->
                FilterChip(
                    selected = printerModul == id,
                    onClick = { onPrinterModulChange(id) },
                    label = { Text(label) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = PrimaryBlueContainer,
                        selectedLabelColor = PrimaryBlue
                    )
                )
            }
        }

        Text("Tipe Koneksi Printer", style = MaterialTheme.typography.titleSmall, color = SlateTextSecondary)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            FilterChip(
                selected = printerTipe == "Bluetooth",
                onClick = { onPrinterTipeChange("Bluetooth") },
                leadingIcon = { Icon(Icons.Default.Bluetooth, contentDescription = null, modifier = Modifier.size(16.dp)) },
                label = { Text("Bluetooth") },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = PrimaryBlueContainer,
                    selectedLabelColor = PrimaryBlue
                )
            )
            FilterChip(
                selected = printerTipe == "Thermal USB",
                onClick = { onPrinterTipeChange("Thermal USB") },
                leadingIcon = { Icon(Icons.Default.Usb, contentDescription = null, modifier = Modifier.size(16.dp)) },
                label = { Text("Thermal USB") },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = PrimaryBlueContainer,
                    selectedLabelColor = PrimaryBlue
                )
            )
        }

        Text("Ukuran Kertas Struk", style = MaterialTheme.typography.titleSmall, color = SlateTextSecondary)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            listOf("58mm", "80mm").forEach { size ->
                FilterChip(
                    selected = kertasUkuran == size,
                    onClick = { onKertasUkuranChange(size) },
                    label = { Text(size) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = PrimaryBlueContainer,
                        selectedLabelColor = PrimaryBlue
                    )
                )
            }
        }

        HorizontalDivider(color = SlateBorder)

        fun updateReceiptExtra(next: ReceiptExtraSettings) {
            onReceiptExtraChange(next)
            LocalPosExtrasStore.saveReceiptExtraSettings(context, next)
        }

        SwitchRow("Tampilkan Logo Toko di Struk", tampilLogo, onTampilLogoChange)
        SwitchRow("Tampilkan Alamat di Struk", tampilAlamat, onTampilAlamatChange)
        SwitchRow("Tampilkan Nomor Telepon di Struk", tampilTelp, onTampilTelpChange)
        OutlinedTextField(
            value = receiptExtra.headerSubtitle,
            onValueChange = { updateReceiptExtra(receiptExtra.copy(headerSubtitle = it.take(80))) },
            label = { Text("Subjudul / Jam Buka Header Struk (Opsional)") },
            placeholder = { Text("Misal: Buka Setiap Hari 08.00 – 22.00") },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("settings_receipt_subtitle_input")
        )
        SwitchRow("Tampilkan Mode Layanan (Dine-In / Take Away)", receiptExtra.tampilModeLayanan) {
            updateReceiptExtra(receiptExtra.copy(tampilModeLayanan = it))
        }
        SwitchRow("Tampilkan Nomor WA Pelanggan", receiptExtra.tampilNoWaPelanggan) {
            updateReceiptExtra(receiptExtra.copy(tampilNoWaPelanggan = it))
        }
        SwitchRow("Tampilkan Catatan Item (Token / Custom)", receiptExtra.tampilCatatanItem) {
            updateReceiptExtra(receiptExtra.copy(tampilCatatanItem = it))
        }
        SwitchRow("Tampilkan Info Member & Poin Loyalty", receiptExtra.tampilInfoLoyalty) {
            updateReceiptExtra(receiptExtra.copy(tampilInfoLoyalty = it))
        }
        SwitchRow("Tampilkan Rekening saat Non-Tunai", receiptExtra.tampilInfoNonTunai) {
            updateReceiptExtra(receiptExtra.copy(tampilInfoNonTunai = it))
        }
        SwitchRow("Tampilkan QR Kode Transaksi di Struk", receiptExtra.tampilQrTransaksi) {
            updateReceiptExtra(receiptExtra.copy(tampilQrTransaksi = it))
        }
        SwitchRow("Tampilkan Footer Promosi Aplikasi", receiptExtra.tampilFooterPromo) {
            updateReceiptExtra(receiptExtra.copy(tampilFooterPromo = it))
        }
        Text("Feed Bawah Minimal (Hemat Kertas)", style = MaterialTheme.typography.titleSmall, color = SlateTextSecondary)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(0, 1, 2, 3).forEach { lines ->
                FilterChip(
                    selected = receiptExtra.feedLinesMinimal == lines,
                    onClick = { updateReceiptExtra(receiptExtra.copy(feedLinesMinimal = lines)) },
                    label = { Text("$lines Baris") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = PrimaryBlueContainer,
                        selectedLabelColor = PrimaryBlue
                    )
                )
            }
        }

        HorizontalDivider(color = SlateBorder)

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (printerTipe == "Bluetooth") "Perangkat Bluetooth Terpasang" else "Perangkat Thermal USB",
                style = MaterialTheme.typography.titleSmall
            )
            OutlinedButton(
                onClick = {
                    if (printerTipe == "Bluetooth" && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        onRequestBtPermissions(
                            arrayOf(
                                Manifest.permission.BLUETOOTH_CONNECT,
                                Manifest.permission.BLUETOOTH_SCAN
                            )
                        )
                    } else {
                        onRefreshPrinters()
                    }
                }
            ) { Text("Scan Ulang") }
        }

        if (devices.isEmpty()) {
            Text(
                text = if (printerTipe == "Bluetooth")
                    "Tidak ada perangkat Bluetooth ter-pair (atau izin Bluetooth belum diberikan)."
                else "Tidak ada printer Thermal USB yang terhubung.",
                style = MaterialTheme.typography.bodySmall,
                color = SlateTextMuted
            )
        } else {
            devices.forEach { dev ->
                val isSelected = selectedPrinterAddr == dev.address
                Surface(
                    color = if (isSelected) PrimaryBlueContainer else SlateBackground,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, if (isSelected) PrimaryBlue else SlateBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelectDevice(dev) }
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(dev.name, style = MaterialTheme.typography.titleSmall)
                            Text(dev.address, style = MaterialTheme.typography.bodySmall, color = SlateTextMuted)
                        }
                        if (isSelected) {
                            Icon(Icons.Default.CheckCircle, contentDescription = "Terpilih", tint = PrimaryBlue)
                        }
                    }
                }
            }
        }

        if (selectedPrinterAddr.isNotBlank()) {
            Text(
                text = "Printer aktif: ${selectedPrinterName.ifBlank { selectedPrinterAddr }} ($selectedPrinterAddr)",
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
                color = SuccessGreen
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(
                onClick = {
                    val requiredPerms = EscPosPrinterManager.requiredBluetoothPermissions()
                    if (printerTipe == "Bluetooth" &&
                        requiredPerms.isNotEmpty() &&
                        !EscPosPrinterManager.hasBluetoothConnectPermission(context)
                    ) {
                        onRequestBtPermissions(requiredPerms)
                    } else {
                        onTestPrint()
                    }
                },
                modifier = Modifier.weight(1f).height(48.dp).testTag("settings_test_print"),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Default.Print, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Tes Print")
            }
            Button(
                onClick = {
                    LocalPosExtrasStore.saveReceiptExtraSettings(context, receiptExtra)
                    onSavePrinter()
                },
                modifier = Modifier.weight(1f).height(48.dp).testTag("settings_save_printer"),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = SuccessGreen)
            ) {
                Text("Simpan Printer")
            }
        }
    }
}
