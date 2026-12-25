package com.example.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import org.json.JSONArray

data class QueueOrderLineItem(
    val productId: String,
    val name: String,
    val variantName: String,
    val qty: Int,
    val unitPrice: Long,
    val lineTotal: Long,
    val note: String
)

@Entity(
    tableName = "queue_orders",
    indices = [
        Index(value = ["queueDate", "queueSeq"]),
        Index(value = ["orderStatus"]),
        Index(value = ["updatedAtMs"])
    ]
)
data class QueueOrderEntity(
    @PrimaryKey val id: String,
    val queueDate: String,
    val queueSeq: Int = 0,
    val queueCode: String = "",
    val source: String = "POS_CASHIER", // QR_MEJA | WEB_SELF_ORDER | RESERVATION | POS_CASHIER
    val serviceMode: String = "DINE_IN", // DINE_IN | TAKE_AWAY
    val tableCode: String = "",
    val customerName: String = "",
    val customerWhatsapp: String = "",
    val customerNote: String = "",
    val paymentMethod: String = "TUNAI", // TUNAI | QRIS | BANK_TRANSFER
    val paymentStatus: String = "UNPAID",
    val orderStatus: String = "MENUNGGU_VALIDASI",
    val grandTotal: Long = 0L,
    val itemsJson: String = "[]",
    val rejectionReason: String = "",
    val isEdited: Boolean = false,
    val isDeleted: Boolean = false,
    val hasProof: Boolean = false,
    val updatedAtMs: Long = System.currentTimeMillis(),
    val pendingSync: Boolean = false
) {
    fun isDineIn(): Boolean = !serviceMode.equals("TAKE_AWAY", ignoreCase = true)

    fun isNonCash(): Boolean = paymentMethod.uppercase() in setOf("QRIS", "BANK_TRANSFER")

    fun isActiveQueueOrder(): Boolean =
        !isDeleted && orderStatus.uppercase() !in setOf("SELESAI", "DITOLAK", "DIBATALKAN")

    fun readyLabel(): String = if (isDineIn()) "Pesanan Siap" else "Pesanan Siap Diambil"

    fun parseOrderItems(): List<QueueOrderLineItem> = runCatching {
        val arr = JSONArray(itemsJson.ifBlank { "[]" })
        buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val qty = obj.optInt("qty", 1).coerceAtLeast(1)
                val name = obj.optString("item_name")
                    .ifBlank { obj.optString("product_name") }
                    .ifBlank { obj.optString("namaProduk") }
                    .ifBlank { "Item" }
                val variant = obj.optString("variant_label")
                    .ifBlank { obj.optString("variant_name") }
                    .trim()
                val note = obj.optString("item_note").trim()
                val unitPrice = when {
                    obj.has("unit_price") -> obj.optLong("unit_price", 0L)
                    obj.has("harga_jual") -> obj.optLong("harga_jual", 0L)
                    else -> obj.optLong("hargaJual", 0L)
                }.coerceAtLeast(0L)
                val lineTotal = obj.optLong("line_total", unitPrice * qty).coerceAtLeast(0L)
                add(
                    QueueOrderLineItem(
                        productId = obj.optString("product_id"),
                        name = name,
                        variantName = variant,
                        qty = qty,
                        unitPrice = unitPrice,
                        lineTotal = lineTotal,
                        note = note
                    )
                )
            }
        }
    }.getOrDefault(emptyList())

    fun displayItemsSummary(): List<String> = parseOrderItems().map { item ->
        buildString {
            append("${item.qty}x ${item.name}")
            if (item.variantName.isNotBlank()) append(" (${item.variantName})")
            if (item.note.isNotBlank()) append(" • ${item.note}")
        }
    }

    fun serviceModeLabel(): String =
        if (!isDineIn()) {
            "Take Away"
        } else if (tableCode.isNotBlank()) {
            "Dine-In · Meja $tableCode"
        } else {
            "Dine-In"
        }

    fun paymentMethodLabel(): String = when (paymentMethod.uppercase()) {
        "QRIS" -> "QRIS (Toko)"
        "BANK_TRANSFER" -> "Transfer Bank (Toko)"
        else -> "Tunai"
    }

    fun paymentMethodReportLabel(): String = when (paymentMethod.uppercase()) {
        "QRIS" -> "QRIS"
        "BANK_TRANSFER" -> "Transfer Bank"
        else -> "Tunai"
    }

    fun sourceReportLabel(): String = when (source.uppercase()) {
        "QR_MEJA" -> "QR Meja"
        "RESERVATION" -> "Reservasi"
        "WEB_SELF_ORDER" -> "Menu Web"
        else -> "POS Kasir"
    }

    fun statusLabel(): String = when (orderStatus.uppercase()) {
        "MENUNGGU_UPLOAD_BUKTI" -> "Diterima • Tunggu Bukti"
        "MENUNGGU_VALIDASI_BAYAR" -> "Validasi Bayar"
        "MENUNGGU_VALIDASI" -> "Menunggu Konfirmasi"
        "DIPROSES" -> "Diproses"
        "SIAP_DIAMBIL" -> readyLabel()
        "SELESAI" -> "Selesai"
        "DITOLAK" -> "Ditolak"
        "DIBATALKAN" -> "Dibatalkan"
        else -> orderStatus
    }

    fun toTransactionRecord(kasirName: String): com.example.domain.model.TransactionRecord {
        val parsed = parseOrderItems()
        val cartItems = if (parsed.isNotEmpty()) {
            parsed.map { item ->
                val fullName = if (item.variantName.isNotBlank()) "${item.name} (${item.variantName})" else item.name
                com.example.domain.model.CartItem(
                    productId = item.productId.ifBlank { "ONL_ITEM" },
                    kodeBarcode = "",
                    namaProduk = fullName,
                    hargaJual = item.unitPrice,
                    qty = item.qty,
                    satuan = "pcs",
                    catatanKhusus = item.note,
                    customSubtotal = if (item.lineTotal > 0L) item.lineTotal else null
                )
            }
        } else {
            listOf(
                com.example.domain.model.CartItem(
                    productId = "ONL_ORDER",
                    kodeBarcode = "",
                    namaProduk = "Pesanan Online ${queueCode.ifBlank { id.takeLast(6) }}",
                    hargaJual = grandTotal,
                    qty = 1,
                    satuan = "paket"
                )
            )
        }
        val queueTag = queueCode.ifBlank { id.takeLast(6) }
        val noteSummary = buildString {
            append("[${sourceReportLabel()} • $queueTag • ${serviceModeLabel()}]")
            if (customerNote.isNotBlank()) {
                append(" ")
                append(customerNote.trim())
            }
        }
        return com.example.domain.model.TransactionRecord(
            idTransaksi = "ONL_$id",
            tanggal = queueDate.ifBlank { com.example.util.Formatters.todayDate() },
            waktu = com.example.util.Formatters.currentTime(),
            kasir = kasirName.ifBlank { "Kasir Online" },
            metodePesanan = "${sourceReportLabel()} • ${serviceModeLabel()}",
            metodeBayar = paymentMethodReportLabel(),
            totalHarga = grandTotal,
            bayar = grandTotal,
            kembalian = 0L,
            status = "Selesai",
            detailItemJson = com.example.domain.model.TransactionRecord.encodeDetailJson(
                items = cartItems,
                customerName = customerName.ifBlank { "Pelanggan Online" },
                customerPhone = customerWhatsapp,
                customerNote = noteSummary
            )
        )
    }
}

@Entity(
    tableName = "notification_events_local",
    indices = [
        Index(value = ["orderId"]),
        Index(value = ["createdAtMs"])
    ]
)
data class NotificationEventEntity(
    @PrimaryKey val eventId: String,
    val orderId: String = "",
    val eventType: String = "NEW_ORDER",
    val title: String = "",
    val body: String = "",
    val createdAtMs: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "reservations_local",
    indices = [
        Index(value = ["status", "reservedForMs"]),
        Index(value = ["tableCode"])
    ]
)
data class ReservationEntity(
    @PrimaryKey val id: String,
    val tableCode: String = "",
    val reservedForMs: Long = 0L,
    val guestCount: Int = 2,
    val customerName: String = "",
    val customerWhatsapp: String = "",
    val dpAmount: Long = 0L,
    val dpMethod: String = "TUNAI",
    val status: String = "PENDING", // PENDING | CONFIRMED | CHECKED_IN | NO_SHOW | CANCELLED
    val notes: String = "",
    val convertedOrderId: String = "",
    val updatedAtMs: Long = System.currentTimeMillis(),
    val pendingSync: Boolean = false
)
