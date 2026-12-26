package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocalOffer
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.domain.model.QUICK_CASH_NOMINALS
import com.example.domain.model.TransactionRecord
import com.example.domain.model.addQuickCashNominal
import com.example.ui.theme.DangerRed
import com.example.ui.theme.PrimaryBlue
import com.example.ui.theme.PrimaryBlueContainer
import com.example.ui.theme.SlateBorder
import com.example.ui.theme.SlateTextMuted
import com.example.ui.theme.SlateTextSecondary
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.SuccessGreenContainer
import com.example.util.Formatters

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SpecialPriceModeSection(
    presets: List<String>,
    specialPriceLabel: String,
    specialSettlementStatus: String,
    effectiveTotal: Long,
    paymentMethod: String,
    paidAmountText: String,
    changeAmount: Long,
    autoPrintReceipt: Boolean,
    onResetCustomPrices: () -> Unit,
    onLabelChange: (String) -> Unit,
    onSettlementStatusChange: (String) -> Unit,
    onSelectPaymentMethod: (String) -> Unit,
    onPaidAmountChange: (String) -> Unit,
    onAutoPrintChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.LocalOffer, contentDescription = null, tint = PrimaryBlue, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("Kategori Harga Khusus", style = MaterialTheme.typography.titleSmall)
        }
        TextButton(onClick = onResetCustomPrices) {
            Icon(Icons.Default.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text("Reset Harga")
        }
    }

    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        presets.forEach { preset ->
            FilterChip(
                selected = specialPriceLabel.equals(preset, ignoreCase = true),
                onClick = { onLabelChange(preset) },
                label = { Text(preset) },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = PrimaryBlueContainer,
                    selectedLabelColor = PrimaryBlue
                )
            )
        }
    }

    OutlinedTextField(
        value = specialPriceLabel,
        onValueChange = onLabelChange,
        label = { Text("Label Harga Khusus (misal: Keluarga / Sahabat)") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth().testTag("checkout_special_label_input"),
        shape = RoundedCornerShape(12.dp)
    )

    Text(
        text = "Anda dapat mengubah harga jual tiap barang di daftar item di atas, lalu pilih status penyelesaian transaksi:",
        style = MaterialTheme.typography.bodySmall,
        color = SlateTextSecondary
    )

    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        listOf(
            "Selesai" to "Bayar Langsung",
            "Pending" to "Buat Pesanan",
            "Hutang" to "Hutang"
        ).forEach { (statusVal, labelText) ->
            FilterChip(
                selected = specialSettlementStatus == statusVal,
                onClick = { onSettlementStatusChange(statusVal) },
                label = { Text(labelText) },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = PrimaryBlueContainer,
                    selectedLabelColor = PrimaryBlue
                )
            )
        }
    }

    if (specialSettlementStatus == "Selesai") {
        DirectPaymentSection(
            effectiveTotal = effectiveTotal,
            paymentMethod = paymentMethod,
            paidAmountText = paidAmountText,
            changeAmount = changeAmount,
            autoPrintReceipt = autoPrintReceipt,
            onSelectPaymentMethod = onSelectPaymentMethod,
            onPaidAmountChange = onPaidAmountChange,
            onAutoPrintChange = onAutoPrintChange
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CreateOrderDpModeSection(
    effectiveTotal: Long,
    paymentMethod: String,
    orderDpText: String,
    onSelectPaymentMethod: (String) -> Unit,
    onOrderDpChange: (String) -> Unit
) {
    val dpVal = orderDpText.toLongOrNull() ?: 0L
    val remainingDue = (effectiveTotal - dpVal).coerceAtLeast(0L)
    Text(
        text = "Pesanan akan disimpan ke Daftar Pesanan (Open Bill). Anda dapat memasukkan Uang Muka (DP) opsional di bawah ini:",
        style = MaterialTheme.typography.bodySmall,
        color = SlateTextSecondary
    )
    Text("Metode Bayar DP", style = MaterialTheme.typography.titleSmall)
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        listOf("Tunai", "Non-Tunai").forEach { methodKey ->
            FilterChip(
                selected = paymentMethod == methodKey,
                onClick = { onSelectPaymentMethod(methodKey) },
                label = { Text(methodKey) },
                modifier = Modifier.testTag(
                    "checkout_dp_payment_${methodKey.lowercase().replace("-", "_")}"
                ),
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = PrimaryBlueContainer,
                    selectedLabelColor = PrimaryBlue
                )
            )
        }
    }
    if (paymentMethod == "Non-Tunai") {
        ActiveNonCashQrPreviewCard()
    }
    OutlinedTextField(
        value = orderDpText,
        onValueChange = { onOrderDpChange(it.filter { ch -> ch.isDigit() }) },
        label = { Text("Nominal Uang Muka / DP (Rp, Opsional)") },
        prefix = { Text("Rp ") },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        singleLine = true,
        modifier = Modifier.fillMaxWidth().testTag("checkout_dp_input"),
        shape = RoundedCornerShape(12.dp)
    )
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        OutlinedButton(
            onClick = { onOrderDpChange("") },
            modifier = Modifier.testTag("checkout_dp_zero_button")
        ) {
            Text("0 / Tanpa DP")
        }
        QUICK_CASH_NOMINALS.forEach { nominal ->
            OutlinedButton(
                onClick = { onOrderDpChange(addQuickCashNominal(orderDpText, nominal)) },
                modifier = Modifier.testTag("checkout_dp_nominal_$nominal")
            ) {
                Text("+${Formatters.rupiah(nominal)}")
            }
        }
    }
    Surface(
        color = if (dpVal >= effectiveTotal && effectiveTotal > 0L) SuccessGreenContainer else PrimaryBlueContainer.copy(alpha = 0.45f),
        border = BorderStroke(1.dp, if (dpVal >= effectiveTotal && effectiveTotal > 0L) SuccessGreen else PrimaryBlue.copy(alpha = 0.4f)),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth().testTag("checkout_dp_summary_card")
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Total Tagihan", style = MaterialTheme.typography.bodySmall, color = SlateTextSecondary)
                Text(Formatters.rupiah(effectiveTotal), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Uang Muka (DP)", style = MaterialTheme.typography.bodySmall, color = SlateTextSecondary)
                Text(Formatters.rupiah(dpVal), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, color = PrimaryBlue)
            }
            HorizontalDivider(color = SlateBorder)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Sisa Tagihan", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text(
                    Formatters.rupiah(remainingDue),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.ExtraBold,
                    color = if (remainingDue == 0L) SuccessGreen else DangerRed
                )
            }
            if (dpVal >= effectiveTotal && effectiveTotal > 0L) {
                Text(
                    text = "DP sudah mencukupi total tagihan. Saat disimpan, Anda dapat memilih langsung lunas.",
                    style = MaterialTheme.typography.labelSmall,
                    color = SuccessGreen,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
internal fun MergeOrdersModeSection(
    mergeableOrders: List<TransactionRecord>,
    selectedMergeIds: Set<String>,
    onToggleOrder: (String, Boolean) -> Unit
) {
    Text(
        "Pilih pesanan Pending/Hutang untuk digabung:",
        style = MaterialTheme.typography.titleSmall
    )
    if (mergeableOrders.isEmpty()) {
        Text(
            "Belum ada pesanan Pending atau Hutang yang tersedia.",
            style = MaterialTheme.typography.bodySmall,
            color = SlateTextMuted
        )
    } else {
        mergeableOrders.forEach { order ->
            val checked = order.idTransaksi in selectedMergeIds
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onToggleOrder(order.idTransaksi, !checked) }
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Checkbox(
                    checked = checked,
                    onCheckedChange = { onToggleOrder(order.idTransaksi, it) }
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = order.parseCustomerName().ifBlank { order.idTransaksi },
                        style = MaterialTheme.typography.titleSmall
                    )
                    Text(
                        text = "${order.status} • ${order.waktu} • ${Formatters.rupiah(order.totalHarga)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = SlateTextSecondary
                    )
                }
            }
        }
    }
}
