package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.local.ProductVariantGroup
import com.example.data.local.ProductVariantOption
import com.example.domain.model.Product
import com.example.domain.model.ProductDiscount
import com.example.ui.theme.DangerRed
import com.example.ui.theme.OnBrandWhite
import com.example.ui.theme.PrimaryBlue
import com.example.ui.theme.PrimaryBlueContainer
import com.example.ui.theme.SlateBackground
import com.example.ui.theme.SlateBorder
import com.example.ui.theme.SlateTextMuted
import com.example.ui.theme.SlateTextPrimary
import com.example.ui.theme.SlateTextSecondary
import com.example.util.Formatters
import java.util.UUID

private fun newVariantId(prefix: String): String =
    "${prefix}_${UUID.randomUUID().toString().take(8)}"

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProductVariantEditorSection(
    groups: List<ProductVariantGroup>,
    onGroupsChange: (List<ProductVariantGroup>) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("product_variant_editor_section"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Tune,
                contentDescription = null,
                tint = PrimaryBlue,
                modifier = Modifier.size(18.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Varian / Topping Kustom (Opsional)",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = SlateTextPrimary
                )
                Text(
                    text = "Misal: Level Pedas, Topping + biaya tambahan",
                    style = MaterialTheme.typography.bodySmall,
                    color = SlateTextSecondary
                )
            }
        }

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            OutlinedButton(
                onClick = {
                    val preset = ProductVariantGroup(
                        id = newVariantId("grp"),
                        name = "Level Pedas",
                        isRequired = true,
                        allowMultiple = false,
                        options = listOf(
                            ProductVariantOption(newVariantId("opt"), "Tidak Pedas", 0L),
                            ProductVariantOption(newVariantId("opt"), "Sedang", 0L),
                            ProductVariantOption(newVariantId("opt"), "Pedas", 2000L),
                            ProductVariantOption(newVariantId("opt"), "Extra Pedas", 3000L)
                        )
                    )
                    onGroupsChange(groups + preset)
                },
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("variant_preset_pedas_btn")
            ) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(4.dp))
                Text("Level Pedas", style = MaterialTheme.typography.labelSmall, maxLines = 1)
            }

            OutlinedButton(
                onClick = {
                    val preset = ProductVariantGroup(
                        id = newVariantId("grp"),
                        name = "Topping",
                        isRequired = false,
                        allowMultiple = true,
                        options = listOf(
                            ProductVariantOption(newVariantId("opt"), "Keju", 3000L),
                            ProductVariantOption(newVariantId("opt"), "Telur", 4000L),
                            ProductVariantOption(newVariantId("opt"), "Sosis", 4000L)
                        )
                    )
                    onGroupsChange(groups + preset)
                },
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("variant_preset_topping_btn")
            ) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(4.dp))
                Text("Topping", style = MaterialTheme.typography.labelSmall, maxLines = 1)
            }

            OutlinedButton(
                onClick = {
                    val custom = ProductVariantGroup(
                        id = newVariantId("grp"),
                        name = "",
                        isRequired = false,
                        allowMultiple = false,
                        options = listOf(ProductVariantOption(newVariantId("opt"), "", 0L))
                    )
                    onGroupsChange(groups + custom)
                },
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("variant_add_group_btn")
            ) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(4.dp))
                Text("Grup Baru", style = MaterialTheme.typography.labelSmall, maxLines = 1)
            }
        }

        groups.forEachIndexed { groupIdx, group ->
            Surface(
                color = SlateBackground,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, SlateBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("variant_group_card_$groupIdx")
            ) {
                Column(
                    modifier = Modifier.padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        OutlinedTextField(
                            value = group.name,
                            onValueChange = { updatedName ->
                                onGroupsChange(
                                    groups.mapIndexed { idx, g ->
                                        if (idx == groupIdx) g.copy(name = updatedName) else g
                                    }
                                )
                            },
                            label = { Text("Nama Grup Varian") },
                            placeholder = { Text("Mis: Ukuran, Level Pedas") },
                            singleLine = true,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = {
                                onGroupsChange(groups.filterIndexed { idx, _ -> idx != groupIdx })
                            },
                            modifier = Modifier.testTag("variant_delete_group_$groupIdx")
                        ) {
                            Icon(
                                imageVector = Icons.Default.DeleteOutline,
                                contentDescription = "Hapus Grup Varian",
                                tint = DangerRed
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Checkbox(
                                checked = group.isRequired,
                                onCheckedChange = { checked ->
                                    onGroupsChange(
                                        groups.mapIndexed { idx, g ->
                                            if (idx == groupIdx) g.copy(isRequired = checked) else g
                                        }
                                    )
                                }
                            )
                            Text("Wajib pilih", style = MaterialTheme.typography.bodySmall, color = SlateTextPrimary)
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Checkbox(
                                checked = group.allowMultiple,
                                onCheckedChange = { checked ->
                                    onGroupsChange(
                                        groups.mapIndexed { idx, g ->
                                            if (idx == groupIdx) g.copy(allowMultiple = checked) else g
                                        }
                                    )
                                }
                            )
                            Text("Pilih banyak", style = MaterialTheme.typography.bodySmall, color = SlateTextPrimary)
                        }
                    }

                    group.options.forEachIndexed { optIdx, option ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            OutlinedTextField(
                                value = option.label,
                                onValueChange = { updatedLabel ->
                                    onGroupsChange(
                                        groups.mapIndexed { gI, g ->
                                            if (gI != groupIdx) g else g.copy(
                                                options = g.options.mapIndexed { oI, o ->
                                                    if (oI == optIdx) o.copy(label = updatedLabel) else o
                                                }
                                            )
                                        }
                                    )
                                },
                                label = { Text("Opsi") },
                                placeholder = { Text("Keju / Pedas") },
                                singleLine = true,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.weight(1.3f)
                            )
                            OutlinedTextField(
                                value = if (option.extraPrice == 0L) "" else option.extraPrice.toString(),
                                onValueChange = { raw ->
                                    val numeric = raw.filter { it.isDigit() }.toLongOrNull() ?: 0L
                                    onGroupsChange(
                                        groups.mapIndexed { gI, g ->
                                            if (gI != groupIdx) g else g.copy(
                                                options = g.options.mapIndexed { oI, o ->
                                                    if (oI == optIdx) o.copy(extraPrice = numeric) else o
                                                }
                                            )
                                        }
                                    )
                                },
                                label = { Text("+Rp") },
                                placeholder = { Text("0") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.weight(0.9f)
                            )
                            IconButton(
                                onClick = {
                                    onGroupsChange(
                                        groups.mapIndexed { gI, g ->
                                            if (gI != groupIdx) g else g.copy(
                                                options = g.options.filterIndexed { oI, _ -> oI != optIdx }
                                            )
                                        }
                                    )
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Hapus Opsi Varian",
                                    tint = SlateTextMuted,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }

                    TextButton(
                        onClick = {
                            onGroupsChange(
                                groups.mapIndexed { gI, g ->
                                    if (gI != groupIdx) g else g.copy(
                                        options = g.options + ProductVariantOption(newVariantId("opt"), "", 0L)
                                    )
                                }
                            )
                        },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("variant_add_option_$groupIdx")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Tambah Opsi")
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProductVariantSelectorDialog(
    product: Product,
    discount: ProductDiscount?,
    variantGroups: List<ProductVariantGroup>,
    initialQty: Int = 1,
    onDismiss: () -> Unit,
    onConfirm: (qty: Int, extraPricePerUnit: Long, variantSummary: String) -> Unit
) {
    val selectedOptionIds = remember(product.id, variantGroups) {
        mutableStateMapOf<String, Set<String>>().apply {
            variantGroups.forEach { group ->
                val defaultIds = if (group.isRequired && group.options.isNotEmpty()) {
                    setOf(group.options.first().id)
                } else {
                    emptySet()
                }
                put(group.id, defaultIds)
            }
        }
    }
    var qty by remember(product.id, initialQty) { mutableIntStateOf(initialQty.coerceAtLeast(1)) }
    var validationError by remember { mutableStateOf<String?>(null) }

    val baseUnitPrice = remember(product.hargaJual, discount) {
        discount?.applyToPrice(product.hargaJual) ?: product.hargaJual
    }

    val extraPerUnit = variantGroups.sumOf { group ->
        val picked = selectedOptionIds[group.id].orEmpty()
        group.options.filter { it.id in picked }.sumOf { it.extraPrice.coerceAtLeast(0L) }
    }
    val finalUnitPrice = (baseUnitPrice + extraPerUnit).coerceAtLeast(0L)
    val totalPrice = finalUnitPrice * qty

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(product.namaProduk, fontWeight = FontWeight.Bold, color = SlateTextPrimary)
                Text(
                    text = "Harga dasar: ${Formatters.rupiah(baseUnitPrice)} / ${product.satuan}",
                    style = MaterialTheme.typography.bodySmall,
                    color = SlateTextSecondary
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                variantGroups.forEach { group ->
                    val picked = selectedOptionIds[group.id].orEmpty()
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = group.name,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = SlateTextPrimary
                            )
                            Text(
                                text = buildString {
                                    if (group.isRequired) append("Wajib") else append("Opsional")
                                    if (group.allowMultiple) append(" • Pilih banyak")
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (group.isRequired) DangerRed else SlateTextMuted
                            )
                        }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            group.options.forEach { option ->
                                val isSelected = option.id in picked
                                val chipLabel = if (option.extraPrice > 0L) {
                                    "${option.label} (+${Formatters.rupiah(option.extraPrice)})"
                                } else {
                                    option.label
                                }
                                FilterChip(
                                    selected = isSelected,
                                    onClick = {
                                        validationError = null
                                        selectedOptionIds[group.id] = if (group.allowMultiple) {
                                            if (isSelected) picked - option.id else picked + option.id
                                        } else {
                                            if (isSelected && !group.isRequired) emptySet() else setOf(option.id)
                                        }
                                    },
                                    label = { Text(chipLabel, style = MaterialTheme.typography.labelSmall) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = PrimaryBlue,
                                        selectedLabelColor = OnBrandWhite
                                    ),
                                    modifier = Modifier.testTag("variant_chip_${group.id}_${option.id}")
                                )
                            }
                        }
                    }
                    HorizontalDivider(color = SlateBorder.copy(alpha = 0.7f))
                }

                if (!validationError.isNullOrBlank()) {
                    Text(
                        text = validationError.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = DangerRed
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Jumlah", style = MaterialTheme.typography.titleSmall, color = SlateTextPrimary)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { if (qty > 1) qty -= 1 },
                            enabled = qty > 1,
                            contentPadding = PaddingValues(0.dp),
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.Default.Remove, contentDescription = "Kurangi Jumlah")
                        }
                        Text(
                            text = Formatters.number(qty),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = SlateTextPrimary
                        )
                        OutlinedButton(
                            onClick = {
                                val max = if (product.isUnlimitedStock) Int.MAX_VALUE else product.stok
                                if (qty < max) qty += 1
                            },
                            contentPadding = PaddingValues(0.dp),
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.Default.Add, contentDescription = "Tambah Jumlah")
                        }
                    }
                }

                Surface(
                    color = PrimaryBlueContainer.copy(alpha = 0.45f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Total (${Formatters.number(qty)}x)", style = MaterialTheme.typography.labelLarge, color = SlateTextPrimary)
                        Text(
                            text = Formatters.rupiah(totalPrice),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = PrimaryBlue
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val missingRequired = variantGroups.firstOrNull { g ->
                        g.isRequired && selectedOptionIds[g.id].orEmpty().isEmpty()
                    }
                    if (missingRequired != null) {
                        validationError = "Pilih minimal 1 opsi pada '${missingRequired.name}'."
                        return@Button
                    }
                    val summaryParts = variantGroups.mapNotNull { g ->
                        val picked = selectedOptionIds[g.id].orEmpty()
                        val labels = g.options
                            .filter { it.id in picked }
                            .map { opt ->
                                if (opt.extraPrice > 0L) {
                                    "${opt.label} (+${Formatters.rupiah(opt.extraPrice)})"
                                } else {
                                    opt.label
                                }
                            }
                        if (labels.isEmpty()) null else "${g.name}: ${labels.joinToString(", ")}"
                    }
                    onConfirm(qty, extraPerUnit, summaryParts.joinToString(" • "))
                },
                colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("variant_selector_confirm_btn")
            ) {
                Text("Tambah ke Keranjang")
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
