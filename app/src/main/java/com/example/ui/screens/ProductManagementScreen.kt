package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.QrCode
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.LocalPosExtrasStore
import com.example.data.local.ProductVariantGroup
import com.example.domain.model.BusinessCategoryTemplate
import com.example.domain.model.BusinessTemplates
import com.example.domain.model.Product
import com.example.domain.model.ProductExpiryState
import com.example.domain.model.ScannerMode
import com.example.domain.model.computeExpiryDaysRemaining
import com.example.domain.model.resolveProductExpiryState
import com.example.ui.components.CameraBarcodeScannerDialog
import com.example.ui.components.ImageCropDialog
import com.example.ui.components.ProductThumbnail
import com.example.ui.components.ProductVariantEditorSection
import com.example.ui.components.ScannedProductNotFoundDialog
import com.example.ui.components.hardwareBarcodeScanner
import com.example.ui.components.playBarcodeFeedback
import com.example.ui.components.playBarcodeNotFoundFeedback
import com.example.ui.theme.DangerRed
import com.example.ui.theme.OnBrandWhite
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
import com.example.util.ExcelManager
import com.example.util.Formatters
import com.example.util.PdfExporter
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ProductManagementScreen(
    viewModel: KasirViewModel,
    readOnly: Boolean = false
) {
    val context = LocalContext.current
    val session by viewModel.sessionState.collectAsStateWithLifecycle()
    val products by viewModel.products.collectAsStateWithLifecycle()
    val scannerSettings by viewModel.scannerSettings.collectAsStateWithLifecycle()

    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("Semua") }
    var showCategoryFilter by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var editingProduct by remember { mutableStateOf<Product?>(null) }
    var deletingSingle by remember { mutableStateOf<Product?>(null) }
    var showBulkDeleteConfirm by remember { mutableStateOf(false) }
    var showManualForm by remember { mutableStateOf(false) }
    var prefillBarcodeForNew by remember { mutableStateOf<String?>(null) }
    var showBarcodeLookupScanner by remember { mutableStateOf(false) }
    var notFoundBarcodeToConfirm by remember { mutableStateOf<String?>(null) }
    var showTemplatePicker by remember { mutableStateOf(false) }
    var selectedTemplate by remember { mutableStateOf<BusinessCategoryTemplate?>(null) }
    var variantsVersion by remember { mutableStateOf(0) }
    val variantSyncScope = androidx.compose.runtime.rememberCoroutineScope()
    val allVariantsMap = remember(variantsVersion, products) {
        LocalPosExtrasStore.getAllProductVariants(context)
    }

    fun handleInputBarcodeScanned(rawCode: String) {
        val code = rawCode.trim()
        if (code.isBlank()) return
        val existing = products.firstOrNull {
            it.kodeBarcode.equals(code, ignoreCase = true) || it.id.equals(code, ignoreCase = true)
        }
        if (existing != null) {
            playBarcodeFeedback(context, scannerSettings)
            editingProduct = existing
            prefillBarcodeForNew = null
            showManualForm = true
        } else {
            playBarcodeNotFoundFeedback(context, scannerSettings)
            notFoundBarcodeToConfirm = code
        }
    }

    val existingCategories = remember(products) {
        products.map { it.kategori.trim() }
            .filter { it.isNotBlank() }
            .distinct()
            .sorted()
    }
    val filterCategories = remember(existingCategories) {
        listOf("Semua") + existingCategories
    }

    LaunchedEffect(products, filterCategories) {
        val existingIds = products.map { it.id }.toSet()
        if (selectedIds.any { it !in existingIds }) {
            selectedIds = selectedIds.intersect(existingIds)
        }
        if (selectedCategory != "Semua" && selectedCategory !in existingCategories) {
            selectedCategory = "Semua"
        }
    }

    val importExcelLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.importProductsFromExcelUri(uri)
        }
    }

    val filteredProducts = remember(products, searchQuery, selectedCategory) {
        products.filter { p ->
            val matchCat = selectedCategory == "Semua" || p.kategori.trim().equals(selectedCategory, ignoreCase = true)
            val matchQuery = searchQuery.isBlank() ||
                p.namaProduk.contains(searchQuery, true) ||
                p.kategori.contains(searchQuery, true) ||
                p.kodeBarcode.contains(searchQuery, true)
            matchCat && matchQuery
        }
    }

    val allFilteredIds = remember(filteredProducts) { filteredProducts.map { it.id }.toSet() }
    val isAllSelected = allFilteredIds.isNotEmpty() && allFilteredIds.all { it in selectedIds }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(SlateBackground)
            .hardwareBarcodeScanner(
                enabled = scannerSettings.mode != ScannerMode.CAMERA_ONLY && !showManualForm && !showBarcodeLookupScanner,
                autoSubmitEnterTab = scannerSettings.autoSubmitHid
            ) { scanned ->
                if (!readOnly) {
                    handleInputBarcodeScanned(scanned)
                } else {
                    searchQuery = scanned
                    playBarcodeFeedback(context, scannerSettings)
                }
            }
    ) {
        // Freeze Header
        Surface(color = PureWhite, shadowElevation = 2.dp) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (!readOnly) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .testTag("product_toolbar_single_row"),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = { showBarcodeLookupScanner = true },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("product_scan_lookup_button"),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, PrimaryBlue.copy(alpha = 0.55f))
                        ) {
                            Icon(Icons.Default.QrCodeScanner, contentDescription = "Scan Barcode Input Barang", tint = PrimaryBlue, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = "Scan",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = PrimaryBlue,
                                maxLines = 1,
                                softWrap = false
                            )
                        }

                        OutlinedButton(
                            onClick = {
                                importExcelLauncher.launch(
                                    arrayOf(
                                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                                        "text/csv",
                                        "text/comma-separated-values",
                                        "*/*"
                                    )
                                )
                            },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("product_import_excel_button"),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Default.UploadFile, contentDescription = "Impor Excel", modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = "Impor",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }

                        OutlinedButton(
                            onClick = {
                                val file = ExcelManager.createProductImportTemplateXlsx(context)
                                PdfExporter.shareOrOpenFile(
                                    context,
                                    file,
                                    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                                    "Download Template Produk Excel"
                                )
                            },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("product_download_template_button"),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Default.Download, contentDescription = "Unduh Template Excel", modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = "Template",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Cari produk, kategori, atau barcode...") },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("product_search_input"),
                        shape = RoundedCornerShape(12.dp)
                    )
                    val hasActiveCat = selectedCategory != "Semua"
                    OutlinedButton(
                        onClick = { showCategoryFilter = !showCategoryFilter },
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.2.dp, if (showCategoryFilter || hasActiveCat) PrimaryBlue else SlateBorder),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = if (showCategoryFilter || hasActiveCat) PrimaryBlueContainer else PureWhite,
                            contentColor = if (showCategoryFilter || hasActiveCat) PrimaryBlue else SlateTextPrimary
                        ),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                        modifier = Modifier
                            .heightIn(min = 50.dp)
                            .testTag("product_toggle_filter_button")
                    ) {
                        Icon(Icons.Default.FilterList, contentDescription = "Filter Kategori", modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = if (hasActiveCat) selectedCategory else "Filter",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                AnimatedVisibility(visible = showCategoryFilter) {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth().testTag("product_category_filter_row")
                    ) {
                        items(filterCategories, key = { it }) { cat ->
                            FilterChip(
                                selected = selectedCategory == cat,
                                onClick = { selectedCategory = cat },
                                label = { Text(cat) },
                                modifier = Modifier.testTag("product_filter_cat_$cat"),
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = PrimaryBlue,
                                    selectedLabelColor = OnBrandWhite
                                )
                            )
                        }
                    }
                }

                if (!readOnly) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .clickable(enabled = filteredProducts.isNotEmpty()) {
                                    selectedIds = if (isAllSelected) {
                                        selectedIds - allFilteredIds
                                    } else {
                                        selectedIds + allFilteredIds
                                    }
                                }
                                .testTag("product_select_all_row")
                        ) {
                            Checkbox(
                                checked = isAllSelected,
                                onCheckedChange = { checked ->
                                    selectedIds = if (checked) {
                                        selectedIds + allFilteredIds
                                    } else {
                                        selectedIds - allFilteredIds
                                    }
                                },
                                enabled = filteredProducts.isNotEmpty(),
                                modifier = Modifier.testTag("product_select_all_checkbox")
                            )
                            Text(
                                text = "Pilih Semua (${Formatters.number(filteredProducts.size)})",
                                style = MaterialTheme.typography.titleSmall,
                                color = SlateTextPrimary
                            )
                        }

                        if (selectedIds.isNotEmpty()) {
                            Button(
                                onClick = { showBulkDeleteConfirm = true },
                                colors = ButtonDefaults.buttonColors(containerColor = DangerRed),
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier.testTag("product_bulk_delete_button")
                            ) {
                                Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Hapus (${Formatters.number(selectedIds.size)})")
                            }
                        } else {
                            Text(
                                text = "${Formatters.number(products.size)} Produk",
                                style = MaterialTheme.typography.labelMedium,
                                color = PrimaryBlue,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }

        // Body: List of Products
        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (filteredProducts.isEmpty()) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = PureWhite),
                        border = BorderStroke(1.dp, SlateBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = if (readOnly) "Belum ada data produk di database."
                            else "Belum ada produk. Gunakan 'Template Produk' atau 'Tambah Manual' di bawah.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = SlateTextSecondary,
                            modifier = Modifier.padding(20.dp)
                        )
                    }
                }
            } else {
                itemsIndexed(filteredProducts, key = { _, p -> p.id }) { index, product ->
                    val isSelected = !readOnly && product.id in selectedIds
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = PureWhite),
                        border = BorderStroke(
                            width = if (isSelected) 2.dp else 1.dp,
                            color = if (isSelected) PrimaryBlue else SlateBorder
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(
                                if (!readOnly) {
                                    Modifier.clickable {
                                        selectedIds = if (isSelected) {
                                            selectedIds - product.id
                                        } else {
                                            selectedIds + product.id
                                        }
                                    }
                                } else {
                                    Modifier
                                }
                            )
                            .testTag("product_card_${product.id}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (!readOnly) {
                                Checkbox(
                                    checked = isSelected,
                                    onCheckedChange = { checked ->
                                        selectedIds = if (checked) {
                                            selectedIds + product.id
                                        } else {
                                            selectedIds - product.id
                                        }
                                    },
                                    modifier = Modifier.testTag("product_checkbox_${product.id}")
                                )
                            }
                            ProductThumbnail(
                                fotoUrl = product.fotoUrl,
                                name = product.namaProduk,
                                modifier = Modifier.size(56.dp)
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = product.namaProduk,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = SlateTextPrimary
                                )
                                Text(
                                    text = "${product.kategori} • Kode: ${product.kodeBarcode}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SlateTextMuted
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Text(
                                        text = Formatters.rupiah(product.hargaJual),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = PrimaryBlue
                                    )
                                    Text(
                                        text = "Stok: ${product.displayStock()}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (!product.isUnlimitedStock && product.stok <= 0) DangerRed else SuccessGreen
                                    )
                                }
                                val variantGroupsCount = allVariantsMap[product.id]?.size ?: 0
                                if (variantGroupsCount > 0) {
                                    Text(
                                        text = "$variantGroupsCount grup varian / topping",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = PrimaryBlue,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                                if (product.expiredDate.isNotBlank()) {
                                    val daysLeft = computeExpiryDaysRemaining(product.expiredDate, Formatters.todayDate())
                                    val expState = resolveProductExpiryState(daysLeft)
                                    val expColor = when (expState) {
                                        ProductExpiryState.EXPIRED -> DangerRed
                                        ProductExpiryState.NEAR_EXPIRY -> DangerRed
                                        ProductExpiryState.WARNING -> WarningAmber
                                        else -> SlateTextMuted
                                    }
                                    Text(
                                        text = "Exp: ${product.expiredDate}" + when {
                                            daysLeft == null -> ""
                                            daysLeft < 0 -> " (Kadaluarsa)"
                                            daysLeft <= 7 -> " (${Formatters.number(daysLeft)}h lagi)"
                                            else -> ""
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = expColor,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }
                            if (!readOnly) {
                                IconButton(
                                    onClick = {
                                        editingProduct = product
                                        showManualForm = true
                                    },
                                    modifier = Modifier.testTag("product_edit_${product.id}")
                                ) {
                                    Icon(Icons.Default.Edit, contentDescription = "Edit Produk", tint = PrimaryBlue)
                                }
                                IconButton(
                                    onClick = { deletingSingle = product },
                                    modifier = Modifier.testTag("product_delete_${product.id}")
                                ) {
                                    Icon(Icons.Default.DeleteOutline, contentDescription = "Hapus Produk", tint = DangerRed)
                                }
                            }
                        }
                    }
                    if (index < filteredProducts.lastIndex) {
                        HorizontalDivider(
                            thickness = 0.75.dp,
                            color = SlateBorder.copy(alpha = 0.75f),
                            modifier = Modifier.padding(top = 6.dp)
                        )
                    }
                }
            }
        }

        // Freeze Footer (Owner & Karyawan full access)
        if (!readOnly) {
            Surface(
                color = PureWhite,
                shadowElevation = 8.dp,
                border = BorderStroke(1.dp, SlateBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                        .navigationBarsPadding(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = { showTemplatePicker = true },
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("product_template_button"),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.5.dp, PrimaryBlue)
                    ) {
                        Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = PrimaryBlue, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Template Produk", color = PrimaryBlue, maxLines = 1)
                    }

                    Button(
                        onClick = {
                            editingProduct = null
                            showManualForm = true
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("product_add_manual_button"),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Tambah Manual", maxLines = 1)
                    }
                }
            }
        }
    }

    if (showBarcodeLookupScanner) {
        CameraBarcodeScannerDialog(
            onDismiss = { showBarcodeLookupScanner = false },
            scannerSettings = scannerSettings,
            allowContinuous = false,
            suppressInternalSuccessSound = true,
            onCodeDetected = { code ->
                showBarcodeLookupScanner = false
                handleInputBarcodeScanned(code)
            }
        )
    }

    notFoundBarcodeToConfirm?.let { missingCode ->
        ScannedProductNotFoundDialog(
            barcode = missingCode,
            onDismiss = { notFoundBarcodeToConfirm = null },
            onSaveProduct = {
                notFoundBarcodeToConfirm = null
                editingProduct = null
                prefillBarcodeForNew = missingCode
                showManualForm = true
            }
        )
    }

    if (showManualForm) {
        ManualProductDialog(
            initial = editingProduct,
            initialBarcode = prefillBarcodeForNew,
            existingCategories = existingCategories,
            viewModel = viewModel,
            onDismiss = {
                showManualForm = false
                prefillBarcodeForNew = null
            },
            onSave = { barcode, nama, kategori, beli, jual, stok, satuan, foto, expDate, variantGroups ->
                viewModel.saveProduct(
                    existingId = editingProduct?.id,
                    kodeBarcode = barcode,
                    namaProduk = nama,
                    kategori = kategori,
                    hargaBeli = beli,
                    hargaJual = jual,
                    stok = stok,
                    satuan = satuan,
                    fotoUrl = foto,
                    expiredDate = expDate,
                    onSavedProductId = { savedId ->
                        LocalPosExtrasStore.saveProductVariants(context, savedId, variantGroups)
                        variantsVersion += 1
                        val appCtx = context.applicationContext
                        com.example.sync.PendingWebSyncStore.enqueueProductVariants(appCtx, savedId, jual)
                        variantSyncScope.launch(kotlinx.coroutines.Dispatchers.IO) {
                            com.example.sync.PendingWebSyncStore.flushPending(appCtx)
                        }
                    }
                ) {
                    showManualForm = false
                    prefillBarcodeForNew = null
                }
            }
        )
    }

    deletingSingle?.let { target ->
        AlertDialog(
            onDismissRequest = { deletingSingle = null },
            title = { Text("Hapus Produk?") },
            text = { Text("Produk '${target.namaProduk}' akan dihapus dari perangkat dan disinkronkan ke server cloud.") },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteProduct(target)
                        LocalPosExtrasStore.clearProductVariants(context, target.id)
                        variantsVersion += 1
                        selectedIds = selectedIds - target.id
                        deletingSingle = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = DangerRed),
                    modifier = Modifier.testTag("product_confirm_single_delete")
                ) { Text("Hapus") }
            },
            dismissButton = {
                TextButton(onClick = { deletingSingle = null }) { Text("Batal") }
            }
        )
    }

    if (showBulkDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showBulkDeleteConfirm = false },
            title = { Text("Hapus ${Formatters.number(selectedIds.size)} Produk?") },
            text = { Text("Sebanyak ${Formatters.number(selectedIds.size)} produk terpilih akan dihapus permanen dari perangkat dan disinkronkan ke server cloud.") },
            confirmButton = {
                Button(
                    onClick = {
                        val idsToDelete = selectedIds
                        showBulkDeleteConfirm = false
                        viewModel.deleteProductsBatch(idsToDelete) {
                            idsToDelete.forEach { LocalPosExtrasStore.clearProductVariants(context, it) }
                            variantsVersion += 1
                            selectedIds = emptySet()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = DangerRed),
                    modifier = Modifier.testTag("product_confirm_bulk_delete")
                ) { Text("Hapus Semua Terpilih") }
            },
            dismissButton = {
                TextButton(onClick = { showBulkDeleteConfirm = false }) { Text("Batal") }
            }
        )
    }

    if (showTemplatePicker) {
        var templateQuery by remember { mutableStateOf("") }
        val totalTemplateItems = remember { BusinessTemplates.all.sumOf { it.items.size } }
        val filteredTemplates = remember(templateQuery) {
            val q = templateQuery.trim().lowercase()
            if (q.isBlank()) {
                BusinessTemplates.all
            } else {
                BusinessTemplates.all.filter { tpl ->
                    tpl.title.lowercase().contains(q) ||
                        tpl.subtitle.lowercase().contains(q) ||
                        tpl.items.any { it.namaProduk.lowercase().contains(q) || it.kategori.lowercase().contains(q) }
                }
            }
        }
        AlertDialog(
            onDismissRequest = { showTemplatePicker = false },
            title = {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("Pilih Kategori Usaha", fontWeight = FontWeight.Bold)
                    Text(
                        text = "${Formatters.number(BusinessTemplates.all.size)} Kategori • ${Formatters.number(totalTemplateItems)} Produk Profesional",
                        style = MaterialTheme.typography.bodySmall,
                        color = SlateTextSecondary
                    )
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = templateQuery,
                        onValueChange = { templateQuery = it },
                        placeholder = { Text("Cari kategori atau nama produk...") },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("template_picker_search")
                    )
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.heightIn(max = 360.dp)
                    ) {
                        items(filteredTemplates) { tpl ->
                            Surface(
                                color = SlateBackground,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, SlateBorder),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        showTemplatePicker = false
                                        selectedTemplate = tpl
                                    }
                                    .testTag("template_cat_${tpl.id}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            tpl.title,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = PrimaryBlue
                                        )
                                        Text(
                                            tpl.subtitle,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = SlateTextSecondary
                                        )
                                    }
                                    Surface(
                                        color = PrimaryBlue.copy(alpha = 0.12f),
                                        shape = RoundedCornerShape(8.dp)
                                    ) {
                                        Text(
                                            text = "${Formatters.number(tpl.items.size)} item",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = PrimaryBlue,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showTemplatePicker = false }) { Text("Tutup") }
            }
        )
    }

    selectedTemplate?.let { tplToShow ->
        TemplateProductSelectionDialog(
            template = tplToShow,
            onDismiss = { selectedTemplate = null },
            onSaveSelected = { itemsToSave ->
                val newProducts = itemsToSave.map {
                    Product(
                        id = Formatters.generateId("PRD"),
                        kodeBarcode = it.kodeBarcode,
                        namaProduk = it.namaProduk,
                        kategori = it.kategori,
                        hargaBeli = it.hargaBeli,
                        hargaJual = it.hargaJual,
                        stok = it.stok,
                        satuan = it.satuan,
                        fotoUrl = ""
                    )
                }
                viewModel.saveProductsBatch(newProducts) {
                    selectedTemplate = null
                }
            }
        )
    }
}

@Composable
private fun TemplateProductSelectionDialog(
    template: BusinessCategoryTemplate,
    onDismiss: () -> Unit,
    onSaveSelected: (List<com.example.domain.model.TemplateProductItem>) -> Unit
) {
    var selectedCodes by remember(template) {
        mutableStateOf(template.items.map { it.kodeBarcode }.toSet())
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Template ${template.title}", fontWeight = FontWeight.Bold)
                Text(
                    template.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = SlateTextSecondary
                )
            }
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("${Formatters.number(selectedCodes.size)} / ${Formatters.number(template.items.size)} dipilih", style = MaterialTheme.typography.bodySmall)
                    TextButton(
                        onClick = {
                            selectedCodes = if (selectedCodes.size == template.items.size) emptySet()
                            else template.items.map { it.kodeBarcode }.toSet()
                        }
                    ) {
                        Text(if (selectedCodes.size == template.items.size) "Hapus Semua" else "Pilih Semua")
                    }
                }
                LazyColumn(modifier = Modifier.height(320.dp)) {
                    items(template.items) { item ->
                        val checked = item.kodeBarcode in selectedCodes
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    selectedCodes = if (checked) selectedCodes - item.kodeBarcode
                                    else selectedCodes + item.kodeBarcode
                                }
                                .padding(vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = {
                                    selectedCodes = if (it) selectedCodes + item.kodeBarcode
                                    else selectedCodes - item.kodeBarcode
                                }
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.namaProduk, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                Text(
                                    "${item.kategori} • Modal: ${Formatters.rupiah(item.hargaBeli)} • Jual: ${Formatters.rupiah(item.hargaJual)}/${item.satuan}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SlateTextSecondary
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSaveSelected(template.items.filter { it.kodeBarcode in selectedCodes })
                },
                enabled = selectedCodes.isNotEmpty(),
                modifier = Modifier.testTag("template_save_mass_button")
            ) {
                Text("Simpan ke Database")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ManualProductDialog(
    initial: Product?,
    initialBarcode: String? = null,
    existingCategories: List<String>,
    viewModel: KasirViewModel,
    onDismiss: () -> Unit,
    onSave: (String, String, String, Long, Long, Int, String, String, String, List<ProductVariantGroup>) -> Unit
) {
    var kodeBarcode by remember(initial?.id, initialBarcode) {
        mutableStateOf(
            initial?.kodeBarcode
                ?: initialBarcode?.takeIf { it.isNotBlank() }
                ?: Formatters.generateBarcodeNumber()
        )
    }
    var nama by remember(initial?.id) { mutableStateOf(initial?.namaProduk ?: "") }
    var kategori by remember(initial?.id) { mutableStateOf(initial?.kategori ?: "") }
    var hargaBeli by remember(initial?.id) { mutableStateOf(initial?.hargaBeli?.toString() ?: "") }
    var hargaJual by remember(initial?.id) { mutableStateOf(initial?.hargaJual?.toString() ?: "") }
    var isUnlimitedStock by remember(initial?.id) { mutableStateOf(initial?.isUnlimitedStock == true) }
    var stok by remember(initial?.id) {
        mutableStateOf(
            if (initial?.isUnlimitedStock == true) "" else (initial?.stok?.toString() ?: "10")
        )
    }
    var satuan by remember(initial?.id) { mutableStateOf(initial?.satuan ?: "pcs") }
    var fotoUrl by remember(initial?.id) { mutableStateOf(initial?.fotoUrl ?: "") }
    var expiredDate by remember(initial?.id) { mutableStateOf(initial?.expiredDate ?: "") }

    val context = LocalContext.current
    var variantGroups by remember(initial?.id) {
        mutableStateOf(
            initial?.id?.let { LocalPosExtrasStore.getProductVariants(context, it) }.orEmpty()
        )
    }
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }
    var pendingCropUri by remember { mutableStateOf<Uri?>(null) }
    var showExpiryDatePicker by remember { mutableStateOf(false) }
    var showBarcodeCameraScanner by remember { mutableStateOf(false) }

    val scannerSettings by viewModel.scannerSettings.collectAsStateWithLifecycle()

    val photoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            pendingCropUri = uri
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.TakePicture()
    ) { captured ->
        val uri = pendingCameraUri
        if (captured && uri != null) {
            pendingCropUri = uri
        }
    }

    fun launchCameraCapture() {
        runCatching {
            val dir = File(context.cacheDir, "camera_photos").apply { mkdirs() }
            val photoFile = File(dir, "prd_cam_${System.currentTimeMillis()}.jpg")
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                photoFile
            )
            pendingCameraUri = uri
            cameraLauncher.launch(uri)
        }.onFailure { err ->
            viewModel.emitMessage("Gagal membuka kamera: ${err.message}")
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            launchCameraCapture()
        } else {
            viewModel.emitMessage("Izin kamera ditolak. Anda tetap bisa memilih foto dari Galeri.")
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Tambah Produk Manual" else "Edit Produk") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    color = SlateBackground,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, SlateBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ProductThumbnail(
                            fotoUrl = fotoUrl,
                            name = nama.ifBlank { "Produk" },
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(16f / 9f)
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = {
                                    photoPicker.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("manual_product_gallery_button")
                            ) {
                                Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Galeri", maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = {
                                    val granted = ContextCompat.checkSelfPermission(
                                        context,
                                        Manifest.permission.CAMERA
                                    ) == PackageManager.PERMISSION_GRANTED
                                    if (granted) {
                                        launchCameraCapture()
                                    } else {
                                        cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                                    }
                                },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("manual_product_camera_button")
                            ) {
                                Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Kamera", maxLines = 1)
                            }

                            if (fotoUrl.startsWith("file://") || fotoUrl.startsWith("content://") || fotoUrl.startsWith("/")) {
                                IconButton(
                                    onClick = {
                                        pendingCropUri = if (fotoUrl.startsWith("/")) {
                                            Uri.fromFile(File(fotoUrl))
                                        } else {
                                            Uri.parse(fotoUrl)
                                        }
                                    },
                                    modifier = Modifier.testTag("manual_product_crop_photo_button")
                                ) {
                                    Icon(Icons.Default.Crop, contentDescription = "Sesuaikan Area Foto", tint = PrimaryBlue)
                                }
                            }

                            if (fotoUrl.isNotBlank()) {
                                IconButton(
                                    onClick = { fotoUrl = "" },
                                    modifier = Modifier.testTag("manual_product_clear_photo_button")
                                ) {
                                    Icon(Icons.Default.Close, contentDescription = "Hapus Foto Produk", tint = DangerRed)
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(thickness = 0.75.dp, color = SlateBorder.copy(alpha = 0.75f))

                OutlinedTextField(
                    value = nama,
                    onValueChange = { nama = it },
                    label = { Text("Nama Produk *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("manual_product_name"),
                    shape = RoundedCornerShape(12.dp)
                )

                OutlinedTextField(
                    value = kategori,
                    onValueChange = { kategori = it },
                    label = { Text("Kategori") },
                    placeholder = { Text("Misal: Makanan, Minuman") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("manual_product_category"),
                    shape = RoundedCornerShape(12.dp)
                )

                val catSuggestions = remember(kategori, existingCategories) {
                    val q = kategori.trim()
                    if (q.isEmpty()) {
                        existingCategories.take(6)
                    } else {
                        existingCategories.filter {
                            it.contains(q, ignoreCase = true) && !it.equals(q, ignoreCase = true)
                        }.take(6)
                    }
                }
                if (catSuggestions.isNotEmpty()) {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth().testTag("manual_category_suggestions")
                    ) {
                        items(catSuggestions, key = { it }) { suggestion ->
                            SuggestionChip(
                                onClick = { kategori = suggestion },
                                label = { Text(suggestion, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                }

                HorizontalDivider(thickness = 0.75.dp, color = SlateBorder.copy(alpha = 0.75f))

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = hargaBeli,
                        onValueChange = { hargaBeli = it.filter { ch -> ch.isDigit() } },
                        label = { Text("Harga Beli") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp)
                    )
                    OutlinedTextField(
                        value = hargaJual,
                        onValueChange = { hargaJual = it.filter { ch -> ch.isDigit() } },
                        label = { Text("Harga Jual *") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("manual_product_price"),
                        shape = RoundedCornerShape(12.dp)
                    )
                }

                HorizontalDivider(thickness = 0.75.dp, color = SlateBorder.copy(alpha = 0.75f))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Stok Tak Terbatas", style = MaterialTheme.typography.titleSmall, color = SlateTextPrimary)
                        Text(
                            text = "Cocok untuk produk jasa, digital, atau dibuat langsung",
                            style = MaterialTheme.typography.bodySmall,
                            color = SlateTextSecondary
                        )
                    }
                    Switch(
                        checked = isUnlimitedStock,
                        onCheckedChange = { isUnlimitedStock = it },
                        modifier = Modifier.testTag("manual_product_unlimited_switch")
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = if (isUnlimitedStock) "Tak Terbatas" else stok,
                        onValueChange = { if (!isUnlimitedStock) stok = it.filter { ch -> ch.isDigit() } },
                        enabled = !isUnlimitedStock,
                        label = { Text("Stok") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("manual_product_stock_input"),
                        shape = RoundedCornerShape(12.dp)
                    )
                    OutlinedTextField(
                        value = satuan,
                        onValueChange = { satuan = it },
                        label = { Text("Satuan") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp)
                    )
                }

                OutlinedTextField(
                    value = kodeBarcode,
                    onValueChange = { kodeBarcode = it },
                    label = { Text("Kode Barcode / QR") },
                    trailingIcon = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = { showBarcodeCameraScanner = true },
                                modifier = Modifier.testTag("manual_product_scan_barcode_button")
                            ) {
                                Icon(Icons.Default.QrCodeScanner, contentDescription = "Scan Barcode Produk", tint = PrimaryBlue)
                            }
                            IconButton(onClick = { kodeBarcode = Formatters.generateBarcodeNumber() }) {
                                Icon(Icons.Default.QrCode, contentDescription = "Generate Barcode", tint = PrimaryBlue)
                            }
                        }
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().hardwareBarcodeScanner(
                        enabled = scannerSettings.mode != ScannerMode.CAMERA_ONLY,
                        autoSubmitEnterTab = scannerSettings.autoSubmitHid
                    ) { scanned ->
                        kodeBarcode = scanned
                        playBarcodeFeedback(context, scannerSettings)
                    },
                    shape = RoundedCornerShape(12.dp)
                )

                HorizontalDivider(thickness = 0.75.dp, color = SlateBorder.copy(alpha = 0.75f))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = { showExpiryDatePicker = true },
                        modifier = Modifier.weight(1f).height(48.dp).testTag("manual_product_expiry_button"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.CalendarToday, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (expiredDate.isBlank()) "Masa Berlaku / Exp (Opsional)" else "Exp: $expiredDate",
                            maxLines = 1
                        )
                    }
                    if (expiredDate.isNotBlank()) {
                        IconButton(
                            onClick = { expiredDate = "" },
                            modifier = Modifier.testTag("manual_product_expiry_clear")
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "Hapus Tanggal Kadaluarsa", tint = DangerRed)
                        }
                    }
                }

                HorizontalDivider(thickness = 0.75.dp, color = SlateBorder.copy(alpha = 0.75f))

                ProductVariantEditorSection(
                    groups = variantGroups,
                    onGroupsChange = { variantGroups = it }
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        kodeBarcode,
                        nama,
                        kategori,
                        hargaBeli.toLongOrNull() ?: 0L,
                        hargaJual.toLongOrNull() ?: 0L,
                        if (isUnlimitedStock) Product.UNLIMITED_STOCK else (stok.toIntOrNull() ?: 0),
                        satuan,
                        fotoUrl,
                        expiredDate,
                        variantGroups
                    )
                },
                modifier = Modifier.testTag("manual_product_save")
            ) {
                Text("Simpan Produk")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        }
    )

    if (showBarcodeCameraScanner) {
        CameraBarcodeScannerDialog(
            onDismiss = { showBarcodeCameraScanner = false },
            scannerSettings = scannerSettings,
            allowContinuous = false,
            onCodeDetected = { code ->
                kodeBarcode = code
                showBarcodeCameraScanner = false
            }
        )
    }

    if (showExpiryDatePicker) {
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = System.currentTimeMillis())
        DatePickerDialog(
            onDismissRequest = { showExpiryDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { millis ->
                            expiredDate = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(millis))
                        }
                        showExpiryDatePicker = false
                    }
                ) { Text("Pilih") }
            },
            dismissButton = {
                TextButton(onClick = { showExpiryDatePicker = false }) { Text("Batal") }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }

    pendingCropUri?.let { cropUri ->
        ImageCropDialog(
            imageUri = cropUri,
            title = "Sesuaikan Area Foto Produk",
            aspectRatio = 16f / 9f,
            onDismiss = { pendingCropUri = null },
            onCropped = { croppedUri ->
                pendingCropUri = null
                viewModel.uploadImage(croppedUri, "produk") { uploadedUrl ->
                    fotoUrl = uploadedUrl
                }
            }
        )
    }
}
