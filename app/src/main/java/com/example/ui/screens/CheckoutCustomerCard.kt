package com.example.ui.screens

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
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.BorderStroke
import com.example.domain.model.Customer
import com.example.domain.model.MemberTier
import com.example.domain.model.PaymentOrderMode
import com.example.ui.theme.OnBrandWhite
import com.example.ui.theme.PrimaryBlue
import com.example.ui.theme.PrimaryBlueContainer
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SlateBorder
import com.example.ui.theme.SlateTextPrimary
import com.example.ui.theme.SlateTextSecondary
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.SuccessGreenContainer
import com.example.ui.theme.WarningAmber
import com.example.ui.theme.WarningAmberContainer
import com.example.util.Formatters

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
internal fun CheckoutCustomerCard(
    selectedMode: PaymentOrderMode,
    customers: List<Customer>,
    matchingCustomers: List<Customer>,
    existingMatchedCustomer: Customer?,
    memberTier: MemberTier,
    customerName: String,
    customerPhone: String,
    customerNote: String,
    saveNewCustomer: Boolean,
    customerDropdownExpanded: Boolean,
    onCustomerDropdownExpandedChange: (Boolean) -> Unit,
    onCustomerNameChange: (String) -> Unit,
    onCustomerPhoneChange: (String) -> Unit,
    onCustomerNoteChange: (String) -> Unit,
    onSaveNewCustomerChange: (Boolean) -> Unit,
    onSelectCustomer: (Customer) -> Unit
) {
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
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Person, contentDescription = null, tint = PrimaryBlue, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Data Pelanggan", style = MaterialTheme.typography.titleSmall, color = SlateTextPrimary)
                }
                if (existingMatchedCustomer != null) {
                    Surface(
                        color = SuccessGreenContainer,
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.CheckCircle, contentDescription = null, tint = SuccessGreen, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = "Pelanggan Terdaftar",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = SuccessGreen
                            )
                        }
                    }
                }
            }

            ExposedDropdownMenuBox(
                expanded = customerDropdownExpanded && matchingCustomers.isNotEmpty(),
                onExpandedChange = onCustomerDropdownExpandedChange
            ) {
                OutlinedTextField(
                    value = customerName,
                    onValueChange = {
                        onCustomerNameChange(it)
                        onCustomerDropdownExpandedChange(true)
                    },
                    label = {
                        Text(
                            when (selectedMode) {
                                PaymentOrderMode.HUTANG -> "Nama Pelanggan (Penghutang)"
                                PaymentOrderMode.BUAT_PESANAN -> "Nama Pelanggan / Nomor Meja"
                                PaymentOrderMode.GABUNGKAN_PESANAN -> "Nama Pelanggan / Pesanan Gabungan"
                                PaymentOrderMode.HARGA_KHUSUS -> "Nama Keluarga / Sahabat"
                                PaymentOrderMode.BAYAR_LANGSUNG -> "Nama Pelanggan (Opsional / Ketik untuk cari)"
                            }
                        )
                    },
                    trailingIcon = {
                        if (customers.isNotEmpty()) {
                            ExposedDropdownMenuDefaults.TrailingIcon(
                                expanded = customerDropdownExpanded && matchingCustomers.isNotEmpty()
                            )
                        }
                    },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .menuAnchor(MenuAnchorType.PrimaryEditable, enabled = true)
                        .testTag("checkout_customer_input"),
                    shape = RoundedCornerShape(12.dp)
                )

                ExposedDropdownMenu(
                    expanded = customerDropdownExpanded && matchingCustomers.isNotEmpty(),
                    onDismissRequest = { onCustomerDropdownExpandedChange(false) }
                ) {
                    matchingCustomers.forEach { cust ->
                        DropdownMenuItem(
                            text = {
                                Column {
                                    Text(cust.nama, fontWeight = FontWeight.SemiBold)
                                    val sub = buildString {
                                        if (cust.noTelepon.isNotBlank()) append(cust.noTelepon)
                                        if (cust.totalTransaksi > 0) {
                                            if (isNotEmpty()) append(" • ")
                                            append("${Formatters.number(cust.totalTransaksi)} trx")
                                        }
                                    }
                                    if (sub.isNotBlank()) {
                                        Text(sub, style = MaterialTheme.typography.bodySmall, color = SlateTextSecondary)
                                    }
                                }
                            },
                            onClick = { onSelectCustomer(cust) }
                        )
                    }
                }
            }

            OutlinedTextField(
                value = customerPhone,
                onValueChange = { onCustomerPhoneChange(it.filter { ch -> ch.isDigit() || ch == '+' }) },
                label = { Text("No. WhatsApp Pelanggan (Opsional untuk kirim struk)") },
                placeholder = { Text("081234567890") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("checkout_wa_phone_input"),
                shape = RoundedCornerShape(12.dp)
            )

            OutlinedTextField(
                value = customerNote,
                onValueChange = onCustomerNoteChange,
                label = { Text("Keterangan Pelanggan / Pesanan (Opsional)") },
                placeholder = { Text("Misal: Meja 5 / Tanpa sambal / Antar jam 12") },
                maxLines = 2,
                modifier = Modifier.fillMaxWidth().testTag("checkout_customer_note_input"),
                shape = RoundedCornerShape(12.dp)
            )

            if (existingMatchedCustomer != null) {
                Surface(
                    color = PrimaryBlueContainer.copy(alpha = 0.45f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    FlowRow(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(color = PrimaryBlue, shape = RoundedCornerShape(6.dp)) {
                            Text(
                                text = "Member ${memberTier.label}",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = OnBrandWhite,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                        Surface(color = WarningAmberContainer, shape = RoundedCornerShape(6.dp)) {
                            Text(
                                text = "${Formatters.number(existingMatchedCustomer.loyaltyPoints)} Poin",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = WarningAmber,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                        if (existingMatchedCustomer.creditBalance > 0L) {
                            Surface(color = SuccessGreenContainer, shape = RoundedCornerShape(6.dp)) {
                                Text(
                                    text = "Saldo ${Formatters.rupiah(existingMatchedCustomer.creditBalance)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = SuccessGreen,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }
                }
            }

            if (existingMatchedCustomer == null && (customerName.isNotBlank() || customerPhone.isNotBlank())) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Simpan Pelanggan Baru?",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                        color = SlateTextSecondary
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = saveNewCustomer,
                            onClick = { onSaveNewCustomerChange(true) },
                            label = { Text("Ya") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = SuccessGreenContainer,
                                selectedLabelColor = SuccessGreen
                            ),
                            modifier = Modifier.testTag("checkout_save_customer_yes")
                        )
                        FilterChip(
                            selected = !saveNewCustomer,
                            onClick = { onSaveNewCustomerChange(false) },
                            label = { Text("Tidak") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = PrimaryBlueContainer,
                                selectedLabelColor = PrimaryBlue
                            ),
                            modifier = Modifier.testTag("checkout_save_customer_no")
                        )
                    }
                }
            }
        }
    }
}
