package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.BankAccountOption
import com.example.data.local.LocalPosExtrasStore
import com.example.domain.model.CartItem
import com.example.ui.components.KeepScreenOnDuringTransaction
import com.example.ui.viewmodel.KasirViewModel
import com.example.util.BarcodeGenerator
import com.example.util.CustomerDisplayLanServer
import com.example.util.Formatters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

private val DisplayBg = Color(0xFF0F172A)
private val DisplayCard = Color(0xFF1E293B)
private val DisplayBorder = Color(0xFF334155)
private val DisplayTextPrimary = Color(0xFFF8FAFC)
private val DisplayTextMuted = Color(0xFF94A3B8)
private val DisplayAccentBlue = Color(0xFF60A5FA)
private val DisplayHeroStart = Color(0xFF1D4ED8)
private val DisplayHeroEnd = Color(0xFF2563EB)
private val DisplaySavingsGreen = Color(0xFFBBF7D0)
private val DisplayLiveGreen = Color(0xFF22C55E)

@Composable
fun CustomerDisplayScreen(
    viewModel: KasirViewModel,
    onClose: (() -> Unit)? = null
) {
    KeepScreenOnDuringTransaction()
    val context = LocalContext.current
    val cart by viewModel.cart.collectAsStateWithLifecycle()
    val storeSettings by viewModel.storeSettings.collectAsStateWithLifecycle()

    val paymentQrConfig = remember(context) {
        LocalPosExtrasStore.getPaymentQrConfig(context)
    }
    val activeBanks = remember(paymentQrConfig) {
        paymentQrConfig.bankAccounts.filter { it.isActive }
    }

    val totalItems = remember(cart) { cart.sumOf { it.qty } }
    val grandTotal = remember(cart) { cart.sumOf { it.subtotal } }
    val totalDiscountSaved = remember(cart) { cart.sumOf { it.diskonSubtotal } }

    val qrisBitmap by produceState<Bitmap?>(initialValue = null, key1 = paymentQrConfig.qrisImagePath, key2 = paymentQrConfig.qrisEnabled) {
        value = if (!paymentQrConfig.qrisEnabled || paymentQrConfig.qrisImagePath.isBlank()) {
            null
        } else {
            withContext(Dispatchers.IO) {
                runCatching {
                    val file = File(paymentQrConfig.qrisImagePath)
                    if (file.exists() && file.length() > 0L) BitmapFactory.decodeFile(file.absolutePath) else null
                }.getOrNull()
            }
        }
    }

    val qrisDataUri by produceState(initialValue = "", key1 = paymentQrConfig.qrisImagePath, key2 = paymentQrConfig.qrisEnabled) {
        value = withContext(Dispatchers.IO) {
            CustomerDisplayLanServer.loadQrisDataUri(paymentQrConfig)
        }
    }

    val lanServer = remember { CustomerDisplayLanServer() }
    var shareLanEnabled by remember { mutableStateOf(false) }
    var lanUrl by remember { mutableStateOf("") }
    var lanError by remember { mutableStateOf("") }

    val lanQrBitmap by produceState<Bitmap?>(initialValue = null, key1 = lanUrl) {
        value = if (lanUrl.isBlank()) null else {
            withContext(Dispatchers.IO) {
                BarcodeGenerator.generateQrBitmap(lanUrl, 320)
            }
        }
    }

    LaunchedEffect(shareLanEnabled) {
        if (shareLanEnabled) {
            lanError = ""
            val res = withContext(Dispatchers.IO) {
                lanServer.start()
            }
            res.onSuccess { url ->
                lanUrl = url
                lanServer.updateState(
                    CustomerDisplayLanServer.createSnapshot(
                        storeSettings = storeSettings,
                        cart = cart,
                        paymentQrConfig = paymentQrConfig,
                        qrisDataUri = qrisDataUri
                    )
                )
            }.onFailure { err ->
                lanError = err.message ?: "Gagal menyalakan server lokal."
                lanUrl = ""
                shareLanEnabled = false
            }
        } else {
            lanUrl = ""
            lanError = ""
            withContext(Dispatchers.IO) { lanServer.stop() }
        }
    }

    LaunchedEffect(cart, storeSettings, paymentQrConfig, qrisDataUri, lanUrl) {
        if (lanServer.isRunning) {
            lanServer.updateState(
                CustomerDisplayLanServer.createSnapshot(
                    storeSettings = storeSettings,
                    cart = cart,
                    paymentQrConfig = paymentQrConfig,
                    qrisDataUri = qrisDataUri
                )
            )
        }
    }

    DisposableEffect(lanServer) {
        onDispose { lanServer.stop() }
    }

    BackHandler(enabled = onClose != null) {
        onClose?.invoke()
    }

    val storeMeta = remember(storeSettings) {
        buildList {
            if (storeSettings.alamat.isNotBlank()) add(storeSettings.alamat.trim())
            if (storeSettings.noTelepon.isNotBlank()) add("Telp: ${storeSettings.noTelepon.trim()}")
        }.joinToString(" • ").ifBlank { "Selamat berbelanja" }
    }

    Surface(
        modifier = Modifier
            .fillMaxSize()
            .background(DisplayBg)
            .testTag("customer_display_screen"),
        color = DisplayBg
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Top bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    color = DisplayHeroEnd.copy(alpha = 0.22f),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, DisplayAccentBlue.copy(alpha = 0.4f)),
                    modifier = Modifier.size(44.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.Tv,
                            contentDescription = "Layar Pelanggan",
                            tint = DisplayAccentBlue,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = storeSettings.namaWarung.ifBlank { "Kasir KU" },
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.ExtraBold,
                        color = DisplayTextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = storeMeta,
                        style = MaterialTheme.typography.bodySmall,
                        color = DisplayTextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Surface(
                    color = DisplayLiveGreen.copy(alpha = 0.16f),
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(1.dp, DisplayLiveGreen.copy(alpha = 0.5f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(DisplayLiveGreen)
                        )
                        Text(
                            text = "LIVE",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = DisplaySavingsGreen
                        )
                    }
                }
                if (onClose != null) {
                    IconButton(
                        onClick = onClose,
                        modifier = Modifier.testTag("customer_display_close_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Tutup Layar Pelanggan",
                            tint = DisplayTextPrimary
                        )
                    }
                }
            }

            BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
                val isWide = maxWidth >= 700.dp

                val cartPanel: @Composable (Modifier) -> Unit = { mod ->
                    CustomerCartListCard(
                        cart = cart,
                        isScrollableContainer = isWide,
                        modifier = mod
                    )
                }

                val paymentPanel: @Composable (Modifier) -> Unit = { mod ->
                    CustomerPaymentAndShareColumn(
                        totalItems = totalItems,
                        grandTotal = grandTotal,
                        totalDiscountSaved = totalDiscountSaved,
                        qrisEnabled = paymentQrConfig.qrisEnabled,
                        qrisLabel = paymentQrConfig.qrisLabel.ifBlank { "QRIS Toko" },
                        qrisInstructions = paymentQrConfig.qrisInstructions,
                        qrisBitmap = qrisBitmap,
                        activeBanks = activeBanks,
                        shareLanEnabled = shareLanEnabled,
                        lanUrl = lanUrl,
                        lanError = lanError,
                        lanQrBitmap = lanQrBitmap,
                        onToggleShareLan = { shareLanEnabled = it },
                        onCopyUrl = { url ->
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            cm?.setPrimaryClip(ClipData.newPlainText("URL Layar Pelanggan", url))
                            viewModel.emitMessage("Tautan Layar Pelanggan disalin")
                        },
                        modifier = mod
                    )
                }

                if (isWide) {
                    Row(
                        modifier = Modifier.fillMaxSize(),
                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        cartPanel(Modifier.weight(1.3f).fillMaxHeight())
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            paymentPanel(Modifier.fillMaxWidth())
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        paymentPanel(Modifier.fillMaxWidth())
                        cartPanel(Modifier.fillMaxWidth())
                    }
                }
            }
        }
    }
}

@Composable
private fun CustomerCartListCard(
    cart: List<CartItem>,
    isScrollableContainer: Boolean,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = DisplayCard,
        border = BorderStroke(1.dp, DisplayBorder),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.ShoppingBag,
                        contentDescription = null,
                        tint = DisplayAccentBlue,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "Rincian Pesanan",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = DisplayTextPrimary
                    )
                }
                Text(
                    text = "${cart.sumOf { it.qty }} item",
                    style = MaterialTheme.typography.labelLarge,
                    color = DisplayTextMuted
                )
            }
            HorizontalDivider(color = DisplayBorder)

            if (cart.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(if (isScrollableContainer) Modifier.weight(1f) else Modifier.height(180.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.ShoppingBag,
                            contentDescription = null,
                            tint = DisplayTextMuted.copy(alpha = 0.6f),
                            modifier = Modifier.size(44.dp)
                        )
                        Text(
                            text = "Selamat datang!",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = DisplayTextPrimary
                        )
                        Text(
                            text = "Pesanan Anda akan tampil otomatis di layar ini saat kasir menambahkan item.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = DisplayTextMuted,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 24.dp)
                        )
                    }
                }
            } else if (isScrollableContainer) {
                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(cart, key = { "${it.productId}_${it.catatanKhusus}" }) { item ->
                        CustomerCartItemRow(item)
                    }
                }
            } else {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    cart.forEach { item ->
                        CustomerCartItemRow(item)
                    }
                }
            }
        }
    }
}

@Composable
private fun CustomerCartItemRow(item: CartItem) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = DisplayBg,
        border = BorderStroke(1.dp, DisplayBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = item.namaProduk,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = DisplayTextPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                val discText = if (item.diskonSubtotal > 0L) " • Hemat ${Formatters.rupiah(item.diskonSubtotal)}" else ""
                Text(
                    text = "${Formatters.number(item.qty)} ${item.satuan.ifBlank { "pcs" }} × ${Formatters.rupiah(item.hargaJual)}$discText",
                    style = MaterialTheme.typography.bodySmall,
                    color = DisplayTextMuted
                )
                if (item.catatanKhusus.isNotBlank()) {
                    Text(
                        text = item.catatanKhusus,
                        style = MaterialTheme.typography.bodySmall,
                        color = DisplayAccentBlue
                    )
                }
            }
            Text(
                text = Formatters.rupiah(item.subtotal),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.ExtraBold,
                color = DisplayAccentBlue
            )
        }
    }
}

@Composable
private fun CustomerPaymentAndShareColumn(
    totalItems: Int,
    grandTotal: Long,
    totalDiscountSaved: Long,
    qrisEnabled: Boolean,
    qrisLabel: String,
    qrisInstructions: String,
    qrisBitmap: Bitmap?,
    activeBanks: List<BankAccountOption>,
    shareLanEnabled: Boolean,
    lanUrl: String,
    lanError: String,
    lanQrBitmap: Bitmap?,
    onToggleShareLan: (Boolean) -> Unit,
    onCopyUrl: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Hero total card
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(Brush.linearGradient(listOf(DisplayHeroStart, DisplayHeroEnd)))
                .padding(20.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "TOTAL TAGIHAN ($totalItems ITEM)",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFFDBEAFE)
                )
                Text(
                    text = Formatters.rupiah(grandTotal),
                    style = MaterialTheme.typography.headlineLarge,
                    fontWeight = FontWeight.Black,
                    color = Color.White,
                    modifier = Modifier.testTag("customer_display_grand_total")
                )
                if (totalDiscountSaved > 0L) {
                    Text(
                        text = "Anda hemat ${Formatters.rupiah(totalDiscountSaved)}",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = DisplaySavingsGreen
                    )
                }
            }
        }

        // QRIS card
        if (qrisEnabled && qrisBitmap != null) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = Color.White,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = qrisLabel,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = DisplayBg
                    )
                    Image(
                        bitmap = qrisBitmap.asImageBitmap(),
                        contentDescription = "Kode QRIS Pembayaran",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .size(220.dp)
                            .clip(RoundedCornerShape(10.dp))
                    )
                    Text(
                        text = qrisInstructions.ifBlank { "Scan kode QRIS di atas untuk membayar." },
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFF475569),
                        textAlign = TextAlign.Center
                    )
                }
            }
        }

        // Active bank accounts
        if (activeBanks.isNotEmpty()) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = DisplayCard,
                border = BorderStroke(1.dp, DisplayBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.AccountBalance,
                            contentDescription = null,
                            tint = DisplayAccentBlue,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Rekening Transfer",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = DisplayTextPrimary
                        )
                    }
                    activeBanks.forEach { bank ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = DisplayBg,
                            border = BorderStroke(1.dp, DisplayBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                                Text(
                                    text = "${bank.bankName} • ${bank.accountNumber}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = DisplayTextPrimary
                                )
                                Text(
                                    text = "a.n. ${bank.accountHolder}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = DisplayTextMuted
                                )
                            }
                        }
                    }
                }
            }
        }

        // Share to second tablet via Local Wi-Fi
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = DisplayCard,
            border = BorderStroke(1.dp, DisplayBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Wifi,
                        contentDescription = null,
                        tint = if (shareLanEnabled) DisplayLiveGreen else DisplayTextMuted,
                        modifier = Modifier.size(20.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Bagikan ke Tablet Kedua (Wi-Fi Lokal)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = DisplayTextPrimary
                        )
                        Text(
                            text = "Tampilkan live di browser tablet/HP pembeli dalam 1 jaringan Wi-Fi.",
                            style = MaterialTheme.typography.bodySmall,
                            color = DisplayTextMuted
                        )
                    }
                    Switch(
                        checked = shareLanEnabled,
                        onCheckedChange = onToggleShareLan,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = DisplayLiveGreen
                        ),
                        modifier = Modifier.testTag("customer_display_lan_switch")
                    )
                }

                if (lanError.isNotBlank()) {
                    Text(
                        text = lanError,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFFFCA5A5)
                    )
                }

                if (shareLanEnabled && lanUrl.isNotBlank()) {
                    HorizontalDivider(color = DisplayBorder)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = Color.White,
                            modifier = Modifier.size(96.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(6.dp)) {
                                if (lanQrBitmap != null) {
                                    Image(
                                        bitmap = lanQrBitmap.asImageBitmap(),
                                        contentDescription = "QR Tautan Layar Pelanggan Wi-Fi",
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Default.QrCode2,
                                        contentDescription = null,
                                        tint = DisplayBg,
                                        modifier = Modifier.size(36.dp)
                                    )
                                }
                            }
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "Scan QR atau buka alamat ini di tablet kedua:",
                                style = MaterialTheme.typography.bodySmall,
                                color = DisplayTextMuted
                            )
                            Text(
                                text = lanUrl,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = DisplayAccentBlue
                            )
                            OutlinedButton(
                                onClick = { onCopyUrl(lanUrl) },
                                border = BorderStroke(1.dp, DisplayAccentBlue.copy(alpha = 0.6f)),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("customer_display_copy_url_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ContentCopy,
                                    contentDescription = null,
                                    tint = DisplayAccentBlue,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = "Salin Alamat",
                                    color = DisplayAccentBlue,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
