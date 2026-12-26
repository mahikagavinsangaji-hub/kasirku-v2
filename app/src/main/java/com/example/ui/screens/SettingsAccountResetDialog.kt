package com.example.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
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
import com.example.domain.model.EmailNormalizer
import com.example.ui.components.RollOtpInfoLinkCard
import com.example.ui.theme.DangerRed
import com.example.ui.theme.DangerRedContainer
import com.example.ui.theme.OnDangerRedContainer
import com.example.ui.theme.OnSuccessGreenContainer
import com.example.ui.theme.SlateTextPrimary
import com.example.ui.theme.SuccessGreenContainer

@Composable
internal fun ResetAccountOtpDialog(
    initialOwnerEmail: String,
    initialOwnerPhone: String,
    onDismiss: () -> Unit,
    onRequestOtp: (email: String, onOtpSent: (String) -> Unit, onError: (String) -> Unit) -> Unit,
    onVerifyAndReset: (email: String, otpCode: String, onSuccess: () -> Unit, onError: (String) -> Unit) -> Unit
) {
    var resetEmailInput by remember(initialOwnerEmail) { mutableStateOf(initialOwnerEmail) }
    var resetConfirmChecked by remember { mutableStateOf(false) }
    var resetOtpStep by remember { mutableStateOf(false) }
    var resetOtpInput by remember { mutableStateOf("") }
    var resetStatusMessage by remember { mutableStateOf<String?>(null) }
    var resetStatusIsError by remember { mutableStateOf(false) }
    var resetIsSubmitting by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = { if (!resetIsSubmitting) onDismiss() },
        title = {
            Text(
                text = if (!resetOtpStep) "Reset Akun Permanen" else "Verifikasi OTP Reset Akun",
                color = DangerRed,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(
                    color = DangerRedContainer,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = if (!resetOtpStep) {
                            "PERINGATAN: Reset akun akan menghapus akun Owner & Kasir, melepas email (${initialOwnerEmail.ifBlank { "-" }}) dan nomor HP (${initialOwnerPhone.ifBlank { "-" }}), serta menghapus seluruh produk, transaksi, pelanggan, dan data toko secara permanen."
                        } else {
                            "Masukkan kode OTP 6 digit yang dikirim ke email ${EmailNormalizer.normalizeStrict(resetEmailInput).ifBlank { resetEmailInput }} untuk mengeksekusi penghapusan permanen akun dan seluruh data."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = OnDangerRedContainer,
                        modifier = Modifier.padding(10.dp)
                    )
                }

                if (!resetStatusMessage.isNullOrBlank()) {
                    Surface(
                        color = if (resetStatusIsError) DangerRedContainer else SuccessGreenContainer,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = resetStatusMessage.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = if (resetStatusIsError) OnDangerRedContainer else OnSuccessGreenContainer,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                if (!resetOtpStep) {
                    OutlinedTextField(
                        value = resetEmailInput,
                        onValueChange = {
                            resetEmailInput = it
                            resetStatusMessage = null
                        },
                        label = { Text("Email Akun Terdaftar *") },
                        placeholder = { Text("nama@email.com") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_reset_account_email_input")
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { resetConfirmChecked = !resetConfirmChecked },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = resetConfirmChecked,
                            onCheckedChange = { resetConfirmChecked = it },
                            colors = CheckboxDefaults.colors(checkedColor = DangerRed),
                            modifier = Modifier.testTag("settings_reset_account_confirm_checkbox")
                        )
                        Text(
                            text = "Saya yakin ingin mereset email, nomor HP, akun, dan menghapus seluruh data toko secara permanen.",
                            style = MaterialTheme.typography.bodySmall,
                            color = SlateTextPrimary
                        )
                    }
                } else {
                    RollOtpInfoLinkCard()
                    OutlinedTextField(
                        value = resetOtpInput,
                        onValueChange = { raw ->
                            resetOtpInput = raw.filter(Char::isDigit).take(6)
                            resetStatusMessage = null
                        },
                        label = { Text("Kode OTP Email (6 Digit) *") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_reset_account_otp_input")
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(
                            onClick = {
                                resetOtpStep = false
                                resetOtpInput = ""
                                resetStatusMessage = null
                            },
                            enabled = !resetIsSubmitting,
                            modifier = Modifier.height(48.dp)
                        ) {
                            Text("Ubah Email")
                        }
                        TextButton(
                            onClick = {
                                if (resetIsSubmitting) return@TextButton
                                resetIsSubmitting = true
                                resetStatusMessage = null
                                onRequestOtp(
                                    resetEmailInput,
                                    { msg ->
                                        resetIsSubmitting = false
                                        resetStatusIsError = false
                                        resetStatusMessage = msg
                                    },
                                    { err ->
                                        resetIsSubmitting = false
                                        resetStatusIsError = true
                                        resetStatusMessage = err
                                    }
                                )
                            },
                            enabled = !resetIsSubmitting,
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("settings_reset_account_resend_otp_button")
                        ) {
                            Text("Kirim Ulang OTP")
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (!resetOtpStep) {
                Button(
                    onClick = {
                        if (resetIsSubmitting) return@Button
                        resetIsSubmitting = true
                        resetStatusMessage = null
                        onRequestOtp(
                            resetEmailInput,
                            { msg ->
                                resetIsSubmitting = false
                                resetOtpStep = true
                                resetOtpInput = ""
                                resetStatusIsError = false
                                resetStatusMessage = msg
                            },
                            { err ->
                                resetIsSubmitting = false
                                resetStatusIsError = true
                                resetStatusMessage = err
                            }
                        )
                    },
                    enabled = resetConfirmChecked && resetEmailInput.isNotBlank() && !resetIsSubmitting,
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("settings_reset_account_send_otp_button"),
                    colors = ButtonDefaults.buttonColors(containerColor = DangerRed)
                ) {
                    Text(if (resetIsSubmitting) "Mengirim OTP..." else "Kirim OTP ke Email")
                }
            } else {
                Button(
                    onClick = {
                        if (resetIsSubmitting) return@Button
                        resetIsSubmitting = true
                        resetStatusMessage = null
                        onVerifyAndReset(
                            resetEmailInput,
                            resetOtpInput,
                            {
                                resetIsSubmitting = false
                                onDismiss()
                            },
                            { err ->
                                resetIsSubmitting = false
                                resetStatusIsError = true
                                resetStatusMessage = err
                            }
                        )
                    },
                    enabled = resetOtpInput.length == 6 && !resetIsSubmitting,
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("settings_reset_account_verify_button"),
                    colors = ButtonDefaults.buttonColors(containerColor = DangerRed)
                ) {
                    Text(if (resetIsSubmitting) "Mereset Akun..." else "Verifikasi OTP & Hapus")
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !resetIsSubmitting,
                modifier = Modifier.height(48.dp)
            ) {
                Text("Batal")
            }
        }
    )
}
