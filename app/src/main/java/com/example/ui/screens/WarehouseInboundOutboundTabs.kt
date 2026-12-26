package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.domain.model.Product
import com.example.domain.model.Supplier
import com.example.ui.components.CameraBarcodeScannerDialog
import com.example.ui.theme.DangerRed
import com.example.ui.theme.DangerRedContainer
import com.example.ui.theme.PrimaryBlue
import com.example.ui.theme.PrimaryBlueContainer
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SlateBorder
import com.example.ui.theme.SlateTextPrimary
import com.example.ui.theme.SlateTextSecondary
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.WarningAmberContainer
import com.example.util.Formatters

@Composable
internal fun WarehouseInboundTab(
    products: List<Product>,
    suppliers: List<Supplier>,
    preselectedProductId: String?,
    onConsumePreselected: () -> Unit,
    onSubmitInbound: (
        product: Product,
        qty: Int,
        hargaBeliBaru: Long?,
        supplier: Supplier?,
        noReferensi: String,
        catatan: String,
        catatKasKeluar: Boolean,
        metodeKas: String,
        onDone: () -> Unit
    ) -> Unit
) {
    var selectedProductId by remember(products, preselectedProductId) {
        val initial = preselectedProductId?.takeIf { id -> products.any { it.id == id } }
            ?: products.firstOrNull()?.id
        if (preselectedProductId != null) onConsumePreselected()
        mutableStateOf(initial)
    }
    val selectedProduct = remember(products, selectedProductId) {
        products.firstOrNull { it.id == selectedProductId }
    }

    var selectedSupplierId by remember { mutableStateOf<String?>(null) }
    val selectedSupplier = remember(suppliers, selectedSupplierId) {
        suppliers.firstOrNull { it.id == selectedSupplierId }
    }

    var qtyText by remember { mutableStateOf("") }
    var hargaBeliText by remember(selectedProductId) {
        mutableStateOf(selectedProduct?.hargaBeli?.toString().orEmpty())
    }
    var noReferensi by remember { mutableStateOf("") }
    var catatan by remember { mutableStateOf("") }
    var catatKasKeluar by remember { mutableStateOf(true) }
    var metodeKas by remember { mutableStateOf("Tunai") }
    var showScanner by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = PureWhite),
            border = BorderStroke(1.dp, SlateBorder)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.ArrowDownward, contentDescription = null, tint = SuccessGreen)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Catat Barang Masuk (Restok)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }

                ProductSelectorField(
                    products = products,
                    selectedProduct = selectedProduct,
                    onSelect = {
                        selectedProductId = it.id
                        hargaBeliText = it.hargaBeli.toString()
                    },
                    onOpenScanner = { showScanner = true }
                )

                SupplierSelectorField(
                    suppliers = suppliers,
                    selectedSupplier = selectedSupplier,
                    onSelect = { selectedSupplierId = it?.id }
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = qtyText,
                        onValueChange = { qtyText = it.filter { c -> c.isDigit() } },
                        label = { Text("Qty Masuk *") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("warehouse_inbound_qty_input"),
                        shape = RoundedCornerShape(12.dp)
                    )
                    OutlinedTextField(
                        value = hargaBeliText,
                        onValueChange = { hargaBeliText = it.filter { c -> c.isDigit() } },
                        label = { Text("HPP / Harga Beli") },
                        prefix = { Text("Rp ") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier
                            .weight(1.2f)
                            .testTag("warehouse_inbound_hpp_input"),
                        shape = RoundedCornerShape(12.dp)
                    )
                }

                OutlinedTextField(
                    value = noReferensi,
                    onValueChange = { noReferensi = it },
                    label = { Text("No. Faktur / PO (Opsional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                )

                OutlinedTextField(
                    value = catatan,
                    onValueChange = { catatan = it },
                    label = { Text("Catatan Gudang") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                )

                HorizontalDivider(color = SlateBorder)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Catat sebagai Kas Keluar", style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = "Otomatis memotong saldo kas sebesar Qty x HPP",
                            style = MaterialTheme.typography.bodySmall,
                            color = SlateTextSecondary
                        )
                    }
                    Switch(checked = catatKasKeluar, onCheckedChange = { catatKasKeluar = it })
                }

                if (catatKasKeluar) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("Tunai", "Non-Tunai").forEach { m ->
                            FilterChip(
                                selected = metodeKas == m,
                                onClick = { metodeKas = m },
                                label = { Text(m) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = PrimaryBlueContainer,
                                    selectedLabelColor = PrimaryBlue
                                )
                            )
                        }
                    }
                }

                val qtyInt = qtyText.toIntOrNull() ?: 0
                val hppLong = hargaBeliText.toLongOrNull() ?: selectedProduct?.hargaBeli ?: 0L
                val isSelectedUnlimited = selectedProduct?.isUnlimitedStock == true
                if (isSelectedUnlimited) {
                    Surface(
                        color = WarningAmberContainer,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Produk ini menggunakan Stok Tak Terbatas sehingga tidak perlu pencatatan barang masuk.",
                            style = MaterialTheme.typography.bodySmall,
                            color = SlateTextPrimary,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                } else if (qtyInt > 0 && selectedProduct != null) {
                    Text(
                        text = "Total Nilai Pembelian: ${Formatters.rupiah(qtyInt * hppLong)} • Stok menjadi ${Formatters.number(selectedProduct.stok + qtyInt)} ${selectedProduct.satuan}",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = SuccessGreen
                    )
                }

                Button(
                    onClick = {
                        val prod = selectedProduct ?: return@Button
                        onSubmitInbound(
                            prod,
                            qtyInt,
                            hargaBeliText.toLongOrNull(),
                            selectedSupplier,
                            noReferensi,
                            catatan,
                            catatKasKeluar,
                            metodeKas
                        ) {
                            qtyText = ""
                            noReferensi = ""
                            catatan = ""
                        }
                    },
                    enabled = selectedProduct != null && !selectedProduct.isUnlimitedStock && qtyInt > 0,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("warehouse_inbound_submit_button"),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = SuccessGreen)
                ) {
                    Text("Simpan Barang Masuk", fontWeight = FontWeight.Bold)
                }
            }
        }
    }

    if (showScanner) {
        CameraBarcodeScannerDialog(
            onDismiss = { showScanner = false },
            onCodeDetected = { code ->
                showScanner = false
                val match = products.firstOrNull {
                    it.kodeBarcode.equals(code, true) || it.id.equals(code, true)
                }
                if (match != null) {
                    selectedProductId = match.id
                    hargaBeliText = match.hargaBeli.toString()
                }
            }
        )
    }
}

@Composable
internal fun WarehouseOutboundTab(
    products: List<Product>,
    onSubmitOutbound: (
        product: Product,
        qtyKeluar: Int,
        alasan: String,
        catatan: String,
        onDone: () -> Unit
    ) -> Unit
) {
    var selectedProductId by remember(products) { mutableStateOf(products.firstOrNull()?.id) }
    val selectedProduct = remember(products, selectedProductId) {
        products.firstOrNull { it.id == selectedProductId }
    }
    var selectedReason by remember { mutableStateOf(OUTBOUND_REASONS.first()) }
    var qtyText by remember { mutableStateOf("") }
    var catatan by remember { mutableStateOf("") }
    var showScanner by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = PureWhite),
            border = BorderStroke(1.dp, SlateBorder)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.ArrowUpward, contentDescription = null, tint = DangerRed)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Catat Stok Keluar / Koreksi",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }

                ProductSelectorField(
                    products = products,
                    selectedProduct = selectedProduct,
                    onSelect = { selectedProductId = it.id },
                    onOpenScanner = { showScanner = true }
                )

                Text("Alasan Pengeluaran Stok", style = MaterialTheme.typography.labelLarge, color = SlateTextSecondary)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OUTBOUND_REASONS.forEach { reason ->
                        FilterChip(
                            selected = selectedReason == reason,
                            onClick = { selectedReason = reason },
                            label = { Text(reason) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = DangerRedContainer,
                                selectedLabelColor = DangerRed
                            )
                        )
                    }
                }

                OutlinedTextField(
                    value = qtyText,
                    onValueChange = { qtyText = it.filter { c -> c.isDigit() } },
                    label = { Text("Jumlah Stok Keluar *") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("warehouse_outbound_qty_input"),
                    shape = RoundedCornerShape(12.dp)
                )

                OutlinedTextField(
                    value = catatan,
                    onValueChange = { catatan = it },
                    label = { Text("Catatan Detail (Opsional)") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                )

                val qtyInt = qtyText.toIntOrNull() ?: 0
                val isSelectedUnlimited = selectedProduct?.isUnlimitedStock == true
                if (isSelectedUnlimited) {
                    Surface(
                        color = WarningAmberContainer,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Produk ini menggunakan Stok Tak Terbatas sehingga stok keluar tidak dihitung.",
                            style = MaterialTheme.typography.bodySmall,
                            color = SlateTextPrimary,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                } else if (qtyInt > 0 && selectedProduct != null) {
                    val after = (selectedProduct.stok - qtyInt).coerceAtLeast(0)
                    Text(
                        text = "Stok setelah pengurangan: ${Formatters.number(after)} ${selectedProduct.satuan} (Sebelumnya ${Formatters.number(selectedProduct.stok)})",
                        style = MaterialTheme.typography.labelMedium,
                        color = DangerRed,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Button(
                    onClick = {
                        val prod = selectedProduct ?: return@Button
                        onSubmitOutbound(prod, qtyInt, selectedReason, catatan) {
                            qtyText = ""
                            catatan = ""
                        }
                    },
                    enabled = selectedProduct != null && !selectedProduct.isUnlimitedStock && qtyInt > 0,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("warehouse_outbound_submit_button"),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = DangerRed)
                ) {
                    Text("Simpan Stok Keluar", fontWeight = FontWeight.Bold)
                }
            }
        }
    }

    if (showScanner) {
        CameraBarcodeScannerDialog(
            onDismiss = { showScanner = false },
            onCodeDetected = { code ->
                showScanner = false
                products.firstOrNull {
                    it.kodeBarcode.equals(code, true) || it.id.equals(code, true)
                }?.let { selectedProductId = it.id }
            }
        )
    }
}
