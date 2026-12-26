package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.LocalPosExtrasStore
import com.example.data.local.ProductVariantGroup
import com.example.domain.model.CartItem
import com.example.domain.model.Product
import com.example.domain.model.ScannerMode
import com.example.domain.model.TransactionRecord
import com.example.ui.components.CameraBarcodeScannerDialog
import com.example.ui.components.KeepScreenOnDuringTransaction
import com.example.ui.components.ProductVariantSelectorDialog
import com.example.ui.components.ReceiptPreviewDialog
import com.example.ui.components.ScannedProductNotFoundDialog
import com.example.ui.components.ScannerFeedbackBanner
import com.example.ui.components.SplitBillOrderDialog
import com.example.ui.components.hardwareBarcodeScanner
import com.example.ui.components.playBarcodeFeedback
import com.example.ui.components.playBarcodeNotFoundFeedback
import com.example.ui.theme.OnBrandWhite
import com.example.ui.theme.PrimaryBlue
import com.example.ui.theme.PrimaryBlueContainer
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SlateBackground
import com.example.ui.theme.SlateBorder
import com.example.ui.theme.SlateTextPrimary
import com.example.ui.theme.SlateTextSecondary
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.rememberResponsiveSpec
import com.example.ui.viewmodel.KasirViewModel
import com.example.util.Formatters
import kotlinx.coroutines.launch

internal enum class PosEntryMode(val label: String) {
    NORMAL("Normal"),
    CUSTOM("Custom")
}

internal enum class PosCatalogViewMode(val label: String) {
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
    var showCustomerDisplay by remember { mutableStateOf(false) }
    var showSplitItemDialog by remember { mutableStateOf(false) }
    var editingCartItem by remember { mutableStateOf<CartItem?>(null) }
    var scannedProductForPopup by remember { mutableStateOf<Product?>(null) }
    var variantPopupState by remember { mutableStateOf<Pair<Product, Pair<List<ProductVariantGroup>, Int>>?>(null) }
    var completedSplitReceipt by remember { mutableStateOf<TransactionRecord?>(null) }
    var lastScanBanner by remember { mutableStateOf<ScannerFeedbackBanner?>(null) }
    var notFoundScannedBarcode by remember { mutableStateOf<String?>(null) }
    var newProductPrefillBarcode by remember { mutableStateOf<String?>(null) }

    val responsiveSpec = rememberResponsiveSpec()
    val variantSyncScope = rememberCoroutineScope()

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

                    val customerDisplayIconButton: @Composable () -> Unit = {
                        IconButton(
                            onClick = { showCustomerDisplay = true },
                            modifier = Modifier.testTag("pos_customer_display_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Tv,
                                contentDescription = "Buka Layar Pelanggan",
                                tint = PrimaryBlue
                            )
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
                            customerDisplayIconButton()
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
                                customerDisplayIconButton()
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
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            color = PrimaryBlueContainer,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.2.dp, PrimaryBlue.copy(alpha = 0.4f)),
                            modifier = Modifier
                                .weight(1f)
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
                        Surface(
                            color = PureWhite,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.2.dp, PrimaryBlue.copy(alpha = 0.4f)),
                            modifier = Modifier
                                .size(52.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { showCustomerDisplay = true }
                                .testTag("pos_customer_display_button")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.Tv,
                                    contentDescription = "Buka Layar Pelanggan",
                                    tint = PrimaryBlue,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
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
            PosBottomCartBar(
                totalItems = totalItems,
                totalPrice = totalPrice,
                totalDiscountSaved = totalDiscountSaved,
                onSplitPayClick = { showSplitItemDialog = true },
                onCheckoutClick = onNavigateToCheckout
            )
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
                        val appCtx = context.applicationContext
                        com.example.sync.PendingWebSyncStore.enqueueProductVariants(appCtx, savedId, jual)
                        variantSyncScope.launch(kotlinx.coroutines.Dispatchers.IO) {
                            com.example.sync.PendingWebSyncStore.flushPending(appCtx)
                        }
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

    if (showCustomerDisplay) {
        Dialog(
            onDismissRequest = { showCustomerDisplay = false },
            properties = DialogProperties(
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = false
            )
        ) {
            CustomerDisplayScreen(
                viewModel = viewModel,
                onClose = { showCustomerDisplay = false }
            )
        }
    }
}
