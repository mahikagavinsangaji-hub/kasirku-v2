package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Receipt
import androidx.compose.material.icons.filled.Store
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.ui.components.ProductThumbnail
import com.example.ui.components.UserAvatar
import com.example.ui.theme.DangerRed
import com.example.ui.theme.DangerRedContainer
import com.example.ui.theme.OnDangerRedContainer
import com.example.ui.theme.SlateTextMuted

@Composable
internal fun OwnerProfileSettingsCard(
    ownerPhotoUrl: String,
    ownerName: String,
    onOwnerNameChange: (String) -> Unit,
    onPickOwnerPhoto: () -> Unit,
    onSaveOwnerProfile: () -> Unit
) {
    SettingsCard(title = "Profil Owner", icon = Icons.Default.Person) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            UserAvatar(fotoUrl = ownerPhotoUrl, name = ownerName, sizeDp = 56)
            OutlinedButton(
                onClick = onPickOwnerPhoto,
                modifier = Modifier.height(48.dp)
            ) {
                Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Ubah Foto Profil")
            }
        }
        OutlinedTextField(
            value = ownerName,
            onValueChange = onOwnerNameChange,
            label = { Text("Nama Owner") },
            placeholder = { Text("Masukkan nama Owner Anda") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("settings_owner_name"),
            shape = RoundedCornerShape(12.dp)
        )
        Button(
            onClick = onSaveOwnerProfile,
            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("settings_save_owner"),
            shape = RoundedCornerShape(12.dp)
        ) {
            Text("Simpan Profil Owner")
        }
    }
}

@Composable
internal fun OwnerPasswordSettingsCard(
    oldPass: String,
    newPass: String,
    onOldPassChange: (String) -> Unit,
    onNewPassChange: (String) -> Unit,
    onChangePassword: () -> Unit
) {
    SettingsCard(title = "Ubah Kata Sandi Owner", icon = Icons.Default.Lock) {
        OutlinedTextField(
            value = oldPass,
            onValueChange = onOldPassChange,
            label = { Text("Kata Sandi Lama") },
            visualTransformation = PasswordVisualTransformation(),
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp)
        )
        OutlinedTextField(
            value = newPass,
            onValueChange = onNewPassChange,
            label = { Text("Kata Sandi Baru") },
            visualTransformation = PasswordVisualTransformation(),
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp)
        )
        Button(
            onClick = onChangePassword,
            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("settings_change_password"),
            shape = RoundedCornerShape(12.dp)
        ) {
            Text("Perbarui Kata Sandi")
        }
    }
}

@Composable
internal fun StoreProfileSettingsCard(
    logoUrl: String,
    namaWarung: String,
    alamat: String,
    noTelp: String,
    catatanStruk: String,
    storePhoneInlineError: String?,
    onPickLogo: () -> Unit,
    onNamaWarungChange: (String) -> Unit,
    onAlamatChange: (String) -> Unit,
    onNoTelpChange: (String) -> Unit,
    onCatatanStrukChange: (String) -> Unit,
    onOpenChangePhoneOtp: () -> Unit,
    onOpenReceiptPreview: () -> Unit,
    onSaveStore: () -> Unit
) {
    SettingsCard(title = "Profil Warung / Toko", icon = Icons.Default.Store) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            ProductThumbnail(fotoUrl = logoUrl, name = namaWarung, modifier = Modifier.size(56.dp))
            OutlinedButton(
                onClick = onPickLogo,
                modifier = Modifier.height(48.dp)
            ) {
                Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Upload Logo Toko")
            }
        }
        OutlinedTextField(
            value = namaWarung,
            onValueChange = onNamaWarungChange,
            label = { Text("Nama Warung / Toko") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("settings_store_name"),
            shape = RoundedCornerShape(12.dp)
        )
        OutlinedTextField(
            value = alamat,
            onValueChange = onAlamatChange,
            label = { Text("Alamat Toko") },
            maxLines = 2,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp)
        )
        OutlinedTextField(
            value = noTelp,
            onValueChange = { onNoTelpChange(it.filter { ch -> ch.isDigit() || ch == '+' }) },
            label = { Text("Nomor Telepon / WhatsApp Toko *") },
            supportingText = {
                Text(
                    "1 Email = 1 No HP • Bebas Device. Mengganti nomor HP wajib verifikasi kode OTP dari email Owner.",
                    color = SlateTextMuted
                )
            },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("settings_store_phone_input"),
            shape = RoundedCornerShape(12.dp)
        )
        if (!storePhoneInlineError.isNullOrBlank()) {
            Surface(
                color = DangerRedContainer,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, DangerRed.copy(alpha = 0.45f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_phone_mismatch_alert")
            ) {
                Text(
                    text = storePhoneInlineError,
                    style = MaterialTheme.typography.bodySmall,
                    color = OnDangerRedContainer,
                    modifier = Modifier.padding(10.dp)
                )
            }
        }
        OutlinedButton(
            onClick = onOpenChangePhoneOtp,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("settings_change_phone_otp_button"),
            shape = RoundedCornerShape(12.dp)
        ) {
            Icon(Icons.Default.SwapHoriz, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("Ganti No HP Akun (OTP Email)")
        }
        OutlinedTextField(
            value = catatanStruk,
            onValueChange = onCatatanStrukChange,
            label = { Text("Catatan Kaki Struk") },
            maxLines = 2,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp)
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(
                onClick = onOpenReceiptPreview,
                modifier = Modifier.weight(1f).height(48.dp).testTag("settings_preview_receipt"),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Default.Receipt, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Preview Struk")
            }
            Button(
                onClick = onSaveStore,
                modifier = Modifier.weight(1f).height(48.dp).testTag("settings_save_store"),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text("Simpan Toko")
            }
        }
    }
}
