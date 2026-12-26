package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.model.CashFlowRecord
import com.example.ui.theme.DangerRed
import com.example.ui.theme.DangerRedContainer
import com.example.ui.theme.PrimaryBlue
import com.example.ui.theme.PrimaryBlueContainer
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SlateTextMuted
import com.example.ui.theme.SlateTextPrimary
import com.example.ui.theme.SlateTextSecondary
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.SuccessGreenContainer
import com.example.util.Formatters
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CashFlowBottomSheet(
    initialType: String = "Masuk",
    onDismiss: () -> Unit,
    onSave: (metode: String, nominal: Long, jenis: String, tanggal: String, waktu: String, keterangan: String) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var metode by remember { mutableStateOf("Tunai") }
    var nominalText by remember { mutableStateOf("") }
    var jenis by remember(initialType) {
        mutableStateOf(if (initialType.equals("Keluar", ignoreCase = true)) "Keluar" else "Masuk")
    }
    var tanggal by remember { mutableStateOf(Formatters.todayDate()) }
    var waktu by remember { mutableStateOf(Formatters.currentTime()) }
    var keterangan by remember { mutableStateOf("") }

    var showDatePicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = PureWhite
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = "Catat Pemasukan / Pengeluaran",
                style = MaterialTheme.typography.headlineSmall,
                color = SlateTextPrimary
            )

            // 1. Pilih Tunai / Non-Tunai
            Text("1. Metode Pembayaran", style = MaterialTheme.typography.titleSmall, color = SlateTextSecondary)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf("Tunai", "Non-Tunai").forEach { option ->
                    FilterChip(
                        selected = metode == option,
                        onClick = { metode = option },
                        label = { Text(option) },
                        modifier = Modifier.testTag("cashflow_method_${option.lowercase()}"),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = PrimaryBlueContainer,
                            selectedLabelColor = PrimaryBlue
                        )
                    )
                }
            }

            // 2. Input Nominal (Rp)
            Text("2. Nominal (Rp)", style = MaterialTheme.typography.titleSmall, color = SlateTextSecondary)
            OutlinedTextField(
                value = nominalText,
                onValueChange = { nominalText = it.filter { ch -> ch.isDigit() } },
                label = { Text("Nominal Rp") },
                prefix = { Text("Rp ") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("cashflow_nominal_input"),
                shape = RoundedCornerShape(12.dp)
            )

            // 3. Pilih Kas Masuk / Kas Keluar
            Text("3. Jenis Transaksi Kas", style = MaterialTheme.typography.titleSmall, color = SlateTextSecondary)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                FilterChip(
                    selected = jenis == "Masuk",
                    onClick = { jenis = "Masuk" },
                    label = { Text("Kas Masuk") },
                    modifier = Modifier.testTag("cashflow_type_in"),
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = SuccessGreenContainer,
                        selectedLabelColor = SuccessGreen
                    )
                )
                FilterChip(
                    selected = jenis == "Keluar",
                    onClick = { jenis = "Keluar" },
                    label = { Text("Kas Keluar") },
                    modifier = Modifier.testTag("cashflow_type_out"),
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = DangerRedContainer,
                        selectedLabelColor = DangerRed
                    )
                )
            }

            // 4 & 5. DatePicker & TimePicker
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("4. Tanggal", style = MaterialTheme.typography.titleSmall, color = SlateTextSecondary)
                    Spacer(Modifier.height(6.dp))
                    OutlinedButton(
                        onClick = { showDatePicker = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("cashflow_date_button"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.CalendarToday, contentDescription = "Pilih tanggal", modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(tanggal, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text("5. Waktu", style = MaterialTheme.typography.titleSmall, color = SlateTextSecondary)
                    Spacer(Modifier.height(6.dp))
                    OutlinedButton(
                        onClick = { showTimePicker = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("cashflow_time_button"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.AccessTime, contentDescription = "Pilih waktu", modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(waktu)
                    }
                }
            }

            // 6. Keterangan
            Text("6. Keterangan", style = MaterialTheme.typography.titleSmall, color = SlateTextSecondary)
            OutlinedTextField(
                value = keterangan,
                onValueChange = { keterangan = it },
                label = { Text("Keterangan transaksi") },
                placeholder = { Text("Misal: Tambah modal laci / Beli plastik") },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("cashflow_note_input"),
                shape = RoundedCornerShape(12.dp),
                maxLines = 2
            )

            // 7. Tombol Simpan
            Button(
                onClick = {
                    val amount = nominalText.toLongOrNull() ?: 0L
                    onSave(metode, amount, jenis, tanggal, waktu, keterangan)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("cashflow_save_button"),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (jenis == "Masuk") SuccessGreen else PrimaryBlue
                )
            ) {
                Text("Simpan Catatan Kas", fontWeight = FontWeight.SemiBold)
            }
        }
    }

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = System.currentTimeMillis())
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { millis ->
                            tanggal = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(millis))
                        }
                        showDatePicker = false
                    }
                ) { Text("Pilih") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("Batal") }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }

    if (showTimePicker) {
        val parts = waktu.split(":")
        val timeState = rememberTimePickerState(
            initialHour = parts.getOrNull(0)?.toIntOrNull() ?: 9,
            initialMinute = parts.getOrNull(1)?.toIntOrNull() ?: 0,
            is24Hour = true
        )
        AlertDialog(
            onDismissRequest = { showTimePicker = false },
            title = { Text("Pilih Waktu") },
            text = { TimePicker(state = timeState) },
            confirmButton = {
                TextButton(
                    onClick = {
                        waktu = String.format(Locale.US, "%02d:%02d", timeState.hour, timeState.minute)
                        showTimePicker = false
                    }
                ) { Text("Pilih") }
            },
            dismissButton = {
                TextButton(onClick = { showTimePicker = false }) { Text("Batal") }
            }
        )
    }
}

@Composable
fun ResetSaldoDialog(
    onDismiss: () -> Unit,
    onConfirm: (String, String) -> Unit
) {
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Default.Warning, contentDescription = null, tint = DangerRed) },
        title = { Text("Peringatan Reset Saldo", color = DangerRed) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(color = DangerRedContainer, shape = RoundedCornerShape(10.dp)) {
                    Text(
                        text = "Tindakan ini akan MENGHAPUS SELURUH data Transaksi & Arus Kas di database lokal dan server hosting sehingga saldo kembali menjadi Rp 0 dan tidak dapat dibatalkan.",
                        style = MaterialTheme.typography.bodySmall,
                        color = DangerRed,
                        modifier = Modifier.padding(10.dp)
                    )
                }
                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it },
                    label = { Text("Username Owner") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("reset_username_input"),
                    shape = RoundedCornerShape(12.dp)
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("Kata Sandi Owner") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth().testTag("reset_password_input"),
                    shape = RoundedCornerShape(12.dp)
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(username, password) },
                colors = ButtonDefaults.buttonColors(containerColor = DangerRed),
                modifier = Modifier.testTag("reset_confirm_button")
            ) {
                Text("Reset Sekarang")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        }
    )
}
@Composable
fun EditCashFlowDialog(
    cashFlow: CashFlowRecord,
    onDismiss: () -> Unit,
    onSave: (CashFlowRecord) -> Unit
) {
    var jenis by remember(cashFlow) {
        mutableStateOf(if (cashFlow.jenisTransaksi.equals("Keluar", true)) "Keluar" else "Masuk")
    }
    var metode by remember(cashFlow) {
        mutableStateOf(if (cashFlow.metode.equals("Non-Tunai", true)) "Non-Tunai" else "Tunai")
    }
    var nominalText by remember(cashFlow) { mutableStateOf(cashFlow.nominal.toString()) }
    var keterangan by remember(cashFlow) { mutableStateOf(cashFlow.keterangan) }
    val nominal = nominalText.toLongOrNull() ?: 0L

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit Arus Kas (Owner)") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "${cashFlow.idKas} • ${cashFlow.tanggal} ${cashFlow.waktu}",
                    style = MaterialTheme.typography.labelSmall,
                    color = SlateTextMuted
                )
                Text("Jenis Arus Kas", style = MaterialTheme.typography.labelMedium, color = SlateTextSecondary)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = jenis == "Masuk",
                        onClick = { jenis = "Masuk" },
                        label = { Text("Kas Masuk") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = SuccessGreenContainer,
                            selectedLabelColor = SuccessGreen
                        )
                    )
                    FilterChip(
                        selected = jenis == "Keluar",
                        onClick = { jenis = "Keluar" },
                        label = { Text("Kas Keluar") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = DangerRedContainer,
                            selectedLabelColor = DangerRed
                        )
                    )
                }
                Text("Metode", style = MaterialTheme.typography.labelMedium, color = SlateTextSecondary)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("Tunai", "Non-Tunai").forEach { m ->
                        FilterChip(
                            selected = metode == m,
                            onClick = { metode = m },
                            label = { Text(m) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = PrimaryBlueContainer,
                                selectedLabelColor = PrimaryBlue
                            )
                        )
                    }
                }
                OutlinedTextField(
                    value = nominalText,
                    onValueChange = { nominalText = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Nominal (Rp)") },
                    prefix = { Text("Rp ") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("edit_kas_nominal"),
                    shape = RoundedCornerShape(12.dp)
                )
                OutlinedTextField(
                    value = keterangan,
                    onValueChange = { keterangan = it },
                    label = { Text("Keterangan") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth().testTag("edit_kas_note"),
                    shape = RoundedCornerShape(12.dp)
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (nominal > 0L) {
                        onSave(
                            cashFlow.copy(
                                jenisTransaksi = jenis,
                                metode = metode,
                                nominal = nominal,
                                keterangan = keterangan.trim().ifBlank { "Kas $jenis ($metode)" }
                            )
                        )
                    }
                },
                enabled = nominal > 0L,
                modifier = Modifier.testTag("edit_kas_save_button")
            ) {
                Text("Simpan Perubahan")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        }
    )
}
