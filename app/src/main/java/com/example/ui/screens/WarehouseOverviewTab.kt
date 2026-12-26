package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.model.Product
import com.example.domain.model.WarehouseSummary
import com.example.ui.components.EconomicEmptyRow
import com.example.ui.components.EconomicHeaderCell
import com.example.ui.components.EconomicNumericCell
import com.example.ui.components.EconomicTableCard
import com.example.ui.components.EconomicTableDataRow
import com.example.ui.components.EconomicTableFooterRow
import com.example.ui.components.EconomicTableHeaderRow
import com.example.ui.components.ProductThumbnail
import com.example.ui.components.ReportExcelActionBar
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
import com.example.ui.theme.WarningAmber
import com.example.ui.viewmodel.KasirViewModel
import com.example.util.Formatters
import com.example.util.ReportExcelCodec
import com.example.util.ReportExcelType

@Composable
internal fun WarehouseOverviewTab(
    viewModel: KasirViewModel,
    storeName: String,
    summary: WarehouseSummary,
    products: List<Product>,
    onQuickRestock: (Product) -> Unit,
    onExportPdf: () -> Unit,
    onPrintPdf: () -> Unit = {}
) {
    var showCriticalStockDialog by remember { mutableStateOf(false) }
    val alertProducts = remember(products) {
        products.filter { !it.isUnlimitedStock && it.stok <= 5 }.sortedBy { it.stok }
    }
    val categoryBreakdowns = remember(products) {
        products.groupBy { it.kategori.ifBlank { "Umum" } }
            .map { (cat, list) ->
                val units = list.sumOf { it.stok.coerceAtLeast(0) }
                val valueModal = list.sumOf { it.hargaBeli * it.stok.coerceAtLeast(0) }
                Triple(cat, list.size to units, valueModal)
            }
            .sortedByDescending { it.third }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                WarehouseKpiCard(
                    label = "Total SKU & Unit",
                    value = "${Formatters.number(summary.totalSku)} SKU",
                    subvalue = "${Formatters.number(summary.totalUnit.toLong())} unit stok",
                    accentColor = PrimaryBlue,
                    modifier = Modifier.weight(1f)
                )
                WarehouseKpiCard(
                    label = "Stok Kritis (<= 5)",
                    value = "${Formatters.number(summary.outOfStockCount + summary.lowStockCount)} SKU",
                    subvalue = "${Formatters.number(summary.outOfStockCount)} habis • ${Formatters.number(summary.lowStockCount)} menipis",
                    accentColor = if (summary.outOfStockCount > 0) DangerRed else WarningAmber,
                    actionHint = "Ketuk untuk edit stok",
                    onClick = { showCriticalStockDialog = true },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("warehouse_critical_stock_card")
                )
            }
        }

        item {
            EconomicTableCard(
                title = "Valuasi Aset Gudang",
                subtitle = "Ikhtisar Nilai Modal HPP & Potensi Laba (Satuan: Rp)"
            ) {
                EconomicTableHeaderRow {
                    EconomicHeaderCell("Komponen Aset", Modifier.weight(0.60f))
                    EconomicHeaderCell("Nilai (Rp)", Modifier.weight(0.40f), TextAlign.End)
                }
                EconomicTableDataRow(index = 0) {
                    Text("Nilai Aset Modal (HPP)", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(0.60f))
                    EconomicNumericCell(Formatters.number(summary.totalAssetModal), Modifier.weight(0.40f), PrimaryBlue, FontWeight.SemiBold)
                }
                EconomicTableDataRow(index = 1) {
                    Text("Potensi Nilai Jual", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(0.60f))
                    EconomicNumericCell(Formatters.number(summary.totalAssetJual), Modifier.weight(0.40f), SlateTextPrimary)
                }
                EconomicTableFooterRow {
                    Text("ESTIMASI POTENSI LABA", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = PrimaryBlue, modifier = Modifier.weight(0.60f))
                    EconomicNumericCell(Formatters.number(summary.potentialProfit), Modifier.weight(0.40f), SuccessGreen, FontWeight.Bold)
                }
            }
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onExportPdf,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("warehouse_export_pdf_button"),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = DangerRed)
                    ) {
                        Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("PDF Formal Gudang", maxLines = 1)
                    }
                    androidx.compose.material3.OutlinedButton(
                        onClick = onPrintPdf,
                        modifier = Modifier
                            .weight(0.65f)
                            .height(48.dp)
                            .testTag("warehouse_print_pdf_button"),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, PrimaryBlue)
                    ) {
                        Icon(Icons.Default.Print, contentDescription = "Cetak Laporan Gudang", tint = PrimaryBlue, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Cetak", color = PrimaryBlue, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    }
                }
                ReportExcelActionBar(
                    reportType = ReportExcelType.GUDANG,
                    viewModel = viewModel,
                    onBuildExportRows = {
                        ReportExcelCodec.buildWarehouseProductsExportRows(
                            products = products,
                            storeName = storeName
                        )
                    }
                )
            }
        }

        item {
            EconomicTableCard(
                title = "Peringatan Stok Habis & Menipis (${Formatters.number(alertProducts.size)} SKU)",
                subtitle = "Ambang stok kritis <= 5 unit",
                scrollableHorizontally = true,
                minScrollTableWidth = 540.dp
            ) {
                EconomicTableHeaderRow {
                    EconomicHeaderCell("Nama Produk", Modifier.weight(0.36f))
                    EconomicHeaderCell("Kategori", Modifier.weight(0.24f))
                    EconomicHeaderCell("Sisa Stok", Modifier.weight(0.20f), TextAlign.End)
                    EconomicHeaderCell("Aksi", Modifier.weight(0.20f), TextAlign.End)
                }
                if (alertProducts.isEmpty()) {
                    EconomicEmptyRow("Semua produk memiliki stok aman (> 5 unit).")
                } else {
                    alertProducts.forEachIndexed { idx, prod ->
                        val isEmpty = prod.stok <= 0
                        EconomicTableDataRow(index = idx) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(0.36f)
                            ) {
                                ProductThumbnail(fotoUrl = prod.fotoUrl, name = prod.namaProduk, modifier = Modifier.size(32.dp))
                                Text(prod.namaProduk, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                            Text(prod.kategori.ifBlank { "-" }, style = MaterialTheme.typography.labelSmall, color = SlateTextSecondary, modifier = Modifier.weight(0.24f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            EconomicNumericCell(
                                text = "${Formatters.number(prod.stok)} ${prod.satuan}",
                                color = if (isEmpty) DangerRed else WarningAmber,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(0.20f)
                            )
                            Box(modifier = Modifier.weight(0.20f), contentAlignment = Alignment.CenterEnd) {
                                OutlinedButton(
                                    onClick = { onQuickRestock(prod) },
                                    shape = RoundedCornerShape(8.dp),
                                    border = BorderStroke(1.dp, PrimaryBlue),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                    modifier = Modifier.height(34.dp)
                                ) {
                                    Text("Restok", color = PrimaryBlue, style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                }
            }
        }

        if (categoryBreakdowns.isNotEmpty()) {
            item {
                val totalSkus = remember(categoryBreakdowns) { categoryBreakdowns.sumOf { it.second.first } }
                val totalUnits = remember(categoryBreakdowns) { categoryBreakdowns.sumOf { it.second.second } }
                val totalModalVal = remember(categoryBreakdowns) { categoryBreakdowns.sumOf { it.third } }
                EconomicTableCard(
                    title = "Tabel Valuasi Aset per Kategori",
                    subtitle = "Distribusi stok dan nilai modal gudang (Satuan: Rp)"
                ) {
                    EconomicTableHeaderRow {
                        EconomicHeaderCell("Kategori", Modifier.weight(0.34f))
                        EconomicHeaderCell("SKU", Modifier.weight(0.14f), TextAlign.End)
                        EconomicHeaderCell("Unit", Modifier.weight(0.20f), TextAlign.End)
                        EconomicHeaderCell("Modal (Rp)", Modifier.weight(0.32f), TextAlign.End)
                    }
                    categoryBreakdowns.forEachIndexed { idx, (cat, counts, assetModal) ->
                        EconomicTableDataRow(index = idx) {
                            Text(cat, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(0.34f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            EconomicNumericCell(Formatters.number(counts.first), Modifier.weight(0.14f))
                            EconomicNumericCell(Formatters.number(counts.second.toLong()), Modifier.weight(0.20f), SlateTextSecondary)
                            EconomicNumericCell(Formatters.number(assetModal), Modifier.weight(0.32f), PrimaryBlue, FontWeight.SemiBold)
                        }
                    }
                    EconomicTableFooterRow {
                        Text("TOTAL", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = PrimaryBlue, modifier = Modifier.weight(0.34f))
                        EconomicNumericCell(Formatters.number(totalSkus), Modifier.weight(0.14f), PrimaryBlue, FontWeight.Bold)
                        EconomicNumericCell(Formatters.number(totalUnits.toLong()), Modifier.weight(0.20f), PrimaryBlue, FontWeight.Bold)
                        EconomicNumericCell(Formatters.number(totalModalVal), Modifier.weight(0.32f), PrimaryBlue, FontWeight.Bold)
                    }
                }
            }
        }
    }

    if (showCriticalStockDialog) {
        CriticalStockDialog(
            alertProducts = alertProducts,
            onSaveInlineStock = { product, newStock, reason ->
                viewModel.adjustProductStockInline(product, newStock, reason)
            },
            onDismiss = { showCriticalStockDialog = false }
        )
    }
}

@Composable
internal fun WarehouseKpiCard(
    label: String,
    value: String,
    subvalue: String,
    accentColor: Color,
    modifier: Modifier = Modifier,
    actionHint: String? = null,
    onClick: (() -> Unit)? = null
) {
    val clickableMod = if (onClick != null) {
        modifier.clickable(onClick = onClick)
    } else {
        modifier
    }
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = PureWhite),
        border = BorderStroke(
            width = if (onClick != null) 1.2.dp else 1.dp,
            color = if (onClick != null) accentColor.copy(alpha = 0.45f) else SlateBorder
        ),
        modifier = clickableMod
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = SlateTextSecondary)
            Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = accentColor)
            Text(subvalue, style = MaterialTheme.typography.labelSmall, color = SlateTextMuted)
            if (!actionHint.isNullOrBlank()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.padding(top = 2.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Edit,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(12.dp)
                    )
                    Text(
                        text = actionHint,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = accentColor
                    )
                }
            }
        }
    }
}

@Composable
internal fun MetricRow(label: String, value: String, valueColor: Color) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = SlateTextSecondary)
        Text(value, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = valueColor)
    }
}

@Composable
internal fun CriticalStockDialog(
    alertProducts: List<Product>,
    onSaveInlineStock: (Product, Int, String) -> Unit,
    onDismiss: () -> Unit
) {
    var editingProduct by remember { mutableStateOf<Product?>(null) }
    var newStockText by remember { mutableStateOf("") }
    var reasonText by remember { mutableStateOf("") }
    val quickReasons = remember { listOf("Restok cepat", "Koreksi opname", "Barang rusak") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Default.Warning, contentDescription = null, tint = DangerRed)
                Text(
                    text = "Stok Kritis (${Formatters.number(alertProducts.size)} SKU)",
                    fontWeight = FontWeight.Bold,
                    color = SlateTextPrimary
                )
            }
        },
        text = {
            if (alertProducts.isEmpty()) {
                Text(
                    text = "Semua produk saat ini memiliki stok aman (> 5 unit).",
                    style = MaterialTheme.typography.bodyMedium,
                    color = SlateTextSecondary
                )
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Pilih produk untuk mengubah stok di tempat. Setiap perubahan tercatat di Log Aktivitas & Kartu Stok.",
                        style = MaterialTheme.typography.bodySmall,
                        color = SlateTextSecondary
                    )

                    alertProducts.forEach { prod ->
                        val isEditing = editingProduct?.id == prod.id
                        val isOut = prod.stok <= 0
                        Surface(
                            color = if (isEditing) PrimaryBlueContainer.copy(alpha = 0.25f) else SlateBackground,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(
                                width = if (isEditing) 1.2.dp else 1.dp,
                                color = if (isEditing) PrimaryBlue else SlateBorder
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("critical_stock_item_${prod.id}")
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        modifier = Modifier.weight(1f),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        ProductThumbnail(
                                            fotoUrl = prod.fotoUrl,
                                            name = prod.namaProduk,
                                            modifier = Modifier.size(36.dp)
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = prod.namaProduk,
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "Stok saat ini: ${Formatters.number(prod.stok)} ${prod.satuan}".trim(),
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = if (isOut) DangerRed else WarningAmber
                                            )
                                        }
                                    }

                                    if (!isEditing) {
                                        OutlinedButton(
                                            onClick = {
                                                editingProduct = prod
                                                newStockText = prod.stok.coerceAtLeast(0).toString()
                                                reasonText = ""
                                            },
                                            shape = RoundedCornerShape(8.dp),
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                            modifier = Modifier
                                                .heightIn(min = 48.dp)
                                                .testTag("critical_stock_edit_${prod.id}")
                                        ) {
                                            Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(14.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Edit", style = MaterialTheme.typography.labelSmall, maxLines = 1)
                                        }
                                    }
                                }

                                if (isEditing) {
                                    val parsedStock = newStockText.toIntOrNull()
                                    val canSave = parsedStock != null && parsedStock >= 0 && parsedStock != prod.stok && reasonText.trim().isNotBlank()

                                    OutlinedTextField(
                                        value = newStockText,
                                        onValueChange = { raw -> newStockText = raw.filter { it.isDigit() } },
                                        label = { Text("Stok Baru (${prod.satuan.ifBlank { "unit" }})") },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                        singleLine = true,
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("critical_stock_input_${prod.id}")
                                    )

                                    OutlinedTextField(
                                        value = reasonText,
                                        onValueChange = { reasonText = it },
                                        label = { Text("Alasan perubahan *") },
                                        singleLine = true,
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("critical_stock_reason_${prod.id}")
                                    )

                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        quickReasons.forEach { preset ->
                                            FilterChip(
                                                selected = reasonText == preset,
                                                onClick = { reasonText = preset },
                                                label = { Text(preset, style = MaterialTheme.typography.labelSmall, maxLines = 1) }
                                            )
                                        }
                                    }

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.End,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        TextButton(
                                            onClick = { editingProduct = null },
                                            modifier = Modifier.heightIn(min = 48.dp)
                                        ) {
                                            Text("Batal")
                                        }
                                        Spacer(Modifier.width(6.dp))
                                        Button(
                                            onClick = {
                                                if (parsedStock != null) {
                                                    onSaveInlineStock(prod, parsedStock, reasonText.trim())
                                                    editingProduct = null
                                                    newStockText = ""
                                                    reasonText = ""
                                                }
                                            },
                                            enabled = canSave,
                                            colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue),
                                            modifier = Modifier
                                                .heightIn(min = 48.dp)
                                                .testTag("critical_stock_save_${prod.id}")
                                        ) {
                                            Text("Simpan", maxLines = 1)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("Tutup", fontWeight = FontWeight.Bold)
            }
        }
    )
}
