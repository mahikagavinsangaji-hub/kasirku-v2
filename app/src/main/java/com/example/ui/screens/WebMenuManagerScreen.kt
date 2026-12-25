package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.Web
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.LocalPosExtrasStore
import com.example.data.local.WebMenuConfig
import com.example.data.local.WebMenuTheme
import com.example.data.local.WebProductOverride
import com.example.domain.model.Product
import com.example.ui.components.ProductThumbnail
import com.example.ui.theme.DangerRed
import com.example.ui.theme.DangerRedContainer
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
import com.example.ui.theme.WarningAmber
import com.example.ui.theme.WarningAmberContainer
import com.example.ui.viewmodel.KasirViewModel
import com.example.util.Formatters

import java.net.URLEncoder

private val WEB_BADGE_OPTIONS = listOf("", "Rekomendasi", "Terlaris", "Baru")

/**
 * Manajemen Produk Menu Web Pelanggan:
 * Atur produk mana yang tampil di web pelanggan, harga/nama khusus web,
 * deskripsi singkat, badge unggulan, status habis sementara, serta tema tampilan.
 */
@Composable
fun WebMenuManagerScreen(
    viewModel: KasirViewModel,
    onOpenPreview: () -> Unit = {}
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val products by viewModel.products.collectAsStateWithLifecycle()
    val storeSettings by viewModel.storeSettings.collectAsStateWithLifecycle()
    val apiBaseUrl by viewModel.apiBaseUrl.collectAsStateWithLifecycle()
    val hostingStoreIdFromToken by viewModel.hostingStoreIdFromToken.collectAsStateWithLifecycle()
    val rollState by viewModel.rollState.collectAsStateWithLifecycle()

    val baseOrderUrl = remember(apiBaseUrl) {
        apiBaseUrl.trim().trimEnd('/').ifBlank { "https://mahika.mitraweb.it/kasirku" }
    }
    val storeName = storeSettings.namaWarung.ifBlank { "Kasir KU" }
    val outletSlug = remember(storeName) {
        storeName.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-').ifBlank { "outlet" }
    }
    var customOutletId by remember { mutableStateOf(LocalPosExtrasStore.getHostingStoreId(context)) }
    var showEditOutletDialog by remember { mutableStateOf(false) }
    val outletKey = remember(customOutletId, hostingStoreIdFromToken, rollState.storeId, outletSlug) {
        customOutletId
            .ifBlank { hostingStoreIdFromToken.trim() }
            .ifBlank { rollState.storeId.orEmpty().trim() }
            .ifBlank { outletSlug }
    }
    val isRealStoreId = remember(outletKey, outletSlug) {
        outletKey.startsWith("STR-", ignoreCase = true) || outletKey != outletSlug
    }
    val publicWebMenuUrl = remember(baseOrderUrl, outletKey) {
        "$baseOrderUrl/order?outlet=${URLEncoder.encode(outletKey, "UTF-8")}"
    }

    var config by remember { mutableStateOf(LocalPosExtrasStore.getWebMenuConfig(context)) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("Semua") }
    var showFilters by remember { mutableStateOf(false) }
    var showAppearanceEditor by remember { mutableStateOf(false) }
    var editingProduct by remember { mutableStateOf<Product?>(null) }

    var taglineDraft by remember(config.tagline) { mutableStateOf(config.tagline) }
    var openHoursDraft by remember(config.openHours) { mutableStateOf(config.openHours) }
    var waDraft by remember(config.whatsappNumber) { mutableStateOf(config.whatsappNumber) }

    fun updateConfig(next: WebMenuConfig) {
        config = next
        LocalPosExtrasStore.saveWebMenuConfig(context, next)
    }

    val categories = remember(products) {
        listOf("Semua") + products
            .map { it.kategori.ifBlank { "Lainnya" } }
            .distinctBy { it.lowercase() }
            .sorted()
    }

    val filteredProducts = remember(products, searchQuery, selectedCategory) {
        val q = searchQuery.trim()
        products.filter { prod ->
            val cat = prod.kategori.ifBlank { "Lainnya" }
            val matchCat = selectedCategory == "Semua" || cat.equals(selectedCategory, ignoreCase = true)
            val matchQ = q.isBlank() ||
                prod.namaProduk.contains(q, ignoreCase = true) ||
                prod.kodeBarcode.contains(q, ignoreCase = true) ||
                cat.contains(q, ignoreCase = true)
            matchCat && matchQ
        }.sortedWith(
            compareBy(
                { config.resolveOverride(it.id).sortOrder },
                { it.kategori.lowercase() },
                { it.namaProduk.lowercase() }
            )
        )
    }

    val visibleCount = remember(products, config) {
        products.count { config.resolveOverride(it.id).visibleOnWeb }
    }
    val hiddenCount = (products.size - visibleCount).coerceAtLeast(0)
    val soldOutCount = remember(products, config) {
        products.count {
            val ov = config.resolveOverride(it.id)
            ov.visibleOnWeb && (ov.soldOut || (!it.isUnlimitedStock && it.stok <= 0))
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(SlateBackground)
            .navigationBarsPadding(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Ringkasan & Tombol Preview Web Menu
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = PureWhite),
                border = BorderStroke(1.dp, SlateBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Default.Web, contentDescription = null, tint = PrimaryBlue)
                            Spacer(Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = "Produk Menu Web Pelanggan",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = SlateTextPrimary
                                )
                                Text(
                                    text = "Pilih produk yang ditampilkan di halaman web pelanggan.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SlateTextSecondary
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        WebStatPill("Total", Formatters.number(products.size), PrimaryBlueContainer, PrimaryBlue, Modifier.weight(1f))
                        WebStatPill("Tampil", Formatters.number(visibleCount), SuccessGreenContainer, SuccessGreen, Modifier.weight(1f))
                        WebStatPill("Sembunyi", Formatters.number(hiddenCount), SlateBackground, SlateTextSecondary, Modifier.weight(1f))
                        WebStatPill("Habis", Formatters.number(soldOutCount), WarningAmberContainer, WarningAmber, Modifier.weight(1f))
                    }

                    Button(
                        onClick = onOpenPreview,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("web_menu_open_preview_btn")
                    ) {
                        Icon(Icons.Default.Visibility, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Lihat Preview Menu Web", fontWeight = FontWeight.Bold)
                    }

                    HorizontalDivider(color = SlateBorder)
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Link Menu Web Pelanggan",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = SlateTextPrimary
                        )
                        Surface(
                            color = SlateBackground,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, SlateBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = publicWebMenuUrl,
                                style = MaterialTheme.typography.bodySmall,
                                color = PrimaryBlue,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    clipboard.setText(AnnotatedString(publicWebMenuUrl))
                                    viewModel.emitMessage("Link Menu Web disalin!")
                                },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("web_menu_copy_link_btn")
                            ) {
                                Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Salin", maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = { showEditOutletDialog = true },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("web_menu_edit_outlet_btn")
                            ) {
                                Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("ID Toko", maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = {
                                    runCatching {
                                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(publicWebMenuUrl))
                                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        context.startActivity(intent)
                                    }.onFailure {
                                        viewModel.emitMessage("Tidak dapat membuka browser untuk link menu web.")
                                    }
                                },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("web_menu_open_link_btn")
                            ) {
                                Icon(Icons.Default.OpenInBrowser, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Buka", maxLines = 1)
                            }
                        }
                        Text(
                            text = if (isRealStoreId) {
                                "ID Toko aktif: $outletKey (otomatis terbuka saat tautan atau QR dipindai)."
                            } else {
                                "Masih memakai nama toko ($outletKey). Login ulang/sinkron ke server atau tekan ID Toko untuk memakai kode STR-..."
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isRealStoreId) SuccessGreen else WarningAmber
                        )
                    }
                }
            }
        }

        // 2. Tema & Info Header Web Menu (Collapsible)
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = PureWhite),
                border = BorderStroke(1.dp, SlateBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Default.Palette, contentDescription = null, tint = PrimaryBlue)
                            Spacer(Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = "Tampilan & Header Web Menu",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = SlateTextPrimary
                                )
                                Text(
                                    text = "Tema aktif: ${WebMenuTheme.fromId(config.themeId).label}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SlateTextMuted
                                )
                            }
                        }
                        TextButton(
                            onClick = { showAppearanceEditor = !showAppearanceEditor },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("web_menu_toggle_appearance_btn")
                        ) {
                            Text(if (showAppearanceEditor) "Tutup" else "Atur")
                            Icon(
                                if (showAppearanceEditor) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                contentDescription = null
                            )
                        }
                    }

                    AnimatedVisibility(visible = showAppearanceEditor) {
                        Column(
                            modifier = Modifier.padding(top = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            HorizontalDivider(color = SlateBorder)
                            Text(
                                text = "Pilih Tema Elegan",
                                style = MaterialTheme.typography.labelLarge,
                                color = SlateTextSecondary
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                WebMenuTheme.entries.forEach { theme ->
                                    FilterChip(
                                        selected = config.themeId.equals(theme.id, ignoreCase = true),
                                        onClick = { updateConfig(config.copy(themeId = theme.id)) },
                                        label = { Text(theme.label) },
                                        modifier = Modifier.heightIn(min = 48.dp),
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = PrimaryBlueContainer,
                                            selectedLabelColor = PrimaryBlue
                                        )
                                    )
                                }
                            }

                            OutlinedTextField(
                                value = taglineDraft,
                                onValueChange = { taglineDraft = it },
                                label = { Text("Tagline / Sambutan Toko") },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = openHoursDraft,
                                onValueChange = { openHoursDraft = it },
                                label = { Text("Jam Operasional") },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = waDraft,
                                onValueChange = { waDraft = it.filter { ch -> ch.isDigit() || ch == '+' } },
                                label = { Text("No. WhatsApp Toko (Opsional)") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Izinkan Dine-In", style = MaterialTheme.typography.bodyMedium)
                                Switch(
                                    checked = config.allowDineIn,
                                    onCheckedChange = { updateConfig(config.copy(allowDineIn = it)) }
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Izinkan Take Away", style = MaterialTheme.typography.bodyMedium)
                                Switch(
                                    checked = config.allowTakeAway,
                                    onCheckedChange = { updateConfig(config.copy(allowTakeAway = it)) }
                                )
                            }
                            Button(
                                onClick = {
                                    updateConfig(
                                        config.copy(
                                            tagline = taglineDraft.trim(),
                                            openHours = openHoursDraft.trim(),
                                            whatsappNumber = waDraft.trim()
                                        )
                                    )
                                    viewModel.emitMessage("Tampilan header Menu Web berhasil disimpan.")
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = SuccessGreen),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("web_menu_save_appearance_btn")
                            ) {
                                Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Simpan Pengaturan Header")
                            }
                        }
                    }
                }
            }
        }

        // 3. Pencarian, Filter Kategori, & Aksi Massal 1 Baris
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                        placeholder = { Text("Cari produk untuk ditampilkan di web...") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("web_menu_search_input")
                    )
                    val hasActiveCat = selectedCategory != "Semua"
                    OutlinedButton(
                        onClick = { showFilters = !showFilters },
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.2.dp, if (showFilters || hasActiveCat) PrimaryBlue else SlateBorder),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = if (showFilters || hasActiveCat) PrimaryBlueContainer else PureWhite,
                            contentColor = if (showFilters || hasActiveCat) PrimaryBlue else SlateTextPrimary
                        ),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                        modifier = Modifier
                            .heightIn(min = 50.dp)
                            .testTag("web_menu_toggle_filter_button")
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
                AnimatedVisibility(visible = showFilters) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(categories, key = { it }) { cat ->
                                FilterChip(
                                    selected = selectedCategory.equals(cat, ignoreCase = true),
                                    onClick = { selectedCategory = cat },
                                    label = { Text(cat) },
                                    modifier = Modifier.heightIn(min = 48.dp),
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = PrimaryBlueContainer,
                                        selectedLabelColor = PrimaryBlue
                                    )
                                )
                            }
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                    OutlinedButton(
                        onClick = {
                            val nextMap = config.overrides.toMutableMap()
                            products.forEach { p ->
                                val prev = config.resolveOverride(p.id)
                                nextMap[p.id] = prev.copy(visibleOnWeb = true)
                            }
                            updateConfig(config.copy(defaultShowAllProducts = true, overrides = nextMap))
                            viewModel.emitMessage("Semua produk ditampilkan di Menu Web.")
                        },
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) { Text("Tampilkan Semua", maxLines = 1) }

                    OutlinedButton(
                        onClick = {
                            val nextMap = config.overrides.toMutableMap()
                            products.forEach { p ->
                                val prev = config.resolveOverride(p.id)
                                nextMap[p.id] = prev.copy(visibleOnWeb = false)
                            }
                            updateConfig(config.copy(defaultShowAllProducts = false, overrides = nextMap))
                            viewModel.emitMessage("Semua produk disembunyikan dari Menu Web.")
                        },
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) { Text("Sembunyikan Semua", maxLines = 1) }

                    OutlinedButton(
                        onClick = {
                            val nextMap = config.overrides.toMutableMap()
                            products.forEach { p ->
                                val prev = config.resolveOverride(p.id)
                                nextMap[p.id] = prev.copy(visibleOnWeb = p.stok > 0.0)
                            }
                            updateConfig(config.copy(overrides = nextMap))
                            viewModel.emitMessage("Hanya produk dengan stok > 0 yang ditampilkan.")
                        },
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) { Text("Hanya Stok > 0", maxLines = 1) }
                        }
                    }
                }
            }
        }

        // 4. Daftar Produk
        if (filteredProducts.isEmpty()) {
            item {
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = PureWhite),
                    border = BorderStroke(1.dp, SlateBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Tidak ada produk yang cocok dengan filter pencarian.",
                        style = MaterialTheme.typography.bodySmall,
                        color = SlateTextMuted,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        } else {
            items(filteredProducts, key = { it.id }) { prod ->
                val ov = config.resolveOverride(prod.id)
                val displayName = ov.webName.trim().ifBlank { prod.namaProduk }
                val displayPrice = ov.webPrice ?: prod.hargaJual
                val isOut = ov.soldOut || prod.stok <= 0.0

                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = PureWhite),
                    border = BorderStroke(
                        1.dp,
                        if (ov.visibleOnWeb) SlateBorder else SlateBorder.copy(alpha = 0.6f)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("web_menu_product_card_${prod.id}")
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            ProductThumbnail(
                                fotoUrl = prod.fotoUrl,
                                name = displayName,
                                modifier = Modifier.size(52.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = displayName,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (ov.visibleOnWeb) SlateTextPrimary else SlateTextMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${Formatters.rupiah(displayPrice)} • Stok ${prod.displayStock()} • ${prod.kategori.ifBlank { "Umum" }}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SlateTextSecondary
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Surface(
                                        color = if (ov.visibleOnWeb) SuccessGreenContainer else SlateBackground,
                                        shape = RoundedCornerShape(6.dp)
                                    ) {
                                        Text(
                                            text = if (ov.visibleOnWeb) "Tampil Web" else "Disembunyikan",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (ov.visibleOnWeb) SuccessGreen else SlateTextMuted,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                    if (isOut) {
                                        Surface(color = DangerRedContainer, shape = RoundedCornerShape(6.dp)) {
                                            Text(
                                                text = "Habis",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = DangerRed,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                    if (ov.badge.isNotBlank()) {
                                        Surface(color = WarningAmberContainer, shape = RoundedCornerShape(6.dp)) {
                                            Text(
                                                text = ov.badge,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = WarningAmber,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }
                            }
                            Switch(
                                checked = ov.visibleOnWeb,
                                onCheckedChange = { checked ->
                                    val nextMap = config.overrides.toMutableMap()
                                    nextMap[prod.id] = ov.copy(visibleOnWeb = checked)
                                    updateConfig(config.copy(overrides = nextMap))
                                },
                                modifier = Modifier.testTag("web_menu_toggle_${prod.id}")
                            )
                        }

                        if (ov.webDescription.isNotBlank()) {
                            Text(
                                text = ov.webDescription,
                                style = MaterialTheme.typography.bodySmall,
                                color = SlateTextSecondary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            OutlinedButton(
                                onClick = { editingProduct = prod },
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("web_menu_edit_${prod.id}")
                            ) {
                                Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Atur Tampilan Web")
                            }
                        }
                    }
                }
            }
        }
    }

    editingProduct?.let { prod ->
        val currentOv = config.resolveOverride(prod.id)
        EditWebProductDialog(
            product = prod,
            initial = currentOv,
            onDismiss = { editingProduct = null },
            onSave = { updated ->
                val nextMap = config.overrides.toMutableMap()
                nextMap[prod.id] = updated
                updateConfig(config.copy(overrides = nextMap))
                editingProduct = null
                viewModel.emitMessage("Tampilan web '${prod.namaProduk}' diperbarui.")
            }
        )
    }

    if (showEditOutletDialog) {
        var outletDraft by remember(customOutletId, hostingStoreIdFromToken, rollState.storeId) {
            mutableStateOf(
                customOutletId
                    .ifBlank { hostingStoreIdFromToken.trim() }
                    .ifBlank { rollState.storeId.orEmpty().trim() }
            )
        }
        AlertDialog(
            onDismissRequest = { showEditOutletDialog = false },
            title = { Text("Atur ID Toko Hosting") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Masukkan store_id asli dari hosting (format STR-...) atau biarkan kosong untuk memakai ID otomatis dari akun login / nama toko.",
                        style = MaterialTheme.typography.bodySmall,
                        color = SlateTextSecondary
                    )
                    OutlinedTextField(
                        value = outletDraft,
                        onValueChange = { outletDraft = it },
                        label = { Text("ID Toko / Store ID") },
                        placeholder = { Text("Contoh: STR-1A2B3C4D5E6F") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("web_menu_outlet_id_input")
                    )
                    Text(
                        text = "ID aktif saat ini: $outletKey",
                        style = MaterialTheme.typography.labelSmall,
                        color = SlateTextMuted
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val cleaned = outletDraft.trim()
                        LocalPosExtrasStore.saveHostingStoreId(context, cleaned)
                        customOutletId = cleaned
                        showEditOutletDialog = false
                        viewModel.emitMessage(
                            if (cleaned.isNotBlank()) "ID Toko diperbarui ke $cleaned"
                            else "ID Toko dikembalikan ke otomatis"
                        )
                    },
                    modifier = Modifier.testTag("web_menu_outlet_id_save_btn")
                ) {
                    Text("Simpan")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showEditOutletDialog = false },
                    modifier = Modifier.testTag("web_menu_outlet_id_cancel_btn")
                ) {
                    Text("Batal")
                }
            }
        )
    }
}

@Composable
private fun WebStatPill(
    label: String,
    value: String,
    bg: androidx.compose.ui.graphics.Color,
    fg: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier
) {
    Surface(color = bg, shape = RoundedCornerShape(10.dp), modifier = modifier) {
        Column(
            modifier = Modifier.padding(vertical = 8.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold, color = fg)
            Text(label, style = MaterialTheme.typography.labelSmall, color = fg, maxLines = 1)
        }
    }
}

@Composable
private fun EditWebProductDialog(
    product: Product,
    initial: WebProductOverride,
    onDismiss: () -> Unit,
    onSave: (WebProductOverride) -> Unit
) {
    var visible by remember { mutableStateOf(initial.visibleOnWeb) }
    var webName by remember { mutableStateOf(initial.webName) }
    var webPriceText by remember { mutableStateOf(initial.webPrice?.toString().orEmpty()) }
    var webDesc by remember { mutableStateOf(initial.webDescription) }
    var badge by remember { mutableStateOf(initial.badge) }
    var soldOut by remember { mutableStateOf(initial.soldOut) }
    var sortOrderText by remember { mutableStateOf(if (initial.sortOrder != 0) initial.sortOrder.toString() else "") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Atur Tampilan Web") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Produk katalog: ${product.namaProduk} (${Formatters.rupiah(product.hargaJual)})",
                    style = MaterialTheme.typography.bodySmall,
                    color = SlateTextSecondary
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Tampilkan di Web", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = visible, onCheckedChange = { visible = it })
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Tandai Habis Sementara", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = soldOut, onCheckedChange = { soldOut = it })
                }
                OutlinedTextField(
                    value = webName,
                    onValueChange = { webName = it },
                    label = { Text("Nama Tampil Web (Opsional)") },
                    placeholder = { Text(product.namaProduk) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = webPriceText,
                    onValueChange = { webPriceText = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Harga Tampil Web Rp (Opsional)") },
                    placeholder = { Text("Kosong = ${Formatters.rupiah(product.hargaJual)}") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = webDesc,
                    onValueChange = { webDesc = it.take(140) },
                    label = { Text("Deskripsi Singkat Menu (Opsional)") },
                    placeholder = { Text("Mis. Kopi arabika segar dengan gula aren asli") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Label Sorotan:", style = MaterialTheme.typography.labelMedium, color = SlateTextSecondary)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    WEB_BADGE_OPTIONS.forEach { opt ->
                        FilterChip(
                            selected = badge.equals(opt, ignoreCase = true),
                            onClick = { badge = opt },
                            label = { Text(opt.ifBlank { "Tidak Ada" }) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }
                OutlinedTextField(
                    value = sortOrderText,
                    onValueChange = { sortOrderText = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Urutan Tampil (Opsional, 0 = default)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        initial.copy(
                            visibleOnWeb = visible,
                            webName = webName.trim(),
                            webPrice = webPriceText.toLongOrNull(),
                            webDescription = webDesc.trim(),
                            badge = badge,
                            soldOut = soldOut,
                            sortOrder = sortOrderText.toIntOrNull() ?: 0
                        )
                    )
                },
                modifier = Modifier.testTag("web_menu_dialog_save_btn")
            ) {
                Text("Simpan")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        }
    )
}
