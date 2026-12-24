package com.example.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import org.json.JSONArray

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
    fun displayItemsSummary(): List<String> = runCatching {
        val arr = JSONArray(itemsJson.ifBlank { "[]" })
        buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val qty = obj.optInt("qty", 1)
                val name = obj.optString("product_name").ifBlank { obj.optString("namaProduk") }.ifBlank { "Item" }
                val variant = obj.optString("variant_name").trim()
                val note = obj.optString("item_note").trim()
                val label = buildString {
                    append("${qty}x $name")
                    if (variant.isNotBlank()) append(" ($variant)")
                    if (note.isNotBlank()) append(" • $note")
                }
                add(label)
            }
        }
    }.getOrDefault(emptyList())

    fun serviceModeLabel(): String =
        if (serviceMode.equals("TAKE_AWAY", ignoreCase = true)) {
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

    fun statusLabel(): String = when (orderStatus.uppercase()) {
        "MENUNGGU_UPLOAD_BUKTI" -> "Tunggu Bukti Bayar"
        "MENUNGGU_VALIDASI_BAYAR" -> "Validasi Bayar"
        "MENUNGGU_VALIDASI" -> "Menunggu Validasi"
        "DIPROSES" -> "Diproses"
        "SIAP_DIAMBIL" -> "Siap Diambil"
        "SELESAI" -> "Selesai"
        "DITOLAK" -> "Ditolak"
        "DIBATALKAN" -> "Dibatalkan"
        else -> orderStatus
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
