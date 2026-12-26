package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.domain.model.TransactionRecord
import com.example.ui.theme.PrimaryBlue
import com.example.ui.theme.PrimaryBlueContainer
import com.example.ui.theme.SlateTextMuted
import com.example.ui.theme.SlateTextSecondary
import com.example.ui.theme.SuccessGreen
import com.example.util.Formatters

@Composable
fun EditTransactionDialog(
    transaction: TransactionRecord,
    onDismiss: () -> Unit,
    onSave: (TransactionRecord) -> Unit
) {
    var customerName by remember(transaction) { mutableStateOf(transaction.parseCustomerName()) }
    var customerPhone by remember(transaction) { mutableStateOf(transaction.parseCustomerPhone()) }
    var customerNote by remember(transaction) { mutableStateOf(transaction.parseCustomerNote()) }
    var paymentMethod by remember(transaction) {
        mutableStateOf(transaction.metodeBayar.ifBlank { "Tunai" })
    }
    var status by remember(transaction) { mutableStateOf(transaction.status) }
    var totalText by remember(transaction) { mutableStateOf(transaction.totalHarga.toString()) }
    var paidText by remember(transaction) { mutableStateOf(transaction.bayar.toString()) }

    val total = totalText.toLongOrNull() ?: transaction.totalHarga
    val paid = paidText.toLongOrNull() ?: 0L
    val change = if (status.equals("Selesai", true) || status.equals("Lunas", true)) {
        (paid - total).coerceAtLeast(0L)
    } else 0L

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit Transaksi (Owner)") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "${transaction.idTransaksi} • ${transaction.tanggal} ${transaction.waktu}",
                    style = MaterialTheme.typography.labelSmall,
                    color = SlateTextMuted
                )
                OutlinedTextField(
                    value = customerName,
                    onValueChange = { customerName = it },
                    label = { Text("Nama Pelanggan") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("edit_trx_customer_name"),
                    shape = RoundedCornerShape(12.dp)
                )
                OutlinedTextField(
                    value = customerPhone,
                    onValueChange = { customerPhone = it.filter { ch -> ch.isDigit() || ch == '+' } },
                    label = { Text("No. WhatsApp Pelanggan") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                )
                OutlinedTextField(
                    value = customerNote,
                    onValueChange = { customerNote = it },
                    label = { Text("Keterangan Pelanggan / Pesanan (Opsional)") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth().testTag("edit_trx_customer_note"),
                    shape = RoundedCornerShape(12.dp)
                )
                Text("Metode Bayar", style = MaterialTheme.typography.labelMedium, color = SlateTextSecondary)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("Tunai", "Non-Tunai", "-").forEach { m ->
                        FilterChip(
                            selected = paymentMethod == m,
                            onClick = { paymentMethod = m },
                            label = { Text(m) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = PrimaryBlueContainer,
                                selectedLabelColor = PrimaryBlue
                            )
                        )
                    }
                }
                Text("Status", style = MaterialTheme.typography.labelMedium, color = SlateTextSecondary)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("Selesai", "Pending", "Hutang").forEach { s ->
                        FilterChip(
                            selected = status.equals(s, ignoreCase = true),
                            onClick = { status = s },
                            label = { Text(s) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = PrimaryBlueContainer,
                                selectedLabelColor = PrimaryBlue
                            )
                        )
                    }
                }
                OutlinedTextField(
                    value = totalText,
                    onValueChange = { totalText = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Total Harga (Rp)") },
                    prefix = { Text("Rp ") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("edit_trx_total"),
                    shape = RoundedCornerShape(12.dp)
                )
                OutlinedTextField(
                    value = paidText,
                    onValueChange = { paidText = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Nominal Dibayar (Rp)") },
                    prefix = { Text("Rp ") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("edit_trx_paid"),
                    shape = RoundedCornerShape(12.dp)
                )
                Text(
                    text = "Kembalian: ${Formatters.rupiah(change)}",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = SuccessGreen
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val items = transaction.parseItems()
                    val splits = transaction.parseSplitPayments()
                    val splitMeta = transaction.parseSplitOrderMeta()
                    val updatedJson = TransactionRecord.encodeDetailJson(
                        items = items,
                        customerName = customerName,
                        customerPhone = customerPhone,
                        splitPayments = splits,
                        specialPriceLabel = transaction.parseSpecialPriceLabel(),
                        totalDiscountOverride = transaction.parseTotalDiscount().takeIf { it > 0L },
                        splitPaymentMode = if (splits.isNotEmpty()) splitMeta.paymentMode else "",
                        splitOrderDiscount = splitMeta.orderDiscount,
                        splitServiceFee = splitMeta.serviceFee,
                        splitTaxAmount = splitMeta.taxAmount,
                        splitTaxPercent = splitMeta.taxPercent,
                        splitServiceLabel = splitMeta.serviceLabel,
                        splitTaxLabel = splitMeta.taxLabel,
                        customerNote = customerNote,
                        voucherCode = transaction.parseVoucherCode(),
                        voucherDiscount = transaction.parseVoucherDiscount(),
                        memberTierName = transaction.parseMemberTierName(),
                        memberTierDiscount = transaction.parseMemberTierDiscount(),
                        pointsEarned = transaction.parsePointsEarned(),
                        pointsRedeemed = transaction.parsePointsRedeemed(),
                        pointsDiscount = transaction.parsePointsDiscount(),
                        creditUsed = transaction.parseCreditUsed()
                    )
                    onSave(
                        transaction.copy(
                            metodeBayar = paymentMethod,
                            status = status,
                            totalHarga = total,
                            bayar = paid,
                            kembalian = change,
                            detailItemJson = updatedJson
                        )
                    )
                },
                modifier = Modifier.testTag("edit_trx_save_button")
            ) {
                Text("Simpan Perubahan")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        }
    )
}
