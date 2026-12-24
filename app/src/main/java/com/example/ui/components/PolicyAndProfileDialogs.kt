package com.example.ui.components

import com.example.util.Formatters
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Store
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.domain.model.PhoneNormalizer
import com.example.domain.model.RollServerConfig
import com.example.domain.model.RollServerState
import com.example.domain.model.StoreSettings
import com.example.domain.model.UserAccount
import com.example.domain.model.sanitizeDefaultOwnerName
import com.example.ui.theme.OnBrandWhite
import com.example.ui.theme.PrimaryBlue
import com.example.ui.theme.PrimaryBlueContainer
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SlateBackground
import com.example.ui.theme.SlateBorder
import com.example.ui.theme.SlateTextPrimary
import com.example.ui.theme.SlateTextSecondary
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.SuccessGreenContainer

@Composable
fun PostLoginProfileSummaryDialog(
    user: UserAccount,
    savedOwnerName: String,
    savedOwnerPhotoUrl: String,
    storeSettings: StoreSettings,
    rollState: RollServerState,
    onContinue: () -> Unit
) {
    val displayName = if (user.isOwner) {
        sanitizeDefaultOwnerName(user.nama)
            .ifBlank { sanitizeDefaultOwnerName(savedOwnerName) }
            .ifBlank { user.email.substringBefore('@').ifBlank { "Pemilik Toko" } }
    } else {
        user.nama.trim().ifBlank { user.username.ifBlank { "Kasir" } }
    }
    val photoUrl = user.fotoUrl.ifBlank { if (user.isOwner) savedOwnerPhotoUrl else "" }
    val rawPhone = storeSettings.noTelepon.ifBlank { user.noTelepon }.ifBlank { user.activeDevicePhone }
    val formattedPhone = PhoneNormalizer.normalize08OrNull(rawPhone) ?: rawPhone.ifBlank { "-" }
    val accountIdentifier = user.email.ifBlank { user.username }.ifBlank { "-" }
    val rollSummary = when {
        rollState.isUnlimitedValid() -> "Unlimited Aktif"
        rollState.isLoggedIn() -> "${Formatters.number(rollState.rollBalance)} Rol Utama • ${Formatters.number(rollState.reserveRollBalance)} Rol Cadangan"
        else -> "Sinkron otomatis saat online"
    }

    Dialog(
        onDismissRequest = {},
        properties = DialogProperties(
            dismissOnBackPress = false,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false
        )
    ) {
        Card(
            shape = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(containerColor = PureWhite),
            border = BorderStroke(1.dp, SlateBorder),
            elevation = CardDefaults.cardElevation(defaultElevation = 8.dp),
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .widthIn(max = 460.dp)
                .testTag("post_login_profile_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(
                                    PrimaryBlueContainer.copy(alpha = 0.85f),
                                    PrimaryBlueContainer.copy(alpha = 0.35f)
                                )
                            )
                        )
                        .padding(horizontal = 20.dp, vertical = 18.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        UserAvatar(
                            fotoUrl = photoUrl,
                            name = displayName,
                            sizeDp = 58
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Informasi Profil Akun",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = SlateTextPrimary
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = displayName,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = PrimaryBlue
                            )
                            Spacer(Modifier.height(4.dp))
                            Surface(
                                color = SuccessGreenContainer,
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.VerifiedUser,
                                        contentDescription = null,
                                        tint = SuccessGreen,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Text(
                                        text = user.role.ifBlank { if (user.isOwner) "Owner" else "Kasir" },
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = SuccessGreen
                                    )
                                }
                            }
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ProfileDetailRow(
                        icon = Icons.Default.Email,
                        label = if (user.email.isNotBlank()) "Email Terdaftar" else "Username",
                        value = accountIdentifier
                    )
                    ProfileDetailRow(
                        icon = Icons.Default.Phone,
                        label = "No. Telepon / WhatsApp",
                        value = formattedPhone
                    )
                    ProfileDetailRow(
                        icon = Icons.Default.Store,
                        label = "Nama Toko / Warung",
                        value = storeSettings.namaWarung.ifBlank { "Kasir KU" }
                    )
                    if (storeSettings.alamat.isNotBlank()) {
                        ProfileDetailRow(
                            icon = Icons.Default.LocationOn,
                            label = "Alamat Toko",
                            value = storeSettings.alamat
                        )
                    }
                    ProfileDetailRow(
                        icon = Icons.Default.Badge,
                        label = "Saldo Rol Transaksi",
                        value = rollSummary
                    )

                    Spacer(Modifier.height(4.dp))

                    Button(
                        onClick = onContinue,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = PrimaryBlue,
                            contentColor = OnBrandWhite
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("post_login_profile_continue_button")
                    ) {
                        Text("Lanjutkan", fontWeight = FontWeight.Bold)
                        Spacer(Modifier.width(6.dp))
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ProfileDetailRow(
    icon: ImageVector,
    label: String,
    value: String
) {
    Surface(
        color = SlateBackground,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, SlateBorder.copy(alpha = 0.7f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = PrimaryBlue,
                modifier = Modifier.size(18.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = SlateTextSecondary
                )
                Text(
                    text = value,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = SlateTextPrimary
                )
            }
        }
    }
}

@Composable
fun ServiceAndPrivacyNoticeDialog(
    onOpenFullPolicy: () -> Unit,
    onAgreeAndContinue: () -> Unit
) {
    Dialog(
        onDismissRequest = {},
        properties = DialogProperties(
            dismissOnBackPress = false,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false
        )
    ) {
        Card(
            shape = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(containerColor = PureWhite),
            border = BorderStroke(1.dp, SlateBorder),
            elevation = CardDefaults.cardElevation(defaultElevation = 8.dp),
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .widthIn(max = 480.dp)
                .testTag("service_privacy_notice_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        color = PrimaryBlueContainer,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.size(46.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.PrivacyTip,
                                contentDescription = "Pemberitahuan Layanan dan Privasi",
                                tint = PrimaryBlue,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                    Text(
                        text = "Pemberitahuan Layanan & Privasi",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = SlateTextPrimary,
                        modifier = Modifier.weight(1f)
                    )
                }

                HorizontalDivider(color = SlateBorder)

                Text(
                    text = "Dengan membuat akun dan menggunakan Kasir KU, Anda memahami dan menyetujui ketentuan berikut:",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = SlateTextPrimary
                )

                PolicyBulletCard(
                    title = "Kuota Penggunaan:",
                    description = "Setiap akun mendapatkan alokasi 20 Rol utama dan 10 Rol cadangan secara gratis yang diperbarui setiap 3 bulan."
                )

                PolicyBulletCard(
                    title = "Pemeliharaan Akun:",
                    description = "Untuk menjaga efisiensi sistem, akun dengan status keanggotaan dasar yang tidak mengalami pembaruan atau peningkatan status akun selama 1 tahun berturut-turut akan dihapus secara otomatis."
                )

                PolicyBulletCard(
                    title = "Privasi Data:",
                    description = "Informasi akun Anda hanya digunakan untuk sinkronisasi layanan dan tidak dibagikan kepada pihak ketiga. Anda dapat menghapus akun kapan saja melalui menu pengaturan."
                )

                Surface(
                    color = PrimaryBlueContainer.copy(alpha = 0.35f),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, PrimaryBlue.copy(alpha = 0.25f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .clickable { onOpenFullPolicy() }
                        .testTag("policy_notice_open_full_link")
                ) {
                    Text(
                        text = buildAnnotatedString {
                            append("Selengkapnya dapat dibaca pada ")
                            withStyle(
                                SpanStyle(
                                    color = PrimaryBlue,
                                    fontWeight = FontWeight.Bold,
                                    textDecoration = TextDecoration.Underline
                                )
                            ) {
                                append("Kebijakan Privasi & Ketentuan Layanan")
                            }
                            append(".")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = SlateTextPrimary,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp)
                    )
                }

                Spacer(Modifier.height(2.dp))

                Button(
                    onClick = onAgreeAndContinue,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = PrimaryBlue,
                        contentColor = OnBrandWhite
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("policy_notice_agree_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Setuju & Lanjutkan", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun PolicyBulletCard(
    title: String,
    description: String
) {
    Surface(
        color = SlateBackground,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, SlateBorder.copy(alpha = 0.8f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.Top
        ) {
            Text(
                text = "•",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = PrimaryBlue
            )
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = SlateTextPrimary
                )
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = SlateTextSecondary
                )
            }
        }
    }
}

@Composable
fun PrivacyAndTermsFullDialog(
    privacyPolicyUrl: String = RollServerConfig.PRIVACY_POLICY_URL,
    accountDeletionUrl: String = RollServerConfig.ACCOUNT_DELETION_URL,
    onOpenWebPolicy: () -> Unit,
    onOpenDeleteAccountWeb: (() -> Unit)? = null,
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
                .testTag("privacy_terms_full_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        color = PrimaryBlueContainer,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.size(42.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Default.Security, contentDescription = null, tint = PrimaryBlue)
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Kebijakan Privasi & Ketentuan Layanan",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = SlateTextPrimary
                        )
                        Text(
                            text = "Kasir KU • Efektif 2026",
                            style = MaterialTheme.typography.labelSmall,
                            color = SlateTextSecondary
                        )
                    }
                }

                HorizontalDivider(color = SlateBorder)

                PolicySection(
                    heading = "1. Data yang Dikumpulkan & Tujuan Penggunaan",
                    body = "Kasir KU menyimpan informasi profil pemilik toko (nama, email, nomor telepon/WhatsApp), profil toko, katalog produk, data pelanggan/pesanan toko (nama, nomor WhatsApp, catatan pesanan, serta bukti pembayaran opsional apabila diaktifkan toko), dan catatan transaksi kasir untuk autentikasi, kode OTP, cetak struk, serta sinkronisasi antar perangkat."
                )
                PolicySection(
                    heading = "2. Kerahasiaan & Keamanan Data",
                    body = "Seluruh komunikasi jaringan dienkripsi melalui HTTPS. Informasi akun Anda hanya digunakan untuk operasional dan sinkronisasi layanan Kasir KU serta tidak dijual atau dibagikan kepada pihak ketiga untuk kepentingan iklan."
                )
                PolicySection(
                    heading = "3. Kuota Rol & Pemeliharaan Akun",
                    body = "Setiap akun memperoleh alokasi 20 Rol utama dan 10 Rol cadangan secara gratis (Rol cadangan diperbarui setiap 3 bulan). Untuk menjaga efisiensi server, akun dengan status keanggotaan dasar yang tidak mengalami pembaruan atau peningkatan status akun selama 1 tahun berturut-turut dapat dihapus otomatis."
                )
                PolicySection(
                    heading = "4. Penghapusan Akun & Data Mandiri",
                    body = "Anda berhak menghapus akun, melepaskan email & nomor HP terdaftar, serta menghapus seluruh data toko kapan saja melalui menu Pengaturan -> Hapus / Reset Akun (dengan verifikasi OTP email) atau melalui halaman web Penghapusan Akun resmi kami."
                )
                PolicySection(
                    heading = "5. Pembayaran QRIS & Transfer Bank (Khusus Transaksi Fisik Toko)",
                    body = "Metode pembayaran Non-Tunai (QRIS dan Transfer Bank) di dalam aplikasi Kasir KU hanya digunakan untuk mencatat dan menyelesaikan transaksi pembelian barang, jasa, atau reservasi fisik secara langsung antara pelanggan dan toko/merchant pengguna. Fitur ini tidak digunakan untuk pembelian fitur digital aplikasi, langganan aplikasi, maupun kuota Rol."
                )

                OutlinedButton(
                    onClick = onOpenWebPolicy,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("privacy_terms_open_web_button")
                ) {
                    Icon(Icons.Default.OpenInBrowser, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Kebijakan Privasi Web (${privacyPolicyUrl.removePrefix("https://")})", fontWeight = FontWeight.SemiBold)
                }

                if (onOpenDeleteAccountWeb != null) {
                    OutlinedButton(
                        onClick = onOpenDeleteAccountWeb,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("privacy_terms_open_delete_web_button")
                    ) {
                        Icon(Icons.Default.OpenInBrowser, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Ajukan Hapus Akun Web (${accountDeletionUrl.removePrefix("https://")})", fontWeight = FontWeight.SemiBold)
                    }
                }

                Button(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = PrimaryBlue,
                        contentColor = OnBrandWhite
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("privacy_terms_close_button")
                ) {
                    Text("Tutup", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun PolicySection(heading: String, body: String) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = heading,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = PrimaryBlue
        )
        Text(
            text = body,
            style = MaterialTheme.typography.bodySmall,
            color = SlateTextSecondary
        )
    }
}
