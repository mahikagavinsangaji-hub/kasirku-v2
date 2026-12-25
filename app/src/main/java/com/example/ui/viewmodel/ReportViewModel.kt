package com.example.ui.viewmodel

import android.net.Uri
import androidx.lifecycle.ViewModel
import com.example.data.remote.PrivateApiClient
import com.example.domain.model.CashFlowRecord
import com.example.domain.model.DashboardQuickMenu
import com.example.domain.model.FinancialSummary
import com.example.domain.model.KeepScreenOnMode
import com.example.domain.model.PhoneNormalizer
import com.example.domain.model.ScannerSettings
import com.example.domain.model.ShiftClosingRecord
import com.example.domain.model.StoreSettings
import com.example.domain.model.TransactionRecord
import com.example.sync.SyncCoordinator
import com.example.util.ExcelManager
import com.example.util.Formatters
import com.example.util.PasswordHasher
import com.example.util.ReportExcelType
import com.example.util.WhatsAppManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * Domain ViewModel managing financial analytics, cash flow, owner history overrides,
 * Excel report import, shift closing (Tutup Kasir), store/printer/WhatsApp settings,
 * retention, and theme preferences.
 */
class ReportViewModel(
    private val coordinator: KasirUiCoordinator,
    private val scope: CoroutineScope = coordinator.scope
) : ViewModel() {

    private val context = coordinator.context
    private val sessionPrefs = coordinator.sessionPrefs
    private val repository = coordinator.repository

    val financialSummary: StateFlow<FinancialSummary> = combine(
        coordinator.transactions,
        coordinator.cashFlows
    ) { trxList, kasList ->
        computeSummary(trxList, kasList)
    }.stateIn(scope, SharingStarted.Eagerly, FinancialSummary())

    fun setDarkTheme(isDark: Boolean) {
        scope.launch {
            sessionPrefs.setDarkTheme(isDark)
        }
    }

    fun setKeepScreenOnMode(mode: KeepScreenOnMode) {
        scope.launch {
            sessionPrefs.setKeepScreenOnMode(mode)
            val msg = when (mode) {
                KeepScreenOnMode.TRANSACTION_ONLY ->
                    "Layar tetap menyala otomatis di halaman POS, Checkout & Scanner."
                KeepScreenOnMode.ALWAYS ->
                    "Layar tetap menyala aktif di seluruh halaman aplikasi."
                KeepScreenOnMode.OFF ->
                    "Layar mengikuti batas waktu mati otomatis perangkat."
            }
            coordinator.emitMessage(msg)
        }
    }

    fun saveTransactionRetentionDays(days: Int) {
        val clamped = days.coerceIn(90, 180)
        scope.launch {
            sessionPrefs.saveTransactionRetentionDays(clamped)
            coordinator.emitMessage("Retensi riwayat transaksi lokal disetel ke ${Formatters.number(clamped)} hari.")
        }
    }

    fun saveWebAppUrl(url: String) {
        scope.launch {
            if (!com.example.data.local.SessionPreferences.isValidPublicWebUrl(url)) {
                coordinator.emitMessage("URL Web tidak valid atau memakai preview sementara. Masukkan URL hosting permanen (https://...).")
                return@launch
            }
            sessionPrefs.saveWebAppUrl(url)
            coordinator.emitMessage("Link Versi Web tersimpan!")
        }
    }

    fun addCashFlow(
        metode: String,
        nominal: Long,
        jenisTransaksi: String,
        tanggal: String,
        waktu: String,
        keterangan: String,
        onDone: () -> Unit
    ) {
        if (nominal <= 0L) {
            coordinator.emitMessage("Nominal harus lebih dari Rp 0.")
            return
        }
        scope.launch {
            coordinator._isBusy.value = true
            coordinator._busyMessage.value = "Menyimpan arus kas..."
            val record = CashFlowRecord(
                idKas = Formatters.generateId("KAS"),
                tanggal = tanggal,
                waktu = waktu,
                jenisTransaksi = jenisTransaksi,
                metode = metode,
                nominal = nominal,
                keterangan = keterangan.ifBlank { "Kas $jenisTransaksi ($metode)" },
                inputOleh = coordinator.currentUser.value?.nama?.ifBlank {
                    coordinator.currentUser.value?.username ?: "Pengguna"
                } ?: "Pengguna"
            )
            val res = repository.appendCashFlow(record)
            coordinator._isBusy.value = false
            res.onSuccess {
                coordinator.logActivity("Arus Kas", "Kas $jenisTransaksi", "$metode ${Formatters.rupiah(nominal)} • ${record.keterangan}")
                coordinator.emitMessage("Catatan kas $jenisTransaksi berhasil disimpan!")
                onDone()
            }.onFailure {
                coordinator.emitMessage("Gagal menyimpan kas: ${PrivateApiClient.extractReadableError(it)}")
            }
        }
    }

    fun resetSaldoWithOwnerVerification(
        username: String,
        password: String,
        onSuccess: () -> Unit
    ) {
        val owner = coordinator.users.value.firstOrNull { it.isOwner }
        if (owner == null || owner.username != username.trim() || !PasswordHasher.verify(password, owner.password)) {
            coordinator.emitMessage("Verifikasi gagal! Username atau kata sandi Owner salah.")
            return
        }
        scope.launch {
            coordinator._isBusy.value = true
            coordinator._busyMessage.value = "Mereset seluruh data transaksi & arus kas..."
            val res = repository.resetSaldo()
            coordinator._isBusy.value = false
            res.onSuccess {
                coordinator.emitMessage("Saldo berhasil di-reset menjadi Rp 0.")
                onSuccess()
            }.onFailure {
                coordinator.emitMessage("Gagal reset saldo: ${PrivateApiClient.extractReadableError(it)}")
            }
        }
    }

    fun updateTransactionOwnerOnly(
        updated: TransactionRecord,
        onDone: () -> Unit = {}
    ) {
        if (coordinator.currentUser.value?.isOwner != true) {
            coordinator.emitMessage("Hanya Owner yang dapat mengedit transaksi/pesanan.")
            return
        }
        scope.launch {
            coordinator._isBusy.value = true
            coordinator._busyMessage.value = "Memperbarui transaksi..."
            val res = repository.updateTransactionsBatch(listOf(updated))
            coordinator._isBusy.value = false
            res.onSuccess {
                coordinator.emitMessage("Data transaksi '${updated.idTransaksi}' diperbarui!")
                onDone()
            }.onFailure { err ->
                coordinator.emitMessage("Gagal memperbarui transaksi: ${PrivateApiClient.extractReadableError(err)}")
            }
        }
    }

    fun deleteTransactionsOwnerOnly(
        transactionIds: Set<String>,
        onDone: () -> Unit = {}
    ) {
        deleteHistoryEntriesOwnerOnly(transactionIds = transactionIds, cashFlowIds = emptySet(), onDone = onDone)
    }

    fun updateCashFlowOwnerOnly(
        updated: CashFlowRecord,
        onDone: () -> Unit = {}
    ) {
        if (coordinator.currentUser.value?.isOwner != true) {
            coordinator.emitMessage("Hanya Owner yang dapat mengedit catatan kas.")
            return
        }
        if (updated.nominal <= 0L) {
            coordinator.emitMessage("Nominal kas harus lebih dari Rp 0.")
            return
        }
        scope.launch {
            val res = repository.updateCashFlow(updated)
            res.onSuccess {
                coordinator.emitMessage("Catatan kas '${updated.idKas}' diperbarui!")
                onDone()
            }.onFailure { err ->
                coordinator.emitMessage("Gagal memperbarui catatan kas: ${PrivateApiClient.extractReadableError(err)}")
            }
        }
    }

    fun deleteHistoryEntriesOwnerOnly(
        transactionIds: Set<String>,
        cashFlowIds: Set<String>,
        onDone: () -> Unit = {}
    ) {
        if (coordinator.currentUser.value?.isOwner != true) {
            coordinator.emitMessage("Hanya Owner yang dapat menghapus riwayat transaksi & kas.")
            return
        }
        val totalCount = transactionIds.size + cashFlowIds.size
        if (totalCount == 0) {
            coordinator.emitMessage("Pilih minimal 1 item untuk dihapus.")
            return
        }
        scope.launch {
            val trxRes = if (transactionIds.isNotEmpty()) {
                repository.deleteTransactionsBatch(transactionIds)
            } else {
                Result.success(Unit)
            }
            val kasRes = if (cashFlowIds.isNotEmpty()) {
                repository.deleteCashFlowsBatch(cashFlowIds)
            } else {
                Result.success(Unit)
            }
            val firstFailure = trxRes.exceptionOrNull() ?: kasRes.exceptionOrNull()
            if (firstFailure == null) {
                coordinator.emitMessage("${Formatters.number(totalCount)} riwayat berhasil dihapus!")
                onDone()
            } else {
                coordinator.emitMessage("Gagal menghapus riwayat: ${PrivateApiClient.extractReadableError(firstFailure)}")
            }
        }
    }

    fun importReportFromUri(reportType: ReportExcelType, uri: Uri) {
        scope.launch {
            coordinator._isBusy.value = true
            coordinator._busyMessage.value = "Membaca file ${reportType.title}..."
            val activeProducts = coordinator.products.value
            val staffName = coordinator.currentUser.value?.nama?.ifBlank {
                coordinator.currentUser.value?.username ?: "Pengguna"
            } ?: "Pengguna"

            val result: Result<String> = when (reportType) {
                ReportExcelType.TRANSAKSI_PENJUALAN -> {
                    ExcelManager.importTransactionsFromUri(context, uri).mapCatching { list ->
                        val count = repository.importTransactionsBatch(list).getOrThrow()
                        "${Formatters.number(count)} transaksi penjualan berhasil di-impor!"
                    }
                }
                ReportExcelType.OMZET_PER_BULAN -> {
                    ExcelManager.importMonthlyOmzetFromUri(context, uri).mapCatching { list ->
                        val count = repository.importTransactionsBatch(list).getOrThrow()
                        "${Formatters.number(count)} rekap omzet bulanan berhasil di-impor!"
                    }
                }
                ReportExcelType.PRODUK_TERJUAL -> {
                    ExcelManager.importSoldProductsFromUri(context, uri, activeProducts).mapCatching { trx ->
                        repository.importTransactionsBatch(listOf(trx)).getOrThrow()
                        val itemCount = trx.parseItems().size
                        "${Formatters.number(itemCount)} data produk terjual berhasil di-impor!"
                    }
                }
                ReportExcelType.GUDANG -> {
                    ExcelManager.importProductsFromUri(context, uri).mapCatching { list ->
                        val (updated, inserted) = repository.importProductsAndWarehouseBatch(list, staffName).getOrThrow()
                        "Impor gudang sukses: ${Formatters.number(inserted)} produk baru, ${Formatters.number(updated)} produk diperbarui!"
                    }
                }
                ReportExcelType.RIWAYAT_STOK -> {
                    ExcelManager.importStockMovementsFromUri(context, uri, activeProducts).mapCatching { list ->
                        val count = repository.importStockMovementsBatch(list).getOrThrow()
                        "${Formatters.number(count)} riwayat stok berhasil di-impor!"
                    }
                }
                ReportExcelType.MASA_BERLAKU -> {
                    ExcelManager.importProductExpiryFromUri(context, uri, activeProducts).mapCatching { list ->
                        val count = repository.importProductExpiryBatch(list).getOrThrow()
                        "${Formatters.number(count)} tanggal kedaluwarsa produk berhasil di-impor!"
                    }
                }
                ReportExcelType.ARUS_KAS -> {
                    ExcelManager.importCashFlowsFromUri(context, uri).mapCatching { list ->
                        val count = repository.importCashFlowsBatch(list).getOrThrow()
                        "${Formatters.number(count)} catatan arus kas berhasil di-impor!"
                    }
                }
                ReportExcelType.RIWAYAT_TUTUP_KASIR -> {
                    ExcelManager.importShiftClosingsFromUri(context, uri).mapCatching { list ->
                        val count = repository.importShiftClosingsBatch(list).getOrThrow()
                        "${Formatters.number(count)} riwayat tutup kasir berhasil di-impor!"
                    }
                }
                ReportExcelType.LAPORAN_TOTAL -> {
                    ExcelManager.importFinancialTotalFromUri(context, uri).mapCatching { bundle ->
                        val (txCount, kasCount) = repository.importFinancialTotalBatch(bundle).getOrThrow()
                        "Impor Laporan Total sukses: ${Formatters.number(txCount)} penjualan & ${Formatters.number(kasCount)} arus kas!"
                    }
                }
            }

            coordinator._isBusy.value = false
            result.onSuccess { msg ->
                coordinator.logActivity("Laporan", "Impor ${reportType.title}", msg)
                coordinator.emitMessage(msg)
            }.onFailure { err ->
                coordinator.emitMessage("Gagal impor ${reportType.title}: ${err.message ?: "Format tidak sesuai template"}")
            }
        }
    }

    fun performTutupKasir(
        modalAwal: Long,
        kasFisik: Long,
        catatan: String = "",
        onDone: (ShiftClosingRecord) -> Unit = {}
    ) {
        scope.launch {
            coordinator._isBusy.value = true
            coordinator._busyMessage.value = "Menghitung & menyimpan Tutup Kasir..."
            val today = Formatters.todayDate()
            val cashierName = coordinator.currentUser.value?.nama ?: "Kasir"
            val todayPaid = coordinator.transactions.value.filter {
                it.tanggal == today && (it.status.equals("Selesai", true) || it.status.equals("Lunas", true))
            }
            var salesCash = 0L
            var salesNonCash = 0L
            todayPaid.forEach { trx ->
                val splits = trx.parseSplitPayments()
                if (splits.isNotEmpty()) {
                    splits.forEach { sp ->
                        if (sp.method.equals("Tunai", true)) salesCash += sp.amount else salesNonCash += sp.amount
                    }
                } else if (trx.metodeBayar.equals("Tunai", true)) {
                    salesCash += trx.totalHarga
                } else {
                    salesNonCash += trx.totalHarga
                }
            }
            val todayCash = coordinator.cashFlows.value.filter { it.tanggal == today }
            val cashInTunai = todayCash.filter {
                it.jenisTransaksi.equals("Masuk", true) && it.metode.equals("Tunai", true)
            }.sumOf { it.nominal }
            val cashOutTunai = todayCash.filter {
                it.jenisTransaksi.equals("Keluar", true) && it.metode.equals("Tunai", true)
            }.sumOf { it.nominal }

            val safeModal = modalAwal.coerceAtLeast(0L)
            val safeFisik = kasFisik.coerceAtLeast(0L)
            val kasSeharusnya = (safeModal + salesCash + cashInTunai - cashOutTunai).coerceAtLeast(0L)
            val selisih = safeFisik - kasSeharusnya

            val record = ShiftClosingRecord(
                id = Formatters.generateId("SHF"),
                tanggal = today,
                waktu = Formatters.currentTime(),
                kasir = cashierName,
                modalAwal = safeModal,
                penjualanTunai = salesCash,
                penjualanNonTunai = salesNonCash,
                kasMasukTunai = cashInTunai,
                kasKeluarTunai = cashOutTunai,
                kasSeharusnya = kasSeharusnya,
                kasFisik = safeFisik,
                selisih = selisih,
                totalTransaksi = todayPaid.size,
                catatan = catatan.trim(),
                createdAtMs = System.currentTimeMillis()
            )
            val res = repository.saveShiftClosing(record)
            coordinator._isBusy.value = false
            res.onSuccess {
                coordinator.logActivity(
                    category = "Keuangan",
                    actionTitle = "Tutup Kasir",
                    description = "Fisik ${Formatters.rupiah(safeFisik)} • Sistem ${Formatters.rupiah(kasSeharusnya)} • Selisih ${Formatters.rupiah(selisih)}"
                )
                coordinator.emitMessage("Laporan Tutup Kasir berhasil disimpan!")
                onDone(record)
            }.onFailure { err ->
                coordinator.emitMessage("Gagal menyimpan tutup kasir: ${PrivateApiClient.extractReadableError(err)}")
            }
        }
    }

    fun saveStoreSettings(settings: StoreSettings, onDone: () -> Unit = {}) {
        saveStoreProfileSettings(
            namaWarung = settings.namaWarung,
            alamat = settings.alamat,
            noTelepon = settings.noTelepon,
            catatanStruk = settings.catatanStruk,
            logoUrl = settings.logoUrl,
            onDone = onDone
        )
    }

    fun saveStoreProfileSettings(
        namaWarung: String,
        alamat: String,
        noTelepon: String,
        catatanStruk: String,
        logoUrl: String? = null,
        onDone: () -> Unit = {}
    ) {
        val rawPhone = noTelepon.trim()
        val norm628 = if (rawPhone.isNotBlank()) PhoneNormalizer.normalize628(rawPhone) else ""
        val phone08 = if (rawPhone.isNotBlank()) PhoneNormalizer.normalize08OrNull(rawPhone).orEmpty() else ""
        if (rawPhone.isNotBlank() && (norm628.isBlank() || phone08.isBlank())) {
            coordinator.emitMessage("Format nomor Telepon / WA toko tidak valid. Gunakan 08... atau 628... (10-14 digit).")
            return
        }
        scope.launch {
            val ownerAcc = coordinator.currentUser.value?.takeIf { it.isOwner }
                ?: coordinator.users.value.firstOrNull { it.isOwner }
            val activeOwnerId = ownerAcc?.id ?: "USR-OWNER"
            val oldBound = PhoneNormalizer.normalize628(ownerAcc?.activeDevicePhone.orEmpty())
                .ifBlank { PhoneNormalizer.normalize628(ownerAcc?.noTelepon.orEmpty()) }
                .ifBlank { PhoneNormalizer.normalize628(coordinator.storeSettings.value.noTelepon) }
            if (oldBound.isNotBlank() && norm628 != oldBound) {
                coordinator.emitMessage("Mengganti nomor HP terdaftar wajib verifikasi kode OTP dari email.")
                return@launch
            }
            if (norm628.isNotBlank() &&
                repository.isPhoneUsedByOtherAccount(
                    normalized628 = norm628,
                    excludeUserId = activeOwnerId,
                    excludeOwnerAccounts = true
                )
            ) {
                coordinator.emitMessage("Nomor HP sudah terdaftar pada akun lain.")
                return@launch
            }
            coordinator._isBusy.value = true
            coordinator._busyMessage.value = "Menyimpan profil toko..."
            val res = repository.saveStoreProfileSettings(
                namaWarung = namaWarung,
                alamat = alamat,
                noTelepon = if (phone08.isNotBlank()) phone08 else rawPhone,
                catatanStruk = catatanStruk,
                logoUrl = logoUrl
            )
            if (res.isSuccess && norm628.isNotBlank()) {
                val resolvedOwner = coordinator.users.value.firstOrNull { it.id == activeOwnerId || it.isOwner }
                if (resolvedOwner != null && PhoneNormalizer.normalize628(resolvedOwner.noTelepon) != norm628) {
                    repository.upsertUser(resolvedOwner.copy(noTelepon = norm628))
                }
            }
            coordinator._isBusy.value = false
            res.onSuccess {
                coordinator.emitMessage("Profil toko berhasil disimpan!")
                onDone()
            }.onFailure {
                coordinator.emitMessage("Gagal menyimpan profil toko: ${PrivateApiClient.extractReadableError(it)}")
            }
        }
    }

    fun savePrinterSettings(
        printerModul: String,
        printerTipe: String,
        kertasUkuran: String,
        tampilLogo: Boolean,
        tampilAlamat: Boolean,
        tampilTelp: Boolean,
        printerAddress: String,
        printerName: String,
        onDone: () -> Unit = {}
    ) {
        scope.launch {
            coordinator._isBusy.value = true
            coordinator._busyMessage.value = "Menyimpan pengaturan printer..."
            val res = repository.savePrinterSettings(
                printerModul = printerModul,
                printerTipe = printerTipe,
                kertasUkuran = kertasUkuran,
                tampilLogo = tampilLogo,
                tampilAlamat = tampilAlamat,
                tampilTelp = tampilTelp,
                printerAddress = printerAddress,
                printerName = printerName
            )
            coordinator._isBusy.value = false
            res.onSuccess {
                coordinator.emitMessage("Pengaturan printer berhasil disimpan!")
                onDone()
            }.onFailure {
                coordinator.emitMessage("Gagal menyimpan pengaturan printer: ${PrivateApiClient.extractReadableError(it)}")
            }
        }
    }

    fun saveStoreLogoUrl(logoUrl: String, onDone: () -> Unit = {}) {
        scope.launch {
            coordinator._isBusy.value = true
            coordinator._busyMessage.value = "Menyimpan logo toko..."
            val res = repository.saveStoreLogoOnly(logoUrl = logoUrl, tampilLogo = true)
            coordinator._isBusy.value = false
            res.onSuccess {
                coordinator.emitMessage("Logo toko berhasil diperbarui!")
                onDone()
            }.onFailure {
                coordinator.emitMessage("Gagal menyimpan logo toko: ${PrivateApiClient.extractReadableError(it)}")
            }
        }
    }

    fun saveLayananSettings(
        serviceEnabled: Boolean,
        serviceName: String,
        serviceType: String,
        serviceValue: Long,
        taxEnabled: Boolean,
        taxName: String,
        taxPercent: Double,
        onDone: () -> Unit = {}
    ) {
        val current = coordinator.storeSettings.value
        val updated = current.copy(
            serviceFeeEnabled = serviceEnabled,
            serviceFeeName = serviceName.trim().ifBlank { "Biaya Layanan" },
            serviceFeeType = if (serviceType.equals("PERCENT", ignoreCase = true)) "PERCENT" else "NOMINAL",
            serviceFeeValue = serviceValue.coerceAtLeast(0L),
            taxEnabled = taxEnabled,
            taxName = taxName.trim().ifBlank { "Pajak" },
            taxPercent = taxPercent.coerceIn(0.0, 100.0)
        )
        scope.launch {
            coordinator._isBusy.value = true
            coordinator._busyMessage.value = "Menyimpan pengaturan layanan & pajak..."
            val res = repository.saveStoreSettings(updated)
            coordinator._isBusy.value = false
            res.onSuccess {
                coordinator.logActivity("Layanan", "Pengaturan Layanan & Pajak", "Layanan=${updated.serviceFeeEnabled}, Pajak=${updated.taxEnabled} (${Formatters.percent(updated.taxPercent)})")
                coordinator.emitMessage("Pengaturan layanan & pajak tersimpan!")
                onDone()
            }.onFailure {
                coordinator.emitMessage("Gagal menyimpan layanan: ${PrivateApiClient.extractReadableError(it)}")
            }
        }
    }

    fun saveQuickAccessMenus(menuIds: List<String>, onDone: () -> Unit = {}) {
        if (menuIds.isEmpty()) {
            coordinator.emitMessage("Pilih minimal 1 menu akses cepat.")
            return
        }
        val normalized = DashboardQuickMenu.normalizeIds(menuIds)
        scope.launch {
            sessionPrefs.saveQuickAccessMenus(normalized)
            coordinator.logActivity("Pengaturan", "Atur Akses Cepat", "${Formatters.number(normalized.size)} menu dipilih")
            coordinator.emitMessage("Akses cepat dashboard (${Formatters.number(normalized.size)} menu) tersimpan!")
            onDone()
        }
    }

    fun pingServerNow() {
        scope.launch {
            coordinator._isBusy.value = true
            coordinator._busyMessage.value = "Menguji ping ke server hosting..."
            val res = SyncCoordinator.pingServerNow(context)
            coordinator._isBusy.value = false
            res.onSuccess { msg -> coordinator.emitMessage("Server Hosting OK: $msg") }
                .onFailure { err -> coordinator.emitMessage("Ping server gagal: ${PrivateApiClient.extractReadableError(err)}") }
        }
    }

    fun saveScannerSettings(settings: ScannerSettings) {
        scope.launch {
            sessionPrefs.saveScannerSettings(settings)
            coordinator.emitMessage("Pengaturan scanner tersimpan!")
        }
    }

    fun saveWhatsAppConfig(storeNumber: String, preferBusiness: Boolean) {
        scope.launch {
            sessionPrefs.saveWhatsAppConfig(storeNumber, preferBusiness)
            coordinator.emitMessage("Pengaturan WhatsApp berhasil disimpan!")
        }
    }

    fun testWhatsAppConnection(phone: String, preferBusiness: Boolean) {
        val storeName = coordinator.storeSettings.value.namaWarung.ifBlank { "Kasir KU" }
        val res = WhatsAppManager.openDirectWhatsAppChat(
            context = context,
            phone = phone,
            message = "Halo, ini adalah pesan tes koneksi WhatsApp dari aplikasi POS *$storeName* (Kasir KU).",
            preferBusiness = preferBusiness
        )
        res.onSuccess { coordinator.emitMessage(it) }
            .onFailure { coordinator.emitMessage("Tes WhatsApp gagal: ${it.message}") }
    }

    companion object {
        fun computeSummary(
            transactions: List<TransactionRecord>,
            cashFlows: List<CashFlowRecord>
        ): FinancialSummary {
            val completed = transactions.filter {
                it.status.equals("Selesai", ignoreCase = true) || it.status.equals("Lunas", ignoreCase = true)
            }
            val pemasukanPenjualan = completed.sumOf { it.totalHarga }
            var tunaiPenjualan = 0L
            var nonTunaiPenjualan = 0L
            completed.forEach { trx ->
                val splits = trx.parseSplitPayments()
                if (splits.isNotEmpty()) {
                    splits.forEach { sp ->
                        if (sp.method.equals("Tunai", ignoreCase = true)) {
                            tunaiPenjualan += sp.amount
                        } else {
                            nonTunaiPenjualan += sp.amount
                        }
                    }
                } else if (trx.metodeBayar.trim().startsWith("Tunai", ignoreCase = true)) {
                    tunaiPenjualan += trx.totalHarga
                } else {
                    nonTunaiPenjualan += trx.totalHarga
                }
            }

            val kasMasuk = cashFlows.filter { it.jenisTransaksi.equals("Masuk", ignoreCase = true) }
            val kasKeluar = cashFlows.filter { it.jenisTransaksi.equals("Keluar", ignoreCase = true) }

            val tunaiMasuk = kasMasuk.filter { it.metode.equals("Tunai", ignoreCase = true) }.sumOf { it.nominal }
            val nonTunaiMasuk = kasMasuk.filter { !it.metode.equals("Tunai", ignoreCase = true) }.sumOf { it.nominal }

            val tunaiKeluar = kasKeluar.filter { it.metode.equals("Tunai", ignoreCase = true) }.sumOf { it.nominal }
            val nonTunaiKeluar = kasKeluar.filter { !it.metode.equals("Tunai", ignoreCase = true) }.sumOf { it.nominal }

            val totalMasukLain = kasMasuk.sumOf { it.nominal }
            val totalKeluar = kasKeluar.sumOf { it.nominal }

            val saldoTunai = tunaiPenjualan + tunaiMasuk - tunaiKeluar
            val saldoNonTunai = nonTunaiPenjualan + nonTunaiMasuk - nonTunaiKeluar

            return FinancialSummary(
                totalSaldo = saldoTunai + saldoNonTunai,
                saldoTunai = saldoTunai,
                saldoNonTunai = saldoNonTunai,
                pemasukanPenjualan = pemasukanPenjualan,
                kasMasukLain = totalMasukLain,
                kasKeluar = totalKeluar,
                labaBersih = pemasukanPenjualan + totalMasukLain - totalKeluar,
                totalTransaksiSelesai = completed.size
            )
        }
    }
}
