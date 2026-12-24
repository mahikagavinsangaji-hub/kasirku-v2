package com.example.data.remote

import com.example.data.local.QueueOrderEntity
import com.example.data.local.ReservationEntity
import com.example.util.Formatters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class AppReleaseInfo(
    val latestVersionCode: Int = 1,
    val minSupportedVersionCode: Int = 1,
    val latestVersionName: String = "1.0",
    val updatePriority: Int = 0,
    val changelogMd: String = "",
    val playStoreUrl: String = DEFAULT_PLAY_STORE_URL
) {
    companion object {
        const val DEFAULT_PLAY_STORE_URL =
            "https://play.google.com/store/apps/details?id=com.aistudio.kasirku.mreugj"
    }
}

data class RemoteNotificationEvent(
    val eventId: String,
    val orderId: String,
    val eventType: String,
    val payload: JSONObject,
    val createdAtMs: Long
)

/**
 * Klien HTTP khusus endpoint /v2/... pada backend hosting Kasir KU.
 * Tidak mengganggu jalur /api -> /v1/ yang dipakai APK lama.
 */
object V2ApiClient {

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(25, TimeUnit.SECONDS)
        .build()

    private fun v2Url(baseUrl: String, path: String): String {
        val clean = PrivateApiClient.normalizeBaseUrl(baseUrl)
        val normalizedPath = if (path.startsWith("/")) path else "/$path"
        return "$clean/v2$normalizedPath"
    }

    private fun requestBuilder(
        url: String,
        authToken: String = "",
        clientKey: String = ""
    ): Request.Builder {
        val builder = Request.Builder()
            .url(url)
            .header("Accept", "application/json")
        if (authToken.isNotBlank()) {
            builder.header("Authorization", "Bearer ${authToken.trim()}")
        }
        val cleanKey = PrivateApiClient.sanitizeClientKey(clientKey)
        if (cleanKey.isNotBlank()) {
            builder.header("X-Client-Key", cleanKey)
        }
        return builder
    }

    private suspend fun executeJson(request: Request): JSONObject = withContext(Dispatchers.IO) {
        httpClient.newCall(request).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                val msg = runCatching {
                    JSONObject(raw).optString("message").ifBlank { JSONObject(raw).optString("error") }
                }.getOrDefault("")
                throw PrivateApiException(
                    statusCode = resp.code,
                    message = msg.ifBlank { "HTTP ${resp.code}" },
                    body = raw
                )
            }
            JSONObject(raw.ifBlank { "{}" })
        }
    }

    suspend fun fetchReleaseInfo(
        baseUrl: String,
        clientKey: String = ""
    ): AppReleaseInfo? = runCatching {
        val json = executeJson(
            requestBuilder(v2Url(baseUrl, "/app/release-info"), clientKey = clientKey)
                .get()
                .build()
        )
        val rel = json.optJSONObject("release") ?: json
        AppReleaseInfo(
            latestVersionCode = rel.optInt("latest_version_code", 1),
            minSupportedVersionCode = rel.optInt("min_supported_version_code", 1),
            latestVersionName = rel.optString("latest_version_name", "1.0").ifBlank { "1.0" },
            updatePriority = rel.optInt("update_priority", 0).coerceIn(0, 5),
            changelogMd = rel.optString("changelog_md", ""),
            playStoreUrl = rel.optString("play_store_url", AppReleaseInfo.DEFAULT_PLAY_STORE_URL)
                .takeIf { it.startsWith("https://") }
                ?: AppReleaseInfo.DEFAULT_PLAY_STORE_URL
        )
    }.getOrNull()

    suspend fun fetchOrders(
        baseUrl: String,
        authToken: String,
        date: String = Formatters.todayDate(),
        status: String = "",
        query: String = "",
        clientKey: String = ""
    ): List<QueueOrderEntity> {
        val params = buildList {
            add("date=${URLEncoder.encode(date, "UTF-8")}")
            if (status.isNotBlank() && status != "SEMUA") {
                add("status=${URLEncoder.encode(status, "UTF-8")}")
            }
            if (query.isNotBlank()) {
                add("q=${URLEncoder.encode(query, "UTF-8")}")
            }
        }.joinToString("&")
        val json = executeJson(
            requestBuilder(v2Url(baseUrl, "/orders?$params"), authToken, clientKey)
                .get()
                .build()
        )
        val arr = json.optJSONArray("orders") ?: JSONArray()
        return buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                add(parseOrderEntity(obj))
            }
        }
    }

    suspend fun updateOrderStatus(
        baseUrl: String,
        authToken: String,
        orderId: String,
        targetStatus: String,
        reason: String = "",
        clientKey: String = ""
    ): JSONObject {
        val payload = JSONObject().apply {
            put("status", targetStatus)
            if (reason.isNotBlank()) put("reason", reason)
        }
        return executeJson(
            requestBuilder(v2Url(baseUrl, "/orders/$orderId/status"), authToken, clientKey)
                .post(payload.toString().toRequestBody(jsonMediaType))
                .build()
        )
    }

    suspend fun verifyOrderPayment(
        baseUrl: String,
        authToken: String,
        orderId: String,
        decision: String, // APPROVE | REJECT
        reason: String = "",
        clientKey: String = ""
    ): JSONObject {
        val payload = JSONObject().apply {
            put("decision", decision)
            if (reason.isNotBlank()) put("reason", reason)
        }
        return executeJson(
            requestBuilder(v2Url(baseUrl, "/orders/$orderId/verify-payment"), authToken, clientKey)
                .post(payload.toString().toRequestBody(jsonMediaType))
                .build()
        )
    }

    suspend fun fetchPaymentProofBytes(
        baseUrl: String,
        authToken: String,
        orderId: String,
        clientKey: String = ""
    ): Pair<ByteArray, String> = withContext(Dispatchers.IO) {
        val req = requestBuilder(v2Url(baseUrl, "/orders/$orderId/payment-proof"), authToken, clientKey)
            .header("Accept", "image/*")
            .get()
            .build()
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw PrivateApiException(resp.code, "Bukti pembayaran belum tersedia (HTTP ${resp.code}).")
            }
            val bytes = resp.body?.bytes() ?: ByteArray(0)
            val mime = resp.header("Content-Type").orEmpty().ifBlank { "image/webp" }
            bytes to mime
        }
    }

    suspend fun fetchNotificationEvents(
        baseUrl: String,
        authToken: String,
        sinceMs: Long,
        clientKey: String = ""
    ): List<RemoteNotificationEvent> {
        val json = executeJson(
            requestBuilder(
                v2Url(baseUrl, "/notifications/events?since_ms=$sinceMs"),
                authToken,
                clientKey
            ).get().build()
        )
        val arr = json.optJSONArray("events") ?: JSONArray()
        return buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val payloadRaw = obj.optString("payload_json", "{}")
                val payloadObj = obj.optJSONObject("payload")
                    ?: runCatching { JSONObject(payloadRaw) }.getOrDefault(JSONObject())
                add(
                    RemoteNotificationEvent(
                        eventId = obj.optString("event_id"),
                        orderId = obj.optString("order_id"),
                        eventType = obj.optString("event_type", "NEW_ORDER"),
                        payload = payloadObj,
                        createdAtMs = obj.optLong("created_at_ms", 0L)
                    )
                )
            }
        }.filter { it.eventId.isNotBlank() }
    }

    suspend fun registerFcmToken(
        baseUrl: String,
        authToken: String,
        deviceId: String,
        fcmToken: String,
        clientKey: String = ""
    ) {
        val payload = JSONObject().apply {
            put("device_id", deviceId)
            put("fcm_token", fcmToken)
        }
        executeJson(
            requestBuilder(v2Url(baseUrl, "/fcm/token"), authToken, clientKey)
                .post(payload.toString().toRequestBody(jsonMediaType))
                .build()
        )
    }

    suspend fun deactivateFcmToken(
        baseUrl: String,
        authToken: String,
        deviceId: String,
        clientKey: String = ""
    ) {
        val payload = JSONObject().apply { put("device_id", deviceId) }
        runCatching {
            executeJson(
                requestBuilder(v2Url(baseUrl, "/fcm/token/deactivate"), authToken, clientKey)
                    .post(payload.toString().toRequestBody(jsonMediaType))
                    .build()
            )
        }
    }

    suspend fun fetchReservations(
        baseUrl: String,
        authToken: String,
        status: String = "SEMUA",
        clientKey: String = ""
    ): List<ReservationEntity> {
        val query = if (status.isNotBlank() && status != "SEMUA") {
            "?status=${URLEncoder.encode(status, "UTF-8")}"
        } else {
            ""
        }
        val json = executeJson(
            requestBuilder(v2Url(baseUrl, "/reservations$query"), authToken, clientKey)
                .get()
                .build()
        )
        val arr = json.optJSONArray("reservations") ?: JSONArray()
        return buildList {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                add(
                    ReservationEntity(
                        id = o.optString("id"),
                        tableCode = o.optString("table_code"),
                        reservedForMs = o.optLong("reserved_for_ms", 0L),
                        guestCount = o.optInt("guest_count", 2),
                        customerName = o.optString("customer_name"),
                        customerWhatsapp = o.optString("customer_whatsapp"),
                        dpAmount = o.optLong("dp_amount", 0L),
                        dpMethod = o.optString("dp_method", "TUNAI"),
                        status = o.optString("status", "PENDING"),
                        notes = o.optString("notes"),
                        convertedOrderId = o.optString("converted_order_id"),
                        updatedAtMs = o.optLong("updated_at_ms", System.currentTimeMillis()),
                        pendingSync = false
                    )
                )
            }
        }
    }

    suspend fun upsertReservation(
        baseUrl: String,
        authToken: String,
        reservation: ReservationEntity,
        clientKey: String = ""
    ): String {
        val payload = JSONObject().apply {
            if (reservation.id.isNotBlank()) put("id", reservation.id)
            put("table_code", reservation.tableCode)
            put("reserved_for_ms", reservation.reservedForMs)
            put("guest_count", reservation.guestCount)
            put("customer_name", reservation.customerName)
            put("customer_whatsapp", reservation.customerWhatsapp)
            put("dp_amount", reservation.dpAmount)
            put("dp_method", reservation.dpMethod)
            put("status", reservation.status)
            put("notes", reservation.notes)
        }
        val json = executeJson(
            requestBuilder(v2Url(baseUrl, "/reservations"), authToken, clientKey)
                .post(payload.toString().toRequestBody(jsonMediaType))
                .build()
        )
        return json.optString("id", reservation.id)
    }

    suspend fun checkInReservation(
        baseUrl: String,
        authToken: String,
        reservationId: String,
        note: String = "",
        clientKey: String = ""
    ): JSONObject {
        val payload = JSONObject().apply {
            put("customer_note", note)
            put("payment_method", "TUNAI")
            put("items", JSONArray())
        }
        return executeJson(
            requestBuilder(v2Url(baseUrl, "/reservations/$reservationId/check-in"), authToken, clientKey)
                .post(payload.toString().toRequestBody(jsonMediaType))
                .build()
        )
    }

    private fun parseOrderEntity(obj: JSONObject): QueueOrderEntity {
        val itemsStr = when {
            obj.has("items") && obj.optJSONArray("items") != null -> obj.optJSONArray("items").toString()
            obj.has("items_json") -> obj.optString("items_json", "[]")
            else -> "[]"
        }
        val payStatus = obj.optString("payment_status", "UNPAID")
        val payMethod = obj.optString("payment_method", "TUNAI")
        return QueueOrderEntity(
            id = obj.optString("id"),
            queueDate = obj.optString("queue_date", Formatters.todayDate()),
            queueSeq = obj.optInt("queue_seq", 0),
            queueCode = obj.optString("queue_code", ""),
            source = obj.optString("source", "POS_CASHIER"),
            serviceMode = obj.optString("service_mode", "DINE_IN"),
            tableCode = obj.optString("table_code", ""),
            customerName = obj.optString("customer_name", "Pelanggan"),
            customerWhatsapp = obj.optString("customer_whatsapp", ""),
            customerNote = obj.optString("customer_note", ""),
            paymentMethod = payMethod,
            paymentStatus = payStatus,
            orderStatus = obj.optString("order_status", "MENUNGGU_VALIDASI"),
            grandTotal = obj.optLong("grand_total", 0L),
            itemsJson = itemsStr,
            rejectionReason = obj.optString("rejection_reason", ""),
            isEdited = obj.optInt("is_edited", 0) == 1 || obj.optBoolean("is_edited", false),
            isDeleted = obj.optInt("is_deleted", 0) == 1 || obj.optBoolean("is_deleted", false),
            hasProof = payMethod.uppercase() != "TUNAI" &&
                (payStatus.equals("WAITING_VALIDATION", true) || payStatus.equals("PAID", true) || obj.optBoolean("has_proof", false)),
            updatedAtMs = obj.optLong("updated_at_ms", System.currentTimeMillis()),
            pendingSync = false
        )
    }
}
