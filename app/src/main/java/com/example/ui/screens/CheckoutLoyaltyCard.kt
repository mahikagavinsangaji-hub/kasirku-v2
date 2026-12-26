package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocalOffer
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.domain.model.Customer
import com.example.domain.model.LoyaltyCalculator
import com.example.domain.model.LoyaltyConfig
import com.example.domain.model.MemberTier
import com.example.domain.model.PaymentOrderMode
import com.example.domain.model.PromoVoucher
import com.example.domain.model.VoucherValidationResult
import com.example.ui.theme.DangerRed
import com.example.ui.theme.PrimaryBlue
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SlateBorder
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.SuccessGreenContainer
import com.example.util.Formatters

@Composable
internal fun CheckoutLoyaltyCard(
    selectedMode: PaymentOrderMode,
    promoVouchers: List<PromoVoucher>,
    todayIso: String,
    loyaltyConfig: LoyaltyConfig,
    existingMatchedCustomer: Customer?,
    memberTier: MemberTier,
    rawOrderSubtotal: Long,
    afterTier: Long,
    afterVoucher: Long,
    canSettleDirectly: Boolean,
    useMemberTierDiscount: Boolean,
    voucherInput: String,
    appliedVoucherCode: String,
    voucherFeedback: String,
    appliedVoucherValidation: VoucherValidationResult,
    pointsToRedeemText: String,
    useCreditBalance: Boolean,
    onUseMemberTierDiscountChange: (Boolean) -> Unit,
    onVoucherInputChange: (String) -> Unit,
    onAppliedVoucherChange: (code: String, input: String, feedback: String) -> Unit,
    onVoucherFeedbackChange: (String) -> Unit,
    onPointsToRedeemChange: (String) -> Unit,
    onUseCreditBalanceChange: (Boolean) -> Unit
) {
    val activeVouchers = remember(promoVouchers, todayIso) {
        promoVouchers.filter { v ->
            v.active && !v.isExhausted() &&
                (v.expiryDate.isBlank() || v.expiryDate.take(10) >= todayIso.take(10))
        }
    }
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
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.LocalOffer, contentDescription = null, tint = PrimaryBlue, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Member, Voucher & Poin Loyalty", style = MaterialTheme.typography.titleSmall)
            }

            if (selectedMode != PaymentOrderMode.HARGA_KHUSUS) {
                val tierPct = LoyaltyCalculator.discountPercentForTier(memberTier, loyaltyConfig)
                if (existingMatchedCustomer != null && loyaltyConfig.enabled && tierPct > 0) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "Diskon Member ${memberTier.label} (${Formatters.percent(tierPct.toDouble())})",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                "Otomatis hemat ${Formatters.rupiah(LoyaltyCalculator.computeMemberTierDiscount(rawOrderSubtotal, memberTier, loyaltyConfig))}",
                                style = MaterialTheme.typography.labelSmall,
                                color = SuccessGreen
                            )
                        }
                        Switch(
                            checked = useMemberTierDiscount,
                            onCheckedChange = onUseMemberTierDiscountChange,
                            modifier = Modifier.testTag("checkout_member_discount_switch")
                        )
                    }
                    HorizontalDivider(color = SlateBorder)
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = voucherInput,
                        onValueChange = {
                            onVoucherInputChange(it.uppercase())
                            onVoucherFeedbackChange("")
                        },
                        label = { Text("Kode Promo / Voucher") },
                        placeholder = { Text("Misal: HEMAT10") },
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("checkout_voucher_input"),
                        shape = RoundedCornerShape(12.dp)
                    )
                    if (appliedVoucherCode.isNotBlank() && appliedVoucherCode == voucherInput.trim().uppercase()) {
                        OutlinedButton(
                            onClick = { onAppliedVoucherChange("", "", "") },
                            modifier = Modifier.height(52.dp).testTag("checkout_voucher_clear_button"),
                            shape = RoundedCornerShape(12.dp)
                        ) { Text("Hapus") }
                    } else {
                        Button(
                            onClick = {
                                val code = voucherInput.trim().uppercase()
                                val found = promoVouchers.firstOrNull { it.normalizedCode == code }
                                if (found == null) {
                                    onVoucherFeedbackChange("Kode '$code' tidak ditemukan.")
                                } else {
                                    val res = LoyaltyCalculator.validateAndComputeVoucher(found, afterTier, memberTier, todayIso)
                                    if (res.valid) {
                                        onAppliedVoucherChange(
                                            found.normalizedCode,
                                            found.normalizedCode,
                                            "Voucher aktif: hemat ${Formatters.rupiah(res.discountAmount)}"
                                        )
                                    } else {
                                        onVoucherFeedbackChange(res.errorMessage)
                                    }
                                }
                            },
                            enabled = voucherInput.isNotBlank(),
                            modifier = Modifier.height(52.dp).testTag("checkout_voucher_apply_button"),
                            shape = RoundedCornerShape(12.dp)
                        ) { Text("Pakai") }
                    }
                }

                if (activeVouchers.isNotEmpty()) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(activeVouchers, key = { it.id }) { v ->
                            val isSelected = appliedVoucherCode == v.normalizedCode
                            val benefitLabel = if (v.discountType == PromoVoucher.TYPE_NOMINAL) {
                                Formatters.rupiah(v.discountValue)
                            } else Formatters.percent(v.discountValue.toDouble())
                            FilterChip(
                                selected = isSelected,
                                onClick = {
                                    if (isSelected) {
                                        onAppliedVoucherChange("", "", "")
                                    } else {
                                        onVoucherInputChange(v.normalizedCode)
                                        val res = LoyaltyCalculator.validateAndComputeVoucher(v, afterTier, memberTier, todayIso)
                                        if (res.valid) {
                                            onAppliedVoucherChange(
                                                v.normalizedCode,
                                                v.normalizedCode,
                                                "Voucher aktif: hemat ${Formatters.rupiah(res.discountAmount)}"
                                            )
                                        } else {
                                            onVoucherFeedbackChange(res.errorMessage)
                                        }
                                    }
                                },
                                label = { Text("${v.normalizedCode} ($benefitLabel)") },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = SuccessGreenContainer,
                                    selectedLabelColor = SuccessGreen
                                )
                            )
                        }
                    }
                }

                val displayedFeedback = when {
                    appliedVoucherCode.isNotBlank() && !appliedVoucherValidation.valid && appliedVoucherValidation.errorMessage.isNotBlank() ->
                        appliedVoucherValidation.errorMessage
                    voucherFeedback.isNotBlank() -> voucherFeedback
                    else -> ""
                }
                if (displayedFeedback.isNotBlank()) {
                    Text(
                        text = displayedFeedback,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (appliedVoucherValidation.valid) SuccessGreen else DangerRed
                    )
                }

                if (existingMatchedCustomer != null && loyaltyConfig.enabled && existingMatchedCustomer.loyaltyPoints > 0) {
                    HorizontalDivider(color = SlateBorder)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = pointsToRedeemText,
                            onValueChange = { onPointsToRedeemChange(it.filter { ch -> ch.isDigit() }) },
                            label = { Text("Tukar Poin (Tersedia: ${Formatters.number(existingMatchedCustomer.loyaltyPoints)})") },
                            supportingText = {
                                Text("1 poin = ${Formatters.rupiah(loyaltyConfig.redeemValuePerPointRp)}")
                            },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("checkout_redeem_points_input"),
                            shape = RoundedCornerShape(12.dp)
                        )
                        OutlinedButton(
                            onClick = {
                                val (maxPts, _) = LoyaltyCalculator.computePointRedemption(
                                    requestedPoints = existingMatchedCustomer.loyaltyPoints,
                                    availablePoints = existingMatchedCustomer.loyaltyPoints,
                                    maxDiscountableRp = afterVoucher,
                                    config = loyaltyConfig
                                )
                                onPointsToRedeemChange(if (maxPts > 0) maxPts.toString() else "")
                            },
                            modifier = Modifier.height(48.dp).testTag("checkout_redeem_max_points_button"),
                            shape = RoundedCornerShape(12.dp)
                        ) { Text("Maks") }
                    }
                }
            }

            if (existingMatchedCustomer != null && existingMatchedCustomer.creditBalance > 0L && canSettleDirectly) {
                HorizontalDivider(color = SlateBorder)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "Gunakan Saldo Kredit Pelanggan",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            "Tersedia ${Formatters.rupiah(existingMatchedCustomer.creditBalance)} (dari retur sebelumnya)",
                            style = MaterialTheme.typography.labelSmall,
                            color = PrimaryBlue
                        )
                    }
                    Switch(
                        checked = useCreditBalance,
                        onCheckedChange = onUseCreditBalanceChange,
                        modifier = Modifier.testTag("checkout_use_credit_switch")
                    )
                }
            }
        }
    }
}
