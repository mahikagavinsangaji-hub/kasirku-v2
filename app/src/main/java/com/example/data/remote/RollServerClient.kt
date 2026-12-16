package com.example.data.remote

import com.example.BuildConfig
import com.example.data.local.SessionPreferences
import com.example.domain.model.OfflineAllowance
import com.example.domain.model.RollAutoConnectResult
import com.example.domain.model.RollConsumeResult
import com.example.domain.model.RollError
import com.example.domain.model.RollOutboxTransaction
import com.example.domain.model.RollRegisterResult
import com.example.domain.model.RollServerConfig
import com.example.domain.model.RollServerState
import com.example.domain.model.RollUser
import com.example.domain.model.optNullableString
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.ConnectionPool
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

data class RollHttpResponse(
    val statusCode: Int,
    val body: String
)

interface RollHttpTransport {
    suspend fun execute(
        method: String,
        path: String,
        bodyJson: String? = null,
        bearerToken: String? = null,
        timeoutMs: Long = RollServerConfig.REQUEST_TIMEOUT_MS
    ): RollHttpResponse
}

class OkHttpRollTransport(
    private val baseUrl: String = RollServerConfig.ROLL_API_BASE,
    private val apiKeyProvider: () -> String = {
        RollServerConfig.sanitizeApiKey(BuildConfig.ROLL_CLIENT_API_KEY)
    }
) : RollHttpTransport {

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val pool = ConnectionPool(3, 5, TimeUnit.MINUTES)

    private val fastClient = buildClient(RollServerConfig.REQUEST_TIMEOUT_MS)
    private val batchClient = buildClient(RollServerConfig.BATCH_TIMEOUT_MS)
    private val authClient = buildClient(RollServerConfig.AUTH_TIMEOUT_MS)

    private fun buildClient(timeoutMs: Long): OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(timeoutMs, TimeUnit.MILLISECONDS)
        .readTimeout(timeoutMs, TimeUnit.MILLISECONDS)
        .writeTimeout(timeoutMs, TimeUnit.MILLISECONDS)
        .callTimeout(timeoutMs, TimeUnit.MILLISECONDS)
        .connectionPool(pool)
        .retryOnConnectionFailure(false)
        .build()

    private fun selectClient(timeoutMs: Long): OkHttpClient = when {
        timeoutMs >= RollServerConfig.AUTH_TIMEOUT_MS -> authClient
        timeoutMs >= RollServerConfig.BATCH_TIMEOUT_MS -> batchClient
        timeoutMs == RollServerConfig.REQUEST_TIMEOUT_MS -> fastClient
        else -> fastClient.newBuilder()
            .connectTimeout(timeoutMs, TimeUnit.MILLISECONDS)
            .readTimeout(timeoutMs, TimeUnit.MILLISECONDS)
            .writeTimeout(timeoutMs, TimeUnit.MILLISECONDS)
            .callTimeout(timeoutMs, TimeUnit.MILLISECONDS)
            .build()
    }

    override suspend fun execute(
        method: String,
        path: String,
        bodyJson: String?,
        bearerToken: String?,
        timeoutMs: Long
    ): RollHttpResponse = withContext(Dispatchers.IO) {
        val apiKey = RollServerConfig.sanitizeApiKey(apiKeyProvider())
        if (apiKey.isBlank()) {
            throw RollError(
                code = "MISSING_API_KEY",
                message = "ROLL_CLIENT_API_KEY belum diisi pada Secrets panel AI Studio.",
                httpStatus = 0
            )
        }
        val cleanBase = baseUrl.trim().trimEnd('/')
        val cleanPath = if (path.startsWith("/")) path else "/$path"
        val reqBuilder = Request.Builder()
            .url("$cleanBase$cleanPath")
            .header("Accept", "application/json")
            .header("X-Roll-Key", apiKey)

        if (!bearerToken.isNullOrBlank()) {
            reqBuilder.header("Authorization", "Bearer ${bearerToken.trim()}")
        }

        if (method.equals("POST", ignoreCase = true)) {
            reqBuilder.header("Content-Type", "application/json")
            reqBuilder.post((bodyJson ?: "{}").toRequestBody(jsonMediaType))
        } else {
            reqBuilder.get()
        }

        selectClient(timeoutMs).newCall(reqBuilder.build()).execute().use { resp ->
            RollHttpResponse(
                statusCode = resp.code,
                body = resp.body?.string().orEmpty()
            )
        }
    }
}

interface RollStateStorage {
    suspend fun load(): RollServerState
    suspend fun save(state: RollServerState)
    suspend fun clear()
}

class SessionPrefsRollStorage(
    private val sessionPrefs: SessionPreferences
) : RollStateStorage {
    override suspend fun load(): RollServerState = sessionPrefs.getRollServerState()
    override suspend fun save(state: RollServerState) = sessionPrefs.saveRollServerState(state)
    override suspend fun clear() = sessionPrefs.clearRollServerState()
}

class RollServerClient(
    private val storage: RollStateStorage,
    transport: RollHttpTransport = OkHttpRollTransport(),
    private val clockMs: () -> Long = { System.currentTimeMillis() }
) {
    constructor(sessionPrefs: SessionPreferences) : this(
        storage = SessionPrefsRollStorage(sessionPrefs)
    )

    @Volatile
    private var activeTransport: RollHttpTransport = transport

    internal fun overrideTransportForTesting(testTransport: RollHttpTransport) {
        activeTransport = testTransport
    }

    private val _state = MutableStateFlow(RollServerState())
    val state: StateFlow<RollServerState> = _state.asStateFlow()

    private val initMutex = Mutex()
    private val stateWriteMutex = Mutex()
    private val syncMutex = Mutex()
    private val flushMutex = Mutex()
    private val consumeMutex = Mutex()

    @Volatile
    private var initialized = false

    @Volatile
    private var lifecycleScope: CoroutineScope? = null

    @Volatile
    private var isForegroundCheck: () -> Boolean = { true }

    private var maintenanceWatcherJob: Job? = null

    suspend fun ensureInitialized(): RollServerState {
        if (initialized) return _state.value
        return initMutex.withLock {
            if (!initialized) {
                val loaded = runCatching { storage.load() }.getOrDefault(RollServerState())
                _state.value = loaded
                initialized = true
            }
            reconcileMaintenanceWatcher()
            _state.value
        }
    }

    private fun reconcileMaintenanceWatcher() {
        val scope = lifecycleScope ?: return
        val current = _state.value
        val needWatch = !current.token.isNullOrBlank() &&
            current.authRequiredReason.isNullOrBlank() &&
            current.maintenanceMode &&
            current.outbox.isNotEmpty()

        if (needWatch) {
            if (maintenanceWatcherJob?.isActive != true) {
                maintenanceWatcherJob = scope.launch {
                    while (isActive) {
                        delay(RollServerConfig.MAINTENANCE_POLL_MS)
                        val s = _state.value
                        if (s.token.isNullOrBlank() || !s.authRequiredReason.isNullOrBlank() ||
                            !s.maintenanceMode || s.outbox.isEmpty()
                        ) {
                            break
                        }
                        if (isForegroundCheck()) {
                            syncDelta(force = true)
                        }
                    }
                }
            }
        } else {
            maintenanceWatcherJob?.cancel()
            maintenanceWatcherJob = null
        }
    }

    fun attachLifecycleListeners(
        scope: CoroutineScope,
        isForeground: () -> Boolean = { true }
    ): () -> Unit {
        lifecycleScope = scope
        isForegroundCheck = isForeground
        reconcileMaintenanceWatcher()
        return {
            if (lifecycleScope === scope) {
                lifecycleScope = null
            }
            maintenanceWatcherJob?.cancel()
            maintenanceWatcherJob = null
        }
    }

    private suspend fun updateAndPersistState(transform: (RollServerState) -> RollServerState): RollServerState {
        ensureInitialized()
        return stateWriteMutex.withLock {
            val next = transform(_state.value)
            _state.value = next
            runCatching { storage.save(next) }
            reconcileMaintenanceWatcher()
            next
        }
    }

    private suspend fun requestJson(
        method: String,
        path: String,
        payload: JSONObject? = null,
        bearerToken: String? = _state.value.token,
        timeoutMs: Long = RollServerConfig.REQUEST_TIMEOUT_MS
    ): JSONObject {
        val response = activeTransport.execute(
            method = method,
            path = path,
            bodyJson = payload?.toString(),
            bearerToken = bearerToken,
            timeoutMs = timeoutMs
        )
        val parsed = runCatching {
            val trimmed = response.body.trim()
            if (trimmed.isNotEmpty()) JSONObject(trimmed) else JSONObject()
        }.getOrDefault(JSONObject())

        if (response.statusCode !in 200..299) {
            val errCode = parsed.optNullableString("error")
                ?: parsed.optNullableString("code")
                ?: "HTTP_${response.statusCode}"
            val errMsg = parsed.optNullableString("message") ?: "Server error (${response.statusCode})"
            val isMaintenance = response.statusCode == 503 ||
                errCode == "MAINTENANCE_MODE_ACTIVE" ||
                parsed.optBoolean("maintenance_mode", false)
            throw RollError(
                code = errCode,
                message = errMsg,
                httpStatus = response.statusCode,
                maintenanceMode = isMaintenance
            )
        }
        return parsed
    }

    suspend fun registerStore(
        storeName: String,
        whatsapp: String,
        email: String,
        password: String,
        ownerName: String = "",
        cashierCode: String = "",
        username: String = "",
        persistSession: Boolean = true
    ): Result<RollRegisterResult> {
        ensureInitialized()
        val cleanName = storeName.trim()
        val cleanWa = whatsapp.trim()
        val cleanEmail = email.trim().lowercase()
        val cleanOwnerName = ownerName.trim().ifBlank { cleanName }
        if (cleanName.isBlank() || cleanWa.isBlank() || cleanEmail.isBlank() || password.isBlank()) {
            return Result.failure(
                RollError("VALIDATION_ERROR", "Nama toko, WhatsApp, email, dan password wajib diisi.")
            )
        }
        return try {
            val body = JSONObject().apply {
                put("store_name", cleanName)
                put("name", cleanOwnerName)
                put("whatsapp", cleanWa)
                put("owner_phone", cleanWa)
                put("phone", cleanWa)
                put("email", cleanEmail)
                put("password", password)
                if (cashierCode.isNotBlank()) put("cashier_code", cashierCode.trim())
                if (username.isNotBlank()) put("username", username.trim())
            }
            val data = requestJson(
                method = "POST",
                path = "/auth/register",
                payload = body,
                bearerToken = null,
                timeoutMs = RollServerConfig.AUTH_TIMEOUT_MS
            )
            val now = clockMs()
            val storeObj = data.optJSONObject("store") ?: data
            val isMaintenance = data.optBoolean("maintenance_mode", false)
            val returnedToken = data.optNullableString("token")
            val returnedUser = RollUser.fromJson(data.optJSONObject("user"))
            val isVerified = if (storeObj.has("is_verified")) {
                storeObj.optBoolean("is_verified", true)
            } else {
                data.optBoolean("is_verified", true)
            }
            val parsedMainBalance = when {
                storeObj.has("roll_balance") -> storeObj.optInt("roll_balance", 50)
                data.has("roll_balance") -> data.optInt("roll_balance", 50)
                else -> 50
            }.coerceAtLeast(0)
            val parsedReserveBalance = when {
                storeObj.has("reserve_roll_balance") -> storeObj.optInt("reserve_roll_balance", 30)
                data.has("reserve_roll_balance") -> data.optInt("reserve_roll_balance", 30)
                else -> 30
            }.coerceAtLeast(0)
            val updated = if (persistSession) {
                updateAndPersistState { prev ->
                    prev.copy(
                        token = returnedToken ?: prev.token,
                        user = returnedUser ?: prev.user,
                        storeId = storeObj.optNullableString("store_id") ?: data.optNullableString("store_id"),
                        storeCode = storeObj.optNullableString("store_code") ?: data.optNullableString("store_code"),
                        storeName = storeObj.optNullableString("store_name") ?: data.optNullableString("store_name") ?: cleanName,
                        isVerified = isVerified,
                        rollBalance = parsedMainBalance,
                        reserveRollBalance = parsedReserveBalance,
                        reserveResetAt = storeObj.optNullableString("reserve_reset_at") ?: data.optNullableString("reserve_reset_at"),
                        reserveResetWib = storeObj.optNullableString("reserve_reset_wib") ?: data.optNullableString("reserve_reset_wib"),
                        unlimitedActive = if (storeObj.has("unlimited_active")) storeObj.optBoolean("unlimited_active", false) else data.optBoolean("unlimited_active", false),
                        unlimitedUntil = storeObj.optNullableString("unlimited_until") ?: data.optNullableString("unlimited_until"),
                        unlimitedUntilWib = storeObj.optNullableString("unlimited_until_wib") ?: data.optNullableString("unlimited_until_wib"),
                        maintenanceMode = isMaintenance,
                        ledgerVersion = (if (storeObj.has("ledger_version")) storeObj.optLong("ledger_version", 1L) else data.optLong("ledger_version", 1L)).coerceAtLeast(0L),
                        offlineAllowance = OfflineAllowance.fromJson(data.optJSONObject("offline_allowance")) ?: prev.offlineAllowance,
                        lastSyncedAt = now,
                        authRequiredReason = if (!returnedToken.isNullOrBlank()) null else prev.authRequiredReason,
                        accountExpiredOrDeleted = false
                    )
                }
            } else {
                RollServerState(
                    token = returnedToken,
                    user = returnedUser,
                    storeId = storeObj.optNullableString("store_id") ?: data.optNullableString("store_id"),
                    storeCode = storeObj.optNullableString("store_code") ?: data.optNullableString("store_code"),
                    storeName = storeObj.optNullableString("store_name") ?: data.optNullableString("store_name") ?: cleanName,
                    isVerified = isVerified,
                    rollBalance = parsedMainBalance,
                    reserveRollBalance = parsedReserveBalance,
                    reserveResetAt = storeObj.optNullableString("reserve_reset_at") ?: data.optNullableString("reserve_reset_at"),
                    reserveResetWib = storeObj.optNullableString("reserve_reset_wib") ?: data.optNullableString("reserve_reset_wib"),
                    unlimitedActive = if (storeObj.has("unlimited_active")) storeObj.optBoolean("unlimited_active", false) else data.optBoolean("unlimited_active", false),
                    unlimitedUntil = storeObj.optNullableString("unlimited_until") ?: data.optNullableString("unlimited_until"),
                    unlimitedUntilWib = storeObj.optNullableString("unlimited_until_wib") ?: data.optNullableString("unlimited_until_wib"),
                    maintenanceMode = isMaintenance,
                    ledgerVersion = (if (storeObj.has("ledger_version")) storeObj.optLong("ledger_version", 1L) else data.optLong("ledger_version", 1L)).coerceAtLeast(0L),
                    offlineAllowance = OfflineAllowance.fromJson(data.optJSONObject("offline_allowance")),
                    lastSyncedAt = now,
                    authRequiredReason = null,
                    accountExpiredOrDeleted = false
                )
            }
            Result.success(
                RollRegisterResult(
                    storeCode = updated.storeCode.orEmpty(),
                    state = updated
                )
            )
        } catch (e: RollError) {
            Result.failure(e)
        } catch (e: IOException) {
            Result.failure(
                RollError("NETWORK_ERROR", "Gagal terhubung ke Roll Server: ${e.message ?: "periksa koneksi internet"}")
            )
        } catch (e: Exception) {
            Result.failure(RollError("REGISTER_FAILED", e.message ?: "Registrasi toko gagal."))
        }
    }

    /**
     * Dipanggil OTOMATIS saat user mendaftarkan akun baru di Kasir KU.
     * Otomatis membuat akun toko di Roll Server + langsung menghubungkan sesi.
     * Jika email ternyata sudah ada di Roll Server (409 / ALREADY_EXISTS), otomatis login dengan email+password tersebut.
     */
    suspend fun registerAndAutoConnect(
        storeName: String,
        ownerPhone: String = "",
        email: String,
        password: String,
        ownerName: String = "",
        deviceInfo: String = "Kasir KU Android"
    ): Result<RollAutoConnectResult> {
        ensureInitialized()
        val cleanEmail = email.trim().lowercase()
        val cleanStore = storeName.trim().ifBlank {
            cleanEmail.substringBefore('@').ifBlank { "Toko Kasir KU" }
        }
        val cleanPhone = ownerPhone.trim().ifBlank { "628000000000" }
        if (cleanEmail.isBlank() || password.isBlank()) {
            return Result.failure(RollError("VALIDATION_ERROR", "Email dan password wajib diisi."))
        }
        val regRes = registerStore(
            storeName = cleanStore,
            whatsapp = cleanPhone,
            email = cleanEmail,
            password = password,
            ownerName = ownerName
        )
        regRes.onSuccess {
            if (_state.value.token.isNullOrBlank()) {
                val loginRes = login(
                    email = cleanEmail,
                    password = password,
                    deviceInfo = deviceInfo
                )
                loginRes.onFailure { err -> return Result.failure(err) }
            }
            return Result.success(
                RollAutoConnectResult(
                    connected = true,
                    newlyRegistered = true,
                    autoRegistered = false,
                    state = _state.value
                )
            )
        }.onFailure { err ->
            val rollErr = err as? RollError
            val isDuplicate = rollErr != null && (
                rollErr.httpStatus == 409 ||
                    rollErr.code.contains("ALREADY_EXISTS", ignoreCase = true) ||
                    rollErr.code.contains("DUPLICATE", ignoreCase = true) ||
                    rollErr.message.contains("sudah terdaftar", ignoreCase = true)
                )
            if (isDuplicate) {
                val loginRes = login(
                    email = cleanEmail,
                    password = password,
                    deviceInfo = deviceInfo
                )
                return loginRes.map { loggedState ->
                    RollAutoConnectResult(
                        connected = true,
                        newlyRegistered = false,
                        autoRegistered = false,
                        state = loggedState
                    )
                }
            }
            return Result.failure(err)
        }
        return Result.failure(RollError("REGISTER_FAILED", "Registrasi Roll Server gagal."))
    }

    fun deriveCashierRollEmail(username: String, cashierCode: String, emailHint: String = ""): String {
        val explicit = emailHint.trim().lowercase()
        if (explicit.contains("@")) return explicit
        val cleanUser = username.trim().lowercase()
        if (cleanUser.contains("@")) return cleanUser
        val userSlug = cleanUser.replace(Regex("[^a-z0-9]"), "").ifBlank { "kasir" }
        val codeSlug = cashierCode.trim().lowercase().replace(Regex("[^a-z0-9]"), "").ifBlank { "000" }
        return "$userSlug.$codeSlug@kasirku.id"
    }

    fun normalizeRollPassword(rawPassword: String): String {
        val clean = rawPassword.trim()
        return if (clean.length >= 6) clean else clean.padEnd(6, '0')
    }

    /**
     * Dipanggil OTOMATIS saat Admin mendaftarkan akun kasir baru.
     * Jika toko Admin sudah terhubung ke Roll Server, coba daftarkan ke endpoint /cashiers terlebih dahulu;
     * bila endpoint /cashiers belum tersedia (404/405) atau toko belum terhubung, daftarkan via /auth/register
     * tanpa mengganggu sesi toko Admin yang sedang aktif.
     */
    suspend fun registerCashierAccount(
        cashierName: String,
        username: String,
        password: String,
        cashierCode: String,
        storeName: String,
        ownerPhone: String = "",
        email: String = ""
    ): Result<RollAutoConnectResult> {
        val current = ensureInitialized()
        if (isDemoSession(current)) {
            return Result.success(RollAutoConnectResult(connected = true, newlyRegistered = false, state = current))
        }
        val cleanCode = cashierCode.trim()
        val cleanUser = username.trim().ifBlank { cleanCode }
        val cleanName = cashierName.trim().ifBlank { cleanUser }
        val safePassword = normalizeRollPassword(password.ifBlank { cleanCode })
        val resolvedEmail = deriveCashierRollEmail(cleanUser, cleanCode, email)
        val resolvedPhone = ownerPhone.trim().ifBlank { "628000000000" }
        val resolvedStore = storeName.trim().ifBlank { cleanName }

        val ownerLoggedIn = current.isLoggedIn() && !current.token.isNullOrBlank()
        if (ownerLoggedIn) {
            try {
                val payload = JSONObject().apply {
                    put("name", cleanName)
                    put("username", cleanUser)
                    put("password", safePassword)
                    if (cleanCode.isNotBlank()) {
                        put("cashier_code", cleanCode)
                        put("token_kasir", cleanCode)
                    }
                    put("role", "CASHIER")
                    put("email", resolvedEmail)
                    if (!current.storeId.isNullOrBlank()) {
                        put("store_id", current.storeId)
                    }
                }
                requestJson(
                    method = "POST",
                    path = "/cashiers",
                    payload = payload,
                    bearerToken = current.token,
                    timeoutMs = RollServerConfig.AUTH_TIMEOUT_MS
                )
                return Result.success(
                    RollAutoConnectResult(
                        connected = true,
                        newlyRegistered = true,
                        autoRegistered = true,
                        state = _state.value
                    )
                )
            } catch (e: RollError) {
                if (e.httpStatus == 409 || e.code.contains("ALREADY_EXISTS", ignoreCase = true)) {
                    return Result.success(
                        RollAutoConnectResult(
                            connected = true,
                            newlyRegistered = false,
                            state = _state.value
                        )
                    )
                }
                if (e.httpStatus !in listOf(404, 405, 501)) {
                    // Fallback ke /auth/register bila bukan error validasi fatal; jika error lain, teruskan ke registerStore
                }
            } catch (_: IOException) {
                return Result.failure(RollError("NETWORK_ERROR", "Tidak dapat terhubung ke Roll Server."))
            } catch (_: Exception) {
                // Fallback ke /auth/register
            }
        }

        val regRes = registerStore(
            storeName = resolvedStore,
            whatsapp = resolvedPhone,
            email = resolvedEmail,
            password = safePassword,
            ownerName = cleanName,
            cashierCode = cleanCode,
            username = cleanUser,
            persistSession = !ownerLoggedIn
        )
        return regRes.fold(
            onSuccess = { reg ->
                Result.success(
                    RollAutoConnectResult(
                        connected = true,
                        newlyRegistered = true,
                        autoRegistered = true,
                        state = if (ownerLoggedIn) _state.value else reg.state
                    )
                )
            },
            onFailure = { err ->
                val rollErr = err as? RollError
                if (rollErr != null && (rollErr.httpStatus == 409 || rollErr.code.contains("ALREADY_EXISTS", ignoreCase = true))) {
                    Result.success(
                        RollAutoConnectResult(
                            connected = ownerLoggedIn,
                            newlyRegistered = false,
                            state = _state.value
                        )
                    )
                } else {
                    Result.failure(err)
                }
            }
        )
    }

    /**
     * Dipanggil OTOMATIS saat user login ke aplikasi Kasir KU.
     * 1. Mencoba login langsung ke Roll Server dengan email+password (atau cashier_code).
     * 2. Jika user adalah akun Kasir KU lama/terhapus yang belum terdaftar di Roll Server (401),
     *    otomatis mendaftarkan tokonya ke Roll Server dan menghubungkan sesi saat itu juga.
     * 3. Jika gagal karena offline, tetap izinkan masuk ke Kasir KU lokal tanpa menghapus data offline.
     */
    suspend fun activateDemoAccount(
        storeName: String = "Toko Demo Kasir KU"
    ): RollServerState {
        ensureInitialized()
        demoConsumedRefs.clear()
        val now = clockMs()
        return updateAndPersistState {
            RollServerState(
                token = DEMO_ROLL_TOKEN,
                user = RollUser(
                    userId = "USR-DEMO-OWNER",
                    name = "Demo Owner",
                    role = "OWNER"
                ),
                storeId = DEMO_STORE_ID,
                storeCode = DEMO_STORE_CODE,
                storeName = storeName.trim().ifBlank { "Toko Demo Kasir KU" },
                isVerified = true,
                rollBalance = RollServerConfig.DEMO_INITIAL_ROLLS,
                reserveRollBalance = 0,
                unlimitedActive = false,
                maintenanceMode = false,
                ledgerVersion = 1L,
                offlineAllowance = OfflineAllowance(
                    storeId = DEMO_STORE_ID,
                    maxOfflineRolls = RollServerConfig.DEMO_INITIAL_ROLLS,
                    ledgerVersion = 1L,
                    expiresAt = RollServerConfig.nowIsoUtc(now + 30L * 24L * 60L * 60L * 1000L)
                ),
                outbox = emptyList(),
                lastSyncedAt = now,
                authRequiredReason = null,
                accountExpiredOrDeleted = false
            )
        }
    }

    fun isDemoSession(state: RollServerState = _state.value): Boolean =
        state.token == DEMO_ROLL_TOKEN || state.storeId == DEMO_STORE_ID

    suspend fun syncWithKasirKuLogin(
        email: String = "",
        password: String = "",
        cashierCode: String = "",
        username: String = "",
        storeName: String = "",
        ownerPhone: String = "",
        deviceInfo: String = "Kasir KU Android"
    ): Result<RollAutoConnectResult> {
        ensureInitialized()
        val cleanEmail = email.trim().lowercase()
        val cleanCashierCode = cashierCode.trim()
        if (cleanCashierCode.isBlank() && RollServerConfig.isDemoCredentials(cleanEmail, password)) {
            val demoState = activateDemoAccount(storeName = storeName.ifBlank { "Toko Demo Kasir KU" })
            return Result.success(
                RollAutoConnectResult(
                    connected = true,
                    newlyRegistered = false,
                    autoRegistered = false,
                    state = demoState
                )
            )
        }
        val loginRes = login(
            email = cleanEmail,
            password = password,
            cashierCode = cleanCashierCode,
            deviceInfo = deviceInfo
        )
        loginRes.onSuccess { loggedState ->
            return Result.success(
                RollAutoConnectResult(
                    connected = true,
                    newlyRegistered = false,
                    autoRegistered = false,
                    state = loggedState
                )
            )
        }.onFailure { err ->
            val rollErr = err as? RollError
            val isUnregisteredRollAccount = rollErr != null && (
                rollErr.httpStatus == 401 ||
                    rollErr.httpStatus == 404 ||
                    rollErr.code.contains("NOT_FOUND", ignoreCase = true) ||
                    rollErr.code.contains("MISSING", ignoreCase = true)
                )
            if (isUnregisteredRollAccount &&
                cleanEmail.isNotBlank() &&
                password.length >= 6
            ) {
                val fallbackStore = storeName.trim().ifBlank {
                    cleanEmail.substringBefore('@').ifBlank { "Toko Kasir KU" }
                }
                val fallbackPhone = ownerPhone.trim().ifBlank { "628000000000" }
                val regRes = registerStore(
                    storeName = fallbackStore,
                    whatsapp = fallbackPhone,
                    email = cleanEmail,
                    password = password,
                    ownerName = username.ifBlank { fallbackStore }
                )
                return regRes.fold(
                    onSuccess = { reg ->
                        if (_state.value.token.isNullOrBlank()) {
                            val followUpLogin = login(
                                email = cleanEmail,
                                password = password,
                                deviceInfo = deviceInfo
                            )
                            followUpLogin.map { logged ->
                                RollAutoConnectResult(
                                    connected = true,
                                    newlyRegistered = true,
                                    autoRegistered = true,
                                    state = logged
                                )
                            }
                        } else {
                            Result.success(
                                RollAutoConnectResult(
                                    connected = true,
                                    newlyRegistered = true,
                                    autoRegistered = true,
                                    state = reg.state
                                )
                            )
                        }
                    },
                    onFailure = { regErr -> Result.failure(regErr) }
                )
            }
            if (rollErr != null &&
                (rollErr.httpStatus == 401 || rollErr.httpStatus == 404) &&
                cleanCashierCode.isNotBlank()
            ) {
                val derivedEmail = deriveCashierRollEmail(username.ifBlank { cleanCashierCode }, cleanCashierCode, cleanEmail)
                val safePass = normalizeRollPassword(password.ifBlank { cleanCashierCode })
                val directEmailLogin = login(
                    email = derivedEmail,
                    password = safePass,
                    deviceInfo = deviceInfo
                )
                if (directEmailLogin.isSuccess) {
                    return directEmailLogin.map { logged ->
                        RollAutoConnectResult(
                            connected = true,
                            newlyRegistered = false,
                            autoRegistered = false,
                            state = logged
                        )
                    }
                }
                val fallbackStore = storeName.trim().ifBlank {
                    username.trim().ifBlank { "Kasir $cleanCashierCode" }
                }
                val fallbackPhone = ownerPhone.trim().ifBlank { "628000000000" }
                val cashierRegRes = registerStore(
                    storeName = fallbackStore,
                    whatsapp = fallbackPhone,
                    email = derivedEmail,
                    password = safePass,
                    ownerName = username.trim().ifBlank { cleanCashierCode },
                    cashierCode = cleanCashierCode,
                    username = username.trim()
                )
                return cashierRegRes.fold(
                    onSuccess = { reg ->
                        if (_state.value.token.isNullOrBlank()) {
                            val followUpLogin = login(
                                email = derivedEmail,
                                password = safePass,
                                deviceInfo = deviceInfo
                            )
                            followUpLogin.map { logged ->
                                RollAutoConnectResult(
                                    connected = true,
                                    newlyRegistered = true,
                                    autoRegistered = true,
                                    state = logged
                                )
                            }
                        } else {
                            Result.success(
                                RollAutoConnectResult(
                                    connected = true,
                                    newlyRegistered = true,
                                    autoRegistered = true,
                                    state = reg.state
                                )
                            )
                        }
                    },
                    onFailure = { regErr -> Result.failure(regErr) }
                )
            }
            return Result.failure(err)
        }
        return Result.failure(RollError("LOGIN_FAILED", "Sinkronisasi login Roll Server gagal."))
    }

    suspend fun login(
        email: String = "",
        password: String = "",
        cashierCode: String = "",
        deviceInfo: String = "Kasir KU Android"
    ): Result<RollServerState> {
        ensureInitialized()
        val cleanEmail = email.trim().lowercase()
        val cleanCashierCode = cashierCode.trim()
        if (cleanCashierCode.isBlank() && (cleanEmail.isBlank() || password.isBlank())) {
            return Result.failure(
                RollError("VALIDATION_ERROR", "Masukkan Email + Password atau Kode Kasir.")
            )
        }
        if (cleanCashierCode.isBlank() && RollServerConfig.isDemoCredentials(cleanEmail, password)) {
            val demoState = activateDemoAccount()
            return Result.success(demoState)
        }
        return try {
            val payload = JSONObject().apply {
                if (cleanCashierCode.isNotBlank()) {
                    put("cashier_code", cleanCashierCode)
                } else {
                    put("email", cleanEmail)
                    put("password", password)
                }
                if (deviceInfo.isNotBlank()) {
                    put("device_info", deviceInfo.trim())
                }
            }
            val data = requestJson(
                method = "POST",
                path = "/auth/login",
                payload = payload,
                bearerToken = null,
                timeoutMs = RollServerConfig.AUTH_TIMEOUT_MS
            )
            val now = clockMs()
            val storeObj = data.optJSONObject("store") ?: data
            val isMaintenance = data.optBoolean("maintenance_mode", false)
            val isVerified = if (storeObj.has("is_verified")) storeObj.optBoolean("is_verified", true) else data.optBoolean("is_verified", true)
            val updated = updateAndPersistState { prev ->
                prev.copy(
                    token = data.optNullableString("token"),
                    user = RollUser.fromJson(data.optJSONObject("user")),
                    storeId = storeObj.optNullableString("store_id") ?: data.optNullableString("store_id"),
                    storeCode = storeObj.optNullableString("store_code") ?: data.optNullableString("store_code"),
                    storeName = storeObj.optNullableString("store_name") ?: data.optNullableString("store_name"),
                    isVerified = isVerified,
                    rollBalance = (if (storeObj.has("roll_balance")) storeObj.optInt("roll_balance", 0) else data.optInt("roll_balance", 0)).coerceAtLeast(0),
                    reserveRollBalance = (if (storeObj.has("reserve_roll_balance")) storeObj.optInt("reserve_roll_balance", 0) else data.optInt("reserve_roll_balance", 0)).coerceAtLeast(0),
                    reserveResetAt = storeObj.optNullableString("reserve_reset_at") ?: data.optNullableString("reserve_reset_at"),
                    reserveResetWib = storeObj.optNullableString("reserve_reset_wib") ?: data.optNullableString("reserve_reset_wib"),
                    unlimitedActive = if (storeObj.has("unlimited_active")) storeObj.optBoolean("unlimited_active", false) else data.optBoolean("unlimited_active", false),
                    unlimitedUntil = storeObj.optNullableString("unlimited_until") ?: data.optNullableString("unlimited_until"),
                    unlimitedUntilWib = storeObj.optNullableString("unlimited_until_wib") ?: data.optNullableString("unlimited_until_wib"),
                    maintenanceMode = isMaintenance,
                    ledgerVersion = (if (storeObj.has("ledger_version")) storeObj.optLong("ledger_version", 0L) else data.optLong("ledger_version", 0L)).coerceAtLeast(0L),
                    offlineAllowance = OfflineAllowance.fromJson(data.optJSONObject("offline_allowance")),
                    lastSyncedAt = now,
                    authRequiredReason = null,
                    accountExpiredOrDeleted = false
                )
            }
            if (updated.outbox.isNotEmpty() && !updated.maintenanceMode) {
                flushOutbox()
            }
            Result.success(_state.value)
        } catch (e: RollError) {
            Result.failure(e)
        } catch (e: IOException) {
            Result.failure(RollError("NETWORK_ERROR", "Tidak dapat terhubung ke Roll Server. Periksa internet Anda."))
        } catch (e: Exception) {
            Result.failure(RollError("LOGIN_FAILED", e.message ?: "Login Roll Server gagal."))
        }
    }

    suspend fun logout() {
        ensureInitialized()
        demoConsumedRefs.clear()
        maintenanceWatcherJob?.cancel()
        maintenanceWatcherJob = null
        stateWriteMutex.withLock {
            _state.value = RollServerState()
            runCatching { storage.clear() }
        }
    }

    fun isExpiredOrDeletedStoreError(e: RollError): Boolean {
        if (e.httpStatus != 401 && e.httpStatus != 403) return false
        val codeUpper = e.code.trim().uppercase()
        if (codeUpper !in ACCOUNT_EXPIRED_ERROR_CODES) return false
        if (codeUpper == "STORE_OR_USER_MISSING" || codeUpper == "STORE_SUSPENDED_OR_MISSING") {
            return true
        }
        val msgLower = e.message.lowercase()
        return "terhapus" in msgLower ||
            "hapus" in msgLower ||
            "tidak ditemukan" in msgLower ||
            "not found" in msgLower ||
            "missing" in msgLower ||
            "deleted" in msgLower ||
            "expired" in msgLower ||
            "kedaluwarsa" in msgLower ||
            "berakhir" in msgLower ||
            "1 tahun" in msgLower ||
            "365" in msgLower
    }

    private suspend fun markAccountExpiredOrDeleted(
        serverMessage: String?,
        httpStatus: Int
    ): RollError {
        maintenanceWatcherJob?.cancel()
        maintenanceWatcherJob = null
        val detail = serverMessage?.trim()?.takeIf { it.isNotEmpty() }
        val lower = detail?.lowercase().orEmpty()
        val friendlyMsg = if (detail != null && "1 tahun" !in lower && "365" !in lower) {
            detail
        } else {
            "Sesi berakhir atau akun toko tidak ditemukan. Silakan login ulang atau daftar akun baru."
        }
        updateAndPersistState {
            RollServerState(
                accountExpiredOrDeleted = true,
                authRequiredReason = friendlyMsg
            )
        }
        return RollError(
            code = "ACCOUNT_EXPIRED_OR_DELETED",
            message = friendlyMsg,
            httpStatus = httpStatus
        )
    }

    suspend fun syncOnResume(force: Boolean = false): Result<RollServerState> = syncDelta(force)

    suspend fun syncDelta(force: Boolean = false): Result<RollServerState> {
        val current = ensureInitialized()
        if (current.accountExpiredOrDeleted) {
            return Result.failure(
                RollError(
                    code = "ACCOUNT_EXPIRED_OR_DELETED",
                    message = current.authRequiredReason
                        ?: "Akun toko tidak ditemukan atau sesi telah berakhir.",
                    httpStatus = 401
                )
            )
        }
        if (current.token.isNullOrBlank()) {
            return Result.failure(RollError("NOT_AUTHENTICATED", "Belum login ke Roll Server", 401))
        }
        val now = clockMs()
        if (!force && (now - current.lastSyncedAt) < RollServerConfig.SYNC_COOLDOWN_MS && current.outbox.isEmpty()) {
            return Result.success(current)
        }

        return syncMutex.withLock {
            val latestBefore = _state.value
            if (latestBefore.accountExpiredOrDeleted) {
                return@withLock Result.failure(
                    RollError(
                        code = "ACCOUNT_EXPIRED_OR_DELETED",
                        message = latestBefore.authRequiredReason
                            ?: "Akun toko tidak ditemukan atau telah dihapus otomatis.",
                        httpStatus = 401
                    )
                )
            }
            if (latestBefore.token.isNullOrBlank()) {
                return@withLock Result.failure(RollError("NOT_AUTHENTICATED", "Belum login ke Roll Server", 401))
            }
            val lockNow = clockMs()
            if (isDemoSession(latestBefore)) {
                val syncedDemo = updateAndPersistState { prev ->
                    prev.copy(
                        lastSyncedAt = lockNow,
                        authRequiredReason = null,
                        accountExpiredOrDeleted = false
                    )
                }
                return@withLock Result.success(syncedDemo)
            }
            if (!force && (lockNow - latestBefore.lastSyncedAt) < RollServerConfig.SYNC_COOLDOWN_MS && latestBefore.outbox.isEmpty()) {
                return@withLock Result.success(latestBefore)
            }

            if (latestBefore.outbox.isNotEmpty() && !latestBefore.maintenanceMode) {
                flushOutbox()
                val afterFlush = _state.value
                if (afterFlush.accountExpiredOrDeleted) {
                    return@withLock Result.failure(
                        RollError(
                            code = "ACCOUNT_EXPIRED_OR_DELETED",
                            message = afterFlush.authRequiredReason
                                ?: "Akun toko tidak ditemukan atau telah dihapus otomatis.",
                            httpStatus = 401
                        )
                    )
                }
            }

            val stateForSync = _state.value
            val token = stateForSync.token
            if (token.isNullOrBlank()) {
                return@withLock Result.failure(RollError("NOT_AUTHENTICATED", "Belum login ke Roll Server", 401))
            }

            try {
                val data = requestJson(
                    method = "GET",
                    path = "/rolls/sync?v=${stateForSync.ledgerVersion}",
                    payload = null,
                    bearerToken = token,
                    timeoutMs = RollServerConfig.REQUEST_TIMEOUT_MS
                )
                val syncedAt = clockMs()
                val updated = updateAndPersistState { prev ->
                    applyBalancePatch(prev = prev, data = data, nowMs = syncedAt)
                }
                if (!updated.maintenanceMode && updated.outbox.isNotEmpty()) {
                    flushOutbox()
                    val afterSecondFlush = _state.value
                    if (afterSecondFlush.accountExpiredOrDeleted) {
                        return@withLock Result.failure(
                            RollError(
                                code = "ACCOUNT_EXPIRED_OR_DELETED",
                                message = afterSecondFlush.authRequiredReason
                                    ?: "Akun toko tidak ditemukan atau telah dihapus otomatis.",
                                httpStatus = 401
                            )
                        )
                    }
                }
                Result.success(_state.value)
            } catch (e: RollError) {
                if (e.httpStatus == 503 || e.code == "MAINTENANCE_MODE_ACTIVE" || e.maintenanceMode) {
                    val maintState = updateAndPersistState { it.copy(maintenanceMode = true) }
                    return@withLock Result.success(maintState)
                }
                if (isExpiredOrDeletedStoreError(e)) {
                    val expiredErr = markAccountExpiredOrDeleted(e.message, e.httpStatus)
                    return@withLock Result.failure(expiredErr)
                }
                if (e.httpStatus == 401 || e.code == "STORE_NOT_ACTIVE") {
                    updateAndPersistState { it.copy(authRequiredReason = e.message) }
                }
                Result.failure(e)
            } catch (e: IOException) {
                // Offline/timeout: preserve token, balance cache, and outbox
                Result.failure(RollError("NETWORK_ERROR", "Offline: gagal sinkronisasi saldo Roll Server."))
            } catch (e: Exception) {
                Result.failure(RollError("SYNC_FAILED", e.message ?: "Sinkronisasi saldo gagal."))
            }
        }
    }

    suspend fun syncDeltaIfLoggedInSilent(force: Boolean = false) {
        val current = ensureInitialized()
        if (current.accountExpiredOrDeleted) return
        if (current.isLoggedIn() || (!current.token.isNullOrBlank() && current.outbox.isNotEmpty())) {
            syncDelta(force = force)
        }
    }

    private suspend fun queueLocallyForMaintenance(
        cleanRef: String,
        note: String,
        nowMs: Long
    ): Result<RollConsumeResult> {
        val latest = _state.value
        if (latest.outbox.any { it.referenceUuid == cleanRef }) {
            val updated = if (!latest.maintenanceMode) {
                updateAndPersistState { it.copy(maintenanceMode = true) }
            } else latest
            return Result.success(RollConsumeResult.Maintenance(updated.outbox.size))
        }
        if (!latest.isUnlimitedValid(nowMs) && latest.getEffectiveRemainingRolls(nowMs) <= 0) {
            return Result.failure(
                RollError(
                    code = "INSUFFICIENT_ROLLS",
                    message = "Saldo Rol habis selama Maintenance Mode. Tunggu maintenance selesai untuk isi ulang.",
                    httpStatus = 402
                )
            )
        }
        val queuedItem = RollOutboxTransaction(
            referenceUuid = cleanRef,
            note = note,
            queuedAt = RollServerConfig.nowIsoUtc(nowMs)
        )
        val updated = updateAndPersistState { prev ->
            val nextOutbox = if (prev.outbox.any { it.referenceUuid == cleanRef }) {
                prev.outbox
            } else {
                prev.outbox + queuedItem
            }
            prev.copy(
                maintenanceMode = true,
                outbox = nextOutbox
            )
        }
        return Result.success(RollConsumeResult.Maintenance(updated.outbox.size))
    }

    suspend fun consumeRoll(
        referenceUuid: String,
        note: String = ""
    ): Result<RollConsumeResult> = consumeRollForTransaction(referenceUuid, note)

    suspend fun consumeRollForTransaction(
        referenceUuid: String,
        note: String = ""
    ): Result<RollConsumeResult> {
        val cleanRef = referenceUuid.trim()
        if (cleanRef.isEmpty()) {
            return Result.failure(RollError("VALIDATION_ERROR", "reference_uuid transaksi tidak valid."))
        }
        return consumeMutex.withLock {
            val current = ensureInitialized()
            if (current.accountExpiredOrDeleted) {
                return@withLock Result.failure(
                    RollError(
                        code = "ACCOUNT_EXPIRED_OR_DELETED",
                        message = current.authRequiredReason
                            ?: "Sesi berakhir atau akun toko tidak ditemukan. Silakan login ulang.",
                        httpStatus = 401
                    )
                )
            }
            if (!current.isLoggedIn()) {
                return@withLock Result.failure(
                    RollError(
                        code = "NOT_AUTHENTICATED",
                        message = current.authRequiredReason
                            ?: "Sesi Roll Server tidak aktif. Silakan masuk atau daftar toko terlebih dahulu.",
                        httpStatus = 401
                    )
                )
            }

            val now = clockMs()
            if (current.outbox.any { it.referenceUuid == cleanRef }) {
                return@withLock Result.success(
                    if (current.maintenanceMode) RollConsumeResult.Maintenance(current.outbox.size)
                    else RollConsumeResult.Offline(current.outbox.size)
                )
            }
            if (!current.isUnlimitedValid(now) && current.getEffectiveRemainingRolls(now) <= 0) {
                return@withLock Result.failure(
                    RollError(
                        code = "INSUFFICIENT_ROLLS",
                        message = "Saldo rol utama dan rol cadangan habis. Silakan isi ulang rol atau aktifkan Unlimited.",
                        httpStatus = 402
                    )
                )
            }

            // Akun demo: kurangi rol secara lokal tanpa koneksi jaringan ke Roll Server
            if (isDemoSession(current)) {
                if (!demoConsumedRefs.add(cleanRef)) {
                    return@withLock Result.success(RollConsumeResult.Online(deductedFrom = "main"))
                }
                var deductedSource: String? = null
                var insufficient = false
                updateAndPersistState { prev ->
                    if (prev.isUnlimitedValid(now)) {
                        deductedSource = "unlimited"
                        prev
                    } else if (prev.rollBalance > 0) {
                        deductedSource = "main"
                        prev.copy(
                            rollBalance = (prev.rollBalance - 1).coerceAtLeast(0),
                            ledgerVersion = prev.ledgerVersion + 1L,
                            lastSyncedAt = now
                        )
                    } else if (prev.reserveRollBalance > 0) {
                        deductedSource = "reserve"
                        prev.copy(
                            reserveRollBalance = (prev.reserveRollBalance - 1).coerceAtLeast(0),
                            ledgerVersion = prev.ledgerVersion + 1L,
                            lastSyncedAt = now
                        )
                    } else {
                        insufficient = true
                        prev
                    }
                }
                return@withLock if (insufficient) {
                    demoConsumedRefs.remove(cleanRef)
                    Result.failure(
                        RollError(
                            code = "INSUFFICIENT_ROLLS",
                            message = "Saldo rol akun demo sudah habis. Silakan hubungi tim Layanan Pelanggan (Customer Service) kami.",
                            httpStatus = 402
                        )
                    )
                } else {
                    Result.success(RollConsumeResult.Online(deductedFrom = deductedSource))
                }
            }

            // Jika client sudah tahu server sedang Maintenance Mode, langsung simpan lokal tanpa menunggu timeout
            if (current.maintenanceMode) {
                return@withLock queueLocallyForMaintenance(cleanRef, note, now)
            }

            try {
                val payload = JSONObject().apply {
                    put("reference_uuid", cleanRef)
                    put("note", note)
                }
                val data = requestJson(
                    method = "POST",
                    path = "/rolls/consume",
                    payload = payload,
                    bearerToken = current.token,
                    timeoutMs = RollServerConfig.REQUEST_TIMEOUT_MS
                )
                if (data.optBoolean("maintenance_mode", false) && !data.has("deducted_from")) {
                    return@withLock queueLocallyForMaintenance(cleanRef, note, clockMs())
                }
                val responseTime = clockMs()
                updateAndPersistState { prev ->
                    applyBalancePatch(prev = prev, data = data, nowMs = responseTime)
                }
                Result.success(RollConsumeResult.Online(deductedFrom = data.optNullableString("deducted_from")))
            } catch (e: RollError) {
                if (e.httpStatus == 503 || e.code == "MAINTENANCE_MODE_ACTIVE" || e.maintenanceMode) {
                    return@withLock queueLocallyForMaintenance(cleanRef, note, clockMs())
                }
                if (isExpiredOrDeletedStoreError(e)) {
                    val expiredErr = markAccountExpiredOrDeleted(e.message, e.httpStatus)
                    return@withLock Result.failure(expiredErr)
                }
                if (e.httpStatus == 401 || e.code == "STORE_NOT_ACTIVE") {
                    updateAndPersistState { it.copy(authRequiredReason = e.message) }
                } else if (e.httpStatus == 402 || e.code == "INSUFFICIENT_ROLLS") {
                    updateAndPersistState {
                        it.copy(
                            rollBalance = 0,
                            reserveRollBalance = 0,
                            unlimitedActive = false
                        )
                    }
                }
                Result.failure(e)
            } catch (_: IOException) {
                // Fast-fail 3s timeout / offline network fallback -> queue into persistent outbox
                val latest = _state.value
                if (latest.outbox.any { it.referenceUuid == cleanRef }) {
                    return@withLock Result.success(RollConsumeResult.Offline(latest.outbox.size))
                }
                val allowance = latest.offlineAllowance
                val offlineNow = clockMs()
                if (allowance == null || latest.storeId.isNullOrBlank() || allowance.storeId != latest.storeId ||
                    RollServerConfig.parseIsoEpochMs(allowance.expiresAt) <= offlineNow
                ) {
                    return@withLock Result.failure(
                        RollError(
                            code = "OFFLINE_ALLOWANCE_EXPIRED",
                            message = "Batas transaksi offline sudah kedaluwarsa. Hubungkan internet untuk sinkronisasi.",
                            httpStatus = 0
                        )
                    )
                }
                if (latest.outbox.size >= allowance.maxOfflineRolls) {
                    return@withLock Result.failure(
                        RollError(
                            code = "OFFLINE_LIMIT_REACHED",
                            message = "Batas antrean offline (${allowance.maxOfflineRolls} transaksi) tercapai. Hubungkan internet untuk sinkronisasi.",
                            httpStatus = 0
                        )
                    )
                }
                if (!latest.isUnlimitedValid(offlineNow) && latest.getEffectiveRemainingRolls(offlineNow) <= 0) {
                    return@withLock Result.failure(
                        RollError(
                            code = "INSUFFICIENT_ROLLS",
                            message = "Saldo rol habis untuk transaksi offline.",
                            httpStatus = 402
                        )
                    )
                }
                val queuedItem = RollOutboxTransaction(
                    referenceUuid = cleanRef,
                    note = note,
                    queuedAt = RollServerConfig.nowIsoUtc(offlineNow)
                )
                val updated = updateAndPersistState { prev ->
                    if (prev.outbox.any { it.referenceUuid == cleanRef }) prev
                    else prev.copy(outbox = prev.outbox + queuedItem)
                }
                Result.success(RollConsumeResult.Offline(updated.outbox.size))
            } catch (e: Exception) {
                Result.failure(RollError("CONSUME_FAILED", e.message ?: "Gagal memotong rol transaksi."))
            }
        }
    }

    suspend fun flushOutbox() {
        ensureInitialized()
        flushMutex.withLock {
            while (true) {
                val snapshot = _state.value
                val token = snapshot.token
                if (snapshot.accountExpiredOrDeleted ||
                    isDemoSession(snapshot) ||
                    token.isNullOrBlank() ||
                    !snapshot.authRequiredReason.isNullOrBlank() ||
                    snapshot.outbox.isEmpty()
                ) {
                    break
                }
                val batch = snapshot.outbox.take(RollServerConfig.MAX_BATCH_SIZE)
                val batchUuids = batch.map { it.referenceUuid }.toSet()
                try {
                    val txArray = JSONArray().apply {
                        batch.forEach { put(it.toJson()) }
                    }
                    val data = requestJson(
                        method = "POST",
                        path = "/rolls/sync-batch",
                        payload = JSONObject().put("transactions", txArray),
                        bearerToken = token,
                        timeoutMs = RollServerConfig.BATCH_TIMEOUT_MS
                    )
                    if (data.optBoolean("maintenance_mode", false) && !data.has("roll_balance")) {
                        updateAndPersistState { it.copy(maintenanceMode = true) }
                        break
                    }
                    val now = clockMs()
                    updateAndPersistState { prev ->
                        val remaining = prev.outbox.filterNot { it.referenceUuid in batchUuids }
                        applyBalancePatch(prev = prev, data = data, nowMs = now).copy(
                            outbox = remaining
                        )
                    }
                } catch (e: RollError) {
                    if (e.httpStatus == 503 || e.code == "MAINTENANCE_MODE_ACTIVE" || e.maintenanceMode) {
                        updateAndPersistState { it.copy(maintenanceMode = true) }
                    } else if (isExpiredOrDeletedStoreError(e)) {
                        markAccountExpiredOrDeleted(e.message, e.httpStatus)
                    } else if (e.httpStatus == 401 || e.code == "STORE_NOT_ACTIVE") {
                        updateAndPersistState { it.copy(authRequiredReason = e.message) }
                    }
                    // Do not retry
                    break
                } catch (_: Exception) {
                    // Network/timeout/transient failure: keep outbox intact for next lifecycle sync
                    break
                }
            }
        }
    }

    private val demoConsumedRefs = mutableSetOf<String>()

    private companion object {
        const val DEMO_ROLL_TOKEN = "demo-roll-token-kasirku"
        const val DEMO_STORE_ID = "DEMO-STORE-1000"
        const val DEMO_STORE_CODE = "DEMO1000"

        val ACCOUNT_EXPIRED_ERROR_CODES = setOf(
            "INVALID_OR_EXPIRED_SESSION",
            "STORE_OR_USER_MISSING",
            "INVALID_CREDENTIALS",
            "STORE_SUSPENDED_OR_MISSING"
        )
    }

    private fun applyBalancePatch(
        prev: RollServerState,
        data: JSONObject,
        nowMs: Long
    ): RollServerState {
        val nextMaintenance = data.optBoolean("maintenance_mode", false)
        val changed = !data.has("changed") || data.optBoolean("changed", true)
        if (!changed) {
            return prev.copy(
                maintenanceMode = nextMaintenance,
                lastSyncedAt = nowMs,
                authRequiredReason = null
            )
        }
        return prev.copy(
            user = RollUser.fromJson(data.optJSONObject("user")) ?: prev.user,
            storeId = data.optNullableString("store_id") ?: prev.storeId,
            storeCode = data.optNullableString("store_code") ?: prev.storeCode,
            storeName = data.optNullableString("store_name") ?: prev.storeName,
            isVerified = if (data.has("is_verified")) data.optBoolean("is_verified", prev.isVerified) else prev.isVerified,
            rollBalance = if (data.has("roll_balance")) data.optInt("roll_balance", prev.rollBalance).coerceAtLeast(0) else prev.rollBalance,
            reserveRollBalance = if (data.has("reserve_roll_balance")) data.optInt("reserve_roll_balance", prev.reserveRollBalance).coerceAtLeast(0) else prev.reserveRollBalance,
            reserveResetAt = if (data.has("reserve_reset_at")) data.optNullableString("reserve_reset_at") else prev.reserveResetAt,
            reserveResetWib = if (data.has("reserve_reset_wib")) data.optNullableString("reserve_reset_wib") else prev.reserveResetWib,
            unlimitedActive = if (data.has("unlimited_active")) data.optBoolean("unlimited_active", prev.unlimitedActive) else prev.unlimitedActive,
            unlimitedUntil = if (data.has("unlimited_until")) data.optNullableString("unlimited_until") else prev.unlimitedUntil,
            unlimitedUntilWib = if (data.has("unlimited_until_wib")) data.optNullableString("unlimited_until_wib") else prev.unlimitedUntilWib,
            maintenanceMode = nextMaintenance,
            ledgerVersion = if (data.has("ledger_version")) data.optLong("ledger_version", prev.ledgerVersion).coerceAtLeast(0L) else prev.ledgerVersion,
            offlineAllowance = OfflineAllowance.fromJson(data.optJSONObject("offline_allowance")) ?: prev.offlineAllowance,
            lastSyncedAt = nowMs,
            authRequiredReason = null
        )
    }
}
