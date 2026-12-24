package com.example.ui.screens

import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.local.BankAccountOption
import com.example.data.local.LocalPosExtrasStore
import com.example.data.local.StorePaymentQrConfig
import com.example.ui.theme.DangerRed
import com.example.ui.theme.PrimaryBlue
import com.example.ui.theme.PrimaryBlueContainer
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SlateBackground
import com.example.ui.theme.SlateBorder
import com.example.ui.theme.SlateTextMuted
import com.example.ui.theme.SlateTextPrimary
import com.example.ui.theme.SlateTextSecondary
import com.example.ui.theme.SuccessGreen
import com.example.ui.viewmodel.KasirViewModel
import com.example.util.ProofImageCompressor
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

/**
 * Halaman Admin untuk upload/ganti QRIS aktif toko dan mengatur multi-rekening Transfer Bank.
 * Seluruh gambar dipilih lewat Android Photo Picker (tanpa izin penyimpanan luas) dan
 * dikompres lokal (maks. 1280 px WebP) agar hemat penyimpanan.
 */
@Composable
fun PaymentQrSettingsScreen(viewModel: KasirViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var config by remember { mutableStateOf(LocalPosExtrasStore.getPaymentQrConfig(context)) }
    var qrisLabel by remember { mutableStateOf(config.qrisLabel) }
    var qrisFeeType by remember { mutableStateOf(config.qrisFeeType) }
    var qrisFeeText by remember { mutableStateOf(if (config.qrisFeeValue > 0L) config.qrisFeeValue.toString() else "") }
    var qrisInstructions by remember { mutableStateOf(config.qrisInstructions) }
    var showAddBankDialog by remember { mutableStateOf(false) }

    val qrisBitmap = remember(config.qrisImagePath) {
        val path = config.qrisImagePath
        if (path.isNotBlank() && File(path).isFile) {
            runCatching { BitmapFactory.decodeFile(path) }.getOrNull()
        } else {
            null
        }
    }

    val photoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    val compressed = ProofImageCompressor.compressFromUri(context, uri)
                    val ext = if (compressed.mimeType == "image/webp") "webp" else "jpg"
                    val savedPath = LocalPosExtrasStore.saveActiveQrisBytes(context, compressed.bytes, ext)
                    val updated = config.copy(qrisImagePath = savedPath, qrisEnabled = true)
                    config = updated
                    LocalPosExtrasStore.savePaymentQrConfig(context, updated)
                    viewModel.emitMessage("Gambar QRIS toko berhasil diunggah (${compressed.bytes.size / 1024} KB).")
                }.onFailure { err ->
                    viewModel.emitMessage(err.message ?: "Gagal memproses gambar QRIS.")
                }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(SlateBackground)
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
            .navigationBarsPadding(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Surface(
            color = PrimaryBlueContainer.copy(alpha = 0.65f),
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, PrimaryBlue.copy(alpha = 0.3f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = "QRIS & Transfer Bank di halaman ini khusus untuk pembayaran barang, jasa, atau reservasi fisik toko pelanggan (bukan fitur digital atau saldo Rol aplikasi).",
                style = MaterialTheme.typography.bodySmall,
                color = PrimaryBlue,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.padding(12.dp)
            )
        }

        // Card 1: QRIS Toko
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = PureWhite),
            border = BorderStroke(1.dp, SlateBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.QrCode2, contentDescription = null, tint = PrimaryBlue)
                        Spacer(Modifier.width(8.dp))
                        Text("QR Code QRIS Aktif", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    }
                    Switch(
                        checked = config.qrisEnabled,
                        onCheckedChange = { enabled ->
                            val updated = config.copy(qrisEnabled = enabled)
                            config = updated
                            LocalPosExtrasStore.savePaymentQrConfig(context, updated)
                        },
                        modifier = Modifier.testTag("payment_qris_active_switch")
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(
                            text = "Tampilkan QRIS di Checkout Non-Tunai",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            color = SlateTextPrimary
                        )
                        Text(
                            text = "Default disembunyikan. Kasir tetap bisa menekan tombol Tampilkan QRIS bila diperlukan.",
                            style = MaterialTheme.typography.labelSmall,
                            color = SlateTextMuted
                        )
                    }
                    Switch(
                        checked = config.showQrisOnCheckout,
                        onCheckedChange = { show ->
                            val updated = config.copy(showQrisOnCheckout = show)
                            config = updated
                            LocalPosExtrasStore.savePaymentQrConfig(context, updated)
                        },
                        enabled = config.qrisEnabled,
                        modifier = Modifier.testTag("payment_qris_show_checkout_switch")
                    )
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(220.dp)
                        .background(SlateBackground, RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    if (qrisBitmap != null) {
                        Image(
                            bitmap = qrisBitmap.asImageBitmap(),
                            contentDescription = "Preview QRIS Toko Aktif",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(10.dp)
                        )
                    } else {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(16.dp)
                        ) {
                            Icon(
                                Icons.Default.QrCode2,
                                contentDescription = null,
                                tint = SlateTextMuted,
                                modifier = Modifier.size(48.dp)
                            )
                            Text(
                                "Belum ada gambar QRIS diunggah",
                                style = MaterialTheme.typography.bodySmall,
                                color = SlateTextMuted
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("payment_qris_upload_btn")
                    ) {
                        Icon(Icons.Default.Upload, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (qrisBitmap != null) "Ganti Gambar QRIS" else "Upload Gambar QRIS", maxLines = 1)
                    }
                    if (qrisBitmap != null) {
                        OutlinedButton(
                            onClick = {
                                LocalPosExtrasStore.clearActiveQrisFile(context)
                                val updated = config.copy(qrisImagePath = "")
                                config = updated
                                LocalPosExtrasStore.savePaymentQrConfig(context, updated)
                                viewModel.emitMessage("Gambar QRIS dihapus.")
                            },
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = DangerRed),
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Default.DeleteOutline, contentDescription = "Hapus gambar QRIS")
                        }
                    }
                }

                OutlinedTextField(
                    value = qrisLabel,
                    onValueChange = { qrisLabel = it },
                    label = { Text("Label Tampilan QRIS") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Biaya Tambahan:", style = MaterialTheme.typography.labelLarge, color = SlateTextSecondary)
                    FilterChip(
                        selected = qrisFeeType == "NOMINAL",
                        onClick = { qrisFeeType = "NOMINAL" },
                        label = { Text("Rp") },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                    FilterChip(
                        selected = qrisFeeType == "PERCENT",
                        onClick = { qrisFeeType = "PERCENT" },
                        label = { Text("%") },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                }

                OutlinedTextField(
                    value = qrisFeeText,
                    onValueChange = { qrisFeeText = it.filter { ch -> ch.isDigit() } },
                    label = { Text(if (qrisFeeType == "PERCENT") "Biaya (%) opsional" else "Biaya (Rp) opsional") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = qrisInstructions,
                    onValueChange = { qrisInstructions = it },
                    label = { Text("Instruksi Pembayaran") },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                Button(
                    onClick = {
                        val updated = config.copy(
                            qrisLabel = qrisLabel.trim().ifBlank { "QRIS Toko" },
                            qrisFeeType = qrisFeeType,
                            qrisFeeValue = qrisFeeText.toLongOrNull() ?: 0L,
                            qrisInstructions = qrisInstructions.trim()
                        )
                        config = updated
                        LocalPosExtrasStore.savePaymentQrConfig(context, updated)
                        viewModel.emitMessage("Pengaturan QRIS & Pembayaran berhasil disimpan.")
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = SuccessGreen),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("payment_qris_save_btn")
                ) {
                    Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Simpan Pengaturan QRIS")
                }
            }
        }

        // Card 2: Multi-Rekening Transfer Bank
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = PureWhite),
            border = BorderStroke(1.dp, SlateBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.AccountBalance, contentDescription = null, tint = PrimaryBlue)
                        Spacer(Modifier.width(8.dp))
                        Text("Rekening Transfer Bank", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = { showAddBankDialog = true },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("payment_add_bank_btn")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Tambah")
                    }
                }

                if (config.bankAccounts.isEmpty()) {
                    Text(
                        text = "Belum ada rekening bank terdaftar. Ketuk Tambah untuk menampilkan rekening transfer di Checkout Non-Tunai.",
                        style = MaterialTheme.typography.bodySmall,
                        color = SlateTextMuted
                    )
                } else {
                    config.bankAccounts.forEachIndexed { idx, bank ->
                        if (idx > 0) HorizontalDivider(color = SlateBorder)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${bank.bankName} • ${bank.accountNumber}",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = SlateTextPrimary
                                )
                                Text(
                                    text = "a.n. ${bank.accountHolder}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SlateTextSecondary
                                )
                            }
                            Switch(
                                checked = bank.isActive,
                                onCheckedChange = { checked ->
                                    val next = config.bankAccounts.map {
                                        if (it.id == bank.id) it.copy(isActive = checked) else it
                                    }
                                    val updated = config.copy(bankAccounts = next)
                                    config = updated
                                    LocalPosExtrasStore.savePaymentQrConfig(context, updated)
                                }
                            )
                            IconButton(
                                onClick = {
                                    val next = config.bankAccounts.filterNot { it.id == bank.id }
                                    val updated = config.copy(bankAccounts = next)
                                    config = updated
                                    LocalPosExtrasStore.savePaymentQrConfig(context, updated)
                                }
                            ) {
                                Icon(Icons.Default.DeleteOutline, contentDescription = "Hapus rekening", tint = DangerRed)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddBankDialog) {
        var bankName by remember { mutableStateOf("") }
        var accNo by remember { mutableStateOf("") }
        var accHolder by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddBankDialog = false },
            title = { Text("Tambah Rekening Bank Toko") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = bankName,
                        onValueChange = { bankName = it },
                        label = { Text("Nama Bank (mis. BCA / BRI / Mandiri)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = accNo,
                        onValueChange = { accNo = it.filter { ch -> ch.isDigit() || ch == '-' || ch == ' ' } },
                        label = { Text("Nomor Rekening") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = accHolder,
                        onValueChange = { accHolder = it },
                        label = { Text("Atas Nama Pemilik Rekening") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val newBank = BankAccountOption(
                            id = "bank_${UUID.randomUUID().toString().take(8)}",
                            bankName = bankName.trim(),
                            accountNumber = accNo.trim(),
                            accountHolder = accHolder.trim(),
                            isActive = true
                        )
                        val updated = config.copy(bankAccounts = config.bankAccounts + newBank)
                        config = updated
                        LocalPosExtrasStore.savePaymentQrConfig(context, updated)
                        showAddBankDialog = false
                        viewModel.emitMessage("Rekening ${newBank.bankName} berhasil ditambahkan.")
                    },
                    enabled = bankName.isNotBlank() && accNo.isNotBlank() && accHolder.isNotBlank()
                ) { Text("Simpan") }
            },
            dismissButton = {
                TextButton(onClick = { showAddBankDialog = false }) { Text("Batal") }
            }
        )
    }
}
