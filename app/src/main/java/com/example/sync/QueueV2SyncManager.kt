package com.example.sync

import android.content.Context
import android.provider.Settings
import com.example.data.local.KasirDatabase
import com.example.data.local.QueueOrderEntity
import com.example.data.local.ReservationEntity
import com.example.data.local.SessionPreferences
import com.example.data.remote.AppReleaseInfo
import com.example.data.remote.PrivateApiException
import com.example.data.remote.V2ApiClient
import com.example.util.Formatters
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Mengatur sinkronisasi real-time ringan untuk Menu Pesanan v2, Reservasi, Info Rilis,
 * serta fallback polling adaptif (20s normal, mundur ke 60s bila v2 belum aktif / gangguan jaringan).
 */
object QueueV2SyncManager {

    private const val PREF_NAME = "kasir_ku_v2_runtime"
    private const val KEY_FCM_TOKEN = "fcm_token"
    private const val NORMAL_POLL_MS = 20_000L
    private const val BACKOFF_POLL_MS = 60_000L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var pollingJob: Job? = null

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    private val _lastSyncMessage = MutableStateFlow("")
    val lastSyncMessage: StateFlow<String> = _lastSyncMessage.asStateFlow()

    private val _v2Available = MutableStateFlow<Boolean?>(null)
    val v2Available: StateFlow<Boolean?> = _v2Available.asStateFlow()

    private val _releaseInfo = MutableStateFlow<AppReleaseInfo?>(null)
    val releaseInfo: StateFlow<AppReleaseInfo?> = _releaseInfo.asStateFlow()

    private fun resolveDeviceId(context: Context): String {
        val raw = runCatching {
            Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID)
        }.getOrNull().orEmpty()
        return raw.ifBlank { "android_${context.packageName}" }.take(120)
    }

    fun startForegroundPolling(context: Context) {
        val appContext = context.applicationContext
        if (pollingJob?.isActive == true) return
        pollingJob = scope.launch {
            var nextDelay = NORMAL_POLL_MS
            while (isActive) {
                val ok = runCatching {
                    val prefs = SessionPreferences(appContext)
                    val token = prefs.getAuthToken()
                    if (token.isNotBlank()) {
                        val hadEvents = pollNotificationEventsOnce(appContext)
                        if (hadEvents || _v2Available.value != true) {
                            syncOrdersNow(appContext)
                        }
                        if (PendingWebSyncStore.hasPending(appContext)) {
                            PendingWebSyncStore.flushPending(appContext)
                        }
                        true
                    } else {
                        true
                    }
                }.getOrDefault(false)
                nextDelay = if (ok && _v2Available.value != false) NORMAL_POLL_MS else BACKOFF_POLL_MS
                delay(nextDelay)
            }
        }
        scope.launch {
            refreshReleaseInfo(appContext)
            registerCurrentFcmTokenIfLoggedIn(appContext)
        }
    }

    fun stopForegroundPolling() {
        pollingJob?.cancel()
        pollingJob = null
    }

    suspend fun refreshReleaseInfo(context: Context): AppReleaseInfo? {
        val prefs = SessionPreferences(context.applicationContext)
        val info = V2ApiClient.fetchReleaseInfo(
            baseUrl = prefs.getApiBaseUrl(),
            clientKey = prefs.getApiClientKey()
        )
        if (info != null) {
            _releaseInfo.value = info
        }
        return info
    }

    fun registerCurrentFcmTokenIfLoggedIn(context: Context) {
        val appContext = context.applicationContext
        runCatching {
            FirebaseMessaging.getInstance().token.addOnSuccessListener { token ->
                if (!token.isNullOrBlank()) {
                    scope.launch { cacheAndRegisterFcmToken(appContext, token) }
                }
            }
        }
    }

    suspend fun cacheAndRegisterFcmToken(context: Context, fcmToken: String) {
        val appContext = context.applicationContext
        appContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_FCM_TOKEN, fcmToken)
            .apply()

        val prefs = SessionPreferences(appContext)
        val authToken = prefs.getAuthToken()
        if (authToken.isBlank()) return
        runCatching {
            V2ApiClient.registerFcmToken(
                baseUrl = prefs.getApiBaseUrl(),
                authToken = authToken,
                deviceId = resolveDeviceId(appContext),
                fcmToken = fcmToken,
                clientKey = prefs.getApiClientKey()
            )
        }
    }

    suspend fun deactivateFcmOnLogout(context: Context) {
        val appContext = context.applicationContext
        val prefs = SessionPreferences(appContext)
        val authToken = prefs.getAuthToken()
        if (authToken.isBlank()) return
        V2ApiClient.deactivateFcmToken(
            baseUrl = prefs.getApiBaseUrl(),
            authToken = authToken,
            deviceId = resolveDeviceId(appContext),
            clientKey = prefs.getApiClientKey()
        )
    }

    suspend fun pollNotificationEventsOnce(context: Context): Boolean {
        val appContext = context.applicationContext
        val prefs = SessionPreferences(appContext)
        val authToken = prefs.getAuthToken()
        if (authToken.isBlank()) return false

        val dao = KasirDatabase.getInstance(appContext).queueV2Dao()
        val lastMs = dao.getLatestNotificationEventMs()
        return try {
            val events = V2ApiClient.fetchNotificationEvents(
                baseUrl = prefs.getApiBaseUrl(),
                authToken = authToken,
                sinceMs = lastMs,
                clientKey = prefs.getApiClientKey()
            )
            _v2Available.value = true
            var anyNew = false
            for (ev in events) {
                val p = ev.payload
                val shown = OrderNotificationHelper.recordAndShowIfNew(
                    context = appContext,
                    eventId = ev.eventId,
                    orderId = ev.orderId.ifBlank { p.optString("order_id") },
                    eventType = ev.eventType,
                    queueCode = p.optString("queue_code"),
                    customerName = p.optString("customer_name"),
                    serviceMode = p.optString("service_mode", "DINE_IN"),
                    paymentMethod = p.optString("payment_method", "TUNAI")
                )
                if (shown) anyNew = true
            }
            anyNew
        } catch (e: PrivateApiException) {
            if (e.statusCode == 404 || e.statusCode == 501) {
                _v2Available.value = false
            }
            false
        } catch (_: Throwable) {
            false
        }
    }

    suspend fun syncOrdersNow(context: Context, date: String = Formatters.todayDate()): Result<List<QueueOrderEntity>> {
        val appContext = context.applicationContext
        val prefs = SessionPreferences(appContext)
        val authToken = prefs.getAuthToken()
        if (authToken.isBlank()) {
            _lastSyncMessage.value = "Mode lokal — login akun server untuk sinkronisasi pesanan online."
            return Result.success(emptyList())
        }
        _isSyncing.value = true
        return try {
            val orders = V2ApiClient.fetchOrders(
                baseUrl = prefs.getApiBaseUrl(),
                authToken = authToken,
                date = date,
                clientKey = prefs.getApiClientKey()
            )
            KasirDatabase.getInstance(appContext).queueV2Dao().upsertQueueOrders(orders)
            OrderNotificationHelper.refreshUnreadFromDb(appContext)
            if (PendingWebSyncStore.hasPending(appContext)) {
                PendingWebSyncStore.flushPending(appContext)
            }
            _v2Available.value = true
            _lastSyncMessage.value = "Sinkron (${orders.size} tiket hari ini)"
            Result.success(orders)
        } catch (e: PrivateApiException) {
            if (e.statusCode == 404 || e.statusCode == 501) {
                _v2Available.value = false
                _lastSyncMessage.value = "Endpoint /v2 belum aktif di hosting — antrean lokal tetap berjalan."
            } else {
                _lastSyncMessage.value = e.message
            }
            Result.failure(e)
        } catch (e: Throwable) {
            _lastSyncMessage.value = e.message ?: "Gagal menyinkronkan antrean."
            Result.failure(e)
        } finally {
            _isSyncing.value = false
        }
    }

    suspend fun syncReservationsNow(context: Context): Result<List<ReservationEntity>> {
        val appContext = context.applicationContext
        val prefs = SessionPreferences(appContext)
        val authToken = prefs.getAuthToken()
        if (authToken.isBlank()) return Result.success(emptyList())
        return try {
            val list = V2ApiClient.fetchReservations(
                baseUrl = prefs.getApiBaseUrl(),
                authToken = authToken,
                clientKey = prefs.getApiClientKey()
            )
            KasirDatabase.getInstance(appContext).queueV2Dao().upsertReservations(list)
            Result.success(list)
        } catch (e: Throwable) {
            Result.failure(e)
        }
    }
}
