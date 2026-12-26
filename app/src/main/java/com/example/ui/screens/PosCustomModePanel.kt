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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Remove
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.local.LocalPosExtrasStore
import com.example.domain.model.CartItem
import com.example.ui.theme.DangerRed
import com.example.ui.theme.PrimaryBlue
import com.example.ui.theme.PrimaryBlueContainer
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SlateBorder
import com.example.ui.theme.SlateTextMuted
import com.example.ui.theme.SlateTextPrimary
import com.example.ui.theme.SlateTextSecondary
import com.example.util.Formatters

@Composable
internal fun CustomPosModePanel(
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
