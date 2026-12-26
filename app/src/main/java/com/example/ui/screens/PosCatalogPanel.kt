package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.domain.model.CartItem
import com.example.domain.model.Product
import com.example.domain.model.ProductDiscount
import com.example.ui.components.ProductThumbnail
import com.example.ui.theme.DangerRed
import com.example.ui.theme.OnBrandWhite
import com.example.ui.theme.PrimaryBlue
import com.example.ui.theme.PrimaryBlueContainer
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SlateBorder
import com.example.ui.theme.SlateTextMuted
import com.example.ui.theme.SlateTextPrimary
import com.example.ui.theme.SlateTextSecondary
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.SuccessGreenContainer
import com.example.util.Formatters

@Composable
internal fun NormalPosCatalogPanel(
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
