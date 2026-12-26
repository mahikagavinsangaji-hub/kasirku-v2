package com.example.sync

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.RingtoneManager
import android.media.ToneGenerator
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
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
enum class OrderNotifTone(val label: String) {
    DING_DONG("Ding-Dong"),
    CHIME_POS("Chime Kasir"),
    ALARM_LOUD("Kencang (Alarm)"),
    SYSTEM_DEFAULT("Default HP")
}

data class OrderNotifSettings(
    val soundEnabled: Boolean = true,
    val vibrateEnabled: Boolean = true,
    val volume: Int = 90,
    val tone: OrderNotifTone = OrderNotifTone.DING_DONG,
    val estimatedPrepMinutes: Int = 15
)

object OrderNotificationHelper {

    const val CHANNEL_ID = "kasir_ku_new_orders_v2"
    const val PUSH_FALLBACK_CHANNEL_ID = "kasir_ku_push_alert_v2"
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
    private const val KEY_NOTIFIED_ORDER_IDS = "notified_order_ids_csv"
    private const val KEY_SOUND_ENABLED = "order_notif_sound_enabled"
    private const val KEY_VIBRATE_ENABLED = "order_notif_vibrate_enabled"
    private const val KEY_VOLUME = "order_notif_volume"
    private const val KEY_TONE = "order_notif_tone"
    private const val KEY_PREP_MINUTES = "order_estimated_prep_minutes"
    private const val MAX_NOTIFIED_ORDER_IDS = 300

    private val activeNotifIds: MutableSet<Int> = Collections.synchronizedSet(mutableSetOf())

    private val seenInMemory: MutableSet<String> =
        Collections.synchronizedSet(object : LinkedHashMap<String, Boolean>(128, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Boolean>?): Boolean = size > 200
        }.let { Collections.newSetFromMap(it) })

    private val notifiedOrderIdsLock = Any()
    private var notifiedOrderIdsCache: LinkedHashSet<String>? = null

    private fun notifPrefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREF_NOTIF_STATE, Context.MODE_PRIVATE)

    fun getOrderNotifSettings(context: Context): OrderNotifSettings {
        val sp = notifPrefs(context)
        val rawTone = sp.getString(KEY_TONE, OrderNotifTone.DING_DONG.name).orEmpty()
        val parsedTone = OrderNotifTone.entries.firstOrNull { it.name == rawTone } ?: OrderNotifTone.DING_DONG
        return OrderNotifSettings(
            soundEnabled = sp.getBoolean(KEY_SOUND_ENABLED, true),
            vibrateEnabled = sp.getBoolean(KEY_VIBRATE_ENABLED, true),
            volume = sp.getInt(KEY_VOLUME, 90).coerceIn(10, 100),
            tone = parsedTone,
            estimatedPrepMinutes = sp.getInt(KEY_PREP_MINUTES, 15).coerceIn(5, 120)
        )
    }

    fun saveOrderNotifSettings(context: Context, settings: OrderNotifSettings) {
        notifPrefs(context).edit()
            .putBoolean(KEY_SOUND_ENABLED, settings.soundEnabled)
            .putBoolean(KEY_VIBRATE_ENABLED, settings.vibrateEnabled)
            .putInt(KEY_VOLUME, settings.volume.coerceIn(10, 100))
            .putString(KEY_TONE, settings.tone.name)
            .putInt(KEY_PREP_MINUTES, settings.estimatedPrepMinutes.coerceIn(5, 120))
            .apply()
    }

    fun playOrderNotificationFeedback(context: Context, settings: OrderNotifSettings = getOrderNotifSettings(context)) {
        val appContext = context.applicationContext
        if (settings.vibrateEnabled) {
            runCatching {
                val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    (appContext.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
                } else {
                    @Suppress("DEPRECATION")
                    appContext.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    vibrator?.vibrate(VibrationEffect.createWaveform(longArrayOf(0L, 180L, 90L, 220L), -1))
                } else {
                    @Suppress("DEPRECATION")
                    vibrator?.vibrate(longArrayOf(0L, 180L, 90L, 220L), -1)
                }
            }
        }
        if (!settings.soundEnabled) return
        if (settings.tone == OrderNotifTone.SYSTEM_DEFAULT) {
            runCatching {
                val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                RingtoneManager.getRingtone(appContext, uri)?.play()
            }
            return
        }
        Thread {
            var gen: ToneGenerator? = null
            try {
                val vol = settings.volume.coerceIn(10, 100)
                gen = ToneGenerator(AudioManager.STREAM_ALARM, vol)
                when (settings.tone) {
                    OrderNotifTone.DING_DONG -> {
                        gen.startTone(ToneGenerator.TONE_PROP_BEEP2, 220)
                        Thread.sleep(240)
                        gen.startTone(ToneGenerator.TONE_PROP_ACK, 300)
                        Thread.sleep(340)
                    }
                    OrderNotifTone.CHIME_POS -> {
                        gen.startTone(ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD, 180)
                        Thread.sleep(200)
                        gen.startTone(ToneGenerator.TONE_PROP_BEEP, 220)
                        Thread.sleep(260)
                    }
                    OrderNotifTone.ALARM_LOUD -> {
                        gen.startTone(ToneGenerator.TONE_CDMA_EMERGENCY_RINGBACK, 360)
                        Thread.sleep(390)
                        gen.startTone(ToneGenerator.TONE_PROP_BEEP2, 260)
                        Thread.sleep(300)
                    }
                    OrderNotifTone.SYSTEM_DEFAULT -> Unit
                }
            } catch (_: Throwable) {
                // Abaikan bila perangkat membatasi audio
            } finally {
                runCatching { gen?.release() }
            }
        }.start()
    }

    private fun markOrderNotifiedOnce(context: Context, orderId: String): Boolean {
        val cleanId = orderId.trim()
        if (cleanId.isBlank()) return false
        synchronized(notifiedOrderIdsLock) {
            val prefs = notifPrefs(context)
            val set = notifiedOrderIdsCache ?: LinkedHashSet<String>().apply {
                val raw = prefs.getString(KEY_NOTIFIED_ORDER_IDS, "").orEmpty()
                raw.split(',').map { it.trim() }.filter { it.isNotBlank() }.forEach { add(it) }
                notifiedOrderIdsCache = this
            }
            if (cleanId in set) {
                return false
            }
            set.add(cleanId)
            while (set.size > MAX_NOTIFIED_ORDER_IDS) {
                val iter = set.iterator()
                if (iter.hasNext()) {
                    iter.next()
                    iter.remove()
                } else {
                    break
                }
            }
            prefs.edit().putString(KEY_NOTIFIED_ORDER_IDS, set.joinToString(",")).apply()
            return true
        }
    }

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
        // Hentikan banner/suara notifikasi aktif, tetapi biarkan angka badge tetap menunjukkan jumlah pesanan online yang belum selesai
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
                            sbn.notification.channelId == CHANNEL_ID || sbn.notification.channelId == PUSH_FALLBACK_CHANNEL_ID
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
        }
        // Selalu tampilkan jumlah pesanan online yang belum selesai
        _unreadOrderCount.value = activeOrders.size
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
            if (manager.getNotificationChannel(CHANNEL_ID) == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    context.getString(R.string.notif_channel_orders_name),
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = context.getString(R.string.notif_channel_orders_desc)
                    enableVibration(true)
                    vibrationPattern = longArrayOf(0L, 220L, 120L, 220L)
                    // Suara diputar terkontrol melalui playOrderNotificationFeedback sesuai volume & nada pilihan kasir
                    setSound(null, null)
                    setShowBadge(true)
                }
                manager.createNotificationChannel(channel)
            }
            if (manager.getNotificationChannel(PUSH_FALLBACK_CHANNEL_ID) == null) {
                val soundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                val audioAttrs = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_NOTIFICATION_EVENT)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
                val pushChannel = NotificationChannel(
                    PUSH_FALLBACK_CHANNEL_ID,
                    "${context.getString(R.string.notif_channel_orders_name)} (Push Latar)",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "Cadangan notifikasi push bersuara saat aplikasi tertutup penuh."
                    enableVibration(true)
                    vibrationPattern = longArrayOf(0L, 250L, 120L, 250L)
                    setSound(soundUri, audioAttrs)
                    setShowBadge(true)
                }
                manager.createNotificationChannel(pushChannel)
            }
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
                val isNewOrderEvent = eventType.equals("NEW_ORDER", ignoreCase = true)
                val shouldNotifyOnce = isNewOrderEvent && markOrderNotifiedOnce(context.applicationContext, orderId)
                if (shouldNotifyOnce) {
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
            }
            if (rowId != -1L && eventType.equals("NEW_ORDER", ignoreCase = true)) {
                refreshUnreadFromDb(context.applicationContext)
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
        val notifId = ("order_${alert.orderId.ifBlank { alert.eventId }}").hashCode()
        val pendingIntent = PendingIntent.getActivity(
            context,
            notifId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val orderNotifSettings = getOrderNotifSettings(context)
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_sync_warning)
            .setContentTitle(alert.title)
            .setContentText(alert.body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(alert.body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setSilent(true)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        runCatching {
            activeNotifIds.add(notifId)
            NotificationManagerCompat.from(context).notify(notifId, notification)
            playOrderNotificationFeedback(context, orderNotifSettings)
        }
    }
}
