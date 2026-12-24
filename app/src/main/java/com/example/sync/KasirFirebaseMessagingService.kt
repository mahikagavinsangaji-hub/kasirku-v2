package com.example.sync

import com.example.data.local.SessionPreferences
import com.example.data.remote.V2ApiClient
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Menerima notifikasi push FCM real-time saat pesanan baru masuk atau bukti bayar diunggah.
 * Setiap event dideduplikasi via OrderNotificationHelper agar tidak muncul ganda dengan polling.
 */
class KasirFirebaseMessagingService : FirebaseMessagingService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        if (token.isBlank()) return
        val appContext = applicationContext
        serviceScope.launch {
            QueueV2SyncManager.cacheAndRegisterFcmToken(appContext, token)
        }
    }

    override fun onMessageReceived(message: RemoteMessage) {
        super.onMessageReceived(message)
        val data = message.data
        val eventType = data["event_type"].orEmpty().ifBlank { "NEW_ORDER" }
        val orderId = data["order_id"].orEmpty()
        val eventId = data["event_id"].orEmpty().ifBlank {
            message.messageId.orEmpty().ifBlank { "${eventType}_${orderId}_${System.currentTimeMillis()}" }
        }
        val queueCode = data["queue_code"].orEmpty()
        val customerName = data["customer_name"].orEmpty()
            .ifBlank { message.notification?.title.orEmpty() }
        val serviceMode = data["service_mode"].orEmpty().ifBlank { "DINE_IN" }
        val paymentMethod = data["payment_method"].orEmpty().ifBlank { "TUNAI" }

        val appContext = applicationContext
        serviceScope.launch {
            OrderNotificationHelper.recordAndShowIfNew(
                context = appContext,
                eventId = eventId,
                orderId = orderId,
                eventType = eventType,
                queueCode = queueCode,
                customerName = customerName,
                serviceMode = serviceMode,
                paymentMethod = paymentMethod
            )
            // Segarkan antrean lokal bila sesi login aktif
            runCatching {
                val prefs = SessionPreferences(appContext)
                if (prefs.getAuthToken().isNotBlank()) {
                    QueueV2SyncManager.syncOrdersNow(appContext)
                }
            }
        }
    }
}
