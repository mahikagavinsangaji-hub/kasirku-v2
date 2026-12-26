package com.example.sync

import android.content.Context
import com.example.data.local.LocalPosExtrasStore
import com.example.data.local.SessionPreferences
import com.example.data.remote.V2ApiClient
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject

/**
 * Antrean sinkronisasi ulang offline (outbox ringan berbasis SharedPreferences)
 * untuk Estimasi Waktu Siap (prep_minutes) dan Varian Produk (product_variants)
 * agar perubahan yang dibuat saat internet terputus otomatis dikirim ulang saat online.
 */
object PendingWebSyncStore {

    private const val PREF_NAME = "kasir_ku_pending_web_sync_v1"
    private const val KEY_PENDING_PREP_MINUTES = "pending_prep_minutes"
    private const val KEY_PENDING_VARIANTS_MAP = "pending_variants_map_json"

    private val flushMutex = Mutex()
    private val _pendingCount = MutableStateFlow(0)
    val pendingCount: StateFlow<Int> = _pendingCount.asStateFlow()

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)

    private fun readVariantsMap(context: Context): JSONObject {
        val raw = prefs(context).getString(KEY_PENDING_VARIANTS_MAP, "{}").orEmpty()
        return runCatching { JSONObject(raw) }.getOrDefault(JSONObject())
    }

    private fun refreshPendingCount(context: Context) {
        val p = prefs(context)
        val hasPrep = if (p.contains(KEY_PENDING_PREP_MINUTES)) 1 else 0
        val varCount = readVariantsMap(context).length()
        _pendingCount.value = hasPrep + varCount
    }

    fun enqueuePrepMinutes(context: Context, minutes: Int) {
        val safe = minutes.coerceIn(5, 120)
        prefs(context).edit().putInt(KEY_PENDING_PREP_MINUTES, safe).apply()
        refreshPendingCount(context)
    }

    fun enqueueProductVariants(context: Context, productId: String, basePrice: Long) {
        if (productId.isBlank()) return
        val map = readVariantsMap(context)
        map.put(productId, basePrice.coerceAtLeast(0L))
        prefs(context).edit().putString(KEY_PENDING_VARIANTS_MAP, map.toString()).apply()
        refreshPendingCount(context)
    }

    fun hasPending(context: Context): Boolean {
        val p = prefs(context)
        return p.contains(KEY_PENDING_PREP_MINUTES) || readVariantsMap(context).length() > 0
    }

    /**
     * Mencoba mengirim seluruh antrean yang tertunda ke server.
     * Item hanya dihapus dari antrean jika server mengonfirmasi sukses.
     */
    suspend fun flushPending(context: Context): Boolean = flushMutex.withLock {
        val appCtx = context.applicationContext
        val p = prefs(appCtx)
        val hasPrep = p.contains(KEY_PENDING_PREP_MINUTES)
        val pendingVars = readVariantsMap(appCtx)
        if (!hasPrep && pendingVars.length() == 0) {
            _pendingCount.value = 0
            return@withLock true
        }

        val session = SessionPreferences(appCtx)
        val authToken = session.getAuthToken()
        if (authToken.isBlank()) {
            refreshPendingCount(appCtx)
            return@withLock false
        }

        val baseUrl = session.getApiBaseUrl()
        val clientKey = session.getApiClientKey()
        var allOk = true

        if (hasPrep) {
            val mins = p.getInt(KEY_PENDING_PREP_MINUTES, 15).coerceIn(5, 120)
            val ok = runCatching {
                V2ApiClient.saveStoreWebMeta(
                    baseUrl = baseUrl,
                    authToken = authToken,
                    prepMinutes = mins,
                    clientKey = clientKey
                )
            }.isSuccess
            if (ok) {
                p.edit().remove(KEY_PENDING_PREP_MINUTES).apply()
            } else {
                allOk = false
            }
        }

        if (pendingVars.length() > 0) {
            val remaining = JSONObject()
            val keys = pendingVars.keys().asSequence().toList()
            for (productId in keys) {
                val basePrice = pendingVars.optLong(productId, 0L).coerceAtLeast(0L)
                val groups = LocalPosExtrasStore.getProductVariants(appCtx, productId)
                val ok = runCatching {
                    V2ApiClient.syncProductVariantGroups(
                        baseUrl = baseUrl,
                        authToken = authToken,
                        productId = productId,
                        basePrice = basePrice,
                        groups = groups,
                        clientKey = clientKey
                    )
                }.getOrDefault(false)
                if (!ok) {
                    remaining.put(productId, basePrice)
                    allOk = false
                }
            }
            p.edit().putString(KEY_PENDING_VARIANTS_MAP, remaining.toString()).apply()
        }

        refreshPendingCount(appCtx)
        allOk
    }
}
