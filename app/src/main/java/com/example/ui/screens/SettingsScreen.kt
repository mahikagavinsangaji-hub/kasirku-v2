package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Receipt
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.filled.Store
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Usb
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Warning
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import com.example.BuildConfig
import com.example.data.remote.KasirRepository
import com.example.domain.model.RollServerConfig
import com.example.ui.components.PrivacyAndTermsFullDialog
import com.example.ui.components.RollOtpInfoLinkCard
import com.example.util.WhatsAppManager
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.model.CartItem
import com.example.domain.model.EmailNormalizer
import com.example.domain.model.KeepScreenOnMode
import com.example.domain.model.PhoneNormalizer
import com.example.domain.model.ScannerBeepTone
import com.example.domain.model.TransactionRecord
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.ui.res.stringResource
import com.example.R
import com.example.data.local.LocalPosExtrasStore
import com.example.data.local.ReceiptExtraSettings
import com.example.ui.components.ImageCropDialog
import com.example.ui.components.LegalWebUrlsEditorDialog
import com.example.ui.components.ProductThumbnail
import com.example.ui.components.ReceiptPreviewDialog
import com.example.ui.components.ResetSaldoDialog
import com.example.ui.components.ServerConfigEditorDialog
import com.example.ui.components.SettingsSecurityAndServerCard
import com.example.ui.components.UserAvatar
import com.example.ui.components.playBarcodeFeedback
import com.example.ui.theme.DangerRed
import com.example.ui.theme.DangerRedContainer
import com.example.ui.theme.InfoTeal
import com.example.ui.theme.InfoTealContainer
import com.example.ui.theme.OnDangerRedContainer
import com.example.ui.theme.OnSuccessGreenContainer
import com.example.ui.theme.PrimaryBlue
import com.example.ui.theme.PrimaryBlueContainer
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SlateBackground
import com.example.ui.theme.SlateBorder
import com.example.ui.theme.SlateTextMuted
import com.example.ui.theme.SlateTextPrimary
import com.example.ui.theme.SlateTextSecondary
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.SuccessGreenContainer
import com.example.ui.viewmodel.KasirViewModel
import com.example.util.EscPosPrinterManager
import com.example.util.Formatters
import com.example.util.PrinterDeviceInfo

@Composable
fun SettingsScreen(
    viewModel: KasirViewModel,
    onLogout: () -> Unit
) {
    val context = LocalContext.current
    val currentUser by viewModel.currentUser.collectAsStateWithLifecycle()
    val users by viewModel.users.collectAsStateWithLifecycle()
    val apiBaseUrl by viewModel.apiBaseUrl.collectAsStateWithLifecycle()
    val apiClientKey by viewModel.apiClientKey.collectAsStateWithLifecycle()
    val keepAliveStatus by viewModel.keepAliveStatus.collectAsStateWithLifecycle()
    val serverConnectionStatus by viewModel.serverConnectionStatus.collectAsStateWithLifecycle()
    val savedOwnerProfile by viewModel.savedOwnerProfile.collectAsStateWithLifecycle()
    val retentionDays by viewModel.transactionRetentionDays.collectAsStateWithLifecycle()
    val keepScreenOnMode by viewModel.keepScreenOnMode.collectAsStateWithLifecycle()
    val developerModeEnabled by viewModel.developerModeEnabled.collectAsStateWithLifecycle()
    val privacyPolicyUrl by viewModel.privacyPolicyUrl.collectAsStateWithLifecycle()
    val accountDeletionUrl by viewModel.accountDeletionUrl.collectAsStateWithLifecycle()
    var showResetSaldoDialog by remember { mutableStateOf(false) }
    var showServerConfigDialog by remember { mutableStateOf(false) }
    var showLegalUrlsDialog by remember { mutableStateOf(false) }
    var pendingCropUri by remember { mutableStateOf<Uri?>(null) }
    var pendingCropTarget by remember { mutableStateOf("") } // "owner" or "logo"
    val storeSettings by viewModel.storeSettings.collectAsStateWithLifecycle()
    val scannerSettings by viewModel.scannerSettings.collectAsStateWithLifecycle()
    var pendingPhoneChangeTarget by remember { mutableStateOf<Pair<String, String>?>(null) }
    var pendingPhoneOtpInput by remember { mutableStateOf("") }
    var pendingPhoneOtpStatus by remember { mutableStateOf<String?>(null) }
    var pendingPhoneOtpIsError by remember { mutableStateOf(false) }
    var storePhoneInlineError by remember { mutableStateOf<String?>(null) }
    var showChangePhoneOtpDialog by remember { mutableStateOf(false) }
    var showResetAccountDialog by remember { mutableStateOf(false) }
    var showPrivacyPolicyDialog by remember { mutableStateOf(false) }

    // Owner Profile State (default blank "" if never explicitly set)
    var ownerName by remember(currentUser, savedOwnerProfile) {
        mutableStateOf(
            savedOwnerProfile.first.ifBlank {
                com.example.domain.model.sanitizeDefaultOwnerName(currentUser?.nama.orEmpty())
            }
        )
    }
    var ownerPhotoUrl by remember(currentUser, savedOwnerProfile) {
        mutableStateOf(currentUser?.fotoUrl.orEmpty().ifBlank { savedOwnerProfile.second })
    }

    // Owner Password State
    var oldPass by remember { mutableStateOf("") }
    var newPass by remember { mutableStateOf("") }

    // Store & Printer State
    var namaWarung by remember(storeSettings) { mutableStateOf(storeSettings.namaWarung) }
    var alamat by remember(storeSettings) { mutableStateOf(storeSettings.alamat) }
    var noTelp by remember(storeSettings) { mutableStateOf(storeSettings.noTelepon) }
    var catatanStruk by remember(storeSettings) { mutableStateOf(storeSettings.catatanStruk) }
    var logoUrl by remember(storeSettings) { mutableStateOf(storeSettings.logoUrl) }
    var printerModul by remember(storeSettings) { mutableStateOf(storeSettings.printerModul) }
    var printerTipe by remember(storeSettings) { mutableStateOf(storeSettings.printerTipe) }
    var kertasUkuran by remember(storeSettings) { mutableStateOf(storeSettings.kertasUkuran) }
    var tampilAlamat by remember(storeSettings) { mutableStateOf(storeSettings.tampilAlamat) }
    var tampilTelp by remember(storeSettings) { mutableStateOf(storeSettings.tampilTelp) }
    var tampilLogo by remember(storeSettings) { mutableStateOf(storeSettings.tampilLogo) }
    var receiptExtra by remember { mutableStateOf(LocalPosExtrasStore.getReceiptExtraSettings(context)) }
    var selectedPrinterAddr by remember(storeSettings) { mutableStateOf(storeSettings.printerAddress) }
    var selectedPrinterName by remember(storeSettings) { mutableStateOf(storeSettings.printerName) }
    var waStoreNumber by remember(storeSettings) { mutableStateOf(storeSettings.waStoreNumber) }
    var waPreferBusiness by remember(storeSettings) { mutableStateOf(storeSettings.waPreferBusiness) }

    val waInstallStatus = remember { WhatsAppManager.detectInstalledWhatsApp(context) }

    var showReceiptPreview by remember { mutableStateOf(false) }
    var devices by remember { mutableStateOf<List<PrinterDeviceInfo>>(emptyList()) }

    fun refreshPrinters() {
        devices = if (printerTipe == "Thermal USB") {
            EscPosPrinterManager.getConnectedUsbPrinters(context)
        } else {
            EscPosPrinterManager.getPairedBluetoothPrinters(context)
        }
    }

    val btPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { granted ->
        if (granted.values.all { it }) {
            refreshPrinters()
        } else {
            viewModel.emitMessage("Izin Bluetooth diperlukan untuk membaca daftar printer.")
        }
    }

    LaunchedEffect(printerTipe) {
        if (printerTipe == "Bluetooth" && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val hasConnect = ContextCompat.checkSelfPermission(
                context, Manifest.permission.BLUETOOTH_CONNECT
            ) == PackageManager.PERMISSION_GRANTED
            if (hasConnect) refreshPrinters()
        } else {
            refreshPrinters()
        }
    }

    val ownerPhotoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            pendingCropTarget = "owner"
            pendingCropUri = uri
        }
    }

    val logoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            pendingCropTarget = "logo"
            pendingCropUri = uri
        }
    }

    val currentDraftSettings = storeSettings.copy(
        namaWarung = namaWarung,
        alamat = alamat,
        noTelepon = noTelp,
        catatanStruk = catatanStruk,
        logoUrl = logoUrl,
        printerModul = printerModul,
        printerTipe = printerTipe,
        kertasUkuran = kertasUkuran,
        tampilAlamat = tampilAlamat,
        tampilTelp = tampilTelp,
        tampilLogo = tampilLogo,
        printerAddress = selectedPrinterAddr,
        printerName = selectedPrinterName,
        waStoreNumber = waStoreNumber,
        waPreferBusiness = waPreferBusiness
    )

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(SlateBackground)
            .navigationBarsPadding(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // 1. Profil Owner (Modular)
        item {
            OwnerProfileSettingsCard(
                ownerPhotoUrl = ownerPhotoUrl,
                ownerName = ownerName,
                onOwnerNameChange = { ownerName = it },
                onPickOwnerPhoto = {
                    ownerPhotoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                },
                onSaveOwnerProfile = { viewModel.updateOwnerProfile(ownerName, ownerPhotoUrl) {} }
            )
        }

        // 2. Kata Sandi Owner (Modular)
        item {
            OwnerPasswordSettingsCard(
                oldPass = oldPass,
                newPass = newPass,
                onOldPassChange = { oldPass = it },
                onNewPassChange = { newPass = it },
                onChangePassword = {
                    viewModel.changeOwnerPassword(oldPass, newPass) {
                        oldPass = ""
                        newPass = ""
                    }
                }
            )
        }

        // 3. Profil Warung / Toko (Modular)
        item {
            StoreProfileSettingsCard(
                logoUrl = logoUrl,
                namaWarung = namaWarung,
                alamat = alamat,
                noTelp = noTelp,
                catatanStruk = catatanStruk,
                storePhoneInlineError = storePhoneInlineError,
                onPickLogo = {
                    logoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                },
                onNamaWarungChange = { namaWarung = it },
                onAlamatChange = { alamat = it },
                onNoTelpChange = {
                    noTelp = it
                    storePhoneInlineError = null
                },
                onCatatanStrukChange = { catatanStruk = it },
                onOpenChangePhoneOtp = { showChangePhoneOtpDialog = true },
                onOpenReceiptPreview = { showReceiptPreview = true },
                onSaveStore = {
                    val ownerAcc = currentUser?.takeIf { it.isOwner }
                        ?: users.firstOrNull { it.isOwner }
                    val ownerEmail = ownerAcc?.email.orEmpty().trim()
                    val existingBound628 = PhoneNormalizer.normalize628(ownerAcc?.activeDevicePhone.orEmpty())
                        .ifBlank { PhoneNormalizer.normalize628(ownerAcc?.noTelepon.orEmpty()) }
                        .ifBlank { PhoneNormalizer.normalize628(storeSettings.noTelepon) }
                    val draftNorm628 = if (noTelp.isNotBlank()) PhoneNormalizer.normalize628(noTelp) else ""

                    if (existingBound628.isNotBlank() && draftNorm628 != existingBound628) {
                        if (draftNorm628.isBlank()) {
                            val errMsg = "Format nomor Telepon / WA toko tidak valid. Gunakan 08... atau 628... (10-14 digit)."
                            storePhoneInlineError = errMsg
                            viewModel.emitMessage(errMsg)
                        } else if (ownerEmail.isBlank()) {
                            val errMsg = "Email Owner belum terdaftar untuk mengirim kode OTP ganti nomor HP."
                            storePhoneInlineError = errMsg
                            viewModel.emitMessage(errMsg)
                        } else {
                            storePhoneInlineError = null
                            viewModel.requestPhoneChangeOtp(
                                email = ownerEmail,
                                newPhone = draftNorm628,
                                reason = "Ganti nomor HP Owner dari Pengaturan Toko",
                                onOtpSent = { msg ->
                                    storePhoneInlineError = null
                                    pendingPhoneOtpInput = ""
                                    pendingPhoneOtpIsError = false
                                    pendingPhoneOtpStatus = msg
                                    pendingPhoneChangeTarget = ownerEmail to draftNorm628
                                },
                                onError = { err ->
                                    storePhoneInlineError = err
                                    pendingPhoneOtpIsError = true
                                    pendingPhoneOtpStatus = err
                                }
                            )
                        }
                    } else {
                        storePhoneInlineError = null
                        viewModel.saveStoreProfileSettings(
                            namaWarung = namaWarung,
                            alamat = alamat,
                            noTelepon = noTelp,
                            catatanStruk = catatanStruk
                        )
                    }
                }
            )
        }

        // 4. Pengaturan Struk & Printer Thermal (Modular)
        item {
            PrinterAndReceiptSettingsCard(
                context = context,
                printerModul = printerModul,
                printerTipe = printerTipe,
                kertasUkuran = kertasUkuran,
                tampilLogo = tampilLogo,
                tampilAlamat = tampilAlamat,
                tampilTelp = tampilTelp,
                receiptExtra = receiptExtra,
                devices = devices,
                selectedPrinterAddr = selectedPrinterAddr,
                selectedPrinterName = selectedPrinterName,
                onPrinterModulChange = { printerModul = it },
                onPrinterTipeChange = { printerTipe = it },
                onKertasUkuranChange = { kertasUkuran = it },
                onTampilLogoChange = { tampilLogo = it },
                onTampilAlamatChange = { tampilAlamat = it },
                onTampilTelpChange = { tampilTelp = it },
                onReceiptExtraChange = { receiptExtra = it },
                onSelectDevice = { dev ->
                    selectedPrinterAddr = dev.address
                    selectedPrinterName = dev.name
                },
                onRequestBtPermissions = { perms -> btPermissionLauncher.launch(perms) },
                onRefreshPrinters = { refreshPrinters() },
                onTestPrint = { viewModel.testPrint(currentDraftSettings) },
                onSavePrinter = {
                    viewModel.savePrinterSettings(
                        printerModul = printerModul,
                        printerTipe = printerTipe,
                        kertasUkuran = kertasUkuran,
                        tampilLogo = tampilLogo,
                        tampilAlamat = tampilAlamat,
                        tampilTelp = tampilTelp,
                        printerAddress = selectedPrinterAddr,
                        printerName = selectedPrinterName
                    )
                }
            )
        }

        // 4A2. Bunyi & Pengaturan Scanner QR / Barcode (Modular)
        item {
            ScannerSettingsCard(
                context = context,
                scannerSettings = scannerSettings,
                onSaveScannerSettings = { viewModel.saveScannerSettings(it) }
            )
        }

        // 4A-2. Suara Notifikasi Pesanan Online & Estimasi Waktu Siap (Modular)
        item {
            com.example.ui.components.OrderNotificationSettingsCard(
                onStatusMessage = { msg -> viewModel.emitMessage(msg) }
            )
        }

        // 4B. Koneksi WhatsApp (Struk Digital) (Modular)
        item {
            WhatsAppSettingsCard(
                waInstallStatus = waInstallStatus,
                waStoreNumber = waStoreNumber,
                waPreferBusiness = waPreferBusiness,
                onWaStoreNumberChange = { waStoreNumber = it },
                onWaPreferBusinessChange = { waPreferBusiness = it },
                onTestWhatsApp = { viewModel.testWhatsAppConnection(waStoreNumber, waPreferBusiness) },
                onSaveWhatsApp = { viewModel.saveWhatsAppConfig(waStoreNumber, waPreferBusiness) }
            )
        }

        // 4B-2. Reset Saldo Toko (Modular)
        item {
            ResetSaldoSettingsCard(onOpenResetSaldo = { showResetSaldoDialog = true })
        }

        // 4B-3. Reset Akun (Modular)
        item {
            val registeredOwnerAcc = remember(currentUser, users) {
                currentUser?.takeIf { it.isOwner } ?: users.firstOrNull { it.isOwner }
            }
            val registeredEmail = registeredOwnerAcc?.email.orEmpty().trim()
            val registeredPhoneRaw = registeredOwnerAcc?.activeDevicePhone.orEmpty()
                .ifBlank { registeredOwnerAcc?.noTelepon.orEmpty() }
                .ifBlank { storeSettings.noTelepon }
            val registeredPhoneDisplay = PhoneNormalizer.normalize08OrNull(registeredPhoneRaw)
                ?: registeredPhoneRaw
            ResetAccountSettingsCard(
                registeredEmail = registeredEmail,
                registeredPhoneDisplay = registeredPhoneDisplay,
                onOpenResetAccount = { showResetAccountDialog = true }
            )
        }

        // 4C. Server Hosting & Keamanan APK (Server URL/Key dikunci di Mode Pengembang 7x tap)
        item {
            SettingsSecurityAndServerCard(
                apiBaseUrl = apiBaseUrl,
                apiClientKey = apiClientKey,
                keepAliveStatus = keepAliveStatus,
                serverConnectionStatus = serverConnectionStatus,
                developerModeEnabled = developerModeEnabled,
                onSetDeveloperMode = { viewModel.setDeveloperModeEnabled(it) },
                onNotify = { viewModel.emitMessage(it) },
                onPingServer = { viewModel.pingServerNow() },
                onSyncDatabase = { viewModel.syncDatabase() },
                onOpenServerConfigDialog = { showServerConfigDialog = true },
                onOpenLegalUrlsDialog = { showLegalUrlsDialog = true },
                onOpenPrivacyPolicyDialog = { showPrivacyPolicyDialog = true },
                onOpenDeleteAccountWeb = {
                    runCatching {
                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(accountDeletionUrl))
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        context.startActivity(intent)
                    }.onFailure {
                        viewModel.emitMessage("Silakan buka $accountDeletionUrl di browser Anda.")
                    }
                }
            )
        }

        // 4C-2. Pembaruan Aplikasi Resmi Google Play (tanpa sideload APK)
        item {
            com.example.ui.components.PlayUpdateSettingsCard(
                onStatusMessage = { msg -> viewModel.emitMessage(msg) }
            )
        }

        // 4D. Retensi Riwayat Lokal (90-180 Hari) (Modular)
        item {
            LocalRetentionSettingsCard(
                retentionDays = retentionDays,
                onSelectDays = { viewModel.saveTransactionRetentionDays(it) }
            )
        }

        // 4E. Layar Tetap Menyala (Modular)
        item {
            KeepScreenOnSettingsCard(
                keepScreenOnMode = keepScreenOnMode,
                onSelectMode = { viewModel.setKeepScreenOnMode(it) }
            )
        }

        // 5. Logout dari Akun
        item {
            Button(
                onClick = onLogout,
                modifier = Modifier.fillMaxWidth().height(52.dp).testTag("settings_logout_button"),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = DangerRed)
            ) {
                Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Logout dari Akun", fontWeight = FontWeight.Bold)
            }
        }

        // 6. Informasi Versi Aplikasi (bagian paling bawah Pengaturan)
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp, bottom = 12.dp)
                    .testTag("settings_app_version_footer"),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = "Kasir KU • Versi v${com.example.BuildConfig.VERSION_NAME} (Build ${com.example.BuildConfig.VERSION_CODE})",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = SlateTextSecondary
                )
                Text(
                    text = context.packageName,
                    style = MaterialTheme.typography.labelSmall,
                    color = SlateTextMuted
                )
            }
        }
    }

    pendingCropUri?.let { cropSrc ->
        ImageCropDialog(
            imageUri = cropSrc,
            title = if (pendingCropTarget == "logo") "Sesuaikan Area Logo Toko" else "Sesuaikan Foto Owner",
            onDismiss = {
                pendingCropUri = null
                pendingCropTarget = ""
            },
            onCropped = { croppedUri ->
                val target = pendingCropTarget
                pendingCropUri = null
                pendingCropTarget = ""
                if (target == "logo") {
                    viewModel.uploadImage(croppedUri, "logo") { url ->
                        logoUrl = url
                        tampilLogo = true
                        viewModel.saveStoreLogoUrl(url)
                    }
                } else {
                    viewModel.uploadImage(croppedUri, "owner") { url -> ownerPhotoUrl = url }
                }
            }
        )
    }

    if (showResetSaldoDialog) {
        ResetSaldoDialog(
            onDismiss = { showResetSaldoDialog = false },
            onConfirm = { username, password ->
                viewModel.resetSaldoWithOwnerVerification(username, password) {
                    showResetSaldoDialog = false
                }
            }
        )
    }

    if (showServerConfigDialog && developerModeEnabled) {
        ServerConfigEditorDialog(
            initialBaseUrl = apiBaseUrl,
            initialClientKey = apiClientKey,
            onTestConnection = { serverUrl, clientKey, onSuccess, onError ->
                viewModel.testServerConnectionInline(
                    serverUrl = serverUrl,
                    clientKey = clientKey,
                    onSuccess = onSuccess,
                    onError = onError
                )
            },
            onSave = { serverUrl, clientKey ->
                viewModel.saveHostingServerSettings(serverUrl, clientKey) {
                    showServerConfigDialog = false
                    viewModel.verifyServerConnection(silent = false)
                }
            },
            onDismiss = { showServerConfigDialog = false }
        )
    }

    if (showLegalUrlsDialog && developerModeEnabled) {
        LegalWebUrlsEditorDialog(
            initialPrivacyPolicyUrl = privacyPolicyUrl,
            initialAccountDeletionUrl = accountDeletionUrl,
            onSave = { privacyUrl, deletionUrl ->
                viewModel.saveLegalWebUrls(privacyUrl, deletionUrl) {
                    showLegalUrlsDialog = false
                }
            },
            onDismiss = { showLegalUrlsDialog = false }
        )
    }

    if (showReceiptPreview) {
        val sampleTrx = TransactionRecord(
            idTransaksi = "TRX-PREVIEW-001",
            tanggal = Formatters.todayDate(),
            waktu = Formatters.currentTime(),
            kasir = ownerName,
            metodePesanan = "Dine-In • Meja 1",
            metodeBayar = "Non-Tunai",
            totalHarga = 77000L,
            bayar = 77000L,
            kembalian = 0L,
            status = "Selesai",
            detailItemJson = TransactionRecord.encodeDetailJson(
                items = listOf(
                    CartItem("1", "8991001", "Es Kopi Susu Aren", 18000L, 1, "cup"),
                    CartItem("2", "8991002", "Roti Bakar Cokelat", 9000L, 1, "pcs"),
                    CartItem(
                        productId = "CUSTOM-TOKEN",
                        kodeBarcode = "CUSTOM",
                        namaProduk = "Token Listrik 50.000",
                        hargaJual = 50000L,
                        qty = 1,
                        satuan = "trx",
                        catatanKhusus = "[Token] 1234-5678-9012-3456"
                    )
                ),
                customerName = "Budi Santoso",
                customerPhone = "081234567890",
                kasirRole = "Admin"
            )
        )
        ReceiptPreviewDialog(
            transaction = sampleTrx,
            settings = currentDraftSettings,
            onDismiss = { showReceiptPreview = false },
            onPrintClick = { viewModel.testPrint(currentDraftSettings) },
            extraSettings = receiptExtra
        )
    }

    pendingPhoneChangeTarget?.let { (ownerEmail, targetPhone628) ->
        AlertDialog(
            onDismissRequest = { pendingPhoneChangeTarget = null },
            title = { Text("Verifikasi OTP Ganti Nomor HP") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Masukkan kode OTP 6 digit yang dikirim ke email $ownerEmail untuk mengganti nomor HP ke $targetPhone628.",
                        style = MaterialTheme.typography.bodySmall,
                        color = SlateTextSecondary
                    )
                    if (!pendingPhoneOtpStatus.isNullOrBlank()) {
                        Surface(
                            color = if (pendingPhoneOtpIsError) DangerRedContainer else SuccessGreenContainer,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = pendingPhoneOtpStatus.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = if (pendingPhoneOtpIsError) OnDangerRedContainer else OnSuccessGreenContainer,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                    RollOtpInfoLinkCard()
                    OutlinedTextField(
                        value = pendingPhoneOtpInput,
                        onValueChange = { raw -> pendingPhoneOtpInput = raw.filter(Char::isDigit).take(6) },
                        label = { Text("Kode OTP Email (6 Digit) *") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth().testTag("settings_phone_otp_input")
                    )
                    TextButton(
                        onClick = {
                            viewModel.requestPhoneChangeOtp(
                                email = ownerEmail,
                                newPhone = targetPhone628,
                                reason = "Kirim ulang OTP ganti nomor HP Owner",
                                onOtpSent = { msg ->
                                    pendingPhoneOtpIsError = false
                                    pendingPhoneOtpStatus = msg
                                },
                                onError = { err ->
                                    pendingPhoneOtpIsError = true
                                    pendingPhoneOtpStatus = err
                                }
                            )
                        },
                        modifier = Modifier.height(48.dp).testTag("settings_phone_otp_resend_button")
                    ) {
                        Text("Kirim Ulang OTP")
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.verifyPhoneChangeOtp(
                            email = ownerEmail,
                            newPhone = targetPhone628,
                            otpCode = pendingPhoneOtpInput,
                            onSuccess = {
                                val normalized08 = PhoneNormalizer.normalize08OrNull(targetPhone628) ?: targetPhone628
                                noTelp = normalized08
                                pendingPhoneChangeTarget = null
                                viewModel.saveStoreProfileSettings(
                                    namaWarung = namaWarung,
                                    alamat = alamat,
                                    noTelepon = normalized08,
                                    catatanStruk = catatanStruk
                                )
                            },
                            onError = { err ->
                                pendingPhoneOtpIsError = true
                                pendingPhoneOtpStatus = err
                            }
                        )
                    },
                    enabled = pendingPhoneOtpInput.length == 6,
                    modifier = Modifier.height(48.dp).testTag("settings_phone_otp_verify_button"),
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue)
                ) {
                    Text("Verifikasi & Simpan")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { pendingPhoneChangeTarget = null },
                    modifier = Modifier.height(48.dp)
                ) {
                    Text("Batal")
                }
            }
        )
    }

    if (showChangePhoneOtpDialog) {
        val ownerEmail = remember(currentUser, users) {
            val ownerAcc = currentUser?.takeIf { it.isOwner } ?: users.firstOrNull { it.isOwner }
            ownerAcc?.email.orEmpty().trim()
        }
        DeviceTransferRequestDialog(
            viewModel = viewModel,
            initialEmail = ownerEmail,
            initialNewPhone = "",
            initialDeviceLabel = "Pengaturan Toko",
            onDismiss = { showChangePhoneOtpDialog = false },
            onTransferCompleted = { _, transferredPhone ->
                val normalized08 = PhoneNormalizer.normalize08OrNull(transferredPhone) ?: transferredPhone
                noTelp = normalized08
                showChangePhoneOtpDialog = false
                viewModel.saveStoreProfileSettings(
                    namaWarung = namaWarung,
                    alamat = alamat,
                    noTelepon = normalized08,
                    catatanStruk = catatanStruk
                )
            }
        )
    }

    if (showResetAccountDialog) {
        val ownerAcc = remember(currentUser, users) {
            currentUser?.takeIf { it.isOwner } ?: users.firstOrNull { it.isOwner }
        }
        val initialOwnerEmail = ownerAcc?.email.orEmpty().trim()
        val initialOwnerPhone = PhoneNormalizer.normalize08OrNull(
            ownerAcc?.activeDevicePhone.orEmpty()
                .ifBlank { ownerAcc?.noTelepon.orEmpty() }
                .ifBlank { storeSettings.noTelepon }
        ) ?: ownerAcc?.noTelepon.orEmpty()
        ResetAccountOtpDialog(
            initialOwnerEmail = initialOwnerEmail,
            initialOwnerPhone = initialOwnerPhone,
            onDismiss = { showResetAccountDialog = false },
            onRequestOtp = { email, onOtpSent, onError ->
                viewModel.requestAccountResetOtp(
                    email = email,
                    onOtpSent = onOtpSent,
                    onError = onError
                )
            },
            onVerifyAndReset = { email, otpCode, onSuccess, onError ->
                viewModel.verifyAccountResetOtpAndResetAccount(
                    email = email,
                    otpCode = otpCode,
                    onSuccess = onSuccess,
                    onError = onError
                )
            }
        )
    }

    if (showPrivacyPolicyDialog) {
        PrivacyAndTermsFullDialog(
            privacyPolicyUrl = privacyPolicyUrl,
            accountDeletionUrl = accountDeletionUrl,
            onOpenWebPolicy = {
                runCatching {
                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(privacyPolicyUrl))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    context.startActivity(intent)
                }.onFailure {
                    viewModel.emitMessage("Silakan buka $privacyPolicyUrl di browser Anda.")
                }
            },
            onOpenDeleteAccountWeb = {
                runCatching {
                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(accountDeletionUrl))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    context.startActivity(intent)
                }.onFailure {
                    viewModel.emitMessage("Silakan buka $accountDeletionUrl di browser Anda.")
                }
            },
            onDismiss = { showPrivacyPolicyDialog = false }
        )
    }
}


