package com.example.sync

/**
 * Kode Spesial Stabilisasi Sinkronisasi Jaringan Lemah & Anti-Stall:
 * - Mengukur latensi aktual & EMA tiap respons server untuk menyesuaikan ukuran batch (120 -> 35)
 *   serta jeda antar-batch (40ms -> 180ms) agar payload ringan & tidak membanjiri hosting.
 * - Menerapkan retry otomatis ber-jitter hanya untuk error jaringan/TLS/5xx sementara, menjaga
 *   CancellationException agar tidak merusak status kesehatan jaringan.
 * - Circuit breaker adaptif mencegah retry berlebihan saat jaringan mati total / timeout berulang.
 */
object WeakNetworkSyncStabilizer {
    const val DEFAULT_BATCH_SIZE = 120
    const val WEAK_NETWORK_BATCH_SIZE = 35
    const val DEFAULT_PAGE_SIZE = 200
    const val WEAK_NETWORK_PAGE_SIZE = 80
    const val DEFAULT_BATCH_PACING_MS = 40L
    const val WEAK_NETWORK_BATCH_PACING_MS = 180L
    const val HIGH_LATENCY_THRESHOLD_MS = 3_000L
    const val MAX_RETRY_ATTEMPTS = 3
    const val MAX_RETRYABLE_RATE_LIMIT_SEC = 15L
    const val CIRCUIT_BREAKER_THRESHOLD = 4
    const val MAX_CIRCUIT_COOLDOWN_MS = 60_000L

    @Volatile
    var lastObservedLatencyMs: Long = 0L
        private set

    @Volatile
    var emaLatencyMs: Long = 0L
        private set

    @Volatile
    var weakNetworkDetected: Boolean = false
        private set

    @Volatile
    var consecutiveFailures: Int = 0
        private set

    @Volatile
    var circuitOpenUntilMs: Long = 0L
        private set

    fun recordLatency(latencyMs: Long, succeeded: Boolean, nowMs: Long = System.currentTimeMillis()) {
        val clampedLatency = latencyMs.coerceAtLeast(0L)
        lastObservedLatencyMs = clampedLatency
        emaLatencyMs = if (emaLatencyMs <= 0L) {
            clampedLatency
        } else {
            ((emaLatencyMs * 7L) + (clampedLatency * 3L)) / 10L
        }
        if (succeeded) {
            consecutiveFailures = 0
            circuitOpenUntilMs = 0L
        } else {
            consecutiveFailures = (consecutiveFailures + 1).coerceAtMost(20)
            if (consecutiveFailures >= CIRCUIT_BREAKER_THRESHOLD) {
                val shift = (consecutiveFailures - CIRCUIT_BREAKER_THRESHOLD).coerceIn(0, 3)
                val cooldownMs = (15_000L shl shift).coerceAtMost(MAX_CIRCUIT_COOLDOWN_MS)
                circuitOpenUntilMs = nowMs + cooldownMs
            }
        }
        weakNetworkDetected = !succeeded ||
            lastObservedLatencyMs >= HIGH_LATENCY_THRESHOLD_MS ||
            emaLatencyMs >= HIGH_LATENCY_THRESHOLD_MS
    }

    fun resetHealth() {
        lastObservedLatencyMs = 0L
        emaLatencyMs = 0L
        weakNetworkDetected = false
        consecutiveFailures = 0
        circuitOpenUntilMs = 0L
    }

    fun canAttemptSyncNow(nowMs: Long = System.currentTimeMillis()): Boolean =
        nowMs >= circuitOpenUntilMs

    fun remainingCircuitCooldownMs(nowMs: Long = System.currentTimeMillis()): Long =
        (circuitOpenUntilMs - nowMs).coerceAtLeast(0L)

    fun recommendedBatchSize(): Int =
        if (weakNetworkDetected) WEAK_NETWORK_BATCH_SIZE else DEFAULT_BATCH_SIZE

    fun recommendedPageSize(): Int =
        if (weakNetworkDetected) WEAK_NETWORK_PAGE_SIZE else DEFAULT_PAGE_SIZE

    fun recommendedBatchPacingMs(): Long =
        if (weakNetworkDetected) WEAK_NETWORK_BATCH_PACING_MS else DEFAULT_BATCH_PACING_MS

    fun shouldRetryTransientException(err: Throwable): Boolean {
        var cursor: Throwable? = err
        var depth = 0
        while (cursor != null && depth < 4) {
            if (cursor is kotlinx.coroutines.CancellationException) {
                return false
            }
            if (cursor is com.example.data.remote.PrivateApiException) {
                if (cursor.errorCode.equals("MAINTENANCE_MODE", ignoreCase = true)) {
                    return false
                }
                if (cursor.statusCode == 503 && cursor.retryAfterSeconds > MAX_RETRYABLE_RATE_LIMIT_SEC) {
                    return false
                }
                if (cursor.statusCode == 429) {
                    return cursor.retryAfterSeconds <= MAX_RETRYABLE_RATE_LIMIT_SEC
                }
                return cursor.statusCode == 408 || cursor.statusCode in 500..599
            }
            if (cursor is java.net.SocketTimeoutException ||
                cursor is java.net.ConnectException ||
                cursor is java.net.UnknownHostException ||
                cursor is java.net.SocketException ||
                cursor is java.net.ProtocolException ||
                cursor is javax.net.ssl.SSLException ||
                cursor is java.io.EOFException ||
                cursor is java.io.InterruptedIOException ||
                cursor is java.io.IOException
            ) {
                return true
            }
            cursor = cursor.cause
            depth++
        }
        return false
    }

    fun computeBackoffDelayMs(
        attemptIndex: Int,
        jitterMs: Long = kotlin.random.Random.nextLong(120L, 450L)
    ): Long {
        val base = when (attemptIndex.coerceAtLeast(0)) {
            0 -> 1_200L
            1 -> 2_500L
            else -> 5_000L
        }
        return base + jitterMs.coerceAtLeast(0L)
    }

    suspend fun <T> executeWithWeakNetworkRetry(
        maxAttempts: Int = MAX_RETRY_ATTEMPTS,
        block: suspend (attemptIndex: Int) -> T
    ): T {
        val safeAttempts = maxAttempts.coerceAtLeast(1)
        var lastError: Throwable? = null
        for (attempt in 0 until safeAttempts) {
            val startMs = System.currentTimeMillis()
            try {
                val result = block(attempt)
                recordLatency(System.currentTimeMillis() - startMs, succeeded = true)
                return result
            } catch (err: Throwable) {
                if (err is kotlinx.coroutines.CancellationException) {
                    throw err
                }
                recordLatency(System.currentTimeMillis() - startMs, succeeded = false)
                lastError = err
                val canRetry = attempt < (safeAttempts - 1) && shouldRetryTransientException(err)
                if (!canRetry) {
                    throw err
                }
                val retryAfterMs = (err as? com.example.data.remote.PrivateApiException)
                    ?.takeIf { it.statusCode == 429 && it.retryAfterSeconds > 0L }
                    ?.let { (it.retryAfterSeconds.coerceAtMost(MAX_RETRYABLE_RATE_LIMIT_SEC) * 1000L) + 150L }
                kotlinx.coroutines.delay(retryAfterMs ?: computeBackoffDelayMs(attempt))
            }
        }
        throw (lastError ?: java.io.IOException("Koneksi tidak stabil saat sinkronisasi."))
    }
}
