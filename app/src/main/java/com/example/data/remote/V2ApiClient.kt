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

data class RemotePaymentMethod(
    val id: String,
    val methodType: String,
    val label: String,
    val bankName: String,
    val accountNumber: String,
    val accountHolder: String,
    val qrisImageUrl: String,
    val feeType: String,
    val feeValue: Long,
    val instructions: String,
    val isActive: Boolean,
    val sortOrder: Int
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

    suspend fun upsertPaymentMethod(
        baseUrl: String,
        authToken: String,
        id: String,
        methodType: String, // QRIS | BANK_TRANSFER
        label: String,
        bankName: String = "",
        accountNumber: String = "",
        accountHolder: String = "",
        qrisImageUrl: String = "",
        feeType: String = "NOMINAL",
        feeValue: Long = 0L,
        instructions: String = "",
        isActive: Boolean = true,
        sortOrder: Int = 0,
        clientKey: String = ""
    ): JSONObject {
        val payload = JSONObject().apply {
            put("id", id)
            put("method_type", methodType)
            put("label", label)
            put("bank_name", bankName)
            put("account_number", accountNumber)
            put("account_holder", accountHolder)
            put("qris_image_url", qrisImageUrl)
            put("fee_type", feeType)
            put("fee_value", feeValue.coerceAtLeast(0L))
            put("instructions", instructions)
            put("is_active", if (isActive) 1 else 0)
            put("sort_order", sortOrder)
        }
        return executeJson(
            requestBuilder(v2Url(baseUrl, "/payment-methods"), authToken, clientKey)
                .post(payload.toString().toRequestBody(jsonMediaType))
                .build()
        )
    }

    suspend fun fetchPaymentMethods(
        baseUrl: String,
        authToken: String,
        clientKey: String = ""
    ): List<RemotePaymentMethod> {
        val json = executeJson(
            requestBuilder(v2Url(baseUrl, "/payment-methods"), authToken, clientKey)
                .get()
                .build()
        )
        val arr = json.optJSONArray("payment_methods") ?: JSONArray()
        return buildList {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                add(
                    RemotePaymentMethod(
                        id = o.optString("id"),
                        methodType = o.optString("method_type").uppercase(),
                        label = o.optString("label"),
                        bankName = o.optString("bank_name"),
                        accountNumber = o.optString("account_number"),
                        accountHolder = o.optString("account_holder"),
                        qrisImageUrl = o.optString("qris_image_url"),
                        feeType = o.optString("fee_type", "NOMINAL").ifBlank { "NOMINAL" },
                        feeValue = o.optLong("fee_value", 0L),
                        instructions = o.optString("instructions"),
                        isActive = o.optInt("is_active", 1) == 1 || o.optBoolean("is_active", false),
                        sortOrder = o.optInt("sort_order", 0)
                    )
                )
            }
        }
    }

    suspend fun upsertVariant(
        baseUrl: String,
        authToken: String,
        id: String,
        productId: String,
        variantName: String,
        hargaJual: Long,
        hargaBeli: Long = 0L,
        isActive: Boolean = true,
        isUnlimited: Boolean = true,
        attributes: JSONObject? = null,
        clientKey: String = ""
    ): JSONObject {
        val payload = JSONObject().apply {
            put("id", id)
            put("product_id", productId)
            put("variant_name", variantName)
            put("harga_jual", hargaJual.coerceAtLeast(0L))
            put("harga_beli", hargaBeli.coerceAtLeast(0L))
            put("stok", 0)
            put("is_unlimited", if (isUnlimited) 1 else 0)
            put("is_active", if (isActive) 1 else 0)
            if (attributes != null) {
                put("attributes", attributes)
            }
        }
        return executeJson(
            requestBuilder(v2Url(baseUrl, "/variants"), authToken, clientKey)
                .post(payload.toString().toRequestBody(jsonMediaType))
                .build()
        )
    }

    suspend fun syncProductVariantGroups(
        baseUrl: String,
        authToken: String,
        productId: String,
        basePrice: Long,
        groups: List<com.example.data.local.ProductVariantGroup>,
        clientKey: String = ""
    ): Boolean {
        if (authToken.isBlank() || productId.isBlank()) return false
        var allOk = true
        val existingArr = runCatching {
            val json = executeJson(
                requestBuilder(
                    v2Url(baseUrl, "/variants?product_id=${URLEncoder.encode(productId, "UTF-8")}"),
                    authToken,
                    clientKey
                ).get().build()
            )
            json.optJSONArray("variants") ?: JSONArray()
        }.getOrElse {
            allOk = false
            JSONArray()
        }

        val desiredIds = mutableSetOf<String>()
        for (group in groups) {
            for (opt in group.options) {
                val safeId = ("v_${productId}_${group.id}_${opt.id}")
                    .replace(Regex("[^a-zA-Z0-9_-]"), "_")
                    .take(60)
                desiredIds.add(safeId)
                val label = "${group.name}: ${opt.label}".take(140)
                val attrs = JSONObject().apply {
                    put("group_id", group.id)
                    put("group_name", group.name)
                    put("option_label", opt.label)
                    put("extra_price", opt.extraPrice.coerceAtLeast(0L))
                    put("is_required", group.isRequired)
                    put("allow_multiple", group.allowMultiple)
                }
                val ok = runCatching {
                    upsertVariant(
                        baseUrl = baseUrl,
                        authToken = authToken,
                        id = safeId,
                        productId = productId,
                        variantName = label,
                        hargaJual = (basePrice + opt.extraPrice).coerceAtLeast(0L),
                        isActive = true,
                        isUnlimited = true,
                        attributes = attrs,
                        clientKey = clientKey
                    )
                }.isSuccess
                if (!ok) allOk = false
            }
        }
        // Nonaktifkan varian lama yang sudah dihapus penjual
        for (i in 0 until existingArr.length()) {
            val obj = existingArr.optJSONObject(i) ?: continue
            val vid = obj.optString("id")
            if (vid.isNotBlank() && vid !in desiredIds && obj.optInt("is_active", 1) == 1) {
                val ok = runCatching {
                    upsertVariant(
                        baseUrl = baseUrl,
                        authToken = authToken,
                        id = vid,
                        productId = productId,
                        variantName = obj.optString("variant_name").ifBlank { "Varian" },
                        hargaJual = obj.optLong("harga_jual", basePrice),
                        isActive = false,
                        isUnlimited = true,
                        clientKey = clientKey
                    )
                }.isSuccess
                if (!ok) allOk = false
            }
        }
        return allOk
    }

    suspend fun saveStoreWebMeta(
        baseUrl: String,
        authToken: String,
        prepMinutes: Int,
        clientKey: String = ""
    ): JSONObject {
        val payload = JSONObject().apply {
            put("prep_minutes", prepMinutes.coerceIn(5, 120))
        }
        return executeJson(
            requestBuilder(v2Url(baseUrl, "/web-meta"), authToken, clientKey)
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
