package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.LocalPosExtrasStore
import com.example.data.local.ProductVariantGroup
import com.example.domain.model.CartItem
import com.example.domain.model.Product
import com.example.domain.model.ProductDiscount
import com.example.domain.model.ScannerMode
import com.example.domain.model.TransactionRecord
import com.example.ui.components.CameraBarcodeScannerDialog
import com.example.ui.components.KeepScreenOnDuringTransaction
import com.example.ui.components.ProductThumbnail
import com.example.ui.components.ProductVariantSelectorDialog
import com.example.ui.components.ReceiptPreviewDialog
import com.example.ui.components.ScannedProductNotFoundDialog
import com.example.ui.components.ScannerFeedbackBanner
import com.example.ui.components.SplitBillOrderDialog
import com.example.ui.components.hardwareBarcodeScanner
import com.example.ui.components.playBarcodeFeedback
import com.example.ui.components.playBarcodeNotFoundFeedback
import com.example.ui.theme.DangerRed
import com.example.ui.theme.DangerRedContainer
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
import com.example.ui.theme.SuccessGreenContainer
import com.example.ui.theme.rememberResponsiveSpec
import com.example.ui.viewmodel.KasirViewModel
import com.example.util.Formatters

private enum class PosEntryMode(val label: String) {
    NORMAL("Normal"),
    CUSTOM("Custom")
}

private enum class PosCatalogViewMode(val label: String) {
    THUMBNAIL("Thumbnail"),
    LIST("List")
}

@Composable
fun PosScreen(
    viewModel: KasirViewModel,
    onNavigateToCheckout: () -> Unit
) {
    KeepScreenOnDuringTransaction()
    val context = LocalContext.current
    val products by viewModel.products.collectAsStateWithLifecycle()
    val cart by viewModel.cart.collectAsStateWithLifecycle()
    val discounts by viewModel.productDiscounts.collectAsStateWithLifecycle()
    val storeSettings by viewModel.storeSettings.collectAsStateWithLifecycle()
    val scannerSettings by viewModel.scannerSettings.collectAsStateWithLifecycle()
    val customItemsHistory by viewModel.customItemsHistory.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()

    var posEntryMode by remember { mutableStateOf(PosEntryMode.NORMAL) }
    var catalogViewMode by remember { mutableStateOf(PosCatalogViewMode.THUMBNAIL) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("Semua") }
    var showScannerDialog by remember { mutableStateOf(false) }
    var showSplitItemDialog by remember { mutableStateOf(false) }
    var editingCartItem by remember { mutableStateOf<CartItem?>(null) }
    var scannedProductForPopup by remember { mutableStateOf<Product?>(null) }
    var variantPopupState by remember { mutableStateOf<Pair<Product, Pair<List<ProductVariantGroup>, Int>>?>(null) }
    var completedSplitReceipt by remember { mutableStateOf<TransactionRecord?>(null) }
    var lastScanBanner by remember { mutableStateOf<ScannerFeedbackBanner?>(null) }
    var notFoundScannedBarcode by remember { mutableStateOf<String?>(null) }
    var newProductPrefillBarcode by remember { mutableStateOf<String?>(null) }

    val responsiveSpec = rememberResponsiveSpec()

    val activeDiscountMap = remember(discounts) {
        discounts.filter { it.active }.associateBy { it.productId }
    }

    val existingCategories = remember(products) {
        products.map { it.kategori.trim() }
            .filter { it.isNotBlank() }
            .distinct()
            .sorted()
    }

    val totalItems = remember(cart) { cart.sumOf { it.qty } }
    val totalPrice = remember(cart) { cart.sumOf { it.subtotal } }
    val totalDiscountSaved = remember(cart) { cart.sumOf { it.diskonSubtotal } }

    fun handleBarcodeScanned(rawCode: String) {
        val code = rawCode.trim()
        if (code.isBlank()) return
        val match = viewModel.findProductByBarcode(code)
        if (match != null) {
            playBarcodeFeedback(context, scannerSettings)
            lastScanBanner = ScannerFeedbackBanner(
                id = android.os.SystemClock.elapsedRealtime(),
                title = match.namaProduk,
                subtitle = "Kode: ${match.kodeBarcode.ifBlank { code }}",
                isSuccess = true
            )
            scannedProductForPopup = match
        } else {
            playBarcodeNotFoundFeedback(context, scannerSettings)
            lastScanBanner = ScannerFeedbackBanner(
                id = android.os.SystemClock.elapsedRealtime(),
                title = "Tidak ditemukan: $code",
                isSuccess = false
            )
            notFoundScannedBarcode = code
        }
    }

    fun handleContinuousBarcodeScanned(rawCode: String) {
        val code = rawCode.trim()
        if (code.isBlank()) return
        val nowMs = android.os.SystemClock.elapsedRealtime()
        val match = viewModel.findProductByBarcode(code)
        if (match == null) {
            playBarcodeNotFoundFeedback(context, scannerSettings)
            lastScanBanner = ScannerFeedbackBanner(
                id = nowMs,
                title = "Produk tidak ditemukan",
                subtitle = code,
                isSuccess = false
            )
            showScannerDialog = false
            notFoundScannedBarcode = code
            return
        }
        val groups = LocalPosExtrasStore.getProductVariants(context, match.id)
        if (groups.isNotEmpty()) {
            playBarcodeFeedback(context, scannerSettings)
            lastScanBanner = ScannerFeedbackBanner(
                id = nowMs,
                title = match.namaProduk,
                subtitle = "Pilih varian terlebih dahulu",
                isSuccess = true,
                isWarning = true
            )
            showScannerDialog = false
            variantPopupState = match to (groups to 1)
        } else if (!match.isUnlimitedStock && match.stok <= 0) {
            playBarcodeNotFoundFeedback(context, scannerSettings)
            lastScanBanner = ScannerFeedbackBanner(
                id = nowMs,
                title = "Stok habis: ${match.namaProduk}",
                subtitle = "Stok saat ini 0 ${match.satuan}",
                isSuccess = true,
                isWarning = true
            )
            viewModel.emitMessage("Stok '${match.namaProduk}' sedang habis.")
        } else {
            val prevQty = cart.filter { it.productId == match.id }.sumOf { it.qty }
            viewModel.addToCart(match)
            playBarcodeFeedback(context, scannerSettings)
            lastScanBanner = ScannerFeedbackBanner(
                id = nowMs,
                title = "+1 ${match.namaProduk}",
                subtitle = "Di keranjang: ${Formatters.number(prevQty + 1)} ${match.satuan}",
                isSuccess = true
            )
        }
    }

    val hardwareModifier = Modifier.hardwareBarcodeScanner(
        enabled = scannerSettings.mode != ScannerMode.CAMERA_ONLY &&
            !showScannerDialog && !showSplitItemDialog &&
            editingCartItem == null && scannedProductForPopup == null &&
            notFoundScannedBarcode == null && newProductPrefillBarcode == null,
        autoSubmitEnterTab = scannerSettings.autoSubmitHid
    ) { code ->
        handleBarcodeScanned(code)
    }

    val posHeaderBlock: @Composable (Boolean, Dp) -> Unit = { isCompactLandscape, catalogPaneWidth ->
        Surface(color = PureWhite, shadowElevation = if (isCompactLandscape) 1.dp else 2.dp) {
            if (isCompactLandscape) {
                val singleRowToolbar = catalogPaneWidth >= 540.dp
                val isNormalSelected = posEntryMode == PosEntryMode.NORMAL
                val isThumb = catalogViewMode == PosCatalogViewMode.THUMBNAIL
                val thumbActive = posEntryMode == PosEntryMode.NORMAL && isThumb
                val listActive = posEntryMode == PosEntryMode.NORMAL && !isThumb

                Column(modifier = Modifier.fillMaxWidth()) {
                    val modeSegmentedPill: @Composable () -> Unit = {
                        Surface(
                            color = SlateBackground,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, SlateBorder)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(3.dp),
                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Surface(
                                    color = if (isNormalSelected) PrimaryBlue else androidx.compose.ui.graphics.Color.Transparent,
                                    shape = RoundedCornerShape(7.dp),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .heightIn(min = 34.dp)
                                        .clip(RoundedCornerShape(7.dp))
                                        .clickable { posEntryMode = PosEntryMode.NORMAL }
                                        .testTag("pos_mode_normal_button")
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                    ) {
                                        Text(
                                            text = "Normal",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            softWrap = false,
                                            color = if (isNormalSelected) OnBrandWhite else SlateTextPrimary
                                        )
                                    }
                                }
                                Surface(
                                    color = if (!isNormalSelected) PrimaryBlue else androidx.compose.ui.graphics.Color.Transparent,
                                    shape = RoundedCornerShape(7.dp),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .heightIn(min = 34.dp)
                                        .clip(RoundedCornerShape(7.dp))
                                        .clickable { posEntryMode = PosEntryMode.CUSTOM }
                                        .testTag("pos_mode_custom_button")
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                    ) {
                                        Text(
                                            text = "Custom",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            softWrap = false,
                                            color = if (!isNormalSelected) OnBrandWhite else SlateTextPrimary
                                        )
                                    }
                                }
                            }
                        }
                    }

                    val viewModePill: @Composable (Boolean) -> Unit = { showLabels ->
                        Surface(
                            color = SlateBackground,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, SlateBorder),
                            modifier = Modifier.testTag("pos_catalog_view_mode_switch")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(3.dp),
                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Surface(
                                    color = if (thumbActive) PrimaryBlue else androidx.compose.ui.graphics.Color.Transparent,
                                    shape = RoundedCornerShape(7.dp),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .heightIn(min = 34.dp)
                                        .clip(RoundedCornerShape(7.dp))
                                        .clickable {
                                            catalogViewMode = PosCatalogViewMode.THUMBNAIL
                                            posEntryMode = PosEntryMode.NORMAL
                                        }
                                        .testTag("pos_view_mode_thumbnail")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.GridView,
                                            contentDescription = "Mode Grid",
                                            tint = if (thumbActive) OnBrandWhite else SlateTextSecondary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        if (showLabels) {
                                            Text(
                                                text = "Grid",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                softWrap = false,
                                                color = if (thumbActive) OnBrandWhite else SlateTextPrimary
                                            )
                                        }
                                    }
                                }
                                Surface(
                                    color = if (listActive) PrimaryBlue else androidx.compose.ui.graphics.Color.Transparent,
                                    shape = RoundedCornerShape(7.dp),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .heightIn(min = 34.dp)
                                        .clip(RoundedCornerShape(7.dp))
                                        .clickable {
                                            catalogViewMode = PosCatalogViewMode.LIST
                                            posEntryMode = PosEntryMode.NORMAL
                                        }
                                        .testTag("pos_view_mode_list")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.FormatListBulleted,
                                            contentDescription = "Mode List",
                                            tint = if (listActive) OnBrandWhite else SlateTextSecondary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        if (showLabels) {
                                            Text(
                                                text = "List",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                softWrap = false,
                                                color = if (listActive) OnBrandWhite else SlateTextPrimary
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    val scanQuickButton: @Composable () -> Unit = {
                        Surface(
                            color = PrimaryBlueContainer,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.2.dp, PrimaryBlue.copy(alpha = 0.45f)),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .heightIn(min = 40.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { showScannerDialog = true }
                                .testTag("pos_scan_toggle_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    Icons.Default.QrCodeScanner,
                                    contentDescription = "Scan QR / Barcode Produk",
                                    tint = PrimaryBlue,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "Scan Cepat",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = PrimaryBlue,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }

                    if (singleRowToolbar) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 60.dp)
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            modeSegmentedPill()
                            viewModePill(catalogPaneWidth >= 640.dp)
                            Spacer(Modifier.weight(1f))
                            scanQuickButton()
                        }
                    } else {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = if (isNormalSelected) "Kasir POS" else "POS Custom",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = SlateTextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                viewModePill(false)
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                modeSegmentedPill()
                                Spacer(Modifier.weight(1f))
                                scanQuickButton()
                            }
                        }
                    }
                    HorizontalDivider(thickness = 1.dp, color = SlateBorder)
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (posEntryMode == PosEntryMode.NORMAL) {
                                    "Transaksi POS (Normal)"
                                } else {
                                    "Transaksi POS (Custom)"
                                },
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = SlateTextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (posEntryMode == PosEntryMode.NORMAL) {
                                    "Pilih produk dari katalog atau scan barcode"
                                } else {
                                    "Input produk/jasa manual ke keranjang"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = SlateTextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Surface(
                            color = SlateBackground,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, SlateBorder),
                            modifier = Modifier.testTag("pos_catalog_view_mode_switch")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(3.dp),
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                val isThumb = catalogViewMode == PosCatalogViewMode.THUMBNAIL
                                val thumbActive = posEntryMode == PosEntryMode.NORMAL && isThumb
                                val listActive = posEntryMode == PosEntryMode.NORMAL && !isThumb
                                Surface(
                                    color = if (thumbActive) PrimaryBlue else androidx.compose.ui.graphics.Color.Transparent,
                                    shape = RoundedCornerShape(7.dp),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .heightIn(min = 34.dp)
                                        .clip(RoundedCornerShape(7.dp))
                                        .clickable {
                                            catalogViewMode = PosCatalogViewMode.THUMBNAIL
                                            posEntryMode = PosEntryMode.NORMAL
                                        }
                                        .testTag("pos_view_mode_thumbnail")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.GridView,
                                            contentDescription = "Mode Thumbnail",
                                            tint = if (thumbActive) OnBrandWhite else SlateTextSecondary,
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Text(
                                            text = "Thumbnail",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            softWrap = false,
                                            color = if (thumbActive) OnBrandWhite else SlateTextPrimary
                                        )
                                    }
                                }

                                Surface(
                                    color = if (listActive) PrimaryBlue else androidx.compose.ui.graphics.Color.Transparent,
                                    shape = RoundedCornerShape(7.dp),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .heightIn(min = 34.dp)
                                        .clip(RoundedCornerShape(7.dp))
                                        .clickable {
                                            catalogViewMode = PosCatalogViewMode.LIST
                                            posEntryMode = PosEntryMode.NORMAL
                                        }
                                        .testTag("pos_view_mode_list")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.FormatListBulleted,
                                            contentDescription = "Mode List",
                                            tint = if (listActive) OnBrandWhite else SlateTextSecondary,
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Text(
                                            text = "List",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            softWrap = false,
                                            color = if (listActive) OnBrandWhite else SlateTextPrimary
                                        )
                                    }
                                }
                            }
                        }
                    }
                    Surface(
                        color = PrimaryBlueContainer,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.2.dp, PrimaryBlue.copy(alpha = 0.4f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { showScannerDialog = true }
                            .testTag("pos_scan_toggle_button")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                Icons.Default.QrCodeScanner,
                                contentDescription = "Scan QR / Barcode Produk",
                                tint = PrimaryBlue,
                                modifier = Modifier.size(24.dp)
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = "Scan QR / Barcode",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                color = PrimaryBlue
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val isNormalSelected = posEntryMode == PosEntryMode.NORMAL
                        FilterChip(
                            selected = isNormalSelected,
                            onClick = { posEntryMode = PosEntryMode.NORMAL },
                            label = {
                                Text(
                                    text = "Normal",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = PrimaryBlue,
                                selectedLabelColor = OnBrandWhite,
                                containerColor = SlateBackground,
                                labelColor = SlateTextPrimary
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = isNormalSelected,
                                borderColor = SlateBorder
                            ),
                            modifier = Modifier
                                .height(32.dp)
                                .testTag("pos_mode_normal_button")
                        )
                        FilterChip(
                            selected = !isNormalSelected,
                            onClick = { posEntryMode = PosEntryMode.CUSTOM },
                            label = {
                                Text(
                                    text = "Custom",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = PrimaryBlue,
                                selectedLabelColor = OnBrandWhite,
                                containerColor = SlateBackground,
                                labelColor = SlateTextPrimary
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = !isNormalSelected,
                                borderColor = SlateBorder
                            ),
                            modifier = Modifier
                                .height(32.dp)
                                .testTag("pos_mode_custom_button")
                        )
                    }
                }
            }
        }
    }

    val posBodyContent: @Composable (Int, Boolean) -> Unit = { resolvedCols, isCompactLandscape ->
        if (posEntryMode == PosEntryMode.NORMAL) {
            NormalPosCatalogPanel(
                products = products,
                cart = cart,
                activeDiscountMap = activeDiscountMap,
                catalogViewMode = catalogViewMode,
                gridColumns = resolvedCols,
                horizontalPadding = if (isCompactLandscape) 12.dp else responsiveSpec.horizontalPadding,
                isCompactLandscape = isCompactLandscape,
                searchQuery = searchQuery,
                onSearchQueryChange = { searchQuery = it },
                selectedCategory = selectedCategory,
                onCategorySelected = { selectedCategory = it },
                onAddProduct = { product ->
                    val groups = LocalPosExtrasStore.getProductVariants(context, product.id)
                    if (groups.isNotEmpty()) {
                        variantPopupState = product to (groups to 1)
                    } else {
                        viewModel.addToCart(product)
                    }
                },
                onIncrementCart = { viewModel.incrementCartItem(it) },
                onDecrementCart = { viewModel.decrementCartItem(it) },
                onSwitchToCustom = { posEntryMode = PosEntryMode.CUSTOM }
            )
        } else {
            CustomPosModePanel(
                history = customItemsHistory,
                cart = cart,
                onAddCustom = { name, price, qty, unit, subMenu, detailNote ->
                    viewModel.addCustomProductToCart(name, price, qty, unit, subMenu, detailNote)
                },
                onIncrementCart = { viewModel.incrementCartItem(it) },
                onDecrementCart = { viewModel.decrementCartItem(it) },
                onEditCartItem = { editingCartItem = it },
                onDeleteCartItem = { viewModel.removeCartItem(it.productId) }
            )
        }
    }

    if (responsiveSpec.useTwoPanePos) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(SlateBackground)
                .then(hardwareModifier)
        ) {
            val cartPaneWidth = (maxWidth * 0.36f).coerceIn(270.dp, 360.dp)
            val catalogPaneWidth = (maxWidth - cartPaneWidth - 1.dp).coerceAtLeast(320.dp)
            val landscapeCols = when {
                catalogPaneWidth >= 700.dp -> 4
                catalogPaneWidth >= 460.dp -> 3
                else -> 2
            }

            Row(modifier = Modifier.fillMaxSize()) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                ) {
                    posHeaderBlock(true, catalogPaneWidth)
                    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        posBodyContent(landscapeCols, true)
                    }
                }
                VerticalDivider(thickness = 1.dp, color = SlateBorder)
                LandscapeCartPane(
                    cart = cart,
                    totalItems = totalItems,
                    totalPrice = totalPrice,
                    totalDiscountSaved = totalDiscountSaved,
                    onIncrement = { viewModel.incrementCartItem(it) },
                    onDecrement = { viewModel.decrementCartItem(it) },
                    onEdit = { editingCartItem = it },
                    onDelete = { viewModel.removeCartItem(it.productId) },
                    onClear = { viewModel.clearCart() },
                    onSplitPay = { showSplitItemDialog = true },
                    onCheckout = onNavigateToCheckout,
                    modifier = Modifier
                        .width(cartPaneWidth)
                        .fillMaxHeight()
                )
            }
        }
    } else {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(SlateBackground)
                .then(hardwareModifier)
        ) {
            posHeaderBlock(false, responsiveSpec.windowWidthDp)
            Box(modifier = Modifier.weight(1f)) {
                posBodyContent(responsiveSpec.posGridColumns, false)
            }
            // Bottom bar khusus portrait (pada mode landscape keranjang & checkout ada di panel kanan)

        // Frozen Bottom Bar
        Surface(
            color = PureWhite,
            shadowElevation = 10.dp,
            border = BorderStroke(1.dp, SlateBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp)
                    .navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Surface(
                            color = PrimaryBlueContainer,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.size(42.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Default.ShoppingCart, contentDescription = null, tint = PrimaryBlue)
                            }
                        }
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(
                                text = if (totalDiscountSaved > 0L) {
                                    "${Formatters.number(totalItems)} Item • Hemat ${Formatters.rupiah(totalDiscountSaved)}"
                                } else {
                                    "${Formatters.number(totalItems)} Item dipilih"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = if (totalDiscountSaved > 0L) SuccessGreen else SlateTextSecondary,
                                fontWeight = if (totalDiscountSaved > 0L) FontWeight.SemiBold else FontWeight.Normal,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = Formatters.rupiah(totalPrice),
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = PrimaryBlue,
                                modifier = Modifier.testTag("pos_total_price")
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.weight(1.15f),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = { showSplitItemDialog = true },
                            modifier = Modifier
                                .weight(0.85f)
                                .height(46.dp)
                                .testTag("pos_split_pay_button"),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.2.dp, PrimaryBlue),
                            contentPadding = PaddingValues(horizontal = 8.dp)
                        ) {
                            Icon(
                                Icons.Default.Group,
                                contentDescription = "Bayar Terpisah",
                                tint = PrimaryBlue,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                "Terpisah",
                                color = PrimaryBlue,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Button(
                            onClick = onNavigateToCheckout,
                            enabled = totalItems > 0,
                            modifier = Modifier
                                .weight(1.45f)
                                .height(54.dp)
                                .testTag("pos_beli_button"),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue),
                            contentPadding = PaddingValues(horizontal = 14.dp)
                        ) {
                            Text(
                                text = "Beli",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
        }
    }

    if (showScannerDialog) {
        CameraBarcodeScannerDialog(
            onDismiss = {
                showScannerDialog = false
                lastScanBanner = null
            },
            scannerSettings = scannerSettings,
            allowContinuous = true,
            lastScanStatus = lastScanBanner,
            suppressInternalSuccessSound = true,
            onContinuousCodeDetected = { code ->
                handleContinuousBarcodeScanned(code)
            },
            onCodeDetected = { code ->
                showScannerDialog = false
                handleBarcodeScanned(code)
            }
        )
    }

    notFoundScannedBarcode?.let { missingCode ->
        ScannedProductNotFoundDialog(
            barcode = missingCode,
            onDismiss = { notFoundScannedBarcode = null },
            onSaveProduct = {
                notFoundScannedBarcode = null
                newProductPrefillBarcode = missingCode
            }
        )
    }

    newProductPrefillBarcode?.let { prefillCode ->
        ManualProductDialog(
            initial = null,
            initialBarcode = prefillCode,
            existingCategories = existingCategories,
            viewModel = viewModel,
            onDismiss = { newProductPrefillBarcode = null },
            onSave = { barcode, nama, kategori, beli, jual, stok, satuan, foto, expDate, variantGroups ->
                viewModel.saveProduct(
                    existingId = null,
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
                    }
                ) {
                    newProductPrefillBarcode = null
                }
            }
        )
    }

    scannedProductForPopup?.let { product ->
        ScannedProductPopupDialog(
            product = product,
            discount = activeDiscountMap[product.id],
            onDismiss = { scannedProductForPopup = null },
            onAddToCart = { qty ->
                val groups = LocalPosExtrasStore.getProductVariants(context, product.id)
                scannedProductForPopup = null
                if (groups.isNotEmpty()) {
                    variantPopupState = product to (groups to qty)
                } else {
                    viewModel.addToCartWithQty(product, qty)
                    viewModel.emitMessage("Ditambahkan: ${product.namaProduk} (${Formatters.number(qty)} ${product.satuan})")
                }
            }
        )
    }

    variantPopupState?.let { (product, groupsAndQty) ->
        ProductVariantSelectorDialog(
            product = product,
            discount = activeDiscountMap[product.id],
            variantGroups = groupsAndQty.first,
            initialQty = groupsAndQty.second,
            onDismiss = { variantPopupState = null },
            onConfirm = { qty, extraPerUnit, variantSummary ->
                viewModel.addToCartWithVariant(
                    product = product,
                    qtyToAdd = qty,
                    extraPricePerUnit = extraPerUnit,
                    variantSummary = variantSummary
                )
                viewModel.emitMessage("Ditambahkan: ${product.namaProduk} (${Formatters.number(qty)} ${product.satuan})")
                variantPopupState = null
            }
        )
    }

    if (showSplitItemDialog) {
        SplitBillOrderDialog(
            initialCartItems = cart,
            products = products,
            activeDiscountMap = activeDiscountMap,
            storeSettings = storeSettings,
            isBusy = isBusy,
            onDismiss = { showSplitItemDialog = false },
            onConfirm = { input, custName, custPhone, custNote ->
                viewModel.checkoutRevampedSplitBill(
                    input = input,
                    customerName = custName,
                    customerPhone = custPhone,
                    customerNote = custNote
                ) { savedTrx ->
                    showSplitItemDialog = false
                    completedSplitReceipt = savedTrx
                }
            }
        )
    }

    editingCartItem?.let { target ->
        EditCartItemDialog(
            item = target,
            onDismiss = { editingCartItem = null },
            onSave = { newName, newPrice, newQty, newUnit ->
                viewModel.updateCartItem(
                    productId = target.productId,
                    name = newName,
                    price = newPrice,
                    qty = newQty,
                    unit = newUnit
                )
                editingCartItem = null
            }
        )
    }

    completedSplitReceipt?.let { receipt ->
        ReceiptPreviewDialog(
            transaction = receipt,
            settings = storeSettings,
            onDismiss = { completedSplitReceipt = null },
            onPrintClick = { viewModel.printTransactionReceipt(receipt) }
        )
    }
}

@Composable
private fun NormalPosCatalogPanel(
    products: List<Product>,
    cart: List<CartItem>,
    activeDiscountMap: Map<String, ProductDiscount>,
    catalogViewMode: PosCatalogViewMode,
    gridColumns: Int,
    horizontalPadding: Dp,
    isCompactLandscape: Boolean = false,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    selectedCategory: String,
    onCategorySelected: (String) -> Unit,
    onAddProduct: (Product) -> Unit,
    onIncrementCart: (String) -> Unit,
    onDecrementCart: (String) -> Unit,
    onSwitchToCustom: () -> Unit
) {
    val categories = remember(products) {
        listOf("Semua") + products.mapNotNull { it.kategori.trim().takeIf(String::isNotBlank) }.distinct().sorted()
    }
    val filteredProducts = remember(products, searchQuery, selectedCategory) {
        val q = searchQuery.trim().lowercase()
        products.filter { p ->
            val matchCat = selectedCategory == "Semua" || p.kategori.equals(selectedCategory, ignoreCase = true)
            val matchQ = q.isBlank() ||
                p.namaProduk.contains(q, ignoreCase = true) ||
                p.kategori.contains(q, ignoreCase = true) ||
                p.kodeBarcode.contains(q, ignoreCase = true)
            matchCat && matchQ
        }
    }
    val cartMap = remember(cart) { cart.associateBy { it.productId } }

    LazyColumn(
        contentPadding = PaddingValues(
            horizontal = horizontalPadding,
            vertical = if (isCompactLandscape) 10.dp else 14.dp
        ),
        verticalArrangement = Arrangement.spacedBy(if (isCompactLandscape) 8.dp else 10.dp),
        modifier = Modifier
            .fillMaxSize()
            .testTag("pos_normal_catalog_panel")
    ) {
        item {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchQueryChange,
                label = { Text("Cari Produk / Barcode / Kategori") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchQuery.isNotBlank()) {
                        IconButton(
                            onClick = { onSearchQueryChange("") },
                            modifier = Modifier.testTag("pos_normal_search_clear_btn")
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "Hapus pencarian", modifier = Modifier.size(18.dp))
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("pos_normal_search_input")
            )
        }

        if (categories.size > 1) {
            item {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    items(categories, key = { it }) { cat ->
                        FilterChip(
                            selected = selectedCategory == cat,
                            onClick = { onCategorySelected(cat) },
                            label = {
                                Text(
                                    text = cat,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (selectedCategory == cat) FontWeight.Bold else FontWeight.Medium,
                                    maxLines = 1
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = PrimaryBlueContainer,
                                selectedLabelColor = PrimaryBlue
                            ),
                            modifier = Modifier.testTag("pos_category_chip_$cat")
                        )
                    }
                }
            }
        }

        if (filteredProducts.isEmpty()) {
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = PureWhite),
                    border = BorderStroke(1.dp, SlateBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = if (products.isEmpty()) "Belum ada produk di katalog." else "Produk tidak ditemukan.",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = SlateTextPrimary
                        )
                        Text(
                            text = "Tambahkan produk di menu Produk atau gunakan Mode Custom untuk input manual.",
                            style = MaterialTheme.typography.bodySmall,
                            color = SlateTextSecondary
                        )
                        OutlinedButton(
                            onClick = onSwitchToCustom,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.height(48.dp)
                        ) {
                            Text("Gunakan Mode Custom", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        } else if (catalogViewMode == PosCatalogViewMode.THUMBNAIL) {
            val safeCols = gridColumns.coerceAtLeast(2)
            val rows = filteredProducts.chunked(safeCols)
            items(rows, key = { row -> row.joinToString("_") { it.id } }) { rowProducts ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Max),
                    horizontalArrangement = Arrangement.spacedBy(if (isCompactLandscape) 8.dp else 10.dp)
                ) {
                    rowProducts.forEach { prod ->
                        val discount = activeDiscountMap[prod.id]
                        val finalPrice = discount?.applyToPrice(prod.hargaJual) ?: prod.hargaJual
                        val cartItem = cartMap[prod.id]
                        val outOfStock = !prod.isUnlimitedStock && prod.stok <= 0

                        Card(
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = PureWhite),
                            border = BorderStroke(
                                width = if (cartItem != null) 1.5.dp else 1.dp,
                                color = if (cartItem != null) PrimaryBlue else SlateBorder
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .testTag("pos_catalog_product_${prod.id}")
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clickable(enabled = !outOfStock) {
                                        onAddProduct(prod)
                                    }
                                    .padding(if (isCompactLandscape) 8.dp else 10.dp),
                                verticalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Box(modifier = Modifier.fillMaxWidth()) {
                                    ProductThumbnail(
                                        fotoUrl = prod.fotoUrl,
                                        name = prod.namaProduk,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(if (isCompactLandscape) 74.dp else 92.dp)
                                    )
                                    if (discount != null) {
                                        Surface(
                                            color = SuccessGreenContainer,
                                            shape = RoundedCornerShape(6.dp),
                                            modifier = Modifier
                                                .align(Alignment.TopEnd)
                                                .padding(6.dp)
                                        ) {
                                            Text(
                                                text = "Diskon",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = SuccessGreen,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                    if (cartItem != null) {
                                        Surface(
                                            color = PrimaryBlue,
                                            shape = CircleShape,
                                            modifier = Modifier
                                                .align(Alignment.TopStart)
                                                .padding(6.dp)
                                        ) {
                                            Text(
                                                text = "${Formatters.number(cartItem.qty)}x",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = OnBrandWhite,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }

                                Text(
                                    text = prod.namaProduk,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = SlateTextPrimary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )

                                Text(
                                    text = when {
                                        prod.isUnlimitedStock -> "Stok Unlimited"
                                        outOfStock -> "Stok Habis"
                                        else -> "Stok: ${Formatters.number(prod.stok)} ${prod.satuan}".trim()
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (outOfStock) DangerRed else SlateTextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )

                                Spacer(modifier = Modifier.weight(1f))

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = Formatters.rupiah(finalPrice),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = PrimaryBlue,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (discount != null && finalPrice < prod.hargaJual) {
                                        Text(
                                            text = Formatters.rupiah(prod.hargaJual),
                                            style = MaterialTheme.typography.labelSmall,
                                            textDecoration = TextDecoration.LineThrough,
                                            color = SlateTextMuted,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }

                                if (cartItem != null) {
                                    Surface(
                                        color = PrimaryBlueContainer.copy(alpha = 0.65f),
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(48.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxSize(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            IconButton(
                                                onClick = { onDecrementCart(prod.id) },
                                                modifier = Modifier.testTag("pos_catalog_dec_${prod.id}")
                                            ) {
                                                Icon(Icons.Default.Remove, contentDescription = "Kurangi ${prod.namaProduk}", tint = PrimaryBlue, modifier = Modifier.size(18.dp))
                                            }
                                            Text(
                                                text = Formatters.number(cartItem.qty),
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = PrimaryBlue,
                                                textAlign = TextAlign.Center
                                            )
                                            IconButton(
                                                onClick = { onIncrementCart(prod.id) },
                                                modifier = Modifier.testTag("pos_catalog_inc_${prod.id}")
                                            ) {
                                                Icon(Icons.Default.Add, contentDescription = "Tambah ${prod.namaProduk}", tint = PrimaryBlue, modifier = Modifier.size(18.dp))
                                            }
                                        }
                                    }
                                } else {
                                    Button(
                                        onClick = { onAddProduct(prod) },
                                        enabled = !outOfStock,
                                        shape = RoundedCornerShape(10.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue),
                                        contentPadding = PaddingValues(horizontal = 8.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(48.dp)
                                            .testTag("pos_catalog_add_${prod.id}")
                                    ) {
                                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text(
                                            text = if (outOfStock) "Habis" else "Tambah",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }
                    repeat(safeCols - rowProducts.size) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        } else {
            items(filteredProducts, key = { it.id }) { prod ->
                val discount = activeDiscountMap[prod.id]
                val finalPrice = discount?.applyToPrice(prod.hargaJual) ?: prod.hargaJual
                val cartItem = cartMap[prod.id]
                val outOfStock = !prod.isUnlimitedStock && prod.stok <= 0

                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = PureWhite),
                    border = BorderStroke(
                        width = if (cartItem != null) 1.5.dp else 1.dp,
                        color = if (cartItem != null) PrimaryBlue else SlateBorder
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("pos_catalog_product_${prod.id}")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = !outOfStock) {
                                onAddProduct(prod)
                            }
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ProductThumbnail(
                            fotoUrl = prod.fotoUrl,
                            name = prod.namaProduk,
                            modifier = Modifier.size(46.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = prod.namaProduk,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = SlateTextPrimary,
                                    modifier = Modifier.weight(1f, fill = false),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (discount != null) {
                                    Surface(color = SuccessGreenContainer, shape = RoundedCornerShape(6.dp)) {
                                        Text(
                                            text = "Diskon",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = SuccessGreen,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                            Text(
                                text = listOfNotNull(
                                    prod.kategori.takeIf { it.isNotBlank() },
                                    when {
                                        prod.isUnlimitedStock -> "Stok Unlimited"
                                        outOfStock -> "Stok Habis"
                                        else -> "Stok: ${Formatters.number(prod.stok)} ${prod.satuan}".trim()
                                    }
                                ).joinToString(" • "),
                                style = MaterialTheme.typography.bodySmall,
                                color = if (outOfStock) DangerRed else SlateTextSecondary
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (discount != null && finalPrice < prod.hargaJual) {
                                    Text(
                                        text = Formatters.rupiah(prod.hargaJual),
                                        style = MaterialTheme.typography.labelSmall,
                                        textDecoration = TextDecoration.LineThrough,
                                        color = SlateTextMuted
                                    )
                                }
                                Text(
                                    text = Formatters.rupiah(finalPrice),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = PrimaryBlue
                                )
                            }
                        }

                        Spacer(Modifier.width(8.dp))

                        if (cartItem != null) {
                            Surface(
                                color = PrimaryBlueContainer.copy(alpha = 0.6f),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(
                                        onClick = { onDecrementCart(prod.id) },
                                        modifier = Modifier.testTag("pos_catalog_dec_${prod.id}")
                                    ) {
                                        Icon(Icons.Default.Remove, contentDescription = "Kurangi ${prod.namaProduk}", tint = PrimaryBlue, modifier = Modifier.size(18.dp))
                                    }
                                    Text(
                                        text = Formatters.number(cartItem.qty),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = PrimaryBlue,
                                        modifier = Modifier.padding(horizontal = 2.dp)
                                    )
                                    IconButton(
                                        onClick = { onIncrementCart(prod.id) },
                                        modifier = Modifier.testTag("pos_catalog_inc_${prod.id}")
                                    ) {
                                        Icon(Icons.Default.Add, contentDescription = "Tambah ${prod.namaProduk}", tint = PrimaryBlue, modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        } else {
                            Button(
                                onClick = { onAddProduct(prod) },
                                enabled = !outOfStock,
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue),
                                contentPadding = PaddingValues(horizontal = 12.dp),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("pos_catalog_add_${prod.id}")
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(if (outOfStock) "Habis" else "Tambah", fontWeight = FontWeight.Bold, maxLines = 1)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CustomPosModePanel(
    history: List<com.example.domain.model.CustomItemHistory>,
    cart: List<CartItem>,
    onAddCustom: (name: String, price: Long, qty: Int, unit: String, subMenu: String, detailNote: String) -> Unit,
    onIncrementCart: (String) -> Unit,
    onDecrementCart: (String) -> Unit,
    onEditCartItem: (CartItem) -> Unit,
    onDeleteCartItem: (CartItem) -> Unit
) {
    val context = LocalContext.current
    var subMenus by remember { mutableStateOf(LocalPosExtrasStore.getCustomSubMenus(context)) }
    var selectedSubMenu by remember { mutableStateOf(subMenus.firstOrNull() ?: "Umum") }
    var detailNote by remember { mutableStateOf("") }
    var showAddSubMenuDialog by remember { mutableStateOf(false) }
    var newSubMenuInput by remember { mutableStateOf("") }

    var name by remember { mutableStateOf("") }
    var priceText by remember { mutableStateOf("") }
    var qtyText by remember { mutableStateOf("1") }
    var unit by remember { mutableStateOf("") }

    val parsedPrice = priceText.toLongOrNull() ?: 0L
    val parsedQty = (qtyText.toIntOrNull() ?: 0).coerceAtLeast(0)
    val isValid = name.trim().isNotEmpty() && parsedQty > 0 && priceText.isNotBlank() && parsedPrice >= 0L

    val detailLabel = when {
        selectedSubMenu.equals("Token", ignoreCase = true) -> "Nomor Token / ID Pelanggan Listrik"
        selectedSubMenu.equals("Pulsa", ignoreCase = true) -> "Nomor HP Tujuan"
        selectedSubMenu.equals("Tagihan", ignoreCase = true) -> "ID Pelanggan / Nomor Tagihan"
        selectedSubMenu.equals("Jasa", ignoreCase = true) -> "Detail Jasa / Catatan"
        else -> "Catatan Sub-Menu ($selectedSubMenu, Opsional)"
    }
    val detailPlaceholder = when {
        selectedSubMenu.equals("Token", ignoreCase = true) -> "Contoh: 1234-5678-9012-3456 / ID PLN"
        selectedSubMenu.equals("Pulsa", ignoreCase = true) -> "Contoh: 0812xxxxxxxx"
        selectedSubMenu.equals("Tagihan", ignoreCase = true) -> "Contoh: No. Kontrak / ID Pelanggan"
        else -> "Tulis detail tambahan bila diperlukan..."
    }

    val suggestions = remember(history, name) {
        val q = name.trim()
        val list = if (q.isBlank()) history else history.filter {
            it.namaProduk.contains(q, ignoreCase = true)
        }
        list.take(8)
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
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
                    Text(
                        text = "Mode Kasir Custom",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = PrimaryBlue
                    )
                    Text(
                        text = "Pilih atau tambah sub-menu (misal: Token untuk mencatat token listrik), lalu isi detail produk atau jasa.",
                        style = MaterialTheme.typography.bodySmall,
                        color = SlateTextSecondary
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Sub-Menu Custom",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = SlateTextSecondary
                        )
                        if (!selectedSubMenu.equals("Umum", ignoreCase = true)) {
                            TextButton(
                                onClick = {
                                    val updated = LocalPosExtrasStore.removeCustomSubMenu(context, selectedSubMenu)
                                    subMenus = updated
                                    selectedSubMenu = updated.firstOrNull() ?: "Umum"
                                },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("pos_custom_remove_submenu_button")
                            ) {
                                Icon(
                                    Icons.Default.Close,
                                    contentDescription = "Hapus sub-menu $selectedSubMenu",
                                    tint = DangerRed,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text("Hapus \"$selectedSubMenu\"", color = DangerRed, style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }

                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(subMenus, key = { it }) { sub ->
                            FilterChip(
                                selected = selectedSubMenu.equals(sub, ignoreCase = true),
                                onClick = { selectedSubMenu = sub },
                                label = { Text(sub) },
                                modifier = Modifier.testTag("pos_custom_submenu_${sub.lowercase().replace(" ", "_")}"),
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = PrimaryBlueContainer,
                                    selectedLabelColor = PrimaryBlue
                                )
                            )
                        }
                        item(key = "__add_submenu__") {
                            FilterChip(
                                selected = false,
                                onClick = { showAddSubMenuDialog = true },
                                label = { Text("+ Sub Menu") },
                                leadingIcon = {
                                    Icon(
                                        Icons.Default.Add,
                                        contentDescription = "Tambah sub-menu baru",
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                modifier = Modifier.testTag("pos_custom_add_submenu_chip")
                            )
                        }
                    }

                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Nama Produk / Jasa *") },
                        placeholder = {
                            Text(
                                if (selectedSubMenu.equals("Token", ignoreCase = true)) {
                                    "Misal: Token Listrik 50.000"
                                } else {
                                    "Misal: Jasa Kirim / Kopi Susu / Custom Order"
                                }
                            )
                        },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("pos_custom_mode_name_input"),
                        shape = RoundedCornerShape(12.dp)
                    )

                    OutlinedTextField(
                        value = detailNote,
                        onValueChange = { detailNote = it },
                        label = { Text(detailLabel) },
                        placeholder = { Text(detailPlaceholder) },
                        singleLine = false,
                        maxLines = 3,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("pos_custom_mode_detail_input"),
                        shape = RoundedCornerShape(12.dp)
                    )

                    if (suggestions.isNotEmpty()) {
                        Text(
                            text = "Saran Riwayat Custom (Ketuk untuk isi otomatis):",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = SlateTextSecondary
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(suggestions, key = { it.id }) { item ->
                                FilterChip(
                                    selected = name.equals(item.namaProduk, ignoreCase = true),
                                    onClick = {
                                        name = item.namaProduk
                                        unit = item.satuan
                                        priceText = item.hargaTerakhir.toString()
                                    },
                                    label = {
                                        val unitSuffix = item.satuan.trim().takeIf { it.isNotEmpty() }?.let { "/$it" } ?: ""
                                        Text("${item.namaProduk} (${Formatters.rupiah(item.hargaTerakhir)}$unitSuffix)")
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = PrimaryBlueContainer,
                                        selectedLabelColor = PrimaryBlue
                                    )
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = qtyText,
                            onValueChange = { qtyText = it.filter { ch -> ch.isDigit() } },
                            label = { Text("Jumlah *") },
                            placeholder = { Text("Contoh: 1") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("pos_custom_mode_qty_input"),
                            shape = RoundedCornerShape(12.dp)
                        )
                        OutlinedTextField(
                            value = unit,
                            onValueChange = { unit = it },
                            label = { Text("Satuan") },
                            placeholder = { Text("Opsional (pcs/kg/dll)") },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("pos_custom_mode_unit_input"),
                            shape = RoundedCornerShape(12.dp)
                        )
                    }

                    OutlinedTextField(
                        value = priceText,
                        onValueChange = { priceText = it.filter { ch -> ch.isDigit() } },
                        label = { Text("Harga Satuan (Rp) *") },
                        prefix = { Text("Rp ") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("pos_custom_mode_price_input"),
                        shape = RoundedCornerShape(12.dp)
                    )

                    if (parsedQty > 0 && priceText.isNotBlank()) {
                        Text(
                            text = "Subtotal: ${Formatters.rupiah(parsedPrice * parsedQty)}",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = PrimaryBlue
                        )
                    }

                    Button(
                        onClick = {
                            onAddCustom(name, parsedPrice, parsedQty, unit, selectedSubMenu, detailNote)
                            name = ""
                            priceText = ""
                            qtyText = "1"
                            unit = ""
                            detailNote = ""
                        },
                        enabled = isValid,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("pos_custom_mode_add_button")
                    ) {
                        Icon(Icons.Default.AddCircleOutline, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Tambah ke Keranjang", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // Daftar Keranjang Langsung Di Bawah Tombol "Tambah ke Keranjang" (Bisa Diubah / Dihapus)
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp, start = 2.dp, end = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Daftar Keranjang (${Formatters.number(cart.size)} item)",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = SlateTextPrimary
                )
                if (cart.isNotEmpty()) {
                    Text(
                        text = "Ketuk Edit untuk ubah nama, qty, satuan & harga",
                        style = MaterialTheme.typography.labelSmall,
                        color = SlateTextMuted
                    )
                }
            }
        }

        if (cart.isEmpty()) {
            item {
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = PureWhite),
                    border = BorderStroke(1.dp, SlateBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("pos_custom_empty_cart_card")
                ) {
                    Text(
                        text = "Belum ada item di keranjang. Tambahkan produk di atas untuk mulai transaksi.",
                        style = MaterialTheme.typography.bodySmall,
                        color = SlateTextMuted,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        } else {
            items(cart, key = { it.productId }) { item ->
                val cleanUnit = item.satuan.trim()
                val unitSuffix = if (cleanUnit.isNotBlank()) " $cleanUnit" else ""
                val pricePerLabel = if (cleanUnit.isNotBlank()) {
                    "${Formatters.rupiah(item.hargaJual)}/$cleanUnit"
                } else {
                    Formatters.rupiah(item.hargaJual)
                }

                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = PureWhite),
                    border = BorderStroke(1.dp, SlateBorder),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("pos_cart_item_${item.productId}")
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.namaProduk,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = SlateTextPrimary
                                )
                                if (item.catatanKhusus.isNotBlank() && item.catatanKhusus != "Produk Custom") {
                                    Text(
                                        text = item.catatanKhusus,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = PrimaryBlue
                                    )
                                }
                                Text(
                                    text = "${Formatters.number(item.qty)}$unitSuffix × $pricePerLabel",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SlateTextSecondary
                                )
                            }
                            Text(
                                text = Formatters.rupiah(item.subtotal),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = PrimaryBlue
                            )
                        }

                        HorizontalDivider(color = SlateBorder.copy(alpha = 0.65f))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = { onDecrementCart(item.productId) },
                                    modifier = Modifier.size(40.dp).testTag("pos_cart_dec_${item.productId}")
                                ) {
                                    Icon(Icons.Default.Remove, contentDescription = "Kurangi Jumlah")
                                }
                                Text(
                                    text = "${Formatters.number(item.qty)}$unitSuffix",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = PrimaryBlue,
                                    modifier = Modifier.padding(horizontal = 6.dp)
                                )
                                IconButton(
                                    onClick = { onIncrementCart(item.productId) },
                                    modifier = Modifier.size(40.dp).testTag("pos_cart_inc_${item.productId}")
                                ) {
                                    Icon(Icons.Default.Add, contentDescription = "Tambah Jumlah", tint = PrimaryBlue)
                                }
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                OutlinedButton(
                                    onClick = { onEditCartItem(item) },
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, PrimaryBlue.copy(alpha = 0.6f)),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    modifier = Modifier.height(36.dp).testTag("pos_cart_edit_${item.productId}")
                                ) {
                                    Icon(Icons.Default.Edit, contentDescription = "Ubah Item", tint = PrimaryBlue, modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Ubah", style = MaterialTheme.typography.labelMedium, color = PrimaryBlue)
                                }
                                IconButton(
                                    onClick = { onDeleteCartItem(item) },
                                    modifier = Modifier.size(36.dp).testTag("pos_cart_delete_${item.productId}")
                                ) {
                                    Icon(Icons.Default.DeleteOutline, contentDescription = "Hapus Item", tint = DangerRed)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddSubMenuDialog) {
        AlertDialog(
            onDismissRequest = {
                showAddSubMenuDialog = false
                newSubMenuInput = ""
            },
            title = { Text("Tambah Sub-Menu Custom") },
            text = {
                OutlinedTextField(
                    value = newSubMenuInput,
                    onValueChange = { newSubMenuInput = it.take(40) },
                    label = { Text("Nama Sub-Menu") },
                    placeholder = { Text("Misal: Token, PDAM, Voucher Game") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("pos_custom_new_submenu_input"),
                    shape = RoundedCornerShape(12.dp)
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val label = newSubMenuInput.trim()
                        if (label.isNotEmpty()) {
                            val updated = LocalPosExtrasStore.addCustomSubMenu(context, label)
                            subMenus = updated
                            selectedSubMenu = updated.firstOrNull { it.equals(label, ignoreCase = true) } ?: label
                        }
                        showAddSubMenuDialog = false
                        newSubMenuInput = ""
                    },
                    enabled = newSubMenuInput.trim().isNotEmpty(),
                    modifier = Modifier.testTag("pos_custom_save_submenu_button")
                ) {
                    Text("Simpan")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showAddSubMenuDialog = false
                        newSubMenuInput = ""
                    }
                ) {
                    Text("Batal")
                }
            }
        )
    }
}

@Composable
private fun EditCartItemDialog(
    item: CartItem,
    onDismiss: () -> Unit,
    onSave: (name: String, price: Long, qty: Int, unit: String) -> Unit
) {
    var name by remember(item) { mutableStateOf(item.namaProduk) }
    var priceText by remember(item) { mutableStateOf(item.hargaJual.toString()) }
    var qtyText by remember(item) { mutableStateOf(item.qty.toString()) }
    var unit by remember(item) { mutableStateOf(item.satuan) }

    val parsedPrice = priceText.toLongOrNull() ?: 0L
    val parsedQty = qtyText.toIntOrNull() ?: 0
    val isValid = name.trim().isNotBlank() && parsedQty > 0 && priceText.isNotBlank() && parsedPrice >= 0L

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Default.Edit, contentDescription = null, tint = PrimaryBlue) },
        title = { Text("Ubah Item Keranjang") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Nama Produk / Jasa *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("pos_edit_cart_name_input"),
                    shape = RoundedCornerShape(12.dp)
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = qtyText,
                        onValueChange = { qtyText = it.filter { ch -> ch.isDigit() } },
                        label = { Text("Jumlah *") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("pos_edit_cart_qty_input"),
                        shape = RoundedCornerShape(12.dp)
                    )
                    OutlinedTextField(
                        value = unit,
                        onValueChange = { unit = it },
                        label = { Text("Satuan") },
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("pos_edit_cart_unit_input"),
                        shape = RoundedCornerShape(12.dp)
                    )
                }
                OutlinedTextField(
                    value = priceText,
                    onValueChange = { priceText = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Harga Satuan (Rp) *") },
                    prefix = { Text("Rp ") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("pos_edit_cart_price_input"),
                    shape = RoundedCornerShape(12.dp)
                )
                if (parsedQty > 0 && priceText.isNotBlank()) {
                    Text(
                        text = "Subtotal Baru: ${Formatters.rupiah(parsedPrice * parsedQty)}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = PrimaryBlue
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(name.trim(), parsedPrice, parsedQty, unit.trim()) },
                enabled = isValid,
                modifier = Modifier.testTag("pos_edit_cart_save_button")
            ) {
                Text("Simpan Perubahan")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        }
    )
}

@Composable
private fun ScannedProductPopupDialog(
    product: Product,
    discount: ProductDiscount?,
    onDismiss: () -> Unit,
    onAddToCart: (Int) -> Unit
) {
    val finalUnitPrice = discount?.applyToPrice(product.hargaJual) ?: product.hargaJual
    val outOfStock = !product.isUnlimitedStock && product.stok <= 0
    val maxQty = if (product.isUnlimitedStock) 9999 else product.stok.coerceAtLeast(0)
    var qtyText by remember(product.id) { mutableStateOf(if (outOfStock) "0" else "1") }
    val parsedQty = qtyText.toIntOrNull() ?: 0
    val isValidQty = !outOfStock && parsedQty >= 1 && (product.isUnlimitedStock || parsedQty <= maxQty)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Produk Ditemukan",
                fontWeight = FontWeight.Bold,
                color = SlateTextPrimary
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ProductThumbnail(
                        fotoUrl = product.fotoUrl,
                        name = product.namaProduk,
                        modifier = Modifier.size(64.dp)
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Text(
                            text = product.namaProduk,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = SlateTextPrimary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (product.kodeBarcode.isNotBlank()) {
                            Text(
                                text = "Barcode: ${product.kodeBarcode}",
                                style = MaterialTheme.typography.labelSmall,
                                color = SlateTextMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            text = when {
                                product.isUnlimitedStock -> "Stok: Unlimited"
                                outOfStock -> "Stok Habis"
                                else -> "Stok: ${Formatters.number(product.stok)} ${product.satuan}".trim()
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (outOfStock) DangerRed else SlateTextSecondary,
                            fontWeight = if (outOfStock) FontWeight.Bold else FontWeight.Normal
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = Formatters.rupiah(finalUnitPrice),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = PrimaryBlue
                    )
                    if (discount != null && finalUnitPrice < product.hargaJual) {
                        Text(
                            text = Formatters.rupiah(product.hargaJual),
                            style = MaterialTheme.typography.bodySmall,
                            textDecoration = TextDecoration.LineThrough,
                            color = SlateTextMuted
                        )
                    }
                    if (product.satuan.isNotBlank()) {
                        Text(
                            text = "/ ${product.satuan}",
                            style = MaterialTheme.typography.bodySmall,
                            color = SlateTextSecondary
                        )
                    }
                }

                HorizontalDivider(color = SlateBorder)

                Text(
                    text = "Jumlah Beli",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = SlateTextPrimary
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            val next = (parsedQty - 1).coerceAtLeast(1)
                            qtyText = next.toString()
                        },
                        enabled = !outOfStock && parsedQty > 1,
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(0.dp),
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("pos_scan_popup_qty_dec")
                    ) {
                        Icon(Icons.Default.Remove, contentDescription = "Kurangi Jumlah")
                    }

                    OutlinedTextField(
                        value = qtyText,
                        onValueChange = { raw ->
                            qtyText = raw.filter { it.isDigit() }
                        },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        isError = !outOfStock && qtyText.isNotBlank() && !isValidQty,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("pos_scan_popup_qty_input"),
                        shape = RoundedCornerShape(10.dp)
                    )

                    OutlinedButton(
                        onClick = {
                            val next = if (product.isUnlimitedStock) parsedQty + 1 else (parsedQty + 1).coerceAtMost(maxQty)
                            qtyText = next.toString()
                        },
                        enabled = !outOfStock && (product.isUnlimitedStock || parsedQty < maxQty),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(0.dp),
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("pos_scan_popup_qty_inc")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = "Tambah Jumlah")
                    }
                }

                if (!outOfStock && !product.isUnlimitedStock && parsedQty > maxQty) {
                    Text(
                        text = "Melebihi stok tersedia (${Formatters.number(maxQty)} ${product.satuan}).",
                        style = MaterialTheme.typography.labelSmall,
                        color = DangerRed
                    )
                }

                if (isValidQty) {
                    Surface(
                        color = PrimaryBlueContainer.copy(alpha = 0.45f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Subtotal",
                                style = MaterialTheme.typography.bodySmall,
                                color = SlateTextSecondary
                            )
                            Text(
                                text = Formatters.rupiah(finalUnitPrice * parsedQty),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = PrimaryBlue
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onAddToCart(parsedQty) },
                enabled = isValidQty,
                colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("pos_scan_popup_add_button")
            ) {
                Icon(Icons.Default.ShoppingCart, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (outOfStock) "Stok Habis" else "Tambah ke Keranjang")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("Batal")
            }
        }
    )
}

@Composable
private fun LandscapeCartPane(
    cart: List<CartItem>,
    totalItems: Int,
    totalPrice: Long,
    totalDiscountSaved: Long,
    onIncrement: (String) -> Unit,
    onDecrement: (String) -> Unit,
    onEdit: (CartItem) -> Unit,
    onDelete: (CartItem) -> Unit,
    onClear: () -> Unit,
    onSplitPay: () -> Unit,
    onCheckout: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = PureWhite,
        shadowElevation = 4.dp,
        modifier = modifier
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Header aligned cleanly with left landscape toolbar (min 60dp + bottom hairline divider)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 60.dp)
                    .background(SlateBackground.copy(alpha = 0.65f))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        color = PrimaryBlueContainer,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.size(36.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Default.ShoppingCart,
                                contentDescription = null,
                                tint = PrimaryBlue,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    Column {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "Keranjang",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = SlateTextPrimary,
                                maxLines = 1
                            )
                            if (totalItems > 0) {
                                Surface(
                                    color = PrimaryBlue,
                                    shape = CircleShape
                                ) {
                                    Text(
                                        text = Formatters.number(totalItems),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = OnBrandWhite,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                    )
                                }
                            }
                        }
                        Text(
                            text = if (totalItems > 0) "${Formatters.number(cart.size)} jenis produk" else "Siap menerima pesanan",
                            style = MaterialTheme.typography.labelSmall,
                            color = SlateTextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                if (cart.isNotEmpty()) {
                    TextButton(
                        onClick = onClear,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("pos_landscape_clear_cart_btn")
                    ) {
                        Text(
                            "Kosongkan",
                            color = DangerRed,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                }
            }
            HorizontalDivider(thickness = 1.dp, color = SlateBorder)

            if (cart.isEmpty()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(20.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            color = SlateBackground,
                            shape = CircleShape,
                            modifier = Modifier.size(56.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    Icons.Default.ShoppingCart,
                                    contentDescription = null,
                                    tint = SlateTextMuted,
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                        }
                        Text(
                            text = "Keranjang Kosong",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = SlateTextSecondary
                        )
                        Text(
                            text = "Ketuk produk di sebelah kiri atau tekan Scan Cepat untuk menambah.",
                            style = MaterialTheme.typography.labelSmall,
                            color = SlateTextMuted,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(cart, key = { it.productId }) { item ->
                        Card(
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(containerColor = PureWhite),
                            border = BorderStroke(1.dp, SlateBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = item.namaProduk,
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.Bold,
                                            color = SlateTextPrimary,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (item.catatanKhusus.isNotBlank()) {
                                            Text(
                                                text = item.catatanKhusus,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = PrimaryBlue,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Text(
                                            text = "${Formatters.rupiah(item.hargaJual)} / ${item.satuan.ifBlank { "pcs" }}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = SlateTextSecondary,
                                            maxLines = 1
                                        )
                                    }
                                    Text(
                                        text = Formatters.rupiah(item.subtotal),
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = PrimaryBlue,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                                HorizontalDivider(thickness = 0.5.dp, color = SlateBorder.copy(alpha = 0.7f))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        IconButton(onClick = { onEdit(item) }) {
                                            Icon(
                                                Icons.Default.Edit,
                                                contentDescription = "Edit ${item.namaProduk}",
                                                tint = SlateTextSecondary,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                        IconButton(onClick = { onDelete(item) }) {
                                            Icon(
                                                Icons.Default.DeleteOutline,
                                                contentDescription = "Hapus ${item.namaProduk}",
                                                tint = DangerRed,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Surface(
                                            color = SlateBackground,
                                            shape = RoundedCornerShape(8.dp),
                                            border = BorderStroke(1.dp, SlateBorder),
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .size(32.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                                .clickable { onDecrement(item.productId) }
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(
                                                    Icons.Default.Remove,
                                                    contentDescription = "Kurangi ${item.namaProduk}",
                                                    tint = SlateTextPrimary,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                        }
                                        Text(
                                            text = Formatters.number(item.qty),
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = SlateTextPrimary,
                                            textAlign = TextAlign.Center,
                                            modifier = Modifier.width(24.dp)
                                        )
                                        Surface(
                                            color = PrimaryBlue,
                                            shape = RoundedCornerShape(8.dp),
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .size(32.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                                .clickable { onIncrement(item.productId) }
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(
                                                    Icons.Default.Add,
                                                    contentDescription = "Tambah ${item.namaProduk}",
                                                    tint = OnBrandWhite,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Surface(
                color = PureWhite,
                shadowElevation = 6.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    HorizontalDivider(thickness = 1.dp, color = SlateBorder)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                            .navigationBarsPadding(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (totalDiscountSaved > 0L) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "Hemat Diskon",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = SuccessGreen
                                )
                                Text(
                                    "-${Formatters.rupiah(totalDiscountSaved)}",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = SuccessGreen,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "Total Bayar",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = SlateTextSecondary
                            )
                            Text(
                                text = Formatters.rupiah(totalPrice),
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.ExtraBold,
                                color = PrimaryBlue,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.testTag("pos_total_price")
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = onSplitPay,
                                enabled = totalItems > 0,
                                modifier = Modifier
                                    .weight(0.95f)
                                    .height(50.dp)
                                    .testTag("pos_split_pay_button"),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.2.dp, if (totalItems > 0) PrimaryBlue else SlateBorder),
                                contentPadding = PaddingValues(horizontal = 8.dp)
                            ) {
                                Icon(
                                    Icons.Default.Group,
                                    contentDescription = "Bayar Terpisah",
                                    tint = if (totalItems > 0) PrimaryBlue else SlateTextMuted,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    "Terpisah",
                                    color = if (totalItems > 0) PrimaryBlue else SlateTextMuted,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                            Button(
                                onClick = onCheckout,
                                enabled = totalItems > 0,
                                modifier = Modifier
                                    .weight(1.35f)
                                    .height(50.dp)
                                    .testTag("pos_beli_button"),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue),
                                contentPadding = PaddingValues(horizontal = 10.dp)
                            ) {
                                Icon(
                                    Icons.Default.PointOfSale,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    "Beli",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.ExtraBold,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}


