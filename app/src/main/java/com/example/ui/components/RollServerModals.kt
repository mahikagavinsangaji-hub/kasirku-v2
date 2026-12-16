package com.example.ui.components

import com.example.util.Formatters
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.SupportAgent
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.R
import com.example.domain.model.RollServerConfig
import com.example.domain.model.RollServerState
import com.example.ui.theme.DangerRed
import com.example.ui.theme.DangerRedContainer
import com.example.ui.theme.OnDangerRedContainer
import com.example.ui.theme.OnWarningAmberContainer
import com.example.ui.theme.PrimaryBlue
import com.example.ui.theme.PrimaryBlueContainer
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SlateBackground
import com.example.ui.theme.SlateBorder
import com.example.ui.theme.SlateTextPrimary
import com.example.ui.theme.SlateTextSecondary
import com.example.ui.theme.WarningAmber
import com.example.ui.theme.WarningAmberContainer

@Composable
fun RollAuthDialog(
    initialTab: Int = 0,
    errorMessage: String?,
    isLoading: Boolean,
    onLogin: (email: String, password: String, cashierCode: String) -> Unit,
    onRegister: (storeName: String, whatsapp: String, email: String, password: String) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedTab by remember(initialTab) { mutableIntStateOf(initialTab.coerceIn(0, 1)) } // 0 = Masuk Toko, 1 = Daftar Toko Baru
    var useCashierCode by remember { mutableStateOf(false) }

    var loginEmail by remember { mutableStateOf("") }
    var loginPassword by remember { mutableStateOf("") }
    var loginCashierCode by remember { mutableStateOf("") }
    var showLoginPassword by remember { mutableStateOf(false) }

    var regStoreName by remember { mutableStateOf("") }
    var regWhatsapp by remember { mutableStateOf("") }
    var regEmail by remember { mutableStateOf("") }
    var regPassword by remember { mutableStateOf("") }
    var showRegPassword by remember { mutableStateOf(false) }

    Dialog(onDismissRequest = { if (!isLoading) onDismiss() }) {
        Surface(
            color = PureWhite,
            shape = RoundedCornerShape(20.dp),
            border = BorderStroke(1.dp, SlateBorder),
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 460.dp)
                .testTag("roll_auth_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        RollBadgeLogo(size = 32.dp)
                        Column {
                            Text(
                                text = "Koneksi Roll Server",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = SlateTextPrimary
                            )
                            Text(
                                text = stringResource(R.string.roll_title),
                                style = MaterialTheme.typography.labelSmall,
                                color = SlateTextSecondary
                            )
                        }
                    }
                    IconButton(
                        onClick = onDismiss,
                        enabled = !isLoading,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("roll_auth_close_button")
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Tutup Modal Roll Server")
                    }
                }

                if (!errorMessage.isNullOrBlank()) {
                    Surface(
                        color = DangerRedContainer,
                        border = BorderStroke(1.dp, DangerRed.copy(alpha = 0.5f)),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("roll_auth_error_banner")
                    ) {
                        Text(
                            text = errorMessage,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = DangerRed,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                        FilterChip(
                            selected = selectedTab == 0,
                            onClick = { selectedTab = 0 },
                            label = { Text("Masuk Toko", fontWeight = FontWeight.SemiBold) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = PrimaryBlueContainer,
                                selectedLabelColor = PrimaryBlue
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("roll_tab_login")
                        )
                        FilterChip(
                            selected = selectedTab == 1,
                            onClick = { selectedTab = 1 },
                            label = { Text("Daftar Toko Baru", fontWeight = FontWeight.SemiBold) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = PrimaryBlueContainer,
                                selectedLabelColor = PrimaryBlue
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("roll_tab_register")
                        )
                    }

                    HorizontalDivider(color = SlateBorder)

                    if (selectedTab == 0) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(
                                selected = !useCashierCode,
                                onClick = { useCashierCode = false },
                                label = { Text("Email & Password") },
                                modifier = Modifier.testTag("roll_login_mode_email")
                            )
                            FilterChip(
                                selected = useCashierCode,
                                onClick = { useCashierCode = true },
                                label = { Text("Kode Kasir") },
                                modifier = Modifier.testTag("roll_login_mode_cashier_code")
                            )
                        }

                        if (useCashierCode) {
                            OutlinedTextField(
                                value = loginCashierCode,
                                onValueChange = { loginCashierCode = it },
                                label = { Text("Kode Kasir (cashier_code)") },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("roll_cashier_code_input"),
                                shape = RoundedCornerShape(12.dp)
                            )
                        } else {
                            OutlinedTextField(
                                value = loginEmail,
                                onValueChange = { loginEmail = it },
                                label = { Text("Email Pemilik Toko") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("roll_login_email_input"),
                                shape = RoundedCornerShape(12.dp)
                            )
                            OutlinedTextField(
                                value = loginPassword,
                                onValueChange = { loginPassword = it },
                                label = { Text("Password") },
                                singleLine = true,
                                visualTransformation = if (showLoginPassword) VisualTransformation.None else PasswordVisualTransformation(),
                                trailingIcon = {
                                    IconButton(onClick = { showLoginPassword = !showLoginPassword }) {
                                        Icon(
                                            imageVector = if (showLoginPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                            contentDescription = if (showLoginPassword) "Sembunyikan password" else "Tampilkan password"
                                        )
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("roll_login_password_input"),
                                shape = RoundedCornerShape(12.dp)
                            )
                        }

                        Button(
                            onClick = {
                                if (useCashierCode) {
                                    onLogin("", "", loginCashierCode)
                                } else {
                                    onLogin(loginEmail, loginPassword, "")
                                }
                            },
                            enabled = !isLoading,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue),
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("roll_login_submit_button")
                        ) {
                            if (isLoading) {
                                CircularProgressIndicator(
                                    color = PureWhite,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                            }
                            Text("Masuk Toko", fontWeight = FontWeight.Bold)
                        }
                    } else {
                        OutlinedTextField(
                            value = regStoreName,
                            onValueChange = { regStoreName = it },
                            label = { Text("Nama Toko / Usaha") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("roll_register_store_name_input"),
                            shape = RoundedCornerShape(12.dp)
                        )
                        OutlinedTextField(
                            value = regWhatsapp,
                            onValueChange = { regWhatsapp = it },
                            label = { Text("No. WhatsApp (misal: 0812...)") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("roll_register_whatsapp_input"),
                            shape = RoundedCornerShape(12.dp)
                        )
                        OutlinedTextField(
                            value = regEmail,
                            onValueChange = { regEmail = it },
                            label = { Text("Email") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("roll_register_email_input"),
                            shape = RoundedCornerShape(12.dp)
                        )
                        OutlinedTextField(
                            value = regPassword,
                            onValueChange = { regPassword = it },
                            label = { Text("Password") },
                            singleLine = true,
                            visualTransformation = if (showRegPassword) VisualTransformation.None else PasswordVisualTransformation(),
                            trailingIcon = {
                                IconButton(onClick = { showRegPassword = !showRegPassword }) {
                                    Icon(
                                        imageVector = if (showRegPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                        contentDescription = if (showRegPassword) "Sembunyikan password" else "Tampilkan password"
                                    )
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("roll_register_password_input"),
                            shape = RoundedCornerShape(12.dp)
                        )

                        Button(
                            onClick = { onRegister(regStoreName, regWhatsapp, regEmail, regPassword) },
                            enabled = !isLoading,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue),
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("roll_register_submit_button")
                        ) {
                            if (isLoading) {
                                CircularProgressIndicator(
                                    color = PureWhite,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                            }
                            Text("Daftar Toko Baru", fontWeight = FontWeight.Bold)
                        }
                    }
            }
        }
    }
}

@Composable
fun RollInsufficientBalanceDialog(
    rollState: RollServerState,
    message: String?,
    isSyncing: Boolean,
    onRecheckBalance: () -> Unit,
    onContactCustomerService: () -> Unit,
    onNotify: (String) -> Unit,
    onDismiss: () -> Unit
) {
    @Suppress("DEPRECATION")
    val clipboard = LocalClipboardManager.current

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            color = PureWhite,
            shape = RoundedCornerShape(20.dp),
            border = BorderStroke(1.dp, SlateBorder),
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 440.dp)
                .testTag("roll_insufficient_balance_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                RollBadgeLogo(size = 44.dp)
                Text(
                    text = stringResource(R.string.roll_insufficient_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = SlateTextPrimary,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = message?.takeIf { it.isNotBlank() }
                        ?: "Saldo rol utama dan rol cadangan Anda habis. Silakan hubungi tim Layanan Pelanggan (Customer Service) kami untuk bantuan lebih lanjut.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = SlateTextSecondary,
                    textAlign = TextAlign.Center
                )

                if (!rollState.storeCode.isNullOrBlank()) {
                    Surface(
                        color = SlateBackground,
                        border = BorderStroke(1.dp, SlateBorder),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column {
                                Text(
                                    text = rollState.storeName?.takeIf { it.isNotBlank() } ?: "Kode Toko Anda",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SlateTextSecondary
                                )
                                Text(
                                    text = rollState.storeCode,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = PrimaryBlue
                                )
                            }
                            IconButton(
                                onClick = {
                                    clipboard.setText(AnnotatedString(rollState.storeCode))
                                    onNotify("Kode toko ${rollState.storeCode} disalin.")
                                },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ContentCopy,
                                    contentDescription = "Salin Kode Toko",
                                    tint = PrimaryBlue
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(2.dp))

                CustomerServiceGradientButton(
                    text = stringResource(R.string.roll_action_contact_cs),
                    onClick = onContactCustomerService,
                    modifier = Modifier.testTag("roll_insufficient_contact_cs_button")
                )

                OutlinedButton(
                    onClick = onRecheckBalance,
                    enabled = !isSyncing,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("roll_insufficient_recheck_button")
                ) {
                    if (isSyncing) {
                        CircularProgressIndicator(
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(18.dp),
                            color = PrimaryBlue
                        )
                    } else {
                        Icon(Icons.Default.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.roll_action_recheck_balance), fontWeight = FontWeight.SemiBold)
                }

                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("roll_insufficient_dismiss_button")
                ) {
                    Text("Tutup")
                }
            }
        }
    }
}

@Composable
fun RollAccountExpiredDialog(
    message: String?,
    onLoginAgain: () -> Unit,
    onRegisterNew: () -> Unit,
    onContactCustomerService: () -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            color = PureWhite,
            shape = RoundedCornerShape(20.dp),
            border = BorderStroke(1.dp, DangerRed.copy(alpha = 0.45f)),
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 460.dp)
                .testTag("roll_account_expired_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    color = DangerRedContainer,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.size(56.dp)
                ) {
                    androidx.compose.foundation.layout.Box(
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.WarningAmber,
                            contentDescription = "Peringatan Akun Roll Server",
                            tint = DangerRed,
                            modifier = Modifier.size(30.dp)
                        )
                    }
                }

                Text(
                    text = "Sesi Berakhir / Akun Terhapus",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = SlateTextPrimary,
                    textAlign = TextAlign.Center
                )

                Surface(
                    color = DangerRedContainer.copy(alpha = 0.7f),
                    border = BorderStroke(1.dp, DangerRed.copy(alpha = 0.35f)),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = message?.takeIf { it.isNotBlank() }
                            ?: "Mohon maaf, sesi Roll Server Anda berakhir atau akun toko tidak ditemukan. Silakan login ulang atau daftar akun baru.",
                        style = MaterialTheme.typography.bodySmall,
                        color = OnDangerRedContainer,
                        modifier = Modifier.padding(12.dp)
                    )
                }

                Button(
                    onClick = onLoginAgain,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue),
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("roll_expired_login_again_button")
                ) {
                    Text("Login Ulang", fontWeight = FontWeight.Bold)
                }

                OutlinedButton(
                    onClick = onRegisterNew,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("roll_expired_register_new_button")
                ) {
                    Text("Daftar Akun Baru", fontWeight = FontWeight.SemiBold)
                }

                CustomerServiceGradientButton(
                    text = stringResource(R.string.roll_action_contact_cs),
                    onClick = onContactCustomerService,
                    modifier = Modifier.testTag("roll_expired_contact_cs_button")
                )

                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("roll_expired_dismiss_button")
                ) {
                    Text("Tutup")
                }
            }
        }
    }
}

@Composable
fun LowRollWarningDialog(
    remainingRolls: Int,
    onContactCustomerService: () -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            color = PureWhite,
            shape = RoundedCornerShape(20.dp),
            border = BorderStroke(1.dp, WarningAmber.copy(alpha = 0.65f)),
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 440.dp)
                .testTag("low_roll_warning_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    color = WarningAmberContainer,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.size(56.dp)
                ) {
                    androidx.compose.foundation.layout.Box(
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.WarningAmber,
                            contentDescription = "Peringatan Rol Akan Habis",
                            tint = WarningAmber,
                            modifier = Modifier.size(30.dp)
                        )
                    }
                }

                Text(
                    text = "Sisa Rol Tinggal ${Formatters.number(remainingRolls)}",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = SlateTextPrimary,
                    textAlign = TextAlign.Center
                )

                Surface(
                    color = WarningAmberContainer.copy(alpha = 0.7f),
                    border = BorderStroke(1.dp, WarningAmber.copy(alpha = 0.45f)),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = RollServerConfig.LOW_ROLL_WARNING_MESSAGE,
                        style = MaterialTheme.typography.bodyMedium,
                        color = OnWarningAmberContainer,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(12.dp)
                    )
                }

                CustomerServiceGradientButton(
                    text = stringResource(R.string.roll_action_contact_cs),
                    onClick = onContactCustomerService,
                    modifier = Modifier.testTag("low_roll_contact_cs_button")
                )

                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("low_roll_dismiss_button")
                ) {
                    Text("Tutup")
                }
            }
        }
    }
}
