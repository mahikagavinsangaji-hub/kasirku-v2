package com.example.ui.viewmodel

import android.net.Uri
import androidx.lifecycle.ViewModel
import com.example.data.remote.KasirRepository
import com.example.data.remote.OpnameDraftEntry
import com.example.data.remote.PrivateApiClient
import com.example.domain.model.Customer
import com.example.domain.model.LoyaltyConfig
import com.example.domain.model.Product
import com.example.domain.model.ProductDiscount
import com.example.domain.model.PromoVoucher
import com.example.domain.model.Supplier
import com.example.domain.model.WarehouseSummary
import com.example.util.ExcelManager
import com.example.util.Formatters
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * Domain ViewModel handling Product catalog, Excel/CSV import, Image uploads,
 * Warehouse inventory (Suppliers, Inbound/Outbound, Stock Opname),
 * Product Discounts, Customers, and Loyalty/Vouchers.
 */
class InventoryViewModel(
    private val coordinator: KasirUiCoordinator,
    private val scope: CoroutineScope = coordinator.scope
) : ViewModel() {

    private val context = coordinator.context
    private val repository = coordinator.repository

    val products: StateFlow<List<Product>> = coordinator.products
    val customers: StateFlow<List<Customer>> = coordinator.customers
    val warehouseSummary: StateFlow<WarehouseSummary> = products
        .map { KasirRepository.computeWarehouseSummary(it) }
        .stateIn(scope, SharingStarted.Eagerly, WarehouseSummary())

    fun saveProduct(
        existingId: String?,
        kodeBarcode: String,
        namaProduk: String,
        kategori: String,
        hargaBeli: Long,
        hargaJual: Long,
        stok: Int,
        satuan: String,
        fotoUrl: String,
        expiredDate: String = "",
        onSavedProductId: ((String) -> Unit)? = null,
        onDone: () -> Unit
    ) {
        if (namaProduk.isBlank()) {
            coordinator.emitMessage("Nama produk wajib diisi.")
            return
        }
        scope.launch {
            coordinator._isBusy.value = true
            coordinator._busyMessage.value = "Menyimpan produk lokal..."
            val product = Product(
                id = existingId ?: Formatters.generateId("PRD"),
                kodeBarcode = kodeBarcode.ifBlank { Formatters.generateBarcodeNumber() },
                namaProduk = namaProduk.trim(),
                kategori = kategori.ifBlank { "Umum" }.trim(),
                hargaBeli = hargaBeli,
                hargaJual = hargaJual,
                stok = stok,
                satuan = satuan.ifBlank { "pcs" }.trim(),
                fotoUrl = fotoUrl.trim(),
                expiredDate = expiredDate.trim()
            )
            val res = repository.upsertProduct(product)
            coordinator._isBusy.value = false
            res.onSuccess {
                onSavedProductId?.invoke(product.id)
                coordinator.logActivity(
                    category = "Produk",
                    actionTitle = if (existingId == null) "Tambah Produk" else "Ubah Produk",
                    description = "${product.namaProduk} • Jual ${Formatters.rupiah(product.hargaJual)}"
                )
                coordinator.emitMessage("Produk '${product.namaProduk}' tersimpan!")
                onDone()
            }.onFailure {
                coordinator.emitMessage("Gagal menyimpan produk: ${PrivateApiClient.extractReadableError(it)}")
            }
        }
    }

    fun saveProductsBatch(newProducts: List<Product>, onDone: () -> Unit) {
        if (newProducts.isEmpty()) {
            coordinator.emitMessage("Pilih minimal 1 produk.")
            return
        }
        scope.launch {
            coordinator._isBusy.value = true
            coordinator._busyMessage.value = "Menyimpan ${Formatters.number(newProducts.size)} produk ke database..."
            val res = repository.insertProductsBatch(newProducts)
            coordinator._isBusy.value = false
            res.onSuccess {
                coordinator.logActivity("Produk", "Import / Batch Produk", "${Formatters.number(newProducts.size)} produk ditambahkan")
                coordinator.emitMessage("${Formatters.number(newProducts.size)} produk berhasil ditambahkan!")
                onDone()
            }.onFailure {
                coordinator.emitMessage("Gagal menyimpan produk: ${PrivateApiClient.extractReadableError(it)}")
            }
        }
    }

    fun deleteProduct(product: Product) {
        scope.launch {
            coordinator._isBusy.value = true
            coordinator._busyMessage.value = "Menghapus produk..."
            val res = repository.deleteProduct(product.id)
            coordinator._isBusy.value = false
            res.onSuccess {
                coordinator.logActivity("Produk", "Hapus Produk", product.namaProduk)
                coordinator.emitMessage("Produk '${product.namaProduk}' dihapus.")
            }.onFailure {
                coordinator.emitMessage("Gagal menghapus produk: ${PrivateApiClient.extractReadableError(it)}")
            }
        }
    }

    fun deleteProductsBatch(productIds: Set<String>, onDone: () -> Unit = {}) {
        if (productIds.isEmpty()) {
            coordinator.emitMessage("Pilih minimal 1 produk untuk dihapus.")
            return
        }
        scope.launch {
            coordinator._isBusy.value = true
            coordinator._busyMessage.value = "Menghapus ${Formatters.number(productIds.size)} produk..."
            val res = repository.deleteProductsBatch(productIds)
            coordinator._isBusy.value = false
            res.onSuccess {
                coordinator.logActivity("Produk", "Hapus Banyak Produk", "${Formatters.number(productIds.size)} produk dihapus")
                coordinator.emitMessage("${Formatters.number(productIds.size)} produk berhasil dihapus!")
                onDone()
            }.onFailure {
                coordinator.emitMessage("Gagal menghapus produk: ${PrivateApiClient.extractReadableError(it)}")
            }
        }
    }

    fun importProductsFromExcelUri(uri: Uri) {
        scope.launch {
            coordinator._isBusy.value = true
            coordinator._busyMessage.value = "Membaca file Excel / CSV..."
            val parsed = ExcelManager.importProductsFromUri(context, uri)
            parsed.onSuccess { imported ->
                coordinator._busyMessage.value = "Menyimpan ${Formatters.number(imported.size)} produk ke database lokal..."
                val res = repository.insertProductsBatch(imported)
                coordinator._isBusy.value = false
                res.onSuccess {
                    coordinator.logActivity("Produk", "Import Excel/CSV", "${Formatters.number(imported.size)} produk di-import")
                    coordinator.emitMessage("${Formatters.number(imported.size)} produk berhasil di-import!")
                }.onFailure {
                    coordinator.emitMessage("Gagal sinkron import: ${PrivateApiClient.extractReadableError(it)}")
                }
            }.onFailure { err ->
                coordinator._isBusy.value = false
                coordinator.emitMessage("Gagal import file: ${err.message}")
            }
        }
    }

    fun uploadImage(uri: Uri, prefix: String, onUploaded: (String) -> Unit) {
        scope.launch {
            coordinator._isBusy.value = true
            coordinator._busyMessage.value = "Mengunggah gambar..."
            val res = repository.uploadProductImage(uri, prefix)
            coordinator._isBusy.value = false
            res.onSuccess { url ->
                coordinator.emitMessage("Foto berhasil diunggah!")
                onUploaded(url)
            }.onFailure { err ->
                coordinator.emitMessage("Gagal unggah foto: ${PrivateApiClient.extractReadableError(err)}")
            }
        }
    }

    fun saveProductDiscount(
        product: Product,
        discountType: String,
        discountValue: Long,
        active: Boolean = true,
        onDone: () -> Unit = {}
    ) {
        if (discountValue <= 0L) {
            coordinator.emitMessage("Nilai diskon harus lebih dari 0.")
            return
        }
        val safeVal = if (discountType == ProductDiscount.TYPE_PERCENT) {
            discountValue.coerceIn(1L, 100L)
        } else {
            discountValue.coerceIn(1L, product.hargaJual.coerceAtLeast(1L))
        }
        scope.launch {
            val discount = ProductDiscount(
                productId = product.id,
                productName = product.namaProduk,
                discountType = discountType,
                discountValue = safeVal,
                active = active,
                updatedAtMs = System.currentTimeMillis()
            )
            val res = repository.upsertProductDiscount(discount)
            res.onSuccess {
                coordinator.logActivity(
                    category = "Diskon",
                    actionTitle = "Atur Diskon Produk",
                    description = "${product.namaProduk} (${if (discountType == ProductDiscount.TYPE_PERCENT) "${Formatters.number(safeVal)}%" else Formatters.rupiah(safeVal)})"
                )
                coordinator.emitMessage("Diskon '${product.namaProduk}' tersimpan!")
                onDone()
            }.onFailure { err ->
                coordinator.emitMessage("Gagal menyimpan diskon: ${PrivateApiClient.extractReadableError(err)}")
            }
        }
    }

    fun toggleProductDiscount(discount: ProductDiscount, active: Boolean) {
        scope.launch {
            repository.upsertProductDiscount(
                discount.copy(active = active, updatedAtMs = System.currentTimeMillis())
            ).onSuccess {
                coordinator.emitMessage(if (active) "Diskon '${discount.productName}' diaktifkan." else "Diskon '${discount.productName}' dinonaktifkan.")
            }
        }
    }

    fun deleteProductDiscount(discount: ProductDiscount) {
        scope.launch {
            repository.deleteProductDiscount(discount.productId).onSuccess {
                coordinator.logActivity("Diskon", "Hapus Diskon Produk", discount.productName)
                coordinator.emitMessage("Diskon '${discount.productName}' dihapus.")
            }
        }
    }

    fun saveSupplier(
        existingId: String?,
        nama: String,
        kontak: String,
        noTelepon: String,
        alamat: String,
        kategoriPasokan: String,
        catatan: String,
        onDone: () -> Unit = {}
    ) {
        if (nama.isBlank()) {
            coordinator.emitMessage("Nama supplier wajib diisi.")
            return
        }
        scope.launch {
            coordinator._isBusy.value = true
            coordinator._busyMessage.value = "Menyimpan data supplier..."
            val supplier = Supplier(
                id = existingId ?: Formatters.generateId("SUP"),
                nama = nama.trim(),
                kontak = kontak.trim(),
                noTelepon = noTelepon.trim(),
                alamat = alamat.trim(),
                kategoriPasokan = kategoriPasokan.trim(),
                catatan = catatan.trim(),
                updatedAtMs = System.currentTimeMillis()
            )
            val res = repository.upsertSupplier(supplier)
            coordinator._isBusy.value = false
            res.onSuccess {
                coordinator.emitMessage("Supplier '${supplier.nama}' tersimpan!")
                onDone()
            }.onFailure { err ->
                coordinator.emitMessage("Gagal menyimpan supplier: ${PrivateApiClient.extractReadableError(err)}")
            }
        }
    }

    fun deleteSupplier(supplier: Supplier) {
        scope.launch {
            coordinator._isBusy.value = true
            coordinator._busyMessage.value = "Menghapus supplier..."
            val res = repository.deleteSupplier(supplier.id)
            coordinator._isBusy.value = false
            res.onSuccess { coordinator.emitMessage("Supplier '${supplier.nama}' dihapus.") }
                .onFailure { coordinator.emitMessage("Gagal menghapus supplier: ${PrivateApiClient.extractReadableError(it)}") }
        }
    }

    fun submitStockInbound(
        product: Product,
        qtyMasuk: Int,
        hargaBeliBaru: Long?,
        supplier: Supplier?,
        noReferensi: String,
        catatan: String,
        catatKasKeluar: Boolean,
        metodeKas: String = "Tunai",
        onDone: () -> Unit = {}
    ) {
        if (qtyMasuk <= 0) {
            coordinator.emitMessage("Jumlah barang masuk harus lebih dari 0.")
            return
        }
        scope.launch {
            coordinator._isBusy.value = true
            coordinator._busyMessage.value = "Mencatat barang masuk gudang..."
            val res = repository.recordStockInbound(
                product = product,
                qtyMasuk = qtyMasuk,
                hargaBeliBaru = hargaBeliBaru,
                supplier = supplier,
                noReferensi = noReferensi,
                catatan = catatan,
                petugas = coordinator.currentUser.value?.nama?.ifBlank {
                    coordinator.currentUser.value?.username ?: "Pengguna"
                } ?: "Pengguna",
                catatKasKeluar = catatKasKeluar,
                metodeKas = metodeKas
            )
            coordinator._isBusy.value = false
            res.onSuccess {
                coordinator.logActivity("Gudang", "Stok Masuk", "${product.namaProduk} +${Formatters.number(qtyMasuk)} ${product.satuan}")
                coordinator.emitMessage("Stok '${product.namaProduk}' bertambah +${Formatters.number(qtyMasuk)} ${product.satuan}!")
                onDone()
            }.onFailure { err ->
                coordinator.emitMessage("Gagal mencatat barang masuk: ${PrivateApiClient.extractReadableError(err)}")
            }
        }
    }

    fun submitStockOutbound(
        product: Product,
        qtyKeluar: Int,
        alasan: String,
        catatan: String,
        onDone: () -> Unit = {}
    ) {
        if (qtyKeluar <= 0) {
            coordinator.emitMessage("Jumlah stok keluar harus lebih dari 0.")
            return
        }
        scope.launch {
            coordinator._isBusy.value = true
            coordinator._busyMessage.value = "Mencatat stok keluar gudang..."
            val res = repository.recordStockOutbound(
                product = product,
                qtyKeluar = qtyKeluar,
                alasan = alasan,
                catatan = catatan,
                petugas = coordinator.currentUser.value?.nama?.ifBlank {
                    coordinator.currentUser.value?.username ?: "Pengguna"
                } ?: "Pengguna"
            )
            coordinator._isBusy.value = false
            res.onSuccess {
                coordinator.logActivity("Gudang", "Stok Keluar", "${product.namaProduk} -${Formatters.number(qtyKeluar)} ${product.satuan} ($alasan)")
                coordinator.emitMessage("Stok '${product.namaProduk}' dikurangi ${Formatters.number(qtyKeluar)} ${product.satuan} ($alasan).")
                onDone()
            }.onFailure { err ->
                coordinator.emitMessage("Gagal mencatat stok keluar: ${PrivateApiClient.extractReadableError(err)}")
            }
        }
    }

    fun submitStockOpname(
        entries: List<OpnameDraftEntry>,
        catatanUmum: String,
        onDone: () -> Unit = {}
    ) {
        if (entries.isEmpty()) {
            coordinator.emitMessage("Isi minimal 1 produk untuk Stock Opname.")
            return
        }
        scope.launch {
            coordinator._isBusy.value = true
            coordinator._busyMessage.value = "Menyimpan hasil Stock Opname..."
            val res = repository.applyStockOpname(
                entries = entries,
                catatanUmum = catatanUmum,
                petugas = coordinator.currentUser.value?.nama?.ifBlank {
                    coordinator.currentUser.value?.username ?: "Pengguna"
                } ?: "Pengguna"
            )
            coordinator._isBusy.value = false
            res.onSuccess { adjusted ->
                coordinator.logActivity("Gudang", "Stock Opname", "${Formatters.number(adjusted)} SKU disesuaikan")
                coordinator.emitMessage("Stock Opname tersimpan! ${Formatters.number(adjusted)} SKU disesuaikan.")
                onDone()
            }.onFailure { err ->
                coordinator.emitMessage("Gagal menyimpan opname: ${PrivateApiClient.extractReadableError(err)}")
            }
        }
    }

    fun adjustProductStockInline(
        product: Product,
        newStock: Int,
        reason: String,
        onDone: () -> Unit = {}
    ) {
        val cleanReason = reason.trim()
        if (cleanReason.isBlank()) {
            coordinator.emitMessage("Alasan perubahan stok wajib diisi.")
            return
        }
        if (newStock < 0) {
            coordinator.emitMessage("Stok tidak boleh negatif.")
            return
        }
        val oldStock = product.stok
        if (newStock == oldStock) {
            coordinator.emitMessage("Nilai stok tidak berubah.")
            return
        }
        scope.launch {
            coordinator._isBusy.value = true
            coordinator._busyMessage.value = "Menyimpan penyesuaian stok..."
            val petugas = coordinator.currentUser.value?.nama?.ifBlank {
                coordinator.currentUser.value?.username ?: "Pengguna"
            } ?: "Pengguna"
            val entry = OpnameDraftEntry(
                product = product,
                stokFisik = newStock,
                catatan = "Edit Stok Kritis: $cleanReason"
            )
            val res = repository.applyStockOpname(
                entries = listOf(entry),
                catatanUmum = "Edit Stok Kritis • ${product.namaProduk}: $oldStock -> $newStock ($cleanReason)",
                petugas = petugas
            )
            coordinator._isBusy.value = false
            res.onSuccess {
                coordinator.logActivity(
                    "Gudang",
                    "Edit Stok Kritis",
                    "${product.namaProduk}: ${Formatters.number(oldStock)} -> ${Formatters.number(newStock)} ${product.satuan} ($cleanReason)"
                )
                coordinator.emitMessage(
                    "Stok '${product.namaProduk}' diperbarui menjadi ${Formatters.number(newStock)} ${product.satuan}."
                )
                onDone()
            }.onFailure { err ->
                coordinator.emitMessage("Gagal memperbarui stok: ${PrivateApiClient.extractReadableError(err)}")
            }
        }
    }

    fun saveCustomer(
        existingId: String?,
        nama: String,
        noTelepon: String,
        alamat: String = "",
        catatan: String = "",
        totalHutang: Long = 0L,
        onDone: () -> Unit = {}
    ) {
        val cleanName = nama.trim()
        val cleanPhone = noTelepon.trim()
        if (cleanName.isBlank()) {
            coordinator.emitMessage("Nama pelanggan wajib diisi.")
            return
        }
        val duplicate = customers.value.firstOrNull { c ->
            c.id != existingId && (
                c.nama.equals(cleanName, ignoreCase = true) ||
                    (cleanPhone.isNotBlank() && c.noTelepon.equals(cleanPhone, ignoreCase = true))
                )
        }
        if (duplicate != null) {
            coordinator.emitMessage("Pelanggan '${duplicate.nama}' sudah terdaftar. Gunakan Edit untuk memperbarui.")
            return
        }
        scope.launch {
            coordinator._isBusy.value = true
            coordinator._busyMessage.value = "Menyimpan data pelanggan..."
            val existing = existingId?.let { id -> customers.value.firstOrNull { it.id == id } }
            val customer = Customer(
                id = existingId ?: Formatters.generateId("CST"),
                nama = cleanName,
                noTelepon = cleanPhone,
                alamat = alamat.trim(),
                catatan = catatan.trim(),
                totalTransaksi = existing?.totalTransaksi ?: 0,
                totalBelanja = existing?.totalBelanja ?: 0L,
                totalHutang = totalHutang
            )
            val res = repository.upsertCustomer(customer)
            coordinator._isBusy.value = false
            res.onSuccess {
                coordinator.logActivity("Pelanggan", if (existingId == null) "Tambah Pelanggan" else "Ubah Pelanggan", customer.nama)
                coordinator.emitMessage("Pelanggan '${customer.nama}' tersimpan!")
                onDone()
            }.onFailure {
                coordinator.emitMessage("Gagal menyimpan pelanggan: ${PrivateApiClient.extractReadableError(it)}")
            }
        }
    }

    fun deleteCustomer(customer: Customer) {
        scope.launch {
            coordinator._isBusy.value = true
            coordinator._busyMessage.value = "Menghapus data pelanggan..."
            val res = repository.deleteCustomer(customer.id)
            coordinator._isBusy.value = false
            res.onSuccess {
                coordinator.logActivity("Pelanggan", "Hapus Pelanggan", customer.nama)
                coordinator.emitMessage("Pelanggan '${customer.nama}' dihapus.")
            }.onFailure {
                coordinator.emitMessage("Gagal menghapus pelanggan: ${PrivateApiClient.extractReadableError(it)}")
            }
        }
    }

    fun deleteCustomersBatch(customerIds: Set<String>, onDone: () -> Unit = {}) {
        if (customerIds.isEmpty()) {
            coordinator.emitMessage("Pilih minimal 1 pelanggan untuk dihapus.")
            return
        }
        scope.launch {
            coordinator._isBusy.value = true
            coordinator._busyMessage.value = "Menghapus ${Formatters.number(customerIds.size)} pelanggan..."
            val res = repository.deleteCustomersBatch(customerIds)
            coordinator._isBusy.value = false
            res.onSuccess {
                coordinator.logActivity("Pelanggan", "Hapus Pelanggan", "${Formatters.number(customerIds.size)} pelanggan dihapus")
                coordinator.emitMessage("${Formatters.number(customerIds.size)} pelanggan berhasil dihapus!")
                onDone()
            }.onFailure {
                coordinator.emitMessage("Gagal menghapus pelanggan: ${PrivateApiClient.extractReadableError(it)}")
            }
        }
    }

    fun saveLoyaltyConfig(config: LoyaltyConfig, onDone: () -> Unit = {}) {
        scope.launch {
            repository.saveLoyaltyConfig(config).onSuccess {
                coordinator.logActivity(
                    category = "Loyalty",
                    actionTitle = "Simpan Aturan Loyalty",
                    description = "Rate ${Formatters.rupiah(config.earnStepRp)} = ${Formatters.number(config.pointsPerStep)} poin • 1 poin = ${Formatters.rupiah(config.redeemValuePerPointRp)}"
                )
                coordinator.emitMessage("Pengaturan Poin & Tingkatan Member tersimpan!")
                onDone()
            }.onFailure {
                coordinator.emitMessage("Gagal menyimpan pengaturan loyalty: ${it.message}")
            }
        }
    }

    fun savePromoVoucher(voucher: PromoVoucher, onDone: () -> Unit = {}) {
        scope.launch {
            repository.upsertPromoVoucher(voucher).onSuccess {
                val valueSummary = if (voucher.discountType == PromoVoucher.TYPE_PERCENT) {
                    "${Formatters.number(voucher.discountValue)}%"
                } else {
                    Formatters.rupiah(voucher.discountValue)
                }
                coordinator.logActivity(
                    category = "Promo",
                    actionTitle = "Simpan Voucher ${voucher.normalizedCode}",
                    description = "${voucher.name} ($valueSummary)"
                )
                coordinator.emitMessage("Voucher '${voucher.normalizedCode}' berhasil disimpan!")
                onDone()
            }.onFailure {
                coordinator.emitMessage(it.message ?: "Gagal menyimpan voucher.")
            }
        }
    }

    fun togglePromoVoucher(voucher: PromoVoucher) {
        scope.launch {
            val toggled = voucher.copy(active = !voucher.active, updatedAtMs = System.currentTimeMillis())
            repository.upsertPromoVoucher(toggled).onSuccess {
                coordinator.emitMessage("Voucher ${toggled.normalizedCode} ${if (toggled.active) "diaktifkan" else "dinonaktifkan"}.")
            }.onFailure {
                coordinator.emitMessage(it.message ?: "Gagal mengubah status voucher.")
            }
        }
    }

    fun deletePromoVoucher(voucher: PromoVoucher) {
        scope.launch {
            repository.deletePromoVoucher(voucher.id).onSuccess {
                coordinator.logActivity("Promo", "Hapus Voucher", "Hapus voucher ${voucher.normalizedCode}")
                coordinator.emitMessage("Voucher '${voucher.normalizedCode}' dihapus.")
            }.onFailure {
                coordinator.emitMessage("Gagal menghapus voucher: ${it.message}")
            }
        }
    }

    fun adjustCustomerLoyalty(
        customerId: String,
        pointsDelta: Int,
        creditDelta: Long,
        tierOverride: String? = null,
        reason: String = "Penyesuaian manual",
        onDone: () -> Unit = {}
    ) {
        scope.launch {
            repository.adjustCustomerLoyalty(customerId, pointsDelta, creditDelta, tierOverride).onSuccess { updated ->
                coordinator.logActivity(
                    category = "Loyalty",
                    actionTitle = "Penyesuaian Pelanggan",
                    description = "${updated.nama}: poin=${Formatters.number(updated.loyaltyPoints)}, saldo=${Formatters.rupiah(updated.creditBalance)} ($reason)"
                )
                coordinator.emitMessage("Data loyalty '${updated.nama}' diperbarui!")
                onDone()
            }.onFailure {
                coordinator.emitMessage(it.message ?: "Gagal memperbarui loyalty pelanggan.")
            }
        }
    }
}
