package com.example.sync

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.local.KasirDatabase
import com.example.data.local.NotificationEventEntity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Collections

data class OrderPopupAlert(
    val eventId: String,
    val orderId: String,
    val queueCode: String,
    val customerName: String,
    val serviceModeLabel: String,
    val paymentMethodLabel: String,
    val eventType: String,
    val title: String,
    val body: String
)

/**
 * Mengelola notifikasi pop-up HP (heads-up IMPORTANCE_HIGH) dan pop-up in-app
 * untuk pesanan baru & unggahan bukti bayar, lengkap dengan deduplikasi event_id
 * agar FCM dan polling fallback tidak pernah memunculkan notifikasi ganda.
 */
object OrderNotificationHelper {

    const val CHANNEL_ID = "kasir_ku_new_orders_v1"
    const val EXTRA_OPEN_PESANAN = "extra_open_pesanan"
    const val EXTRA_FOCUS_ORDER_ID = "extra_focus_order_id"

    private val _inAppPopup = MutableStateFlow<OrderPopupAlert?>(null)
    val inAppPopup: StateFlow<OrderPopupAlert?> = _inAppPopup.asStateFlow()

    private val _pendingDeepLinkOrderId = MutableStateFlow<String?>(null)
    val pendingDeepLinkOrderId: StateFlow<String?> = _pendingDeepLinkOrderId.asStateFlow()

    private val _pendingOpenPesanan = MutableStateFlow(false)
    val pendingOpenPesanan: StateFlow<Boolean> = _pendingOpenPesanan.asStateFlow()

    private val _unreadOrderCount = MutableStateFlow(0)
    val unreadOrderCount: StateFlow<Int> = _unreadOrderCount.asStateFlow()

    @Volatile
    private var isPesananScreenVisible: Boolean = false

    private const val PREF_NOTIF_STATE = "kasir_ku_order_notif_state_v1"
    private const val KEY_LAST_SEEN_QUEUE_MS = "last_seen_queue_ms"

    private val activeNotifIds: MutableSet<Int> = Collections.synchronizedSet(mutableSetOf())

    private val seenInMemory: MutableSet<String> =
        Collections.synchronizedSet(object : LinkedHashMap<String, Boolean>(128, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Boolean>?): Boolean = size > 200
        }.let { Collections.newSetFromMap(it) })

    private fun notifPrefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREF_NOTIF_STATE, Context.MODE_PRIVATE)

    fun getLastSeenQueueMs(context: Context): Long =
        notifPrefs(context).getLong(KEY_LAST_SEEN_QUEUE_MS, 0L)

    fun setPesananScreenVisible(context: Context, visible: Boolean) {
        isPesananScreenVisible = visible
        if (visible) {
            markPesananOpened(context)
        }
    }

    fun markPesananOpened(context: Context, latestOrderMs: Long = System.currentTimeMillis()) {
        val now = maxOf(System.currentTimeMillis(), latestOrderMs)
        notifPrefs(context).edit().putLong(KEY_LAST_SEEN_QUEUE_MS, now).apply()
        _unreadOrderCount.value = 0
        dismissInAppPopup()
        clearOrderNotifications(context)
    }

    fun clearOrderNotifications(context: Context) {
        val appContext = context.applicationContext
        val managerCompat = NotificationManagerCompat.from(appContext)
        val idsSnapshot = synchronized(activeNotifIds) {
            val copy = activeNotifIds.toList()
            activeNotifIds.clear()
            copy
        }
        idsSnapshot.forEach { id ->
            runCatching { managerCompat.cancel(id) }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            runCatching {
                val nm = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                nm?.activeNotifications
                    ?.filter { sbn ->
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                            sbn.notification.channelId == CHANNEL_ID
                        } else {
                            true
                        }
                    }
                    ?.forEach { sbn ->
                        nm.cancel(sbn.tag, sbn.id)
                    }
            }
        }
    }

    fun syncUnreadFromOrders(context: Context, orders: List<com.example.data.local.QueueOrderEntity>) {
        val activeOrders = orders.filter { it.isActiveQueueOrder() }
        if (isPesananScreenVisible) {
            val maxMs = activeOrders.maxOfOrNull { it.updatedAtMs } ?: System.currentTimeMillis()
            val saved = getLastSeenQueueMs(context)
            if (maxMs > saved) {
                notifPrefs(context).edit().putLong(KEY_LAST_SEEN_QUEUE_MS, maxMs).apply()
            }
            _unreadOrderCount.value = 0
            return
        }
        val lastSeen = getLastSeenQueueMs(context)
        val count = activeOrders.count { it.updatedAtMs > lastSeen }
        _unreadOrderCount.value = count
    }

    suspend fun refreshUnreadFromDb(context: Context) {
        runCatching {
            val dao = KasirDatabase.getInstance(context.applicationContext).queueV2Dao()
            val all = dao.getAllQueueOrdersOnce()
            syncUnreadFromOrders(context.applicationContext, all)
        }
    }

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                ?: return
            if (manager.getNotificationChannel(CHANNEL_ID) != null) return

            val soundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            val audioAttrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_NOTIFICATION_EVENT)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()

            val channel = NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.notif_channel_orders_name),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = context.getString(R.string.notif_channel_orders_desc)
                enableVibration(true)
                vibrationPattern = longArrayOf(0L, 220L, 120L, 220L)
                setSound(soundUri, audioAttrs)
                setShowBadge(true)
            }
            manager.createNotificationChannel(channel)
        }
    }

    fun dismissInAppPopup() {
        _inAppPopup.value = null
    }

    fun requestOpenPesanan(orderId: String? = null) {
        _pendingFocusOrder(orderId)
        _pendingOpenPesanan.value = true
    }

    fun consumeOpenPesanan(): String? {
        _pendingOpenPesanan.value = false
        val target = _pendingDeepLinkOrderId.value
        _pendingDeepLinkOrderId.value = null
        return target
    }

    private fun _pendingFocusOrder(orderId: String?) {
        _pendingDeepLinkOrderId.value = orderId?.takeIf { it.isNotBlank() }
    }

    fun handleLaunchIntent(intent: Intent?) {
        if (intent == null) return
        val shouldOpen = intent.getBooleanExtra(EXTRA_OPEN_PESANAN, false) ||
            intent.getStringExtra("open_tab").equals("pesanan", ignoreCase = true)
        if (shouldOpen) {
            val focusOrderId = intent.getStringExtra(EXTRA_FOCUS_ORDER_ID)
                ?: intent.getStringExtra("order_id")
            requestOpenPesanan(focusOrderId)
        }
    }

    suspend fun recordAndShowIfNew(
        context: Context,
        eventId: String,
        orderId: String,
        eventType: String,
        queueCode: String,
        customerName: String,
        serviceMode: String,
        paymentMethod: String
    ): Boolean {
        val cleanEventId = eventId.trim().ifBlank { "${eventType}_${orderId}" }
        if (cleanEventId.isBlank()) return false

        if (!seenInMemory.add(cleanEventId)) return false

        val dao = KasirDatabase.getInstance(context.applicationContext).queueV2Dao()
        val insertedId = runCatching {
            val modeLabel = formatModeLabel(serviceMode)
            val payLabel = formatPaymentLabel(paymentMethod)
            val (title, body) = buildCopy(eventType, queueCode, customerName, modeLabel, payLabel)
            val rowId = dao.insertNotificationEvent(
                NotificationEventEntity(
                    eventId = cleanEventId,
                    orderId = orderId,
                    eventType = eventType,
                    title = title,
                    body = body,
                    createdAtMs = System.currentTimeMillis()
                )
            )
            if (rowId != -1L && !isPesananScreenVisible) {
                if (eventType.uppercase() in setOf("NEW_ORDER", "PAYMENT_PROOF_UPLOADED")) {
                    _unreadOrderCount.value = _unreadOrderCount.value + 1
                }
                val alert = OrderPopupAlert(
                    eventId = cleanEventId,
                    orderId = orderId,
                    queueCode = queueCode,
                    customerName = customerName.ifBlank { "Pelanggan" },
                    serviceModeLabel = modeLabel,
                    paymentMethodLabel = payLabel,
                    eventType = eventType,
                    title = title,
                    body = body
                )
                _inAppPopup.value = alert
                showSystemHeadsUpNotification(context.applicationContext, alert)
            }
            rowId
        }.getOrDefault(-1L)

        // Bersihkan catatan event lama > 7 hari secara ringan
        runCatching {
            val cutoff = System.currentTimeMillis() - (7L * 24L * 60L * 60L * 1000L)
            dao.pruneOldNotificationEvents(cutoff)
        }

        return insertedId != -1L
    }

    private fun formatModeLabel(raw: String): String =
        if (raw.equals("TAKE_AWAY", ignoreCase = true)) "Take Away" else "Dine-In"

    private fun formatPaymentLabel(raw: String): String = when (raw.uppercase()) {
        "QRIS" -> "QRIS"
        "BANK_TRANSFER" -> "Transfer Bank"
        else -> "Tunai"
    }

    private fun buildCopy(
        eventType: String,
        queueCode: String,
        customerName: String,
        modeLabel: String,
        payLabel: String
    ): Pair<String, String> {
        val codePrefix = if (queueCode.isNotBlank()) "[$queueCode] " else ""
        val name = customerName.ifBlank { "Pelanggan" }
        return when (eventType.uppercase()) {
            "PAYMENT_PROOF_UPLOADED" -> {
                "${codePrefix}Bukti Bayar Masuk" to "$name • $modeLabel • $payLabel — segera validasi"
            }
            "ORDER_EDITED" -> {
                "${codePrefix}Pesanan Diubah" to "$name • $modeLabel"
            }
            "ORDER_DELETED" -> {
                "${codePrefix}Pesanan Dihapus" to "$name • $modeLabel"
            }
            else -> {
                "${codePrefix}Pesanan Baru Masuk!" to "$name • $modeLabel • $payLabel"
            }
        }
    }

    private fun showSystemHeadsUpNotification(context: Context, alert: OrderPopupAlert) {
        ensureChannel(context)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_PESANAN, true)
            putExtra(EXTRA_FOCUS_ORDER_ID, alert.orderId)
        }
        val notifId = alert.eventId.hashCode()
        val pendingIntent = PendingIntent.getActivity(
            context,
            notifId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_sync_warning)
            .setContentTitle(alert.title)
            .setContentText(alert.body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(alert.body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        runCatching {
            activeNotifIds.add(notifId)
            NotificationManagerCompat.from(context).notify(notifId, notification)
        }
    }
}
