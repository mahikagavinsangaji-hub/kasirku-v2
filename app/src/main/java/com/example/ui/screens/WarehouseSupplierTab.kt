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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.unit.dp
import com.example.domain.model.Supplier
import com.example.ui.theme.DangerRed
import com.example.ui.theme.PrimaryBlue
import com.example.ui.theme.PrimaryBlueContainer
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SlateBorder
import com.example.ui.theme.SlateTextMuted
import com.example.ui.theme.SlateTextSecondary

@Composable
internal fun WarehouseSupplierTab(
    suppliers: List<Supplier>,
    onSaveSupplier: (
        existingId: String?,
        nama: String,
        kontak: String,
        noTelepon: String,
        alamat: String,
        kategoriPasokan: String,
        catatan: String,
        onDone: () -> Unit
    ) -> Unit,
    onDeleteSupplier: (Supplier) -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var editingSupplier by remember { mutableStateOf<Supplier?>(null) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var deletingSupplier by remember { mutableStateOf<Supplier?>(null) }

    val filtered = remember(suppliers, searchQuery) {
        if (searchQuery.isBlank()) suppliers
        else suppliers.filter {
            it.nama.contains(searchQuery, true) ||
                it.kategoriPasokan.contains(searchQuery, true) ||
                it.kontak.contains(searchQuery, true)
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Surface(color = PureWhite, shadowElevation = 1.dp) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Cari supplier...") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp)
                )
                Button(
                    onClick = { showCreateDialog = true },
                    modifier = Modifier
                        .height(52.dp)
                        .testTag("warehouse_add_supplier_button"),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Tambah Supplier")
                    Spacer(Modifier.width(4.dp))
                    Text("Supplier")
                }
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (filtered.isEmpty()) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = PureWhite),
                        border = BorderStroke(1.dp, SlateBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(Icons.Default.LocalShipping, contentDescription = null, tint = SlateTextMuted, modifier = Modifier.size(36.dp))
                            Spacer(Modifier.height(8.dp))
                            Text("Belum ada data supplier.", color = SlateTextSecondary)
                        }
                    }
                }
            } else {
                items(filtered, key = { it.id }) { sup ->
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = PureWhite),
                        border = BorderStroke(1.dp, SlateBorder)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(sup.nama, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                    if (sup.kategoriPasokan.isNotBlank()) {
                                        Surface(color = PrimaryBlueContainer, shape = RoundedCornerShape(6.dp)) {
                                            Text(
                                                text = sup.kategoriPasokan,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = PrimaryBlue,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }
                                val contactLine = listOfNotNull(
                                    sup.kontak.takeIf(String::isNotBlank),
                                    sup.noTelepon.takeIf(String::isNotBlank)
                                ).joinToString(" • ")
                                if (contactLine.isNotBlank()) {
                                    Text(contactLine, style = MaterialTheme.typography.bodySmall, color = SlateTextSecondary)
                                }
                                if (sup.alamat.isNotBlank()) {
                                    Text(sup.alamat, style = MaterialTheme.typography.bodySmall, color = SlateTextMuted)
                                }
                            }
                            IconButton(onClick = { editingSupplier = sup }) {
                                Icon(Icons.Default.Edit, contentDescription = "Edit Supplier", tint = PrimaryBlue)
                            }
                            IconButton(onClick = { deletingSupplier = sup }) {
                                Icon(Icons.Default.Delete, contentDescription = "Hapus Supplier", tint = DangerRed)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog || editingSupplier != null) {
        val current = editingSupplier
        var nama by remember(current) { mutableStateOf(current?.nama.orEmpty()) }
        var kontak by remember(current) { mutableStateOf(current?.kontak.orEmpty()) }
        var telp by remember(current) { mutableStateOf(current?.noTelepon.orEmpty()) }
        var alamat by remember(current) { mutableStateOf(current?.alamat.orEmpty()) }
        var kategori by remember(current) { mutableStateOf(current?.kategoriPasokan.orEmpty()) }
        var catatan by remember(current) { mutableStateOf(current?.catatan.orEmpty()) }

        AlertDialog(
            onDismissRequest = {
                showCreateDialog = false
                editingSupplier = null
            },
            title = { Text(if (current == null) "Tambah Supplier" else "Edit Supplier") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = nama,
                        onValueChange = { nama = it },
                        label = { Text("Nama Perusahaan / Supplier *") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("supplier_name_input"),
                        shape = RoundedCornerShape(10.dp)
                    )
                    OutlinedTextField(
                        value = kontak,
                        onValueChange = { kontak = it },
                        label = { Text("Nama Sales / PIC") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp)
                    )
                    OutlinedTextField(
                        value = telp,
                        onValueChange = { telp = it },
                        label = { Text("No. Telepon / WA") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp)
                    )
                    OutlinedTextField(
                        value = kategori,
                        onValueChange = { kategori = it },
                        label = { Text("Kategori Pasokan (mis. Sembako)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp)
                    )
                    OutlinedTextField(
                        value = alamat,
                        onValueChange = { alamat = it },
                        label = { Text("Alamat") },
                        maxLines = 2,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp)
                    )
                    OutlinedTextField(
                        value = catatan,
                        onValueChange = { catatan = it },
                        label = { Text("Catatan") },
                        maxLines = 2,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp)
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onSaveSupplier(current?.id, nama, kontak, telp, alamat, kategori, catatan) {
                            showCreateDialog = false
                            editingSupplier = null
                        }
                    },
                    modifier = Modifier.testTag("supplier_save_button")
                ) {
                    Text("Simpan")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showCreateDialog = false
                        editingSupplier = null
                    }
                ) { Text("Batal") }
            }
        )
    }

    if (deletingSupplier != null) {
        val sup = deletingSupplier!!
        AlertDialog(
            onDismissRequest = { deletingSupplier = null },
            title = { Text("Hapus Supplier?") },
            text = { Text("Supplier '${sup.nama}' akan dihapus dari daftar gudang.") },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteSupplier(sup)
                        deletingSupplier = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = DangerRed)
                ) { Text("Hapus") }
            },
            dismissButton = {
                TextButton(onClick = { deletingSupplier = null }) { Text("Batal") }
            }
        )
    }
}
