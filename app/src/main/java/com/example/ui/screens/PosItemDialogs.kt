package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.model.CartItem
import com.example.domain.model.Product
import com.example.domain.model.ProductDiscount
import com.example.ui.components.ProductThumbnail
import com.example.ui.theme.DangerRed
import com.example.ui.theme.PrimaryBlue
import com.example.ui.theme.PrimaryBlueContainer
import com.example.ui.theme.SlateBorder
import com.example.ui.theme.SlateTextMuted
import com.example.ui.theme.SlateTextPrimary
import com.example.ui.theme.SlateTextSecondary
import com.example.util.Formatters

@Composable
internal fun EditCartItemDialog(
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
internal fun ScannedProductPopupDialog(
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
