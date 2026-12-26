package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.model.Supplier
import com.example.ui.theme.PrimaryBlue
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SlateBackground
import com.example.ui.viewmodel.KasirViewModel
import com.example.util.Formatters
import com.example.util.PdfExporter
import com.example.util.ReportExcelCodec

internal enum class WarehouseTab(val label: String) {
    RINGKASAN("Ringkasan"),
    BARANG_MASUK("Barang Masuk"),
    STOK_KELUAR("Stok Keluar"),
    STOCK_OPNAME("Stock Opname"),
    SUPPLIER("Supplier"),
    KARTU_STOK("Kartu Stok")
}

internal val OUTBOUND_REASONS = listOf(
    "Rusak / Cacat",
    "Kedaluwarsa",
    "Hilang / Susut",
    "Pemakaian Internal",
    "Retur Supplier",
    "Koreksi Stok"
)

@Composable
fun WarehouseScreen(viewModel: KasirViewModel) {
    val context = LocalContext.current
    val products by viewModel.products.collectAsStateWithLifecycle()
    val suppliers by viewModel.suppliers.collectAsStateWithLifecycle()
    val movements by viewModel.stockMovements.collectAsStateWithLifecycle()
    val opnames by viewModel.stockOpnames.collectAsStateWithLifecycle()
    val summary by viewModel.warehouseSummary.collectAsStateWithLifecycle()
    val storeSettings by viewModel.storeSettings.collectAsStateWithLifecycle()
    val currentUser by viewModel.currentUser.collectAsStateWithLifecycle()
    val users by viewModel.users.collectAsStateWithLifecycle()
    val ownerAccountName = remember(currentUser, users) {
        (currentUser?.takeIf { it.isOwner } ?: users.firstOrNull { it.isOwner })?.nama.orEmpty()
    }
    val preparedByName = currentUser?.nama.orEmpty()

    var activeTab by remember { mutableStateOf(WarehouseTab.RINGKASAN) }
    var preselectedInboundProductId by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(SlateBackground)
            .navigationBarsPadding()
    ) {
        Surface(color = PureWhite, shadowElevation = 2.dp) {
            ScrollableTabRow(
                selectedTabIndex = WarehouseTab.entries.indexOf(activeTab),
                containerColor = PureWhite,
                contentColor = PrimaryBlue,
                edgePadding = 12.dp
            ) {
                WarehouseTab.entries.forEach { tab ->
                    Tab(
                        selected = activeTab == tab,
                        onClick = { activeTab = tab },
                        text = {
                            Text(
                                text = tab.label,
                                fontWeight = if (activeTab == tab) FontWeight.Bold else FontWeight.Normal,
                                maxLines = 1
                            )
                        },
                        modifier = Modifier.testTag("warehouse_tab_${tab.name.lowercase()}")
                    )
                }
            }
        }

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            when (activeTab) {
                WarehouseTab.RINGKASAN -> WarehouseOverviewTab(
                    viewModel = viewModel,
                    storeName = storeSettings.namaWarung,
                    summary = summary,
                    products = products,
                    onQuickRestock = { prod ->
                        preselectedInboundProductId = prod.id
                        activeTab = WarehouseTab.BARANG_MASUK
                    },
                    onExportPdf = {
                        val file = PdfExporter.exportWarehouseReportPdf(
                            context = context,
                            storeName = storeSettings.namaWarung,
                            summary = summary,
                            products = products,
                            movements = movements,
                            storeAddress = storeSettings.alamat,
                            storePhone = storeSettings.noTelepon,
                            preparedBy = preparedByName,
                            ownerName = ownerAccountName
                        )
                        PdfExporter.shareOrOpenFile(
                            context, file, "application/pdf", "Laporan Gudang PDF"
                        )
                    },
                    onPrintPdf = {
                        val docModel = ReportExcelCodec.buildWarehouseProductsDocument(
                            products = products,
                            storeName = storeSettings.namaWarung,
                            periodLabel = "Gudang (${Formatters.number(summary.totalSku)} SKU / ${Formatters.number(summary.totalUnit)} unit • ${Formatters.number(movements.size)} mutasi)"
                        )
                        PdfExporter.printEkonomProReport(
                            context = context,
                            document = docModel,
                            storeAddress = storeSettings.alamat,
                            storePhone = storeSettings.noTelepon,
                            preparedBy = preparedByName,
                            ownerName = ownerAccountName
                        ).onFailure { err ->
                            viewModel.emitMessage("Gagal mencetak laporan gudang: ${err.message ?: "kesalahan sistem"}")
                        }
                    }
                )

                WarehouseTab.BARANG_MASUK -> WarehouseInboundTab(
                    products = products,
                    suppliers = suppliers,
                    preselectedProductId = preselectedInboundProductId,
                    onConsumePreselected = { preselectedInboundProductId = null },
                    onSubmitInbound = { product, qty, hargaBeli, supplier, noRef, catatan, catatKas, metodeKas, onDone ->
                        viewModel.submitStockInbound(
                            product = product,
                            qtyMasuk = qty,
                            hargaBeliBaru = hargaBeli,
                            supplier = supplier,
                            noReferensi = noRef,
                            catatan = catatan,
                            catatKasKeluar = catatKas,
                            metodeKas = metodeKas,
                            onDone = onDone
                        )
                    }
                )

                WarehouseTab.STOK_KELUAR -> WarehouseOutboundTab(
                    products = products,
                    onSubmitOutbound = { product, qty, alasan, catatan, onDone ->
                        viewModel.submitStockOutbound(
                            product = product,
                            qtyKeluar = qty,
                            alasan = alasan,
                            catatan = catatan,
                            onDone = onDone
                        )
                    }
                )

                WarehouseTab.STOCK_OPNAME -> WarehouseOpnameTab(
                    products = products,
                    opnames = opnames,
                    onSubmitOpname = { entries, catatanUmum, onDone ->
                        viewModel.submitStockOpname(entries, catatanUmum, onDone)
                    }
                )

                WarehouseTab.SUPPLIER -> WarehouseSupplierTab(
                    suppliers = suppliers,
                    onSaveSupplier = { id, nama, kontak, telp, alamat, kategori, catatan, onDone ->
                        viewModel.saveSupplier(id, nama, kontak, telp, alamat, kategori, catatan, onDone)
                    },
                    onDeleteSupplier = { viewModel.deleteSupplier(it) }
                )

                WarehouseTab.KARTU_STOK -> WarehouseStockCardTab(movements = movements)
            }
        }
    }
}
