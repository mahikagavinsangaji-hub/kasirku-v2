package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Inventory
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.model.Product
import com.example.domain.model.StockMovement
import com.example.domain.model.Supplier
import com.example.ui.components.EconomicEmptyRow
import com.example.ui.components.EconomicHeaderCell
import com.example.ui.components.EconomicNumericCell
import com.example.ui.components.EconomicTableCard
import com.example.ui.components.EconomicTableDataRow
import com.example.ui.components.EconomicTableFooterRow
import com.example.ui.components.EconomicTableHeaderRow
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
import com.example.util.Formatters

@Composable
internal fun WarehouseStockCardTab(movements: List<StockMovement>) {
    var query by remember { mutableStateOf("") }
    var typeFilter by remember { mutableStateOf("Semua") }
    val types = listOf("Semua", "MASUK", "KELUAR", "PENJUALAN", "OPNAME")

    val filtered = remember(movements, query, typeFilter) {
        movements.filter { m ->
            val matchType = typeFilter == "Semua" || m.jenis.equals(typeFilter, true)
            val matchQuery = query.isBlank() ||
                m.namaProduk.contains(query, true) ||
                m.catatan.contains(query, true) ||
                m.supplierNama.contains(query, true) ||
                m.noReferensi.contains(query, true)
            matchType && matchQuery
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Surface(color = PureWhite, shadowElevation = 1.dp) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Cari produk, supplier, ref, atau catatan...") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    types.forEach { t ->
                        FilterChip(
                            selected = typeFilter == t,
                            onClick = { typeFilter = t },
                            label = { Text(t) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = PrimaryBlueContainer,
                                selectedLabelColor = PrimaryBlue
                            )
                        )
                    }
                }
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                val totalNetQty = filtered.sumOf { it.qtyPerubahan }
                val totalMutasiNilai = filtered.sumOf { kotlin.math.abs(it.qtyPerubahan) * it.hargaSatuan }
                EconomicTableCard(
                    title = "Laporan Kartu Stok (Mutasi Persediaan)",
                    subtitle = "Filter: $typeFilter • ${Formatters.number(filtered.size)} baris • Format Standar Ekonomi",
                    scrollableHorizontally = true,
                    minScrollTableWidth = 640.dp,
                    modifier = Modifier.testTag("warehouse_stock_card_table")
                ) {
                    EconomicTableHeaderRow {
                        EconomicHeaderCell("Tanggal & Produk", modifier = Modifier.weight(2.0f))
                        EconomicHeaderCell("Jenis", modifier = Modifier.weight(0.75f), align = TextAlign.Center)
                        EconomicHeaderCell("Awal", modifier = Modifier.weight(0.55f), align = TextAlign.End)
                        EconomicHeaderCell("Mutasi", modifier = Modifier.weight(0.65f), align = TextAlign.End)
                        EconomicHeaderCell("Akhir", modifier = Modifier.weight(0.55f), align = TextAlign.End)
                        EconomicHeaderCell("Nilai (Rp)", modifier = Modifier.weight(1.2f), align = TextAlign.End)
                    }
                    if (filtered.isEmpty()) {
                        EconomicEmptyRow("Belum ada riwayat kartu stok untuk filter ini.")
                    } else {
                        filtered.forEachIndexed { idx, m ->
                            val isPositive = m.qtyPerubahan > 0
                            val badgeFg = when {
                                m.jenis.equals("MASUK", true) -> SuccessGreen
                                m.jenis.equals("OPNAME", true) -> PrimaryBlue
                                else -> DangerRed
                            }
                            val extra = listOfNotNull(
                                m.supplierNama.takeIf(String::isNotBlank)?.let { "Supp: $it" },
                                m.noReferensi.takeIf(String::isNotBlank)?.let { "Ref: $it" },
                                m.catatan.takeIf(String::isNotBlank)
                            ).joinToString(" • ")
                            val nilaiMutasi = kotlin.math.abs(m.qtyPerubahan) * m.hargaSatuan
                            EconomicTableDataRow(index = idx) {
                                Column(modifier = Modifier.weight(2.0f)) {
                                    Text(
                                        text = m.namaProduk,
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = SlateTextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${m.tanggal} ${m.waktu} • ${m.petugas}" + if (extra.isNotBlank()) " • $extra" else "",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = SlateTextMuted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text(
                                    text = m.jenis.uppercase(),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = badgeFg,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.weight(0.75f)
                                )
                                EconomicNumericCell(Formatters.number(m.stokSebelum), modifier = Modifier.weight(0.55f))
                                EconomicNumericCell(
                                    text = Formatters.signedNumber(m.qtyPerubahan),
                                    color = if (isPositive) SuccessGreen else DangerRed,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.weight(0.65f)
                                )
                                EconomicNumericCell(Formatters.number(m.stokSesudah), modifier = Modifier.weight(0.55f))
                                EconomicNumericCell(
                                    text = Formatters.rupiah(nilaiMutasi),
                                    color = SlateTextPrimary,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.weight(1.2f)
                                )
                            }
                        }
                        EconomicTableFooterRow {
                            Text(
                                text = "TOTAL MUTASI (${Formatters.number(filtered.size)} TRANSAKSI)",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = SlateTextPrimary,
                                modifier = Modifier.weight(3.3f)
                            )
                            EconomicNumericCell(
                                text = Formatters.signedNumber(totalNetQty),
                                color = if (totalNetQty >= 0) SuccessGreen else DangerRed,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(0.65f)
                            )
                            Text("", modifier = Modifier.weight(0.55f))
                            EconomicNumericCell(
                                text = Formatters.rupiah(totalMutasiNilai),
                                color = PrimaryBlue,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1.2f)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun ProductSelectorField(
    products: List<Product>,
    selectedProduct: Product?,
    onSelect: (Product) -> Unit,
    onOpenScanner: () -> Unit
) {
    var expanded by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(modifier = Modifier.weight(1f)) {
            Surface(
                color = SlateBackground,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, SlateBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(enabled = products.isNotEmpty()) { expanded = true }
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Produk", style = MaterialTheme.typography.labelSmall, color = SlateTextMuted)
                        Text(
                            text = selectedProduct?.let { "${it.namaProduk} (Stok: ${it.displayStock()})" }
                                ?: "Belum ada produk",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Icon(Icons.Default.Inventory, contentDescription = null, tint = PrimaryBlue)
                }
            }
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                products.forEach { prod ->
                    DropdownMenuItem(
                        text = { Text("${prod.namaProduk} (${prod.displayStock()})") },
                        onClick = {
                            onSelect(prod)
                            expanded = false
                        }
                    )
                }
            }
        }
        OutlinedButton(
            onClick = onOpenScanner,
            modifier = Modifier.height(54.dp),
            shape = RoundedCornerShape(12.dp)
        ) {
            Icon(Icons.Default.QrCodeScanner, contentDescription = "Scan Barcode Produk")
        }
    }
}

@Composable
internal fun SupplierSelectorField(
    suppliers: List<Supplier>,
    selectedSupplier: Supplier?,
    onSelect: (Supplier?) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier = Modifier.fillMaxWidth()) {
        Surface(
            color = SlateBackground,
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, SlateBorder),
            modifier = Modifier
                .fillMaxWidth()
                .clickable { expanded = true }
        ) {
            Row(
                modifier = Modifier.padding(12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Supplier (Opsional)", style = MaterialTheme.typography.labelSmall, color = SlateTextMuted)
                    Text(
                        text = selectedSupplier?.nama ?: "Tanpa Supplier / Pembelian Umum",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Icon(Icons.Default.LocalShipping, contentDescription = null, tint = SlateTextSecondary)
            }
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(
                text = { Text("Tanpa Supplier") },
                onClick = {
                    onSelect(null)
                    expanded = false
                }
            )
            suppliers.forEach { sup ->
                DropdownMenuItem(
                    text = { Text(sup.nama) },
                    onClick = {
                        onSelect(sup)
                        expanded = false
                    }
                )
            }
        }
    }
}
