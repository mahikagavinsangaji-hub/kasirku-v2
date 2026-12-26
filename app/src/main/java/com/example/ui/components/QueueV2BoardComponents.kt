package com.example.ui.components

import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.EventSeat
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.KasirDatabase
import com.example.data.local.QueueOrderEntity
import com.example.data.local.ReservationEntity
import com.example.data.local.SessionPreferences
import com.example.data.remote.V2ApiClient
import com.example.sync.QueueV2SyncManager
import com.example.ui.theme.DangerRed
import com.example.ui.theme.DangerRedContainer
import com.example.ui.theme.PrimaryBlue
import com.example.ui.theme.PrimaryBlueContainer
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SlateBorder
import com.example.ui.theme.SlateTextMuted
import com.example.ui.theme.SlateTextPrimary
import com.example.ui.theme.SlateTextSecondary
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.SuccessGreenContainer
import com.example.ui.theme.WarningAmber
import com.example.ui.theme.WarningAmberContainer
import com.example.util.Formatters
import com.example.util.WhatsAppManager
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

private val QUEUE_FILTER_TABS = listOf(
    "SEMUA" to "Aktif",
    "WAITING" to "Konfirmasi & Bayar",
    "DIPROSES" to "Diproses",
    "SIAP_DIAMBIL" to "Siap",
    "CLOSED" to "Ditolak/Batal"
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun QueueV2BoardContent(
    focusOrderId: String?,
    onClearFocus: () -> Unit,
    onFeedback: (String) -> Unit,
    onOrderCompleted: (QueueOrderEntity) -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val dao = remember(context) { KasirDatabase.getInstance(context).queueV2Dao() }
    val prefs = remember(context) { SessionPreferences(context) }

    val queueOrders by dao.observeAllQueueOrders().collectAsStateWithLifecycle(initialValue = emptyList())
    val reservations by dao.observeReservations().collectAsStateWithLifecycle(initialValue = emptyList())
    val isSyncing by QueueV2SyncManager.isSyncing.collectAsStateWithLifecycle()
    val syncStatusText by QueueV2SyncManager.lastSyncMessage.collectAsStateWithLifecycle()

    var selectedFilter by remember { mutableStateOf("SEMUA") }
    var searchQuery by remember { mutableStateOf("") }
    var detailDialogOrder by remember { mutableStateOf<QueueOrderEntity?>(null) }
    var proofDialogOrder by remember { mutableStateOf<QueueOrderEntity?>(null) }
    var rejectDialogOrder by remember { mutableStateOf<QueueOrderEntity?>(null) }
    var showReservationsDialog by remember { mutableStateOf(false) }
    var nowTickMs by remember { mutableStateOf(System.currentTimeMillis()) }
    val latestQueueOrders by androidx.compose.runtime.rememberUpdatedState(queueOrders)

    val hasAwaitingProof = remember(queueOrders) {
        queueOrders.any { !it.isDeleted && it.orderStatus == "MENUNGGU_UPLOAD_BUKTI" }
    }

    LaunchedEffect(Unit) {
        QueueV2SyncManager.syncOrdersNow(context)
        QueueV2SyncManager.syncReservationsNow(context)
        while (isActive) {
            delay(15_000L)
            QueueV2SyncManager.syncOrdersNow(context)
        }
    }

    LaunchedEffect(hasAwaitingProof) {
        if (!hasAwaitingProof) return@LaunchedEffect
        var triggeredExpirySync = false
        while (isActive) {
            val now = System.currentTimeMillis()
            nowTickMs = now
            val anyExpired = latestQueueOrders.any {
                !it.isDeleted &&
                    it.orderStatus == "MENUNGGU_UPLOAD_BUKTI" &&
                    it.updatedAtMs > 0L &&
                    (now - it.updatedAtMs) >= 300_000L
            }
            if (anyExpired && !triggeredExpirySync) {
                triggeredExpirySync = true
                QueueV2SyncManager.syncOrdersNow(context)
            } else if (!anyExpired) {
                triggeredExpirySync = false
            }
            delay(1_000L)
        }
    }

    val filteredOrders = remember(queueOrders, selectedFilter, searchQuery) {
        val q = searchQuery.trim().lowercase()
        queueOrders
            .filter { order ->
                // Pesanan yang sudah SELESAI hilang dari antrean online & otomatis masuk Riwayat Transaksi
                if (order.orderStatus.equals("SELESAI", ignoreCase = true)) return@filter false
                if (order.isDeleted) return@filter false
                val matchesTab = when (selectedFilter) {
                    "WAITING" -> order.orderStatus in setOf(
                        "MENUNGGU_VALIDASI",
                        "MENUNGGU_VALIDASI_BAYAR",
                        "MENUNGGU_UPLOAD_BUKTI"
                    )
                    "DIPROSES" -> order.orderStatus == "DIPROSES"
                    "SIAP_DIAMBIL" -> order.orderStatus == "SIAP_DIAMBIL"
                    "CLOSED" -> order.orderStatus in setOf("DITOLAK", "DIBATALKAN")
                    else -> order.isActiveQueueOrder()
                }
                val matchesSearch = q.isEmpty() ||
                    order.queueCode.lowercase().contains(q) ||
                    order.customerName.lowercase().contains(q) ||
                    order.customerWhatsapp.lowercase().contains(q) ||
                    order.tableCode.lowercase().contains(q) ||
                    order.displayItemsSummary().any { it.lowercase().contains(q) }
                matchesTab && matchesSearch
            }
            .sortedWith(compareByDescending<QueueOrderEntity> { it.queueDate }.thenBy { it.queueSeq })
    }

    fun applyOrderStatus(order: QueueOrderEntity, newStatus: String, reason: String = "") {
        scope.launch {
            val token = prefs.getAuthToken()
            val updatedOrder = order.copy(
                orderStatus = newStatus,
                paymentStatus = when (newStatus) {
                    "MENUNGGU_UPLOAD_BUKTI" -> "WAITING_PROOF"
                    "DIPROSES", "SIAP_DIAMBIL", "SELESAI" -> "PAID"
                    "DITOLAK" -> "REJECTED"
                    else -> order.paymentStatus
                },
                rejectionReason = reason.ifBlank { order.rejectionReason },
                updatedAtMs = System.currentTimeMillis()
            )
            if (token.isNotBlank()) {
                runCatching {
                    V2ApiClient.updateOrderStatus(
                        baseUrl = prefs.getApiBaseUrl(),
                        authToken = token,
                        orderId = order.id,
                        targetStatus = newStatus,
                        reason = reason,
                        clientKey = prefs.getApiClientKey()
                    )
                }.onSuccess {
                    dao.upsertQueueOrder(updatedOrder)
                    if (newStatus == "SELESAI") {
                        onOrderCompleted(updatedOrder)
                    } else {
                        onFeedback("Status ${order.queueCode.ifBlank { order.id }} diubah ke ${updatedOrder.statusLabel()}.")
                    }
                    if (detailDialogOrder?.id == order.id) {
                        detailDialogOrder = if (newStatus == "SELESAI") null else updatedOrder
                    }
                }.onFailure { err ->
                    onFeedback(err.message ?: "Gagal memperbarui status pesanan.")
                }
            } else {
                dao.upsertQueueOrder(updatedOrder)
                if (newStatus == "SELESAI") {
                    onOrderCompleted(updatedOrder)
                } else {
                    onFeedback("Status lokal diubah ke ${updatedOrder.statusLabel()}.")
                }
                if (detailDialogOrder?.id == order.id) {
                    detailDialogOrder = if (newStatus == "SELESAI") null else updatedOrder
                }
            }
        }
    }

    fun openCustomerWa(order: QueueOrderEntity) {
        val rawWa = order.customerWhatsapp.trim()
        if (rawWa.isBlank()) {
            onFeedback("Nomor WhatsApp pelanggan belum diisi.")
            return
        }
        val code = order.queueCode.ifBlank { order.id.takeLast(5) }
        val greeting = buildString {
            append("Halo Kak")
            if (order.customerName.isNotBlank()) append(" ${order.customerName.trim()}")
            append(", terkait pesanan #$code: ")
        }
        WhatsAppManager.openWhatsAppChatWithMessage(
            context = context,
            rawPhone = rawWa,
            message = greeting,
            preferBusiness = false
        ).onFailure { err ->
            onFeedback("Gagal membuka WhatsApp: ${err.message}")
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Surface(color = PureWhite, shadowElevation = 1.dp) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Cari antrean / nama / WA / meja", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("queue_v2_search_input")
                    )
                    OutlinedButton(
                        onClick = { showReservationsDialog = true },
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("queue_v2_reservations_btn")
                    ) {
                        Icon(Icons.Default.EventSeat, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Reservasi", maxLines = 1, softWrap = false)
                    }
                    IconButton(
                        onClick = {
                            scope.launch {
                                QueueV2SyncManager.syncOrdersNow(context)
                                QueueV2SyncManager.syncReservationsNow(context)
                            }
                        },
                        enabled = !isSyncing,
                        modifier = Modifier.testTag("queue_v2_refresh_btn")
                    ) {
                        if (isSyncing) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Default.Refresh, contentDescription = "Segarkan Antrean", tint = PrimaryBlue)
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    QUEUE_FILTER_TABS.forEach { (key, label) ->
                        FilterChip(
                            selected = selectedFilter == key,
                            onClick = { selectedFilter = key },
                            label = { Text(label, maxLines = 1, softWrap = false) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = PrimaryBlueContainer,
                                selectedLabelColor = PrimaryBlue
                            ),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("queue_v2_filter_${key.lowercase()}")
                        )
                    }
                }

                if (syncStatusText.isNotBlank()) {
                    Text(
                        text = syncStatusText,
                        style = MaterialTheme.typography.labelSmall,
                        color = SlateTextMuted,
                        maxLines = 2
                    )
                }
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (filteredOrders.isEmpty()) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = PureWhite),
                        border = BorderStroke(1.dp, SlateBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "Belum ada antrean pesanan online/reservasi.",
                                style = MaterialTheme.typography.titleSmall,
                                color = SlateTextPrimary
                            )
                            Text(
                                text = "Pesanan dari QR Meja, Web Self-Order (Tunai/QRIS/Transfer Toko), serta Reservasi yang Check-In akan otomatis masuk ke sini secara berurutan (FIFO).",
                                style = MaterialTheme.typography.bodySmall,
                                color = SlateTextMuted
                            )
                        }
                    }
                }
            } else {
                items(filteredOrders, key = { it.id }) { order ->
                    val isFocused = !focusOrderId.isNullOrBlank() && order.id == focusOrderId
                    val isWaiting = order.orderStatus in setOf(
                        "MENUNGGU_VALIDASI",
                        "MENUNGGU_VALIDASI_BAYAR",
                        "MENUNGGU_UPLOAD_BUKTI"
                    )
                    val isDone = order.orderStatus == "SELESAI"
                    val isClosedBad = order.orderStatus in setOf("DITOLAK", "DIBATALKAN")

                    val statusBg = when {
                        isDone -> SuccessGreenContainer
                        isClosedBad -> DangerRedContainer
                        isWaiting -> WarningAmberContainer
                        else -> PrimaryBlueContainer
                    }
                    val statusFg = when {
                        isDone -> SuccessGreen
                        isClosedBad -> DangerRed
                        isWaiting -> WarningAmber
                        else -> PrimaryBlue
                    }

                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = PureWhite),
                        border = BorderStroke(
                            width = if (isFocused) 2.5.dp else 1.dp,
                            color = if (isFocused) PrimaryBlue else SlateBorder
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { detailDialogOrder = order }
                            .testTag("queue_v2_card_${order.id}")
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Surface(
                                        color = PrimaryBlueContainer,
                                        shape = RoundedCornerShape(10.dp)
                                    ) {
                                        Text(
                                            text = order.queueCode.ifBlank { "#${order.queueSeq}" },
                                            style = MaterialTheme.typography.titleLarge,
                                            fontWeight = FontWeight.Black,
                                            color = PrimaryBlue,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                        )
                                    }
                                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(
                                            text = order.customerName.ifBlank { "Pelanggan" },
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = SlateTextPrimary,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = buildString {
                                                append(order.serviceModeLabel())
                                                if (order.customerWhatsapp.isNotBlank()) append(" • ${order.customerWhatsapp}")
                                            },
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Medium,
                                            color = SlateTextPrimary
                                        )
                                    }
                                }
                                Surface(color = statusBg, shape = RoundedCornerShape(8.dp)) {
                                    Text(
                                        text = order.statusLabel(),
                                        color = statusFg,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                    )
                                }
                            }

                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Surface(color = SlateBorder.copy(alpha = 0.45f), shape = RoundedCornerShape(6.dp)) {
                                    Text(
                                        text = order.paymentMethodLabel(),
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = SlateTextPrimary,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                                if (order.isEdited) {
                                    Surface(color = WarningAmberContainer, shape = RoundedCornerShape(6.dp)) {
                                        Text(
                                            text = "Diedit",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = WarningAmber,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                                if (order.isDeleted) {
                                    Surface(color = DangerRedContainer, shape = RoundedCornerShape(6.dp)) {
                                        Text(
                                            text = "Dihapus",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = DangerRed,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                                if (isFocused) {
                                    TextButton(
                                        onClick = onClearFocus,
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                        modifier = Modifier.heightIn(min = 32.dp)
                                    ) {
                                        Text("Sorotan Baru", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }

                            if (order.customerNote.isNotBlank()) {
                                Surface(
                                    color = PrimaryBlueContainer.copy(alpha = 0.55f),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = "Ket. ${order.customerNote}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = PrimaryBlue,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                    )
                                }
                            }

                            val itemsSummary = remember(order.itemsJson) { order.displayItemsSummary() }
                            if (itemsSummary.isNotEmpty()) {
                                HorizontalDivider(color = SlateBorder)
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    itemsSummary.take(6).forEach { line ->
                                        Text(
                                            text = line,
                                            style = MaterialTheme.typography.bodyLarge,
                                            fontWeight = FontWeight.SemiBold,
                                            color = SlateTextPrimary
                                        )
                                    }
                                    if (itemsSummary.size > 6) {
                                        Text(
                                            text = "+${itemsSummary.size - 6} item lainnya (ketuk kartu untuk detail)",
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.Medium,
                                            color = PrimaryBlue
                                        )
                                    }
                                }
                            }

                            if (order.rejectionReason.isNotBlank()) {
                                val reasonPrefix = if (order.orderStatus.equals("DIBATALKAN", true)) "Alasan Batal" else "Catatan Penolakan"
                                Text(
                                    text = "$reasonPrefix: ${order.rejectionReason}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = DangerRed
                                )
                            }

                            HorizontalDivider(color = SlateBorder)

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = Formatters.rupiah(order.grandTotal),
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Black,
                                    color = PrimaryBlue
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    if (order.hasProof || order.orderStatus == "MENUNGGU_VALIDASI_BAYAR") {
                                        OutlinedButton(
                                            onClick = { proofDialogOrder = order },
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier
                                                .heightIn(min = 48.dp)
                                                .testTag("queue_v2_proof_btn_${order.id}")
                                        ) {
                                            Icon(Icons.Default.Image, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Bukti Bayar", maxLines = 1)
                                        }
                                    }

                                    when (order.orderStatus) {
                                        "MENUNGGU_VALIDASI" -> {
                                            if (order.customerWhatsapp.isNotBlank()) {
                                                OutlinedButton(
                                                    onClick = { openCustomerWa(order) },
                                                    shape = RoundedCornerShape(10.dp),
                                                    border = BorderStroke(1.2.dp, SuccessGreen),
                                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = SuccessGreen),
                                                    contentPadding = PaddingValues(horizontal = 12.dp),
                                                    modifier = Modifier
                                                        .heightIn(min = 48.dp)
                                                        .testTag("queue_v2_wa_btn_${order.id}")
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.AutoMirrored.Filled.Send,
                                                        contentDescription = "Hubungi Pelanggan via WhatsApp",
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                    Spacer(Modifier.width(4.dp))
                                                    Text("WA", fontWeight = FontWeight.Bold, maxLines = 1)
                                                }
                                            }
                                            OutlinedButton(
                                                onClick = { rejectDialogOrder = order },
                                                shape = RoundedCornerShape(10.dp),
                                                colors = ButtonDefaults.outlinedButtonColors(contentColor = DangerRed),
                                                modifier = Modifier
                                                    .heightIn(min = 48.dp)
                                                    .testTag("queue_v2_reject_btn_${order.id}")
                                            ) { Text("Tolak", fontWeight = FontWeight.Bold) }
                                            if (order.isNonCash()) {
                                                Button(
                                                    onClick = { applyOrderStatus(order, "MENUNGGU_UPLOAD_BUKTI") },
                                                    shape = RoundedCornerShape(10.dp),
                                                    modifier = Modifier.heightIn(min = 48.dp)
                                                ) { Text("Terima Pesanan", fontWeight = FontWeight.Bold) }
                                            } else {
                                                Button(
                                                    onClick = { applyOrderStatus(order, "DIPROSES") },
                                                    shape = RoundedCornerShape(10.dp),
                                                    modifier = Modifier.heightIn(min = 48.dp)
                                                ) { Text("Terima & Proses", fontWeight = FontWeight.Bold) }
                                            }
                                        }
                                        "MENUNGGU_UPLOAD_BUKTI" -> {
                                            if (order.customerWhatsapp.isNotBlank()) {
                                                OutlinedButton(
                                                    onClick = { openCustomerWa(order) },
                                                    shape = RoundedCornerShape(10.dp),
                                                    border = BorderStroke(1.2.dp, SuccessGreen),
                                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = SuccessGreen),
                                                    contentPadding = PaddingValues(horizontal = 12.dp),
                                                    modifier = Modifier
                                                        .heightIn(min = 48.dp)
                                                        .testTag("queue_v2_wa_btn_${order.id}")
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.AutoMirrored.Filled.Send,
                                                        contentDescription = "Hubungi Pelanggan via WhatsApp",
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                    Spacer(Modifier.width(4.dp))
                                                    Text("WA", fontWeight = FontWeight.Bold, maxLines = 1)
                                                }
                                            }
                                            val remainMs = (order.updatedAtMs + 300_000L - nowTickMs).coerceAtLeast(0L)
                                            val mins = (remainMs / 60_000L).toInt()
                                            val secs = ((remainMs % 60_000L) / 1000L).toInt()
                                            val labelText = if (remainMs > 0L) {
                                                String.format(Locale.ROOT, "Batas bayar %02d:%02d", mins, secs)
                                            } else {
                                                "Kedaluwarsa — sinkron..."
                                            }
                                            Surface(
                                                color = if (remainMs <= 60_000L) DangerRedContainer else WarningAmberContainer,
                                                shape = RoundedCornerShape(8.dp)
                                            ) {
                                                Text(
                                                    text = labelText,
                                                    color = if (remainMs <= 60_000L) DangerRed else WarningAmber,
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = FontWeight.Bold,
                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                                )
                                            }
                                        }
                                        "DIPROSES" -> {
                                            if (order.customerWhatsapp.isNotBlank()) {
                                                OutlinedButton(
                                                    onClick = { openCustomerWa(order) },
                                                    shape = RoundedCornerShape(10.dp),
                                                    border = BorderStroke(1.2.dp, SuccessGreen),
                                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = SuccessGreen),
                                                    contentPadding = PaddingValues(horizontal = 12.dp),
                                                    modifier = Modifier
                                                        .heightIn(min = 48.dp)
                                                        .testTag("queue_v2_wa_btn_${order.id}")
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.AutoMirrored.Filled.Send,
                                                        contentDescription = "Hubungi Pelanggan via WhatsApp",
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                    Spacer(Modifier.width(4.dp))
                                                    Text("WA", fontWeight = FontWeight.Bold, maxLines = 1)
                                                }
                                            }
                                            Button(
                                                onClick = { applyOrderStatus(order, "SIAP_DIAMBIL") },
                                                shape = RoundedCornerShape(10.dp),
                                                modifier = Modifier.heightIn(min = 48.dp)
                                            ) { Text(order.readyLabel(), fontWeight = FontWeight.Bold) }
                                        }
                                        "SIAP_DIAMBIL" -> {
                                            if (order.customerWhatsapp.isNotBlank()) {
                                                OutlinedButton(
                                                    onClick = { openCustomerWa(order) },
                                                    shape = RoundedCornerShape(10.dp),
                                                    border = BorderStroke(1.2.dp, SuccessGreen),
                                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = SuccessGreen),
                                                    contentPadding = PaddingValues(horizontal = 12.dp),
                                                    modifier = Modifier
                                                        .heightIn(min = 48.dp)
                                                        .testTag("queue_v2_wa_btn_${order.id}")
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.AutoMirrored.Filled.Send,
                                                        contentDescription = "Hubungi Pelanggan via WhatsApp",
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                    Spacer(Modifier.width(4.dp))
                                                    Text("WA", fontWeight = FontWeight.Bold, maxLines = 1)
                                                }
                                            }
                                            Button(
                                                onClick = { applyOrderStatus(order, "SELESAI") },
                                                colors = ButtonDefaults.buttonColors(containerColor = SuccessGreen),
                                                shape = RoundedCornerShape(10.dp),
                                                modifier = Modifier.heightIn(min = 48.dp)
                                            ) { Text("Selesai", fontWeight = FontWeight.Bold) }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (detailDialogOrder != null) {
        val target = detailDialogOrder!!
        QueueOrderDetailDialog(
            order = target,
            onDismiss = { detailDialogOrder = null },
            onOpenWa = { openCustomerWa(target) },
            onOpenProof = {
                detailDialogOrder = null
                proofDialogOrder = target
            },
            onReject = {
                detailDialogOrder = null
                rejectDialogOrder = target
            },
            onAdvanceStatus = { nextStatus ->
                applyOrderStatus(target, nextStatus)
            }
        )
    }

    if (proofDialogOrder != null) {
        val target = proofDialogOrder!!
        PaymentProofReviewDialog(
            order = target,
            onDismiss = { proofDialogOrder = null },
            onDecision = { decision, reason ->
                scope.launch {
                    val token = prefs.getAuthToken()
                    if (token.isNotBlank()) {
                        runCatching {
                            V2ApiClient.verifyOrderPayment(
                                baseUrl = prefs.getApiBaseUrl(),
                                authToken = token,
                                orderId = target.id,
                                decision = decision,
                                reason = reason,
                                clientKey = prefs.getApiClientKey()
                            )
                        }.onSuccess {
                            val newOrderStatus = if (decision == "APPROVE") "DIPROSES" else "MENUNGGU_UPLOAD_BUKTI"
                            val newPayStatus = if (decision == "APPROVE") "PAID" else "REJECTED"
                            dao.upsertQueueOrder(
                                target.copy(
                                    orderStatus = newOrderStatus,
                                    paymentStatus = newPayStatus,
                                    rejectionReason = reason,
                                    updatedAtMs = System.currentTimeMillis()
                                )
                            )
                            proofDialogOrder = null
                            onFeedback(if (decision == "APPROVE") "Bukti bayar disetujui — pesanan diproses." else "Bukti bayar ditolak — pelanggan diminta unggah ulang.")
                        }.onFailure { err ->
                            onFeedback(err.message ?: "Gagal memvalidasi bukti pembayaran.")
                        }
                    } else {
                        onFeedback("Login ke server diperlukan untuk validasi bukti pembayaran.")
                    }
                }
            }
        )
    }

    if (rejectDialogOrder != null) {
        val target = rejectDialogOrder!!
        var reasonText by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { rejectDialogOrder = null },
            title = { Text("Tolak Pesanan ${target.queueCode}?") },
            text = {
                OutlinedTextField(
                    value = reasonText,
                    onValueChange = { reasonText = it },
                    label = { Text("Alasan Penolakan (wajib)") },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        rejectDialogOrder = null
                        applyOrderStatus(target, "DITOLAK", reasonText.trim())
                    },
                    enabled = reasonText.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = DangerRed)
                ) { Text("Tolak Pesanan") }
            },
            dismissButton = {
                TextButton(onClick = { rejectDialogOrder = null }) { Text("Batal") }
            }
        )
    }

    if (showReservationsDialog) {
        ReservationsQuickDialog(
            reservations = reservations,
            onDismiss = { showReservationsDialog = false },
            onAddReservation = { newRsv ->
                scope.launch {
                    val token = prefs.getAuthToken()
                    if (token.isNotBlank()) {
                        runCatching {
                            val id = V2ApiClient.upsertReservation(
                                baseUrl = prefs.getApiBaseUrl(),
                                authToken = token,
                                reservation = newRsv,
                                clientKey = prefs.getApiClientKey()
                            )
                            dao.upsertReservation(newRsv.copy(id = id, pendingSync = false))
                        }.onSuccess {
                            onFeedback("Reservasi berhasil disimpan.")
                        }.onFailure {
                            dao.upsertReservation(newRsv.copy(pendingSync = true))
                            onFeedback("Reservasi disimpan lokal (menunggu koneksi server v2).")
                        }
                    } else {
                        dao.upsertReservation(newRsv.copy(pendingSync = true))
                        onFeedback("Reservasi disimpan lokal.")
                    }
                }
            },
            onCheckIn = { rsv ->
                scope.launch {
                    val token = prefs.getAuthToken()
                    if (token.isNotBlank()) {
                        runCatching {
                            V2ApiClient.checkInReservation(
                                baseUrl = prefs.getApiBaseUrl(),
                                authToken = token,
                                reservationId = rsv.id,
                                note = rsv.notes,
                                clientKey = prefs.getApiClientKey()
                            )
                        }.onSuccess {
                            dao.upsertReservation(rsv.copy(status = "CHECKED_IN", updatedAtMs = System.currentTimeMillis()))
                            QueueV2SyncManager.syncOrdersNow(context)
                            showReservationsDialog = false
                            onFeedback("Check-In berhasil — tiket masuk ke Menu Pesanan.")
                        }.onFailure { err ->
                            onFeedback(err.message ?: "Gagal check-in reservasi.")
                        }
                    } else {
                        onFeedback("Login ke server v2 diperlukan untuk konversi reservasi otomatis.")
                    }
                }
            }
        )
    }
}

@Composable
private fun QueueOrderDetailDialog(
    order: QueueOrderEntity,
    onDismiss: () -> Unit,
    onOpenWa: (String) -> Unit,
    onOpenProof: () -> Unit,
    onReject: () -> Unit,
    onAdvanceStatus: (String) -> Unit
) {
    val lineItems = remember(order.itemsJson) { order.parseOrderItems() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Detail Pesanan ${order.queueCode.ifBlank { "#${order.queueSeq}" }}",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Surface(color = PrimaryBlueContainer, shape = RoundedCornerShape(8.dp)) {
                    Text(
                        text = order.statusLabel(),
                        color = PrimaryBlue,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    color = PrimaryBlueContainer.copy(alpha = 0.28f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = order.customerName.ifBlank { "Pelanggan Online" },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = SlateTextPrimary
                        )
                        Text(
                            text = "${order.sourceReportLabel()} • ${order.serviceModeLabel()}",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            color = SlateTextPrimary
                        )
                        Text(
                            text = "Pembayaran: ${order.paymentMethodLabel()}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = SlateTextSecondary
                        )
                        if (order.customerWhatsapp.isNotBlank()) {
                            TextButton(
                                onClick = { onOpenWa(order.customerWhatsapp) },
                                contentPadding = PaddingValues(horizontal = 0.dp, vertical = 0.dp),
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Text(
                                    "WhatsApp: ${order.customerWhatsapp} (Chat)",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = SuccessGreen
                                )
                            }
                        }
                    }
                }

                if (order.customerNote.isNotBlank()) {
                    Text(
                        text = "Ket. ${order.customerNote}",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = PrimaryBlue
                    )
                }
                if (order.rejectionReason.isNotBlank()) {
                    Text(
                        text = "Alasan Penolakan: ${order.rejectionReason}",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = DangerRed
                    )
                }

                HorizontalDivider(color = SlateBorder)
                Text(
                    text = "Daftar Produk Dipesan (${lineItems.sumOf { it.qty }} item)",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = SlateTextPrimary
                )
                if (lineItems.isEmpty()) {
                    Text(
                        text = "Rincian produk belum tersedia dari server.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = SlateTextMuted
                    )
                } else {
                    lineItems.forEach { item ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                Text(
                                    text = "${item.qty}x ${item.name}",
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = SlateTextPrimary
                                )
                                if (item.variantName.isNotBlank()) {
                                    Text(
                                        text = "Varian: ${item.variantName}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = SlateTextSecondary
                                    )
                                }
                                if (item.note.isNotBlank()) {
                                    Text(
                                        text = "Catatan: ${item.note}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = PrimaryBlue
                                    )
                                }
                                if (item.unitPrice > 0L) {
                                    Text(
                                        text = "${Formatters.rupiah(item.unitPrice)} / pcs",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = SlateTextMuted
                                    )
                                }
                            }
                            Text(
                                text = Formatters.rupiah(item.lineTotal),
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.ExtraBold,
                                color = SlateTextPrimary
                            )
                        }
                        HorizontalDivider(color = SlateBorder.copy(alpha = 0.5f))
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Total Pesanan", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        Formatters.rupiah(order.grandTotal),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Black,
                        color = PrimaryBlue
                    )
                }

                if (order.hasProof || order.orderStatus == "MENUNGGU_VALIDASI_BAYAR") {
                    OutlinedButton(
                        onClick = onOpenProof,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Default.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Lihat & Validasi Bukti Bayar")
                    }
                }
            }
        },
        confirmButton = {
            when (order.orderStatus) {
                "MENUNGGU_VALIDASI" -> Button(
                    onClick = { onAdvanceStatus(if (order.isNonCash()) "MENUNGGU_UPLOAD_BUKTI" else "DIPROSES") },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(if (order.isNonCash()) "Terima Pesanan" else "Terima & Proses")
                }
                "DIPROSES" -> Button(
                    onClick = { onAdvanceStatus("SIAP_DIAMBIL") },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(order.readyLabel())
                }
                "SIAP_DIAMBIL" -> Button(
                    onClick = { onAdvanceStatus("SELESAI") },
                    colors = ButtonDefaults.buttonColors(containerColor = SuccessGreen),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Selesai & Catat Transaksi")
                }
                else -> TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text("Tutup")
                }
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (order.customerWhatsapp.isNotBlank()) {
                    TextButton(
                        onClick = { onOpenWa(order.customerWhatsapp) },
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text("WA", color = SuccessGreen, fontWeight = FontWeight.Bold)
                    }
                }
                if (order.orderStatus == "MENUNGGU_VALIDASI") {
                    TextButton(onClick = onReject, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text("Tolak", color = DangerRed, fontWeight = FontWeight.Bold)
                    }
                }
                if (order.orderStatus in setOf("MENUNGGU_VALIDASI", "DIPROSES", "SIAP_DIAMBIL")) {
                    TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text("Tutup")
                    }
                }
            }
        }
    )
}

@Composable
private fun PaymentProofReviewDialog(
    order: QueueOrderEntity,
    onDismiss: () -> Unit,
    onDecision: (String, String) -> Unit
) {
    val context = LocalContext.current
    val prefs = remember(context) { SessionPreferences(context) }
    var isLoading by remember(order.id) { mutableStateOf(true) }
    var errorMsg by remember(order.id) { mutableStateOf<String?>(null) }
    var proofBitmap by remember(order.id) { mutableStateOf<android.graphics.Bitmap?>(null) }
    var rejectReason by remember(order.id) { mutableStateOf("") }

    LaunchedEffect(order.id) {
        isLoading = true
        errorMsg = null
        val token = prefs.getAuthToken()
        if (token.isBlank()) {
            errorMsg = "Silakan login ke server untuk melihat bukti pembayaran privat."
            isLoading = false
            return@LaunchedEffect
        }
        runCatching {
            val (bytes, _) = V2ApiClient.fetchPaymentProofBytes(
                baseUrl = prefs.getApiBaseUrl(),
                authToken = token,
                orderId = order.id,
                clientKey = prefs.getApiClientKey()
            )
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                ?: throw IllegalStateException("File gambar bukti bayar tidak terbaca.")
        }.onSuccess { bmp ->
            proofBitmap = bmp
        }.onFailure { err ->
            errorMsg = err.message ?: "Bukti pembayaran belum tersedia."
        }
        isLoading = false
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Validasi Bukti Bayar • ${order.queueCode}") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "${order.customerName} • ${order.paymentMethodLabel()} • ${Formatters.rupiah(order.grandTotal)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = SlateTextSecondary
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(220.dp),
                    contentAlignment = Alignment.Center
                ) {
                    when {
                        isLoading -> CircularProgressIndicator()
                        errorMsg != null -> Text(errorMsg.orEmpty(), color = DangerRed, style = MaterialTheme.typography.bodySmall)
                        proofBitmap != null -> Image(
                            bitmap = proofBitmap!!.asImageBitmap(),
                            contentDescription = "Bukti pembayaran pelanggan",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
                OutlinedTextField(
                    value = rejectReason,
                    onValueChange = { rejectReason = it },
                    label = { Text("Alasan jika menolak (opsional bila setuju)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onDecision("APPROVE", "") },
                colors = ButtonDefaults.buttonColors(containerColor = SuccessGreen),
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Setujui")
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TextButton(
                    onClick = {
                        onDecision("REJECT", rejectReason.ifBlank { "Bukti pembayaran kurang jelas atau nominal belum sesuai." })
                    },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Tolak", color = DangerRed)
                }
                TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text("Tutup")
                }
            }
        }
    )
}

@Composable
private fun ReservationsQuickDialog(
    reservations: List<ReservationEntity>,
    onDismiss: () -> Unit,
    onAddReservation: (ReservationEntity) -> Unit,
    onCheckIn: (ReservationEntity) -> Unit
) {
    var adding by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    var wa by remember { mutableStateOf("") }
    var tableCode by remember { mutableStateOf("") }
    var guests by remember { mutableStateOf("2") }
    var dp by remember { mutableStateOf("0") }
    var notes by remember { mutableStateOf("") }
    val dateFmt = remember { SimpleDateFormat("dd MMM HH:mm", Locale("id", "ID")) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Reservasi Meja")
                IconButton(onClick = { adding = !adding }) {
                    Icon(
                        imageVector = if (adding) Icons.Default.Close else Icons.Default.Add,
                        contentDescription = if (adding) "Tutup form reservasi" else "Tambah reservasi"
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 380.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (adding) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Nama Pelanggan") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = wa,
                        onValueChange = { wa = it.filter { ch -> ch.isDigit() || ch == '+' } },
                        label = { Text("No. WhatsApp") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = tableCode,
                            onValueChange = { tableCode = it.uppercase() },
                            label = { Text("Meja") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = guests,
                            onValueChange = { guests = it.filter { ch -> ch.isDigit() } },
                            label = { Text("Tamu") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    OutlinedTextField(
                        value = dp,
                        onValueChange = { dp = it.filter { ch -> ch.isDigit() } },
                        label = { Text("DP Toko (Rp, opsional)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it },
                        label = { Text("Catatan") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = {
                            if (name.isNotBlank()) {
                                onAddReservation(
                                    ReservationEntity(
                                        id = "rsv_${UUID.randomUUID().toString().take(8)}",
                                        tableCode = tableCode.trim(),
                                        reservedForMs = System.currentTimeMillis() + 3_600_000L,
                                        guestCount = (guests.toIntOrNull() ?: 2).coerceAtLeast(1),
                                        customerName = name.trim(),
                                        customerWhatsapp = wa.trim(),
                                        dpAmount = dp.toLongOrNull() ?: 0L,
                                        status = "CONFIRMED",
                                        notes = notes.trim(),
                                        updatedAtMs = System.currentTimeMillis()
                                    )
                                )
                                adding = false
                                name = ""
                                wa = ""
                                tableCode = ""
                                notes = ""
                                dp = "0"
                            }
                        },
                        enabled = name.isNotBlank(),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    ) { Text("Simpan Reservasi") }
                } else if (reservations.isEmpty()) {
                    Text(
                        "Belum ada reservasi terjadwal. Tekan ikon + untuk menambahkan booking meja baru.",
                        style = MaterialTheme.typography.bodySmall,
                        color = SlateTextMuted
                    )
                } else {
                    reservations.forEach { rsv ->
                        Surface(
                            color = PureWhite,
                            border = BorderStroke(1.dp, SlateBorder),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(rsv.customerName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                    Text(rsv.status, style = MaterialTheme.typography.labelSmall, color = PrimaryBlue)
                                }
                                Text(
                                    "${if (rsv.tableCode.isNotBlank()) "Meja ${rsv.tableCode} • " else ""}${rsv.guestCount} tamu • ${dateFmt.format(Date(rsv.reservedForMs))}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SlateTextSecondary
                                )
                                if (rsv.dpAmount > 0L) {
                                    Text("DP: ${Formatters.rupiah(rsv.dpAmount)}", style = MaterialTheme.typography.labelSmall, color = SuccessGreen)
                                }
                                if (rsv.status in setOf("PENDING", "CONFIRMED")) {
                                    OutlinedButton(
                                        onClick = { onCheckIn(rsv) },
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    ) {
                                        Text("Check-In ke Pesanan")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("Tutup")
            }
        }
    )
}
