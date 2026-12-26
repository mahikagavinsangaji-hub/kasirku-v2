package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Store
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.domain.model.PhoneNormalizer
import com.example.domain.model.StoreSettings
import com.example.ui.theme.DangerRed
import com.example.ui.theme.OnBrandWhite
import com.example.ui.theme.PrimaryBlue
import com.example.ui.theme.PrimaryBlueContainer
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SlateBorder
import com.example.ui.theme.SlateSurfaceVariant
import com.example.ui.theme.SlateTextMuted
import com.example.ui.theme.SlateTextPrimary
import com.example.ui.theme.SlateTextSecondary

@Composable
fun ProfileCompletionPopupDialog(
    initialOwnerName: String,
    initialStoreSettings: StoreSettings,
    onSave: (ownerName: String, storeName: String, address: String, phone: String, receiptNote: String) -> Unit
) {
    var ownerName by remember(initialOwnerName) { mutableStateOf(initialOwnerName) }
    var storeName by remember(initialStoreSettings.namaWarung) {
        mutableStateOf(
            if (initialStoreSettings.namaWarung == "Warung Kasir KU") "" else initialStoreSettings.namaWarung
        )
    }
    var address by remember(initialStoreSettings.alamat) { mutableStateOf(initialStoreSettings.alamat) }
    var phone by remember(initialStoreSettings.noTelepon) { mutableStateOf(initialStoreSettings.noTelepon) }
    var receiptNote by remember(initialStoreSettings.catatanStruk) { mutableStateOf(initialStoreSettings.catatanStruk) }

    val isPhoneValid = PhoneNormalizer.isValidIndonesianPhone(phone)
    val canSave = ownerName.trim().isNotEmpty() && storeName.trim().isNotEmpty() && isPhoneValid

    Dialog(
        onDismissRequest = {},
        properties = DialogProperties(
            dismissOnBackPress = false,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false
        )
    ) {
        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = PureWhite),
            border = BorderStroke(1.dp, SlateBorder),
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .testTag("profile_completion_popup_dialog")
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        color = PrimaryBlueContainer,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.size(44.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Default.Store, contentDescription = null, tint = PrimaryBlue)
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Lengkapi Profil Owner & Toko",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = SlateTextPrimary
                        )
                        Text(
                            text = "Wajib dilengkapi untuk identitas struk, keunikan akun, & sinkronisasi toko.",
                            style = MaterialTheme.typography.bodySmall,
                            color = SlateTextSecondary
                        )
                    }
                }

                HorizontalDivider(color = SlateBorder)

                Text(
                    text = "1. Profil Owner",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = PrimaryBlue
                )
                OutlinedTextField(
                    value = ownerName,
                    onValueChange = { ownerName = it },
                    label = { Text("Nama Lengkap Owner *") },
                    placeholder = { Text("Misal: Budi Santoso") },
                    leadingIcon = { Icon(Icons.Default.Person, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("popup_owner_name_input"),
                    shape = RoundedCornerShape(12.dp)
                )

                Text(
                    text = "2. Profil Warung / Toko",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = PrimaryBlue
                )
                OutlinedTextField(
                    value = storeName,
                    onValueChange = { storeName = it },
                    label = { Text("Nama Warung / Toko *") },
                    placeholder = { Text("Misal: Warung Maju Jaya") },
                    leadingIcon = { Icon(Icons.Default.Store, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("popup_store_name_input"),
                    shape = RoundedCornerShape(12.dp)
                )
                OutlinedTextField(
                    value = address,
                    onValueChange = { address = it },
                    label = { Text("Alamat Warung / Toko") },
                    placeholder = { Text("Jl. Merdeka No. 12") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth().testTag("popup_store_address_input"),
                    shape = RoundedCornerShape(12.dp)
                )
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it.filter { ch -> ch.isDigit() || ch == '+' } },
                    label = { Text("No. Telepon / WhatsApp Toko * (Wajib)") },
                    placeholder = { Text("081234567890 atau 628...") },
                    leadingIcon = { Icon(Icons.Default.Phone, contentDescription = null) },
                    supportingText = {
                        Text(
                            text = if (phone.isNotBlank() && !isPhoneValid) {
                                "Format nomor tidak valid. Gunakan 08... atau 628... (10-14 digit)."
                            } else {
                                "Digunakan untuk kontak struk & identitas unik akun (1 nomor = 1 akun)."
                            },
                            color = if (phone.isNotBlank() && !isPhoneValid) DangerRed else SlateTextMuted
                        )
                    },
                    isError = phone.isNotBlank() && !isPhoneValid,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("popup_store_phone_input"),
                    shape = RoundedCornerShape(12.dp)
                )
                OutlinedTextField(
                    value = receiptNote,
                    onValueChange = { receiptNote = it },
                    label = { Text("Catatan Kaki Struk (Opsional)") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth().testTag("popup_store_note_input"),
                    shape = RoundedCornerShape(12.dp)
                )

                Spacer(Modifier.height(4.dp))
                Button(
                    onClick = {
                        onSave(
                            ownerName,
                            storeName.ifBlank { "Warung Kasir KU" },
                            address,
                            phone,
                            receiptNote
                        )
                    },
                    enabled = canSave,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("popup_profile_save_button"),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue)
                ) {
                    Text("Simpan Profil", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
fun ThemeSelectorDialog(
    isDarkTheme: Boolean,
    onSelectTheme: (Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Card(
            shape = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(containerColor = PureWhite),
            border = BorderStroke(1.dp, SlateBorder),
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .widthIn(max = 520.dp)
                .testTag("theme_selector_dialog")
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        color = PrimaryBlueContainer,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.size(44.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Default.Palette, contentDescription = null, tint = PrimaryBlue)
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Pilih Tema Tampilan",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = SlateTextPrimary
                        )
                        Text(
                            text = "Pilih Mode Terang atau Mode Gelap sesuai kenyamanan kerja Anda.",
                            style = MaterialTheme.typography.bodySmall,
                            color = SlateTextSecondary
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Tutup Pilihan Tema", tint = SlateTextSecondary)
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    ThemePreviewOptionCard(
                        title = "Mode Terang",
                        subtitle = "Latar cerah & bersih",
                        isDarkPreview = false,
                        isSelected = !isDarkTheme,
                        onClick = { onSelectTheme(false) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("theme_option_light")
                    )
                    ThemePreviewOptionCard(
                        title = "Mode Gelap",
                        subtitle = "Nyaman di mata",
                        isDarkPreview = true,
                        isSelected = isDarkTheme,
                        onClick = { onSelectTheme(true) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("theme_option_dark")
                    )
                }

                Button(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue, contentColor = OnBrandWhite),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("theme_dialog_close_button")
                ) {
                    Text(
                        text = if (isDarkTheme) "Gunakan Mode Gelap" else "Gunakan Mode Terang",
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

@Composable
private fun ThemePreviewOptionCard(
    title: String,
    subtitle: String,
    isDarkPreview: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bg = if (isDarkPreview) Color(0xFF0F172A) else Color(0xFFF8FAFC)
    val surface = if (isDarkPreview) Color(0xFF1E293B) else Color(0xFFFFFFFF)
    val surfaceVariant = if (isDarkPreview) Color(0xFF273549) else Color(0xFFF1F5F9)
    val border = if (isDarkPreview) Color(0xFF334155) else Color(0xFFE2E8F0)
    val accent = if (isDarkPreview) Color(0xFF3B82F6) else Color(0xFF1D4ED8)
    val textPrimary = if (isDarkPreview) Color(0xFFF8FAFC) else Color(0xFF0F172A)
    val textMuted = if (isDarkPreview) Color(0xFF94A3B8) else Color(0xFF64748B)
    val greenAccent = if (isDarkPreview) Color(0xFF22C55E) else Color(0xFF16A34A)

    Card(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) PrimaryBlueContainer.copy(alpha = 0.45f) else SlateSurfaceVariant.copy(alpha = 0.6f)
        ),
        border = BorderStroke(
            width = if (isSelected) 2.dp else 1.dp,
            color = if (isSelected) PrimaryBlue else SlateBorder
        ),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Miniature live UI preview in fixed Light/Dark palette
            Surface(
                color = bg,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    // Mini TopBar
                    Surface(
                        color = surface,
                        shape = RoundedCornerShape(6.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(34.dp)
                                    .height(5.dp)
                                    .clip(RoundedCornerShape(3.dp))
                                    .background(textPrimary.copy(alpha = 0.85f))
                            )
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(accent)
                            )
                        }
                    }

                    // Mini Hero KPI Strip
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(Brush.horizontalGradient(listOf(accent, Color(0xFF1E40AF))))
                            .padding(horizontal = 7.dp, vertical = 6.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Box(
                                modifier = Modifier
                                    .width(28.dp)
                                    .height(4.dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(OnBrandWhite.copy(alpha = 0.7f))
                            )
                            Box(
                                modifier = Modifier
                                    .width(52.dp)
                                    .height(7.dp)
                                    .clip(RoundedCornerShape(3.dp))
                                    .background(OnBrandWhite)
                            )
                        }
                    }

                    // Mini Content Cards
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        repeat(2) { idx ->
                            Surface(
                                color = surface,
                                shape = RoundedCornerShape(7.dp),
                                border = BorderStroke(0.8.dp, border),
                                modifier = Modifier.weight(1f)
                            ) {
                                Column(
                                    modifier = Modifier.padding(5.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(14.dp)
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(surfaceVariant)
                                    )
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(0.75f)
                                            .height(4.dp)
                                            .clip(RoundedCornerShape(2.dp))
                                            .background(textMuted.copy(alpha = 0.75f))
                                    )
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(0.5f)
                                            .height(4.dp)
                                            .clip(RoundedCornerShape(2.dp))
                                            .background(if (idx == 0) accent else greenAccent)
                                    )
                                }
                            }
                        }
                    }

                    // Mini Primary Button
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(14.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(accent),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .width(26.dp)
                                .height(4.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(OnBrandWhite)
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = if (isDarkPreview) Icons.Default.DarkMode else Icons.Default.LightMode,
                        contentDescription = null,
                        tint = if (isSelected) PrimaryBlue else SlateTextSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                    Column {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = SlateTextPrimary
                        )
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = SlateTextSecondary
                        )
                    }
                }
                if (isSelected) {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = "$title aktif",
                        tint = PrimaryBlue,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}
