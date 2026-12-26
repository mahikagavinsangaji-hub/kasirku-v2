package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.remote.OpnameDraftEntry
import com.example.domain.model.Product
import com.example.domain.model.StockOpnameRecord
import com.example.ui.components.CameraBarcodeScannerDialog
import com.example.ui.components.EconomicHeaderCell
import com.example.ui.components.EconomicNumericCell
import com.example.ui.components.EconomicTableCard
import com.example.ui.components.EconomicTableDataRow
import com.example.ui.components.EconomicTableFooterRow
import com.example.ui.components.EconomicTableHeaderRow
import com.example.ui.theme.DangerRed
import com.example.ui.theme.PrimaryBlue
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SlateBorder
import com.example.ui.theme.SlateTextMuted
import com.example.ui.theme.SlateTextPrimary
import com.example.ui.theme.SlateTextSecondary
import com.example.ui.theme.SuccessGreen
import com.example.util.Formatters

@Composable
internal fun WarehouseOpnameTab(
    products: List<Product>,
    opnames: List<StockOpnameRecord>,
    onSubmitOpname: (entries: List<OpnameDraftEntry>, catatanUmum: String, onDone: () -> Unit) -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var catatanUmum by remember { mutableStateOf("") }
    var showScanner by remember { mutableStateOf(false) }
    val physicalCounts = remember { mutableStateMapOf<String, String>() }

    val opnameProducts = remember(products) {
        products.filter { !it.isUnlimitedStock }
    }

    val filteredProducts = remember(opnameProducts, searchQuery) {
        if (searchQuery.isBlank()) opnameProducts
        else opnameProducts.filter {
            it.namaProduk.contains(searchQuery, true) ||
                it.kodeBarcode.contains(searchQuery, true) ||
                it.kategori.contains(searchQuery, true)
        }
    }

    val entries = remember(opnameProducts, physicalCounts.toMap()) {
        opnameProducts.mapNotNull { prod ->
            val raw = physicalCounts[prod.id] ?: return@mapNotNull null
            val fisik = raw.toIntOrNull() ?: return@mapNotNull null
            OpnameDraftEntry(product = prod, stokFisik = fisik)
        }
    }
    val totalSelisihNilai = remember(entries) {
        entries.sumOf { (it.stokFisik - it.product.stok) * it.product.hargaBeli }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = PureWhite),
                border = BorderStroke(1.dp, SlateBorder)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.FactCheck, contentDescription = null, tint = PrimaryBlue)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Stock Opname Fisik",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text("Cari SKU / barcode...") },
                            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp)
                        )
                        OutlinedButton(
                            onClick = { showScanner = true },
                            modifier = Modifier.height(54.dp),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.QrCodeScanner, contentDescription = "Scan Barcode Opname")
                        }
                    }

                    OutlinedTextField(
                        value = catatanUmum,
                        onValueChange = { catatanUmum = it },
                        label = { Text("Catatan Sesi Opname (Opsional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${Formatters.number(entries.size)} SKU diisi • Selisih nilai: ${Formatters.rupiah(totalSelisihNilai)}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = if (totalSelisihNilai < 0) DangerRed else PrimaryBlue
                        )
                        Button(
                            onClick = {
                                onSubmitOpname(entries, catatanUmum) {
                                    physicalCounts.clear()
                                    catatanUmum = ""
                                }
                            },
                            enabled = entries.isNotEmpty(),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.testTag("warehouse_opname_submit_button")
                        ) {
                            Text("Simpan Opname")
                        }
                    }
                }
            }
        }

        items(filteredProducts, key = { "op_${it.id}" }) { prod ->
            val rawInput = physicalCounts[prod.id].orEmpty()
            val fisikInt = rawInput.toIntOrNull()
            val diff = fisikInt?.minus(prod.stok)

            Card(
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = PureWhite),
                border = BorderStroke(1.dp, SlateBorder)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(prod.namaProduk, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text(
                            text = "Sistem: ${Formatters.number(prod.stok)} ${prod.satuan} • HPP ${Formatters.rupiah(prod.hargaBeli)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = SlateTextSecondary
                        )
                        if (diff != null) {
                            val diffColor = when {
                                diff == 0 -> SuccessGreen
                                diff > 0 -> PrimaryBlue
                                else -> DangerRed
                            }
                            Text(
                                text = "Selisih: ${Formatters.signedNumber(diff)} (${Formatters.rupiah(diff * prod.hargaBeli)})",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = diffColor
                            )
                        }
                    }

                    OutlinedTextField(
                        value = rawInput,
                        onValueChange = { physicalCounts[prod.id] = it.filter { ch -> ch.isDigit() } },
                        label = { Text("Fisik") },
                        placeholder = { Text(Formatters.number(prod.stok)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.width(96.dp),
                        shape = RoundedCornerShape(10.dp)
                    )
                }
            }
        }

        if (opnames.isNotEmpty()) {
            item {
                val recentOpnames = opnames.take(30)
                val totalVariance = recentOpnames.sumOf { it.selisih }
                val totalVarianceVal = recentOpnames.sumOf { it.nilaiSelisih }
                Spacer(Modifier.height(6.dp))
                EconomicTableCard(
                    title = "Tabel Riwayat Stock Opname",
                    subtitle = "${Formatters.number(recentOpnames.size)} catatan audit stok terbaru • Mata uang IDR",
                    scrollableHorizontally = true,
                    minScrollTableWidth = 560.dp,
                    modifier = Modifier.testTag("warehouse_opname_table")
                ) {
                    EconomicTableHeaderRow {
                        EconomicHeaderCell("Tanggal & Produk", modifier = Modifier.weight(2.0f))
                        EconomicHeaderCell("Petugas", modifier = Modifier.weight(0.9f))
                        EconomicHeaderCell("Sis", modifier = Modifier.weight(0.55f), align = TextAlign.End)
                        EconomicHeaderCell("Fisik", modifier = Modifier.weight(0.55f), align = TextAlign.End)
                        EconomicHeaderCell("Selisih", modifier = Modifier.weight(0.65f), align = TextAlign.End)
                        EconomicHeaderCell("Nilai (Rp)", modifier = Modifier.weight(1.25f), align = TextAlign.End)
                    }
                    recentOpnames.forEachIndexed { idx, rec ->
                        val sign = Formatters.signedNumber(rec.selisih)
                        val selisihColor = when {
                            rec.selisih == 0 -> SuccessGreen
                            rec.selisih > 0 -> PrimaryBlue
                            else -> DangerRed
                        }
                        EconomicTableDataRow(index = idx) {
                            Column(modifier = Modifier.weight(2.0f)) {
                                Text(
                                    text = rec.namaProduk,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = SlateTextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${rec.tanggal} ${rec.waktu}" + if (rec.catatan.isNotBlank()) " • ${rec.catatan}" else "",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SlateTextMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                text = rec.petugas.ifBlank { "-" },
                                style = MaterialTheme.typography.labelSmall,
                                color = SlateTextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(0.9f)
                            )
                            EconomicNumericCell(Formatters.number(rec.stokSistem), modifier = Modifier.weight(0.55f))
                            EconomicNumericCell(Formatters.number(rec.stokFisik), modifier = Modifier.weight(0.55f))
                            EconomicNumericCell(
                                text = sign,
                                color = selisihColor,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(0.65f)
                            )
                            EconomicNumericCell(
                                text = Formatters.rupiah(rec.nilaiSelisih),
                                color = if (rec.nilaiSelisih < 0L) DangerRed else SlateTextPrimary,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1.25f)
                            )
                        }
                    }
                    EconomicTableFooterRow {
                        Text(
                            text = "TOTAL SELISIH (${Formatters.number(recentOpnames.size)} ENTRI)",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = SlateTextPrimary,
                            modifier = Modifier.weight(4.0f)
                        )
                        EconomicNumericCell(
                            text = Formatters.signedNumber(totalVariance),
                            color = if (totalVariance >= 0) PrimaryBlue else DangerRed,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(0.65f)
                        )
                        EconomicNumericCell(
                            text = Formatters.rupiah(totalVarianceVal),
                            color = if (totalVarianceVal >= 0L) SuccessGreen else DangerRed,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1.25f)
                        )
                    }
                }
            }
        }
    }

    if (showScanner) {
        CameraBarcodeScannerDialog(
            onDismiss = { showScanner = false },
            onCodeDetected = { code ->
                showScanner = false
                searchQuery = code
            }
        )
    }
}
