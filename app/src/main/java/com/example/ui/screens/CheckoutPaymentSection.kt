package com.example.ui.screens

import android.graphics.BitmapFactory
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import com.example.data.local.LocalPosExtrasStore
import com.example.domain.model.QUICK_CASH_NOMINALS
import com.example.domain.model.addQuickCashNominal
import com.example.ui.components.IndonesianNumberVisualTransformation
import com.example.ui.theme.DangerRed
import com.example.ui.theme.DangerRedContainer
import com.example.ui.theme.PrimaryBlue
import com.example.ui.theme.PrimaryBlueContainer
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SlateBackground
import com.example.ui.theme.SlateBorder
import com.example.ui.theme.SlateTextPrimary
import com.example.ui.theme.SlateTextSecondary
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.SuccessGreenContainer
import com.example.ui.theme.WarningAmber
import com.example.util.Formatters

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DirectPaymentSection(
    effectiveTotal: Long,
    paymentMethod: String,
    paidAmountText: String,
    changeAmount: Long,
    autoPrintReceipt: Boolean,
    onSelectPaymentMethod: (String) -> Unit,
    onPaidAmountChange: (String) -> Unit,
    onAutoPrintChange: (Boolean) -> Unit
) {
    Text("Pilih Metode Bayar", style = MaterialTheme.typography.titleSmall)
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
                    "checkout_payment_${methodKey.lowercase().replace("-", "_")}"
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
        value = paidAmountText,
        onValueChange = { onPaidAmountChange(it.filter { ch -> ch.isDigit() }) },
        label = { Text("Uang Diterima (Rp)") },
        prefix = { Text("Rp ") },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        visualTransformation = IndonesianNumberVisualTransformation,
        singleLine = true,
        modifier = Modifier.fillMaxWidth().testTag("checkout_paid_input"),
        shape = RoundedCornerShape(12.dp)
    )

    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        OutlinedButton(
            onClick = { onPaidAmountChange(effectiveTotal.toString()) },
            modifier = Modifier.testTag("checkout_uang_pas_button")
        ) {
            Text("Uang Pas")
        }
        QUICK_CASH_NOMINALS.forEach { nominal ->
            OutlinedButton(
                onClick = { onPaidAmountChange(addQuickCashNominal(paidAmountText, nominal)) },
                modifier = Modifier.testTag("checkout_nominal_$nominal")
            ) {
                Text("+${Formatters.rupiah(nominal)}")
            }
        }
    }

    val paidVal = paidAmountText.toLongOrNull() ?: 0L
    val isCashShort = paymentMethod == "Tunai" && paidVal > 0L && paidVal < effectiveTotal
    val isCashEnough = paymentMethod != "Tunai" || paidVal >= effectiveTotal
    val changeBg = when {
        isCashShort -> com.example.ui.theme.DangerRedContainer
        isCashEnough && (paidVal > 0L || paymentMethod != "Tunai") -> SuccessGreenContainer
        else -> SlateBackground
    }
    val changeFg = when {
        isCashShort -> DangerRed
        isCashEnough && (paidVal > 0L || paymentMethod != "Tunai") -> SuccessGreen
        else -> SlateTextSecondary
    }
    Surface(
        color = changeBg,
        border = BorderStroke(1.5.dp, changeFg.copy(alpha = 0.7f)),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth().testTag("checkout_change_card")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (isCashShort) "KURANG BAYAR" else "KEMBALIAN",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = changeFg
            )
            Text(
                text = if (isCashShort) {
                    Formatters.rupiah((effectiveTotal - paidVal).coerceAtLeast(0L))
                } else {
                    Formatters.rupiah(changeAmount)
                },
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.ExtraBold,
                color = changeFg
            )
        }
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("Cetak Struk Otomatis", style = MaterialTheme.typography.bodyMedium)
        Switch(checked = autoPrintReceipt, onCheckedChange = onAutoPrintChange)
    }
}

@Composable
internal fun ActiveNonCashQrPreviewCard() {
    val context = LocalContext.current
    val config = remember(context) { LocalPosExtrasStore.getPaymentQrConfig(context) }
    var isQrisExpanded by remember(config.showQrisOnCheckout) {
        mutableStateOf(config.showQrisOnCheckout)
    }
    val qrisBitmap = remember(config.qrisImagePath) {
        if (config.qrisEnabled && config.qrisImagePath.isNotBlank()) {
            runCatching { BitmapFactory.decodeFile(config.qrisImagePath) }.getOrNull()
        } else null
    }
    val activeBanks = remember(config.bankAccounts) {
        config.bankAccounts.filter { it.isActive }
    }

    Surface(
        color = PrimaryBlueContainer.copy(alpha = 0.45f),
        border = BorderStroke(1.dp, PrimaryBlue.copy(alpha = 0.35f)),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("checkout_noncash_qr_preview_card")
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "Non-Tunai (QRIS / Transfer Bank) khusus untuk transaksi barang, jasa, atau reservasi fisik toko.",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = PrimaryBlue
            )

            if (config.qrisEnabled) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isQrisExpanded) config.qrisLabel else "QRIS disembunyikan",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = SlateTextPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedButton(
                        onClick = { isQrisExpanded = !isQrisExpanded },
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.testTag("checkout_toggle_qris_visibility_btn")
                    ) {
                        Text(
                            text = if (isQrisExpanded) "Sembunyikan QRIS" else "Tampilkan QRIS",
                            style = MaterialTheme.typography.labelMedium,
                            color = PrimaryBlue
                        )
                    }
                }
            }

            AnimatedVisibility(visible = config.qrisEnabled && isQrisExpanded) {
                if (qrisBitmap != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            color = PureWhite,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, SlateBorder)
                        ) {
                            Image(
                                bitmap = qrisBitmap.asImageBitmap(),
                                contentDescription = "QRIS Aktif Toko",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .size(116.dp)
                                    .padding(6.dp)
                            )
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = config.qrisLabel,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = SlateTextPrimary
                            )
                            if (config.qrisFeeValue > 0L) {
                                val feeLabel = if (config.qrisFeeType == "PERCENT") {
                                    "${config.qrisFeeValue}%"
                                } else {
                                    Formatters.rupiah(config.qrisFeeValue)
                                }
                                Text(
                                    text = "Biaya admin: $feeLabel",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = WarningAmber
                                )
                            }
                            Text(
                                text = config.qrisInstructions,
                                style = MaterialTheme.typography.bodySmall,
                                color = SlateTextSecondary
                            )
                        }
                    }
                } else {
                    Text(
                        text = "Gambar QRIS belum diunggah. Atur di menu Tambahan → QR Code Pembayaran (QRIS & Bank).",
                        style = MaterialTheme.typography.bodySmall,
                        color = SlateTextSecondary
                    )
                }
            }

            if (activeBanks.isNotEmpty()) {
                HorizontalDivider(color = SlateBorder.copy(alpha = 0.7f))
                Text(
                    text = "Rekening Transfer Aktif:",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = SlateTextPrimary
                )
                activeBanks.forEach { bank ->
                    Text(
                        text = "• ${bank.bankName} ${bank.accountNumber} a.n. ${bank.accountHolder}",
                        style = MaterialTheme.typography.bodySmall,
                        color = SlateTextPrimary
                    )
                }
            }
        }
    }
}
