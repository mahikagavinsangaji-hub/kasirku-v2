package com.example.ui.components

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.DeveloperMode
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.domain.model.ServerKeepAliveStatus
import com.example.ui.theme.DangerRedContainer
import com.example.ui.theme.OnDangerRedContainer
import com.example.ui.theme.OnSuccessGreenContainer
import com.example.ui.theme.PrimaryBlue
import com.example.ui.theme.PrimaryBlueContainer
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SlateBorder
import com.example.ui.theme.SlateTextPrimary
import com.example.ui.theme.SlateTextSecondary
import com.example.ui.theme.SuccessGreenContainer
import com.example.ui.viewmodel.ServerConnectionStatus
import com.example.util.Formatters
import kotlinx.coroutines.delay

@Composable
fun SettingsSecurityAndServerCard(
    apiBaseUrl: String,
    apiClientKey: String,
    keepAliveStatus: ServerKeepAliveStatus,
    serverConnectionStatus: ServerConnectionStatus,
    developerModeEnabled: Boolean,
    onSetDeveloperMode: (Boolean) -> Unit,
    onNotify: (String) -> Unit,
    onPingServer: () -> Unit,
    onSyncDatabase: () -> Unit,
    onOpenServerConfigDialog: () -> Unit,
    onOpenLegalUrlsDialog: () -> Unit,
    onOpenPrivacyPolicyDialog: () -> Unit,
    onOpenDeleteAccountWeb: () -> Unit
) {
    var versionTapCount by remember { mutableIntStateOf(0) }

    LaunchedEffect(versionTapCount) {
        if (versionTapCount in 1..6) {
            delay(4_000L)
            versionTapCount = 0
        }
    }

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
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.CloudUpload, contentDescription = null, tint = PrimaryBlue)
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "Server Hosting & Keamanan",
                    style = MaterialTheme.typography.titleMedium,
                    color = SlateTextPrimary
                )
            }

            val statusLabel = when (serverConnectionStatus) {
                is ServerConnectionStatus.ValidConnected -> "Terhubung • ${serverConnectionStatus.checkedAt}"
                is ServerConnectionStatus.Checking -> "Memeriksa koneksi..."
                is ServerConnectionStatus.Disconnected -> "Terputus: ${serverConnectionStatus.reason}"
                ServerConnectionStatus.NotConfigured -> "Siap (${keepAliveStatus.lastMessage.ifBlank { "Belum diuji" }})"
            }
            Text(
                text = "Status Sinkronisasi: $statusLabel",
                style = MaterialTheme.typography.bodySmall,
                color = SlateTextSecondary
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onPingServer,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("settings_ping_server_button"),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Ping Server")
                }
                Button(
                    onClick = onSyncDatabase,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("settings_sync_server_button"),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue)
                ) {
                    Icon(Icons.Default.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Sinkron")
                }
            }

            if (developerModeEnabled) {
                val clientKeyLabel = if (apiClientKey.isBlank()) "Tidak diset (bebas)" else "Aktif (terenkripsi Keystore)"
                Surface(
                    color = PrimaryBlueContainer.copy(alpha = 0.45f),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, PrimaryBlue.copy(alpha = 0.35f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_developer_mode_panel")
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.DeveloperMode,
                                contentDescription = null,
                                tint = PrimaryBlue,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Mode Pengembang Aktif",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = PrimaryBlue
                            )
                        }
                        Text(
                            text = "Endpoint API: $apiBaseUrl\nClient Key (X-Client-Key): $clientKeyLabel",
                            style = MaterialTheme.typography.bodySmall,
                            color = SlateTextPrimary
                        )
                        OutlinedButton(
                            onClick = onOpenServerConfigDialog,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("settings_server_config_button"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.Settings, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Atur URL Server & Client Key")
                        }
                        OutlinedButton(
                            onClick = onOpenLegalUrlsDialog,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("settings_legal_urls_config_button"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.OpenInBrowser, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Atur Link Privasi & Hapus Akun")
                        }
                        TextButton(
                            onClick = {
                                versionTapCount = 0
                                onSetDeveloperMode(false)
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("settings_developer_mode_lock_button")
                        ) {
                            Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Kunci Mode Pengembang")
                        }
                    }
                }
            }

            HorizontalDivider(color = SlateBorder)

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clickable {
                        if (developerModeEnabled) {
                            onNotify("Mode Pengembang sudah aktif.")
                        } else {
                            val next = versionTapCount + 1
                            if (next >= 7) {
                                versionTapCount = 0
                                onSetDeveloperMode(true)
                            } else {
                                versionTapCount = next
                                if (next >= 4) {
                                    onNotify("Ketuk ${7 - next}x lagi untuk membuka Mode Pengembang.")
                                }
                            }
                        }
                    }
                    .testTag("settings_version_developer_trigger"),
                contentAlignment = Alignment.CenterStart
            ) {
                Text(
                    text = "Package ID: ${BuildConfig.APPLICATION_ID} • Versi ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                    style = MaterialTheme.typography.bodySmall,
                    color = SlateTextSecondary
                )
            }

            Text(
                text = "• HTTPS-Only Network Security (Cleartext diblokir)\n• Enkripsi token sensitif via Android Keystore (AES-256-GCM)\n• Kata sandi dilindungi hash kriptografis (PBKDF2 / bcrypt)\n• Tanpa izin Storage/Install berbahaya (Photo Picker & SAF)\n• Backup cloud tidak terenkripsi dinonaktifkan (allowBackup=false)",
                style = MaterialTheme.typography.bodySmall,
                color = SlateTextPrimary
            )

            OutlinedButton(
                onClick = onOpenPrivacyPolicyDialog,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("settings_privacy_policy_button"),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Default.VerifiedUser, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Kebijakan Privasi & Ketentuan Layanan")
            }

            OutlinedButton(
                onClick = onOpenDeleteAccountWeb,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("settings_delete_account_web_button"),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Default.OpenInBrowser, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Halaman Penghapusan Akun (Web)")
            }
        }
    }
}

@Composable
fun ServerConfigEditorDialog(
    initialBaseUrl: String,
    initialClientKey: String,
    onTestConnection: (
        serverUrl: String,
        clientKey: String,
        onSuccess: (latencyMs: Long, normalizedUrl: String) -> Unit,
        onError: (String) -> Unit
    ) -> Unit,
    onSave: (serverUrl: String, clientKey: String) -> Unit,
    onDismiss: () -> Unit
) {
    var draftServerUrl by remember(initialBaseUrl) { mutableStateOf(initialBaseUrl) }
    var draftClientKey by remember(initialClientKey) { mutableStateOf(initialClientKey) }
    var isTestingDialog by remember { mutableStateOf(false) }
    var dialogTestResult by remember { mutableStateOf<String?>(null) }
    var dialogTestIsError by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Pengaturan Server & Client Key") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Samakan X-Client-Key dengan 'api_client_key' di api/config.php hosting Anda (kosongkan jika tidak diaktifkan).",
                    style = MaterialTheme.typography.bodySmall,
                    color = SlateTextSecondary
                )
                OutlinedTextField(
                    value = draftServerUrl,
                    onValueChange = {
                        draftServerUrl = it
                        dialogTestResult = null
                    },
                    label = { Text("URL Server Hosting") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_server_url_input")
                )
                OutlinedTextField(
                    value = draftClientKey,
                    onValueChange = {
                        draftClientKey = it
                        dialogTestResult = null
                    },
                    label = { Text("X-Client-Key (Opsional)") },
                    placeholder = { Text("Kosongkan jika bebas") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_client_key_input")
                )
                if (!dialogTestResult.isNullOrBlank()) {
                    Surface(
                        color = if (dialogTestIsError) DangerRedContainer else SuccessGreenContainer,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = dialogTestResult.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = if (dialogTestIsError) OnDangerRedContainer else OnSuccessGreenContainer,
                            modifier = Modifier.padding(8.dp)
                        )
                    }
                }
                OutlinedButton(
                    onClick = {
                        if (isTestingDialog) return@OutlinedButton
                        isTestingDialog = true
                        dialogTestResult = null
                        onTestConnection(
                            draftServerUrl,
                            draftClientKey,
                            { latency, normalized ->
                                isTestingDialog = false
                                draftServerUrl = normalized
                                dialogTestIsError = false
                                dialogTestResult = "Terhubung ke $normalized (${Formatters.number(latency)}ms) • X-Client-Key valid."
                            },
                            { err ->
                                isTestingDialog = false
                                dialogTestIsError = true
                                dialogTestResult = err
                            }
                        )
                    },
                    enabled = !isTestingDialog,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("settings_dialog_test_connection_button")
                ) {
                    Text(if (isTestingDialog) "Menguji Koneksi..." else "Tes Koneksi")
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(draftServerUrl, draftClientKey) },
                modifier = Modifier
                    .height(48.dp)
                    .testTag("settings_server_config_save_button"),
                colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue)
            ) {
                Text("Simpan & Uji")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.height(48.dp)
            ) {
                Text("Batal")
            }
        }
    )
}

@Composable
fun LegalWebUrlsEditorDialog(
    initialPrivacyPolicyUrl: String,
    initialAccountDeletionUrl: String,
    onSave: (privacyUrl: String, deletionUrl: String) -> Unit,
    onDismiss: () -> Unit
) {
    var draftPrivacyUrl by remember(initialPrivacyPolicyUrl) { mutableStateOf(initialPrivacyPolicyUrl) }
    var draftDeletionUrl by remember(initialAccountDeletionUrl) { mutableStateOf(initialAccountDeletionUrl) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Tautan Privasi & Hapus Akun (Play Console)") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Masukkan URL publik HTTPS (mis. Google Sites atau hosting Anda) yang digunakan pada halaman Privasi & Penghapusan Akun.",
                    style = MaterialTheme.typography.bodySmall,
                    color = SlateTextSecondary
                )
                OutlinedTextField(
                    value = draftPrivacyUrl,
                    onValueChange = { draftPrivacyUrl = it },
                    label = { Text("URL Privacy Policy (https://...)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_privacy_url_input")
                )
                OutlinedTextField(
                    value = draftDeletionUrl,
                    onValueChange = { draftDeletionUrl = it },
                    label = { Text("URL Account Deletion (https://...)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_delete_url_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(draftPrivacyUrl, draftDeletionUrl) },
                modifier = Modifier
                    .height(48.dp)
                    .testTag("settings_legal_urls_save_button"),
                colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue)
            ) {
                Text("Simpan Tautan")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.height(48.dp)
            ) {
                Text("Batal")
            }
        }
    )
}
