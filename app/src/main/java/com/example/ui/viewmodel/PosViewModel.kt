package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import com.example.data.remote.PrivateApiClient
import com.example.domain.model.CartItem
import com.example.domain.model.LoyaltyCalculator
import com.example.domain.model.MemberTier
import com.example.domain.model.PaymentOrderMode
import com.example.domain.model.Product
import com.example.domain.model.ReturnResolutionMode
import com.example.domain.model.ReturnedLineItem
import com.example.domain.model.SalesReturnRecord
import com.example.domain.model.SplitBillCalculationInput
import com.example.domain.model.SplitBillCalculator
import com.example.domain.model.SplitPaymentMode
import com.example.domain.model.SplitPaymentPart
import com.example.domain.model.StoreSettings
import com.example.domain.model.TransactionRecord
import com.example.util.EscPosPrinterManager
import com.example.util.Formatters
import com.example.util.WhatsAppManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Domain ViewModel managing POS Cart, barcode add, Split Bill & Checkout,
 * Pending Orders settlement/merge, Sales Returns, ESC/POS printing, and WhatsApp receipts.
 */
class PosViewModel(
    private val coordinator: KasirUiCoordinator,
    private val rollViewModel: RollViewModel,
    private val scope: CoroutineScope = coordinator.scope
) : ViewModel() {

    private val context = coordinator.context
    private val repository = coordinator.repository

    private val _cart = MutableStateFlow<List<CartItem>>(emptyList())
    val cart: StateFlow<List<CartItem>> = _cart.asStateFlow()

    private val _lastCompletedTransaction = MutableStateFlow<TransactionRecord?>(null)
    val lastCompletedTransaction: StateFlow<TransactionRecord?> = _lastCompletedTransaction.asStateFlow()

    private var pendingDraftTrxId: String? = null

    fun clearSessionState() {
        clearCart()
        _lastCompletedTransaction.value = null
    }

    private fun resolveOrCreateDraftTrxId(): String {
        val existing = pendingDraftTrxId
        if (!existing.isNullOrBlank()) return existing
        val created = Formatters.generateId("TRX")
        pendingDraftTrxId = created
        return created
    }

    fun effectiveDiscountedPrice(product: Product): Long {
        val discount = coordinator.productDiscounts.value.firstOrNull { it.productId == product.id && it.active }
        return discount?.applyToPrice(product.hargaJual) ?: product.hargaJual
    }

    fun findProductByBarcode(code: String): Product? {
        val trimmed = code.trim()
        if (trimmed.isBlank()) return null
        return coordinator.products.value.firstOrNull {
            it.kodeBarcode.equals(trimmed, ignoreCase = true) || it.id.equals(trimmed, ignoreCase = true)
        }
    }

    fun addToCart(product: Product) = addToCartWithQty(product, qtyToAdd = 1)

    fun addToCartWithQty(product: Product, qtyToAdd: Int) {
        val safeAdd = qtyToAdd.coerceAtLeast(1)
        if (!product.isUnlimitedStock && product.stok <= 0) {
            coordinator.emitMessage("Stok ${product.namaProduk} habis!")
            return
        }
        val activeDiscount = coordinator.productDiscounts.value.firstOrNull { it.productId == product.id && it.active }
        val diskonUnit = activeDiscount?.computeDiscountPerUnit(product.hargaJual) ?: 0L
        val finalUnitPrice = (product.hargaJual - diskonUnit).coerceAtLeast(0L)

        val current = _cart.value.toMutableList()
        val idx = current.indexOfFirst { it.productId == product.id }
        if (idx >= 0) {
            val item = current[idx]
            val targetQty = item.qty + safeAdd
            if (!product.isUnlimitedStock && targetQty > product.stok) {
                coordinator.emitMessage("Stok ${product.namaProduk} hanya tersisa ${Formatters.number(product.stok)}.")
                return
            }
            current[idx] = item.copy(
                qty = targetQty,
                hargaJual = finalUnitPrice,
                hargaAsli = product.hargaJual,
                diskonPerUnit = diskonUnit
            )
        } else {
            if (!product.isUnlimitedStock && safeAdd > product.stok) {
                coordinator.emitMessage("Stok ${product.namaProduk} hanya tersisa ${Formatters.number(product.stok)}.")
                return
            }
            current.add(
                CartItem(
                    productId = product.id,
                    kodeBarcode = product.kodeBarcode,
                    namaProduk = product.namaProduk,
                    hargaJual = finalUnitPrice,
                    qty = safeAdd,
                    satuan = product.satuan,
                    fotoUrl = product.fotoUrl,
                    hargaAsli = product.hargaJual,
                    diskonPerUnit = diskonUnit
                )
            )
        }
        _cart.value = current
    }

    fun addToCartWithVariant(
        product: Product,
        qtyToAdd: Int,
        extraPricePerUnit: Long,
        variantSummary: String
    ) {
        val cleanSummary = variantSummary.trim()
        if (cleanSummary.isBlank() && extraPricePerUnit <= 0L) {
            addToCartWithQty(product, qtyToAdd)
            return
        }
        val safeAdd = qtyToAdd.coerceAtLeast(1)
        val safeExtra = extraPricePerUnit.coerceAtLeast(0L)
        if (!product.isUnlimitedStock && product.stok <= 0) {
            coordinator.emitMessage("Stok ${product.namaProduk} habis!")
            return
        }
        val activeDiscount = coordinator.productDiscounts.value.firstOrNull { it.productId == product.id && it.active }
        val diskonUnit = activeDiscount?.computeDiscountPerUnit(product.hargaJual) ?: 0L
        val baseFinalPrice = (product.hargaJual - diskonUnit).coerceAtLeast(0L)
        val finalUnitPrice = (baseFinalPrice + safeExtra).coerceAtLeast(0L)
        val variantKey = "${product.id}::VAR::${cleanSummary.hashCode()}"

        val current = _cart.value.toMutableList()
        val existingBaseQty = current
            .filter { it.productId.substringBefore("::VAR::") == product.id }
            .sumOf { it.qty }
        if (!product.isUnlimitedStock && existingBaseQty + safeAdd > product.stok) {
            coordinator.emitMessage("Stok ${product.namaProduk} hanya tersisa ${Formatters.number(product.stok)}.")
            return
        }
        val idx = current.indexOfFirst { it.productId == variantKey }
        if (idx >= 0) {
            val item = current[idx]
            current[idx] = item.copy(
                qty = item.qty + safeAdd,
                hargaJual = finalUnitPrice,
                hargaAsli = product.hargaJual + safeExtra,
                diskonPerUnit = diskonUnit,
                catatanKhusus = cleanSummary
            )
        } else {
            current.add(
                CartItem(
                    productId = variantKey,
                    kodeBarcode = product.kodeBarcode,
                    namaProduk = product.namaProduk,
                    hargaJual = finalUnitPrice,
                    qty = safeAdd,
                    satuan = product.satuan,
                    fotoUrl = product.fotoUrl,
                    hargaAsli = product.hargaJual + safeExtra,
                    diskonPerUnit = diskonUnit,
                    catatanKhusus = cleanSummary
                )
            )
        }
        _cart.value = current
    }

    fun incrementCartItem(productId: String) {
        val baseId = productId.substringBefore("::VAR::")
        val product = coordinator.products.value.firstOrNull { it.id == baseId }
        val current = _cart.value.toMutableList()
        val idx = current.indexOfFirst { it.productId == productId }
        if (idx >= 0) {
            val item = current[idx]
            val isUnlimited = product?.isUnlimitedStock == true
            val maxStock = if (isUnlimited) Int.MAX_VALUE else (product?.stok ?: Int.MAX_VALUE)
            val totalQtySameBase = current
                .filter { it.productId.substringBefore("::VAR::") == baseId }
                .sumOf { it.qty }
            if (!isUnlimited && totalQtySameBase >= maxStock) {
                coordinator.emitMessage("Stok maksimal tercapai (${Formatters.number(maxStock)}).")
                return
            }
            current[idx] = item.copy(qty = item.qty + 1)
            _cart.value = current
        }
    }

    fun decrementCartItem(productId: String) {
        val current = _cart.value.toMutableList()
        val idx = current.indexOfFirst { it.productId == productId }
        if (idx >= 0) {
            val item = current[idx]
            if (item.qty <= 1) {
                current.removeAt(idx)
            } else {
                current[idx] = item.copy(qty = item.qty - 1)
            }
            _cart.value = current
        }
    }

    fun removeCartItem(productId: String) {
        _cart.value = _cart.value.filterNot { it.productId == productId }
    }

    fun addCustomProductToCart(
        name: String,
        price: Long,
        qty: Int = 1,
        unit: String = "",
        subMenu: String = "",
        detailNote: String = ""
    ) {
        val cleanName = name.trim()
        if (cleanName.isBlank()) {
            coordinator.emitMessage("Nama produk custom wajib diisi.")
            return
        }
        if (price < 0L) {
            coordinator.emitMessage("Harga produk custom tidak boleh kurang dari Rp 0.")
            return
        }
        val safeQty = qty.coerceAtLeast(1)
        val safeUnit = unit.trim()
        val cleanSub = subMenu.trim()
        val cleanDetail = detailNote.trim()
        val combinedNote = when {
            cleanSub.isNotBlank() && !cleanSub.equals("Umum", ignoreCase = true) && cleanDetail.isNotBlank() ->
                "[$cleanSub] $cleanDetail"
            cleanSub.isNotBlank() && !cleanSub.equals("Umum", ignoreCase = true) ->
                "[$cleanSub]"
            cleanDetail.isNotBlank() -> cleanDetail
            else -> "Produk Custom"
        }
        val customId = Formatters.generateId("CUSTOM")
        val current = _cart.value.toMutableList()
        current.add(
            CartItem(
                productId = customId,
                kodeBarcode = "CUSTOM",
                namaProduk = cleanName,
                hargaJual = price,
                qty = safeQty,
                satuan = safeUnit,
                fotoUrl = "",
                hargaAsli = price,
                diskonPerUnit = 0L,
                catatanKhusus = combinedNote
            )
        )
        _cart.value = current
        scope.launch {
            repository.recordCustomItemHistory(cleanName, safeUnit, price)
        }
        coordinator.emitMessage("Produk custom '$cleanName' ditambahkan ke keranjang.")
    }

    fun updateCartItem(
        productId: String,
        name: String,
        price: Long,
        qty: Int,
        unit: String
    ) {
        val cleanName = name.trim()
        if (cleanName.isBlank()) {
            coordinator.emitMessage("Nama produk tidak boleh kosong.")
            return
        }
        if (qty <= 0) {
            removeCartItem(productId)
            return
        }
        if (price < 0L) {
            coordinator.emitMessage("Harga produk tidak boleh negatif.")
            return
        }
        val cleanUnit = unit.trim()
        val current = _cart.value.toMutableList()
        val idx = current.indexOfFirst { it.productId == productId }
        if (idx >= 0) {
            val prev = current[idx]
            current[idx] = prev.copy(
                namaProduk = cleanName,
                hargaJual = price,
                hargaAsli = price,
                diskonPerUnit = 0L,
                qty = qty,
                satuan = cleanUnit
            )
            _cart.value = current
            coordinator.emitMessage("Item '$cleanName' diperbarui.")
        }
    }

    fun clearCart() {
        pendingDraftTrxId = null
        _cart.value = emptyList()
    }

    fun scanBarcodeAddToCart(code: String): Product? {
        val trimmed = code.trim()
        val match = coordinator.products.value.firstOrNull {
            it.kodeBarcode.equals(trimmed, ignoreCase = true) || it.id.equals(trimmed, ignoreCase = true)
        }
        if (match != null) {
            addToCart(match)
            coordinator.emitMessage("Ditambahkan: ${match.namaProduk}")
        } else {
            coordinator.emitMessage("Produk dengan kode '$trimmed' tidak ditemukan.")
        }
        return match
    }

    private fun normalizeAndValidateSplits(
        splitPayments: List<SplitPaymentPart>,
        total: Long
    ): Result<List<SplitPaymentPart>> {
        if (splitPayments.size < 2) {
            return Result.failure(IllegalArgumentException("Minimal 2 orang untuk bayar terpisah dalam 1 struk."))
        }
        val cleaned = splitPayments.mapIndexed { idx, part ->
            val method = if (part.method.equals("Non-Tunai", ignoreCase = true)) "Non-Tunai" else "Tunai"
            val computedAmount = if (part.items.isNotEmpty()) {
                part.items.sumOf { it.subtotal }
            } else {
                part.amount.coerceAtLeast(0L)
            }
            val paid = if (method == "Non-Tunai" && part.paid < computedAmount) computedAmount else part.paid
            SplitPaymentPart(
                payerName = part.payerName.trim().ifBlank { "Pemesan ${idx + 1}" },
                method = method,
                amount = computedAmount,
                paid = paid.coerceAtLeast(0L),
                change = (paid - computedAmount).coerceAtLeast(0L),
                note = part.note.trim(),
                items = part.items
            )
        }
        if (cleaned.any { it.amount <= 0L }) {
            return Result.failure(IllegalArgumentException("Setiap orang harus memiliki minimal 1 barang dengan nominal > Rp 0."))
        }
        val allocated = cleaned.sumOf { it.amount }
        if (allocated != total) {
            return Result.failure(
                IllegalArgumentException(
                    "Total pembagian barang (${Formatters.rupiah(allocated)}) harus sama dengan total keranjang (${Formatters.rupiah(total)})."
                )
            )
        }
        val underpaid = cleaned.firstOrNull { it.paid < it.amount }
        if (underpaid != null) {
            return Result.failure(
                IllegalArgumentException("Uang pembayaran ${underpaid.payerName} kurang dari tagihannya (${Formatters.rupiah(underpaid.amount)}).")
            )
        }
        return Result.success(cleaned)
    }

    fun checkoutRevampedSplitBill(
        input: SplitBillCalculationInput,
        customerName: String,
        customerPhone: String,
        customerNote: String = "",
        onSuccess: (TransactionRecord) -> Unit
    ) {
        if (coordinator._isBusy.value) return
        scope.launch {
            val liveStockMap = coordinator.products.value.associate { it.id to it.stok }
            val calcResult = SplitBillCalculator.calculate(
                input = input.copy(productStockById = liveStockMap),
                validatePayment = true
            )
            if (calcResult.isFailure) {
                coordinator.emitMessage(calcResult.exceptionOrNull()?.message ?: "Data bayar terpisah tidak valid.")
                return@launch
            }
            val calc = calcResult.getOrThrow()

            coordinator._isBusy.value = true
            coordinator._busyMessage.value = "Menyimpan transaksi bayar terpisah (1 struk)..."
            val (cashierName, cashierRole) = coordinator.resolveActiveCashierNameAndRole()
            val metodeBayarLabel = if (calc.paymentMode == SplitPaymentMode.SINGLE) {
                input.singlePaymentMethod.ifBlank { "Tunai" }
            } else {
                val distinctMethods = calc.splitPaymentParts.map { it.method }.distinct()
                if (distinctMethods.size == 1) distinctMethods.first() else "Split (${Formatters.number(calc.allocations.size)} Org)"
            }
            val totalDiscount = (calc.productDiscountTotal + calc.orderDiscount).coerceAtLeast(0L)

            val matchedCustomer = coordinator.customers.value.firstOrNull { c ->
                (customerPhone.isNotBlank() && c.noTelepon.equals(customerPhone.trim(), ignoreCase = true)) ||
                    (customerName.isNotBlank() && c.nama.equals(customerName.trim(), ignoreCase = true))
            }
            val lCfg = coordinator.loyaltyConfig.value
            val tier = if (matchedCustomer != null) {
                LoyaltyCalculator.resolveMemberTier(matchedCustomer.totalBelanja, matchedCustomer.tierOverride, lCfg)
            } else MemberTier.REGULER
            val earnedPts = if (lCfg.enabled && (matchedCustomer != null || customerName.isNotBlank())) {
                LoyaltyCalculator.computeEarnedPoints(calc.grandTotal, tier, lCfg)
            } else 0

            val trxId = resolveOrCreateDraftTrxId()
            coordinator._busyMessage.value = "Memverifikasi Rol Transaksi..."
            if (rollViewModel.tryConsumeRollBeforeCompletion(trxId, "Penjualan Split #${trxId.takeLast(8)}") == null) {
                return@launch
            }
            coordinator._busyMessage.value = "Menyimpan transaksi bayar terpisah (1 struk)..."
            val trx = TransactionRecord(
                idTransaksi = trxId,
                tanggal = Formatters.todayDate(),
                waktu = Formatters.currentTime(),
                kasir = cashierName,
                metodePesanan = "Bayar Terpisah (1 Struk)",
                metodeBayar = metodeBayarLabel,
                totalHarga = calc.grandTotal,
                bayar = calc.totalPaid,
                kembalian = calc.totalChange,
                status = "Selesai",
                customerId = matchedCustomer?.id,
                detailItemJson = TransactionRecord.encodeDetailJson(
                    items = calc.consolidatedCartItems,
                    customerName = customerName,
                    customerPhone = customerPhone,
                    splitPayments = calc.splitPaymentParts,
                    totalDiscountOverride = totalDiscount,
                    splitPaymentMode = calc.paymentMode.code,
                    splitOrderDiscount = calc.orderDiscount,
                    splitServiceFee = calc.serviceFee,
                    splitTaxAmount = calc.taxAmount,
                    splitTaxPercent = calc.taxPercent,
                    splitServiceLabel = coordinator.storeSettings.value.serviceFeeName.ifBlank { "Biaya Layanan" },
                    splitTaxLabel = coordinator.storeSettings.value.taxName.ifBlank { "Pajak" },
                    customerNote = customerNote,
                    memberTierName = if (matchedCustomer != null && lCfg.enabled) tier.label else "",
                    pointsEarned = earnedPts,
                    kasirRole = cashierRole
                )
            )
            val res = repository.saveTransaction(
                transaction = trx,
                deductStock = true,
                saveNewCustomer = false,
                pointsEarned = earnedPts
            )
            coordinator._isBusy.value = false
            res.onSuccess {
                clearCart()
                _lastCompletedTransaction.value = trx
                coordinator.logActivity(
                    category = "Transaksi",
                    actionTitle = "Bayar Terpisah (1 Struk)",
                    description = "${Formatters.number(calc.allocations.size)} pemesan (${calc.paymentMode.label}) • Total ${Formatters.rupiah(trx.totalHarga)}"
                )
                onSuccess(trx)
            }.onFailure {
                coordinator.emitMessage("Gagal menyimpan transaksi: ${PrivateApiClient.extractReadableError(it)}")
            }
        }
    }

    fun checkoutItemSplitOrder(
        customerName: String,
        customerPhone: String,
        splitParts: List<SplitPaymentPart>,
        onSuccess: (TransactionRecord) -> Unit
    ) {
        val items = _cart.value
        if (items.isEmpty()) {
            coordinator.emitMessage("Keranjang masih kosong.")
            return
        }
        scope.launch {
            val total = items.sumOf { it.subtotal }
            val cartQtyById = items.groupBy { it.productId }.mapValues { (_, list) -> list.sumOf { it.qty } }
            val allocatedQtyById = splitParts.flatMap { it.items }
                .groupBy { it.productId }
                .mapValues { (_, list) -> list.sumOf { it.qty } }
            val mismatch = cartQtyById.any { (pid, qty) -> (allocatedQtyById[pid] ?: 0) != qty } ||
                allocatedQtyById.keys.any { it !in cartQtyById }
            if (mismatch) {
                coordinator.emitMessage("Semua barang di keranjang harus dibagi habis ke setiap pembeli.")
                return@launch
            }

            val validated = normalizeAndValidateSplits(splitParts, total)
            if (validated.isFailure) {
                coordinator.emitMessage(validated.exceptionOrNull()?.message ?: "Data bayar terpisah tidak valid.")
                return@launch
            }
            val cleanSplits = validated.getOrThrow()

            coordinator._isBusy.value = true
            coordinator._busyMessage.value = "Menyimpan transaksi bayar terpisah..."
            val (cashierName, cashierRole) = coordinator.resolveActiveCashierNameAndRole()
            val totalPaid = cleanSplits.sumOf { it.paid }
            val totalChange = cleanSplits.sumOf { it.change }

            val trxId = resolveOrCreateDraftTrxId()
            coordinator._busyMessage.value = "Memverifikasi Rol Transaksi..."
            if (rollViewModel.tryConsumeRollBeforeCompletion(trxId, "Penjualan Split #${trxId.takeLast(8)}") == null) {
                return@launch
            }
            coordinator._busyMessage.value = "Menyimpan transaksi bayar terpisah..."
            val trx = TransactionRecord(
                idTransaksi = trxId,
                tanggal = Formatters.todayDate(),
                waktu = Formatters.currentTime(),
                kasir = cashierName,
                metodePesanan = "Bayar Terpisah (1 Struk)",
                metodeBayar = "Split (${Formatters.number(cleanSplits.size)} Org)",
                totalHarga = total,
                bayar = totalPaid,
                kembalian = totalChange,
                status = "Selesai",
                detailItemJson = TransactionRecord.encodeDetailJson(
                    items = items,
                    customerName = customerName,
                    customerPhone = customerPhone,
                    splitPayments = cleanSplits,
                    kasirRole = cashierRole
                )
            )
            val res = repository.saveTransaction(
                transaction = trx,
                deductStock = true,
                saveNewCustomer = false
            )
            coordinator._isBusy.value = false
            res.onSuccess {
                clearCart()
                _lastCompletedTransaction.value = trx
                coordinator.logActivity(
                    category = "Transaksi",
                    actionTitle = "Bayar Terpisah (1 Struk)",
                    description = "${Formatters.number(cleanSplits.size)} orang • Total ${Formatters.rupiah(trx.totalHarga)}"
                )
                onSuccess(trx)
            }.onFailure {
                coordinator.emitMessage("Gagal menyimpan transaksi: ${PrivateApiClient.extractReadableError(it)}")
            }
        }
    }

    fun checkoutOrder(
        mode: PaymentOrderMode,
        paymentMethod: String,
        paidAmount: Long,
        customerName: String,
        customerPhone: String = "",
        customerNote: String = "",
        saveNewCustomer: Boolean = false,
        mergeOrderIds: Set<String>,
        splitPayments: List<SplitPaymentPart> = emptyList(),
        specialPriceLabel: String = "",
        customCartItems: List<CartItem>? = null,
        specialSettlementStatus: String = "Selesai",
        voucherCode: String = "",
        useMemberTierDiscount: Boolean = true,
        pointsToRedeem: Int = 0,
        useCreditBalance: Boolean = false,
        dpAmount: Long = 0L,
        autoSettleFullDp: Boolean = false,
        onSuccess: (TransactionRecord) -> Unit
    ) {
        val items = (customCartItems ?: _cart.value)
        if (items.isEmpty() && mode != PaymentOrderMode.GABUNGKAN_PESANAN) {
            coordinator.emitMessage("Keranjang masih kosong.")
            return
        }

        scope.launch {
            coordinator._isBusy.value = true
            coordinator._busyMessage.value = "Menyimpan transaksi..."
            val (cashierName, cashierRole) = coordinator.resolveActiveCashierNameAndRole()
            val lCfg = coordinator.loyaltyConfig.value
            val cleanCustName = customerName.trim()
            val cleanCustPhone = customerPhone.trim()
            val matchedCustomer = coordinator.customers.value.firstOrNull { c ->
                (cleanCustPhone.isNotBlank() && c.noTelepon.equals(cleanCustPhone, ignoreCase = true)) ||
                    (cleanCustName.isNotBlank() && c.nama.equals(cleanCustName, ignoreCase = true))
            }
            val memberTier = if (matchedCustomer != null) {
                LoyaltyCalculator.resolveMemberTier(matchedCustomer.totalBelanja, matchedCustomer.tierOverride, lCfg)
            } else {
                MemberTier.REGULER
            }

            if (mode == PaymentOrderMode.GABUNGKAN_PESANAN) {
                if (mergeOrderIds.isEmpty()) {
                    coordinator._isBusy.value = false
                    coordinator.emitMessage("Pilih minimal 1 pesanan yang ingin digabungkan.")
                    return@launch
                }
                val selectedOrders = coordinator.transactions.value.filter { it.idTransaksi in mergeOrderIds }
                val combinedMap = linkedMapOf<String, CartItem>()
                (selectedOrders.flatMap { it.parseItems() } + items).forEach { ci ->
                    val prev = combinedMap[ci.productId]
                    combinedMap[ci.productId] = if (prev == null) ci else prev.copy(qty = prev.qty + ci.qty)
                }
                val combinedItems = combinedMap.values.toList()
                val rawSubtotal = combinedItems.sumOf { it.subtotal }
                val adj = coordinator.storeSettings.value.computeOrderAdjustments(rawSubtotal)
                val total = adj.grandTotal
                val labelCustomer = customerName.ifBlank {
                    selectedOrders.mapNotNull { it.parseCustomerName().takeIf(String::isNotBlank) }
                        .distinct().joinToString(" + ").ifBlank { "Pesanan Gabungan" }
                }
                val mergedId = Formatters.generateId("TRX")
                val mergedTrx = TransactionRecord(
                    idTransaksi = mergedId,
                    tanggal = Formatters.todayDate(),
                    waktu = Formatters.currentTime(),
                    kasir = cashierName,
                    metodePesanan = mode.label,
                    metodeBayar = "-",
                    totalHarga = total,
                    bayar = 0L,
                    kembalian = 0L,
                    status = "Pending",
                    detailItemJson = TransactionRecord.encodeDetailJson(
                        items = combinedItems,
                        customerName = labelCustomer,
                        customerPhone = customerPhone,
                        splitServiceFee = adj.serviceFee,
                        splitTaxAmount = adj.taxAmount,
                        splitTaxPercent = adj.taxPercent,
                        splitServiceLabel = adj.serviceLabel,
                        splitTaxLabel = adj.taxLabel,
                        customerNote = customerNote,
                        kasirRole = cashierRole
                    )
                )
                val updatedOld = selectedOrders.map { it.copy(status = "Digabung") }
                repository.updateTransactionsBatch(updatedOld)
                val res = repository.saveTransaction(
                    transaction = mergedTrx,
                    deductStock = items.isNotEmpty(),
                    saveNewCustomer = saveNewCustomer
                )
                coordinator._isBusy.value = false
                res.onSuccess {
                    clearCart()
                    _lastCompletedTransaction.value = mergedTrx
                    coordinator.logActivity("Pesanan", "Gabung Pesanan", "Gabung ${Formatters.number(selectedOrders.size)} pesanan • Total ${Formatters.rupiah(total)}")
                    onSuccess(mergedTrx)
                }.onFailure {
                    coordinator.emitMessage("Gagal menyimpan: ${PrivateApiClient.extractReadableError(it)}")
                }
                return@launch
            }

            val rawSubtotal = items.sumOf { it.subtotal }
            val memberTierDiscount = if (
                mode != PaymentOrderMode.HARGA_KHUSUS &&
                lCfg.enabled &&
                matchedCustomer != null &&
                useMemberTierDiscount
            ) {
                LoyaltyCalculator.computeMemberTierDiscount(rawSubtotal, memberTier, lCfg)
            } else 0L
            val afterTier = (rawSubtotal - memberTierDiscount).coerceAtLeast(0L)

            val normalizedVoucherCode = voucherCode.trim().uppercase()
            var appliedVoucherCode = ""
            var voucherDiscount = 0L
            if (normalizedVoucherCode.isNotBlank() && mode != PaymentOrderMode.HARGA_KHUSUS) {
                val matchedVoucher = coordinator.promoVouchers.value.firstOrNull {
                    it.normalizedCode == normalizedVoucherCode
                }
                if (matchedVoucher == null) {
                    coordinator._isBusy.value = false
                    coordinator.emitMessage("Kode voucher '$normalizedVoucherCode' tidak ditemukan.")
                    return@launch
                }
                val vRes = LoyaltyCalculator.validateAndComputeVoucher(
                    voucher = matchedVoucher,
                    subtotal = afterTier,
                    customerTier = memberTier,
                    todayIso = Formatters.todayDate()
                )
                if (!vRes.valid) {
                    coordinator._isBusy.value = false
                    coordinator.emitMessage(vRes.errorMessage)
                    return@launch
                }
                appliedVoucherCode = matchedVoucher.normalizedCode
                voucherDiscount = vRes.discountAmount
            }
            val afterVoucher = (afterTier - voucherDiscount).coerceAtLeast(0L)

            val (actualPointsRedeemed, pointsDiscount) = if (
                matchedCustomer != null && pointsToRedeem > 0 && mode != PaymentOrderMode.HARGA_KHUSUS
            ) {
                LoyaltyCalculator.computePointRedemption(
                    requestedPoints = pointsToRedeem,
                    availablePoints = matchedCustomer.loyaltyPoints,
                    maxDiscountableRp = afterVoucher,
                    config = lCfg
                )
            } else {
                0 to 0L
            }

            val netSubtotalAfterPromos = (afterVoucher - pointsDiscount).coerceAtLeast(0L)
            val adj = coordinator.storeSettings.value.computeOrderAdjustments(netSubtotalAfterPromos)
            val creditUsed = if (
                useCreditBalance &&
                matchedCustomer != null &&
                matchedCustomer.creditBalance > 0L &&
                (mode == PaymentOrderMode.BAYAR_LANGSUNG ||
                    (mode == PaymentOrderMode.HARGA_KHUSUS && specialSettlementStatus.equals("Selesai", ignoreCase = true)))
            ) {
                minOf(matchedCustomer.creditBalance, adj.grandTotal)
            } else 0L

            val total = (adj.grandTotal - creditUsed).coerceAtLeast(0L)
            var cleanSplits: List<SplitPaymentPart> = emptyList()
            val (status, bayarVal, kembalianVal, methodVal) = when (mode) {
                PaymentOrderMode.BAYAR_LANGSUNG -> {
                    if (splitPayments.isNotEmpty()) {
                        val validated = normalizeAndValidateSplits(splitPayments, total)
                        if (validated.isFailure) {
                            coordinator._isBusy.value = false
                            coordinator.emitMessage(validated.exceptionOrNull()?.message ?: "Data bayar terpisah tidak valid.")
                            return@launch
                        }
                        cleanSplits = validated.getOrThrow()
                        val totalPaid = cleanSplits.sumOf { it.paid }
                        val totalChange = cleanSplits.sumOf { it.change }
                        Quad("Selesai", totalPaid, totalChange, "Split (${Formatters.number(cleanSplits.size)} Org)")
                    } else {
                        val paid = if (paymentMethod == "Non-Tunai" && paidAmount < total) total else paidAmount
                        if (paid < total) {
                            coordinator._isBusy.value = false
                            coordinator.emitMessage("Nominal pembayaran kurang dari total belanja.")
                            return@launch
                        }
                        Quad("Selesai", paid, (paid - total).coerceAtLeast(0L), if (total == 0L && creditUsed > 0L) "Saldo Kredit" else paymentMethod)
                    }
                }
                PaymentOrderMode.HARGA_KHUSUS -> {
                    when {
                        specialSettlementStatus.equals("Hutang", ignoreCase = true) -> Quad("Hutang", 0L, 0L, "-")
                        specialSettlementStatus.equals("Pending", ignoreCase = true) -> Quad("Pending", 0L, 0L, "-")
                        else -> {
                            val paid = if (paymentMethod == "Non-Tunai" && paidAmount < total) total else paidAmount
                            if (paid < total) {
                                coordinator._isBusy.value = false
                                coordinator.emitMessage("Nominal pembayaran kurang dari total harga khusus.")
                                return@launch
                            }
                            Quad("Selesai", paid, (paid - total).coerceAtLeast(0L), paymentMethod)
                        }
                    }
                }
                PaymentOrderMode.HUTANG -> Quad("Hutang", 0L, 0L, "-")
                PaymentOrderMode.BUAT_PESANAN -> {
                    val cleanDp = dpAmount.coerceAtLeast(0L)
                    if (cleanDp >= total && autoSettleFullDp) {
                        val dpMethod = if (paymentMethod == "Non-Tunai") "Non-Tunai" else paymentMethod.ifBlank { "Tunai" }
                        Quad("Selesai", cleanDp, (cleanDp - total).coerceAtLeast(0L), dpMethod)
                    } else {
                        val cappedDp = cleanDp.coerceIn(0L, total)
                        val dpMethod = if (cappedDp > 0L) paymentMethod.ifBlank { "Tunai" } else "-"
                        Quad("Pending", cappedDp, 0L, dpMethod)
                    }
                }
                PaymentOrderMode.GABUNGKAN_PESANAN -> Quad("Pending", 0L, 0L, "-")
            }

            val pointsEarned = if (
                lCfg.enabled &&
                status == "Selesai" &&
                (matchedCustomer != null || (saveNewCustomer && (cleanCustName.isNotBlank() || cleanCustPhone.isNotBlank())))
            ) {
                LoyaltyCalculator.computeEarnedPoints(total, memberTier, lCfg)
            } else 0

            val metodeLabel = if (mode == PaymentOrderMode.HARGA_KHUSUS) {
                if (specialPriceLabel.isNotBlank()) "Harga Khusus (${specialPriceLabel.trim()})" else "Harga Khusus"
            } else {
                mode.label
            }
            val trxId = resolveOrCreateDraftTrxId()
            if (status == "Selesai") {
                coordinator._busyMessage.value = "Memverifikasi Rol Transaksi..."
                if (rollViewModel.tryConsumeRollBeforeCompletion(trxId, "Penjualan #${trxId.takeLast(8)}") == null) {
                    return@launch
                }
                coordinator._busyMessage.value = "Menyimpan transaksi..."
            }
            val trx = TransactionRecord(
                idTransaksi = trxId,
                tanggal = Formatters.todayDate(),
                waktu = Formatters.currentTime(),
                kasir = cashierName,
                metodePesanan = metodeLabel,
                metodeBayar = methodVal,
                totalHarga = total,
                bayar = bayarVal,
                kembalian = kembalianVal,
                status = status,
                customerId = matchedCustomer?.id,
                detailItemJson = TransactionRecord.encodeDetailJson(
                    items = items,
                    customerName = customerName,
                    customerPhone = customerPhone,
                    splitPayments = cleanSplits,
                    specialPriceLabel = if (mode == PaymentOrderMode.HARGA_KHUSUS) {
                        specialPriceLabel.ifBlank { "Khusus" }
                    } else "",
                    splitServiceFee = adj.serviceFee,
                    splitTaxAmount = adj.taxAmount,
                    splitTaxPercent = adj.taxPercent,
                    splitServiceLabel = adj.serviceLabel,
                    splitTaxLabel = adj.taxLabel,
                    customerNote = customerNote,
                    voucherCode = appliedVoucherCode,
                    voucherDiscount = voucherDiscount,
                    memberTierName = if (matchedCustomer != null && lCfg.enabled) memberTier.label else "",
                    memberTierDiscount = memberTierDiscount,
                    pointsEarned = pointsEarned,
                    pointsRedeemed = actualPointsRedeemed,
                    pointsDiscount = pointsDiscount,
                    creditUsed = creditUsed,
                    kasirRole = cashierRole
                )
            )
            val res = repository.saveTransaction(
                transaction = trx,
                deductStock = true,
                saveNewCustomer = saveNewCustomer,
                appliedVoucherCode = appliedVoucherCode,
                pointsEarned = pointsEarned,
                pointsRedeemed = actualPointsRedeemed,
                creditUsed = creditUsed
            )
            coordinator._isBusy.value = false
            res.onSuccess {
                clearCart()
                _lastCompletedTransaction.value = trx
                val ptsNote = if (pointsEarned > 0) " • +${Formatters.number(pointsEarned)} poin" else ""
                coordinator.logActivity(
                    category = if (status == "Selesai") "Transaksi" else "Pesanan",
                    actionTitle = "$metodeLabel ($status)",
                    description = "ID ${trx.idTransaksi.takeLast(6)} • Total ${Formatters.rupiah(trx.totalHarga)}$ptsNote"
                )
                onSuccess(trx)
            }.onFailure {
                coordinator.emitMessage("Gagal menyimpan transaksi: ${PrivateApiClient.extractReadableError(it)}")
            }
        }
    }

    fun updatePendingOrder(
        updated: TransactionRecord,
        onDone: () -> Unit = {}
    ) {
        scope.launch {
            coordinator._isBusy.value = true
            coordinator._busyMessage.value = "Memperbarui pesanan..."
            val res = repository.updateTransactionsBatch(listOf(updated))
            coordinator._isBusy.value = false
            res.onSuccess {
                coordinator.logActivity("Pesanan", "Ubah Pesanan", "${updated.idTransaksi.takeLast(6)} • Total ${Formatters.rupiah(updated.totalHarga)}")
                coordinator.emitMessage("Data pesanan '${updated.idTransaksi}' diperbarui!")
                onDone()
            }.onFailure { err ->
                coordinator.emitMessage("Gagal memperbarui pesanan: ${PrivateApiClient.extractReadableError(err)}")
            }
        }
    }

    fun deletePendingOrders(
        transactionIds: Set<String>,
        onDone: () -> Unit = {}
    ) {
        if (transactionIds.isEmpty()) {
            coordinator.emitMessage("Pilih minimal 1 pesanan untuk dihapus.")
            return
        }
        scope.launch {
            coordinator._isBusy.value = true
            coordinator._busyMessage.value = "Menghapus ${Formatters.number(transactionIds.size)} pesanan..."
            val res = repository.deleteTransactionsBatch(transactionIds)
            coordinator._isBusy.value = false
            res.onSuccess {
                coordinator.logActivity("Pesanan", "Hapus Pesanan", "Menghapus ${Formatters.number(transactionIds.size)} pesanan")
                coordinator.emitMessage("${Formatters.number(transactionIds.size)} pesanan berhasil dihapus!")
                onDone()
            }.onFailure { err ->
                coordinator.emitMessage("Gagal menghapus pesanan: ${PrivateApiClient.extractReadableError(err)}")
            }
        }
    }

    fun settlePendingOrder(
        order: TransactionRecord,
        paymentMethod: String,
        paidAmount: Long,
        splitPayments: List<SplitPaymentPart> = emptyList(),
        onSuccess: (TransactionRecord) -> Unit
    ) {
        scope.launch {
            val total = order.totalHarga
            val priorDp = order.bayar.coerceIn(0L, total)
            val remainingDue = (total - priorDp).coerceAtLeast(0L)
            val splitMeta = order.parseSplitOrderMeta()
            val settled = if (splitPayments.isNotEmpty()) {
                val validated = normalizeAndValidateSplits(splitPayments, remainingDue)
                if (validated.isFailure) {
                    coordinator.emitMessage(validated.exceptionOrNull()?.message ?: "Data bayar terpisah tidak valid.")
                    return@launch
                }
                val cleanSplits = validated.getOrThrow()
                val addPaid = cleanSplits.sumOf { it.paid }
                val totalChange = cleanSplits.sumOf { it.change }
                val totalPaid = priorDp + addPaid
                order.copy(
                    metodeBayar = "Split (${Formatters.number(cleanSplits.size)} Org)",
                    bayar = totalPaid,
                    kembalian = totalChange,
                    status = "Selesai",
                    detailItemJson = TransactionRecord.encodeDetailJson(
                        items = order.parseItems(),
                        customerName = order.parseCustomerName(),
                        customerPhone = order.parseCustomerPhone(),
                        splitPayments = cleanSplits,
                        specialPriceLabel = order.parseSpecialPriceLabel(),
                        splitPaymentMode = splitMeta.paymentMode,
                        splitOrderDiscount = splitMeta.orderDiscount,
                        splitServiceFee = splitMeta.serviceFee,
                        splitTaxAmount = splitMeta.taxAmount,
                        splitTaxPercent = splitMeta.taxPercent,
                        splitServiceLabel = splitMeta.serviceLabel,
                        splitTaxLabel = splitMeta.taxLabel,
                        customerNote = order.parseCustomerNote(),
                        voucherCode = order.parseVoucherCode(),
                        voucherDiscount = order.parseVoucherDiscount(),
                        memberTierName = order.parseMemberTierName(),
                        memberTierDiscount = order.parseMemberTierDiscount(),
                        pointsEarned = order.parsePointsEarned(),
                        pointsRedeemed = order.parsePointsRedeemed(),
                        pointsDiscount = order.parsePointsDiscount(),
                        creditUsed = order.parseCreditUsed(),
                        kasirRole = order.parseKasirRole().ifBlank { coordinator.resolveActiveCashierNameAndRole().second }
                    )
                )
            } else {
                val addPay = if (paymentMethod == "Non-Tunai" && paidAmount < remainingDue) remainingDue else paidAmount
                if (addPay < remainingDue) {
                    coordinator.emitMessage("Nominal pembayaran kurang dari sisa tagihan pesanan.")
                    return@launch
                }
                val totalPaid = priorDp + addPay
                order.copy(
                    metodeBayar = paymentMethod,
                    bayar = totalPaid,
                    kembalian = (totalPaid - total).coerceAtLeast(0L),
                    status = "Selesai"
                )
            }
            coordinator._isBusy.value = true
            coordinator._busyMessage.value = "Memverifikasi Rol Transaksi..."
            if (rollViewModel.tryConsumeRollBeforeCompletion(order.idTransaksi, "Pelunasan #${order.idTransaksi.takeLast(8)}") == null) {
                return@launch
            }
            coordinator._busyMessage.value = "Menyelesaikan pembayaran pesanan..."
            val res = repository.updateTransactionsBatch(listOf(settled))
            coordinator._isBusy.value = false
            res.onSuccess {
                _lastCompletedTransaction.value = settled
                coordinator.logActivity("Pesanan", "Pelunasan Pesanan", "${order.idTransaksi.takeLast(6)} • ${settled.metodeBayar} ${Formatters.rupiah(total)}")
                coordinator.emitMessage("Pesanan ${order.idTransaksi} lunas!")
                onSuccess(settled)
            }.onFailure {
                coordinator.emitMessage("Gagal melunasi pesanan: ${PrivateApiClient.extractReadableError(it)}")
            }
        }
    }

    fun mergePendingOrdersOnly(orderIds: Set<String>) {
        if (orderIds.size < 2) {
            coordinator.emitMessage("Pilih minimal 2 pesanan untuk digabungkan.")
            return
        }
        scope.launch {
            coordinator._isBusy.value = true
            coordinator._busyMessage.value = "Menggabungkan pesanan..."
            val selected = coordinator.transactions.value.filter { it.idTransaksi in orderIds }
            val combinedMap = linkedMapOf<String, CartItem>()
            selected.flatMap { it.parseItems() }.forEach { ci ->
                val prev = combinedMap[ci.productId]
                combinedMap[ci.productId] = if (prev == null) ci else prev.copy(qty = prev.qty + ci.qty)
            }
            val items = combinedMap.values.toList()
            val total = items.sumOf { it.subtotal }
            val names = selected.mapNotNull { it.parseCustomerName().takeIf(String::isNotBlank) }
                .distinct().joinToString(" + ").ifBlank { "Gabungan Pesanan" }
            val (cashierName, cashierRole) = coordinator.resolveActiveCashierNameAndRole()
            val merged = TransactionRecord(
                idTransaksi = Formatters.generateId("TRX"),
                tanggal = Formatters.todayDate(),
                waktu = Formatters.currentTime(),
                kasir = cashierName,
                metodePesanan = "Gabungkan Pesanan",
                metodeBayar = "-",
                totalHarga = total,
                bayar = 0L,
                kembalian = 0L,
                status = "Pending",
                detailItemJson = TransactionRecord.encodeDetailJson(
                    items = items,
                    customerName = names,
                    kasirRole = cashierRole
                )
            )
            val oldUpdated = selected.map { it.copy(status = "Digabung") }
            val res = repository.updateTransactionsBatch(oldUpdated + merged)
            coordinator._isBusy.value = false
            res.onSuccess {
                coordinator.logActivity("Pesanan", "Gabung Pesanan", "Menggabungkan ${Formatters.number(selected.size)} pesanan • Total ${Formatters.rupiah(total)}")
                coordinator.emitMessage("${Formatters.number(selected.size)} pesanan berhasil digabungkan!")
            }.onFailure {
                coordinator.emitMessage("Gagal menggabungkan pesanan: ${PrivateApiClient.extractReadableError(it)}")
            }
        }
    }

    fun submitSalesReturn(
        transactionId: String,
        returnedItems: List<ReturnedLineItem>,
        resolutionMode: ReturnResolutionMode,
        paymentMethod: String,
        exchangeItems: List<CartItem> = emptyList(),
        exchangeDifferenceSettlement: String = "Tunai",
        alasan: String,
        catatan: String,
        onSuccess: (SalesReturnRecord) -> Unit
    ) {
        if (coordinator._isBusy.value) return
        scope.launch {
            coordinator._isBusy.value = true
            coordinator._busyMessage.value = "Memproses retur & pemulihan stok gudang..."
            val petugas = coordinator.currentUser.value?.nama ?: "Kasir"
            val res = repository.processSalesReturn(
                transactionId = transactionId,
                returnedItems = returnedItems,
                resolutionMode = resolutionMode,
                paymentMethod = paymentMethod,
                exchangeItems = exchangeItems,
                exchangeDifferenceSettlement = exchangeDifferenceSettlement,
                alasan = alasan,
                catatan = catatan,
                petugas = petugas
            )
            coordinator._isBusy.value = false
            res.onSuccess { record ->
                coordinator.logActivity(
                    category = "Retur",
                    actionTitle = "Retur ${record.modeEnum().shortLabel}",
                    description = "${record.id} (${record.transactionId.takeLast(6)}) • Nilai ${Formatters.rupiah(record.totalReturnValue)} • Stok pulih ${Formatters.number(record.stockRestoredCount)} unit"
                )
                coordinator.emitMessage("Retur ${record.id} berhasil diproses (${Formatters.number(record.stockRestoredCount)} unit stok dipulihkan)!")
                onSuccess(record)
            }.onFailure { err ->
                coordinator.emitMessage(err.message ?: "Gagal memproses retur penjualan.")
            }
        }
    }

    fun testPrint(settings: StoreSettings) {
        scope.launch {
            coordinator._isBusy.value = true
            coordinator._busyMessage.value = "Mengirim tes cetak ke printer..."
            val res = EscPosPrinterManager.testPrint(context, settings)
            coordinator._isBusy.value = false
            res.onSuccess { coordinator.emitMessage(it) }
                .onFailure { coordinator.emitMessage("Tes Print gagal: ${it.message}") }
        }
    }

    fun printTransactionReceipt(transaction: TransactionRecord) {
        scope.launch {
            coordinator._isBusy.value = true
            coordinator._busyMessage.value = "Mencetak struk..."
            val res = EscPosPrinterManager.printReceipt(context, transaction, coordinator.storeSettings.value)
            coordinator._isBusy.value = false
            res.onSuccess { coordinator.emitMessage(it) }
                .onFailure { coordinator.emitMessage("Gagal cetak struk: ${it.message}") }
        }
    }

    fun printBarcodeLabels(
        products: List<Product>,
        isQrCode: Boolean,
        onDone: () -> Unit = {}
    ) {
        if (products.isEmpty()) {
            coordinator.emitMessage("Pilih minimal 1 produk untuk dicetak labelnya.")
            return
        }
        scope.launch {
            coordinator._isBusy.value = true
            coordinator._busyMessage.value = "Mencetak ${Formatters.number(products.size)} sticker label thermal..."
            val res = EscPosPrinterManager.printBarcodeLabels(context, products, isQrCode, coordinator.storeSettings.value)
            coordinator._isBusy.value = false
            res.onSuccess {
                coordinator.emitMessage(it)
                onDone()
            }.onFailure {
                coordinator.emitMessage("Gagal cetak label thermal: ${it.message}")
            }
        }
    }

    fun sendReceiptViaWhatsApp(
        transaction: TransactionRecord,
        customerPhone: String,
        asImage: Boolean
    ) {
        val settings = coordinator.storeSettings.value
        if (!asImage) {
            val res = WhatsAppManager.sendReceiptText(
                context,
                transaction,
                settings,
                customerPhone,
                settings.waPreferBusiness
            )
            res.onSuccess { coordinator.emitMessage(it) }
                .onFailure { coordinator.emitMessage("Gagal membuka WhatsApp: ${it.message}") }
            return
        }
        scope.launch {
            coordinator._isBusy.value = true
            coordinator._busyMessage.value = "Menyiapkan gambar struk..."
            val intentRes = withContext(Dispatchers.IO) {
                runCatching {
                    WhatsAppManager.buildReceiptImageIntent(
                        context = context,
                        transaction = transaction,
                        settings = settings,
                        customerPhone = customerPhone,
                        preferBusiness = settings.waPreferBusiness
                    )
                }
            }
            coordinator._isBusy.value = false
            intentRes.onSuccess { intent ->
                runCatching {
                    context.startActivity(intent)
                    coordinator.emitMessage("Mengirim gambar struk ke WhatsApp...")
                }.onFailure { err ->
                    coordinator.emitMessage("Gagal membuka WhatsApp: ${err.message}")
                }
            }.onFailure { err ->
                coordinator.emitMessage("Gagal membuat gambar struk: ${err.message}")
            }
        }
    }
}
