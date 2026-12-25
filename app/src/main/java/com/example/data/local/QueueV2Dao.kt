package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface QueueV2Dao {

    // Queue Orders (FIFO by queueSeq ASC)
    @Query("SELECT * FROM queue_orders WHERE isDeleted = 0 ORDER BY queueDate DESC, queueSeq ASC, updatedAtMs ASC")
    fun observeActiveQueueOrders(): Flow<List<QueueOrderEntity>>

    @Query("SELECT * FROM queue_orders ORDER BY queueDate DESC, queueSeq ASC, updatedAtMs ASC")
    fun observeAllQueueOrders(): Flow<List<QueueOrderEntity>>

    @Query("SELECT * FROM queue_orders WHERE isDeleted = 0 ORDER BY queueDate DESC, queueSeq ASC, updatedAtMs ASC")
    suspend fun getAllQueueOrdersOnce(): List<QueueOrderEntity>

    @Query("SELECT * FROM queue_orders WHERE id = :orderId LIMIT 1")
    suspend fun getQueueOrderById(orderId: String): QueueOrderEntity?

    @Upsert
    suspend fun upsertQueueOrder(order: QueueOrderEntity)

    @Upsert
    suspend fun upsertQueueOrders(orders: List<QueueOrderEntity>)

    @Query("DELETE FROM queue_orders WHERE queueDate < :beforeDate")
    suspend fun pruneOldQueueOrders(beforeDate: String): Int

    // Notification Event Deduplication Ledger
    @Query("SELECT EXISTS(SELECT 1 FROM notification_events_local WHERE eventId = :eventId)")
    suspend fun hasNotificationEvent(eventId: String): Boolean

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertNotificationEvent(event: NotificationEventEntity): Long

    @Query("SELECT COALESCE(MAX(createdAtMs), 0) FROM notification_events_local")
    suspend fun getLatestNotificationEventMs(): Long

    @Query("DELETE FROM notification_events_local WHERE createdAtMs < :beforeMs")
    suspend fun pruneOldNotificationEvents(beforeMs: Long): Int

    // Reservations
    @Query("SELECT * FROM reservations_local ORDER BY reservedForMs ASC")
    fun observeReservations(): Flow<List<ReservationEntity>>

    @Query("SELECT * FROM reservations_local WHERE id = :id LIMIT 1")
    suspend fun getReservationById(id: String): ReservationEntity?

    @Upsert
    suspend fun upsertReservation(reservation: ReservationEntity)

    @Upsert
    suspend fun upsertReservations(reservations: List<ReservationEntity>)

    @Query("DELETE FROM reservations_local WHERE id = :id")
    suspend fun deleteReservationById(id: String)
}
