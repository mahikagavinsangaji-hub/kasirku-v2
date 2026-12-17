package com.example

import android.app.Application
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.example.domain.model.ServerKeepAliveStatus
import com.example.ui.components.SettingsSecurityAndServerCard
import com.example.ui.theme.KasirKuTheme
import com.example.ui.viewmodel.ServerConnectionStatus
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class DeveloperModeAndSecurityTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `server url and client key stay hidden until version badge is tapped 7 times`() {
        val notifications = mutableListOf<String>()
        composeRule.mainClock.autoAdvance = false

        composeRule.setContent {
            KasirKuTheme {
                var devMode by remember { mutableStateOf(false) }
                SettingsSecurityAndServerCard(
                    apiBaseUrl = "https://mahika.mitraweb.it/kasirku",
                    apiClientKey = "secret-key-01",
                    keepAliveStatus = ServerKeepAliveStatus(lastMessage = "Online"),
                    serverConnectionStatus = ServerConnectionStatus.ValidConnected(
                        "https://mahika.mitraweb.it/kasirku",
                        "12:00"
                    ),
                    developerModeEnabled = devMode,
                    onSetDeveloperMode = { devMode = it },
                    onNotify = { notifications.add(it) },
                    onPingServer = {},
                    onSyncDatabase = {},
                    onOpenServerConfigDialog = {},
                    onOpenLegalUrlsDialog = {},
                    onOpenPrivacyPolicyDialog = {},
                    onOpenDeleteAccountWeb = {}
                )
            }
        }
        composeRule.mainClock.advanceTimeBy(100L)

        // Hidden by default for regular users
        composeRule.onNodeWithTag("settings_developer_mode_panel").assertDoesNotExist()
        composeRule.onNodeWithTag("settings_server_config_button").assertDoesNotExist()
        composeRule.onNodeWithText("Endpoint API: https://mahika.mitraweb.it/kasirku", substring = true)
            .assertDoesNotExist()

        // Privacy policy and delete account buttons are visible to regular users
        composeRule.onNodeWithTag("settings_privacy_policy_button").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_delete_account_web_button").assertIsDisplayed()

        // Tap 6 times (fast enough within 4s reset window): remains locked, shows countdown hint
        val trigger = composeRule.onNodeWithTag("settings_version_developer_trigger")
        repeat(6) {
            trigger.performClick()
            composeRule.mainClock.advanceTimeBy(100L)
        }
        composeRule.onNodeWithTag("settings_developer_mode_panel").assertDoesNotExist()
        assertTrue(notifications.any { it.contains("Ketuk 1x lagi") })

        // 7th tap unlocks Developer Mode and reveals Endpoint API + Server Config controls
        trigger.performClick()
        composeRule.mainClock.advanceTimeBy(100L)
        composeRule.onNodeWithTag("settings_developer_mode_panel").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_server_config_button").assertIsDisplayed()
        composeRule.onNodeWithText("Endpoint API: https://mahika.mitraweb.it/kasirku", substring = true)
            .assertIsDisplayed()

        // Tapping Lock re-hides developer configuration
        composeRule.onNodeWithTag("settings_developer_mode_lock_button").performClick()
        composeRule.mainClock.advanceTimeBy(100L)
        composeRule.onNodeWithTag("settings_developer_mode_panel").assertDoesNotExist()
    }

    @Test
    fun `customer service gradient buttons render distinct banner and action button and invoke clicks`() {
        var drawerClicked = 0
        var dialogClicked = 0
        composeRule.mainClock.autoAdvance = false

        composeRule.setContent {
            KasirKuTheme {
                androidx.compose.foundation.layout.Column {
                    com.example.ui.components.CustomerServiceDrawerBannerButton(
                        onClick = { drawerClicked++ },
                        modifier = androidx.compose.ui.Modifier.testTag("test_cs_drawer")
                    )
                    com.example.ui.components.CustomerServiceGradientButton(
                        text = "Hubungi Customer Service",
                        onClick = { dialogClicked++ },
                        modifier = androidx.compose.ui.Modifier.testTag("test_cs_action")
                    )
                }
            }
        }
        composeRule.mainClock.advanceTimeBy(100L)

        composeRule.onNodeWithTag("test_cs_drawer").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("test_cs_action").assertIsDisplayed().performClick()
        composeRule.mainClock.advanceTimeBy(50L)

        org.junit.Assert.assertEquals(1, drawerClicked)
        org.junit.Assert.assertEquals(1, dialogClicked)
        composeRule.onNodeWithText("Bantuan & Chat WhatsApp Resmi").assertIsDisplayed()
        composeRule.onNodeWithText("Hubungi Customer Service").assertIsDisplayed()
    }

    @Test
    fun `top bar roll chip centers cleanly and cloud sync icon displays without status text`() {
        var activeState by mutableStateOf(com.example.domain.model.RollServerState())
        var syncState by mutableStateOf<com.example.sync.SyncStatus>(com.example.sync.SyncStatus.Syncing)

        composeRule.setContent {
            KasirKuTheme {
                androidx.compose.material3.Surface {
                    androidx.compose.foundation.layout.Row(
                        modifier = androidx.compose.ui.Modifier.fillMaxWidth(),
                        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                    ) {
                        androidx.compose.foundation.layout.Box(modifier = androidx.compose.ui.Modifier.weight(1f))
                        com.example.ui.components.TopBarRollBalanceChip(
                            rollState = activeState,
                            isSyncing = false,
                            onSyncClick = {},
                            onOpenAuthModal = {},
                            onContactCustomerService = {},
                            onNotify = {}
                        )
                        androidx.compose.foundation.layout.Box(
                            modifier = androidx.compose.ui.Modifier.weight(1f),
                            contentAlignment = androidx.compose.ui.Alignment.CenterEnd
                        ) {
                            com.example.ui.components.SyncStatusPill(
                                syncStatus = syncState,
                                pendingCount = 0,
                                isCloudConnected = true,
                                onClick = {}
                            )
                        }
                    }
                }
            }
        }
        composeRule.waitForIdle()

        // Disconnected state must not show any roll chip or prompt; sync pill has no "Sinkron..." / "Disinkron" text
        composeRule.onNodeWithTag("topbar_roll_balance_chip").assertDoesNotExist()
        composeRule.onNodeWithTag("frozen_header_store_roll_strip").assertDoesNotExist()
        composeRule.onNodeWithTag("roll_open_auth_modal_button").assertDoesNotExist()
        composeRule.onNodeWithTag("sync_status_pill").assertIsDisplayed()
        composeRule.onNodeWithText("Sinkron...").assertDoesNotExist()
        composeRule.onNodeWithText("Disinkron", substring = true).assertDoesNotExist()
        composeRule.onNodeWithText("Belum Terhubung").assertDoesNotExist()

        // Connected state displays centered roll chip and icon-only synced cloud pill (no timestamp/disinkron text)
        composeRule.runOnIdle {
            activeState = com.example.domain.model.RollServerState(
                token = "tok-active-1",
                storeId = "S-100",
                storeCode = "TOKO100",
                storeName = "Warung Kasir",
                rollBalance = 50,
                reserveRollBalance = 30
            )
            syncState = com.example.sync.SyncStatus.Synced("Tersinkron 12:00", "12:00")
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("topbar_roll_balance_chip").assertIsDisplayed()
        composeRule.onNodeWithText("50 + 30").assertIsDisplayed()
        composeRule.onNodeWithTag("sync_status_pill").assertIsDisplayed()
        composeRule.onNodeWithText("12:00").assertDoesNotExist()
        composeRule.onNodeWithText("Tersinkron", substring = true).assertDoesNotExist()
        composeRule.onNodeWithText("Kode Toko: TOKO100").assertDoesNotExist()

        composeRule.onNodeWithTag("topbar_roll_balance_chip").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Akun Aktif").assertIsDisplayed()
        composeRule.onNodeWithText("Kode Toko: TOKO100").assertIsDisplayed()
        composeRule.onNodeWithText("Rol Utama").assertIsDisplayed()
        composeRule.onNodeWithText("50").assertIsDisplayed()
        composeRule.onNodeWithText("Rol Cadangan").assertIsDisplayed()
        composeRule.onNodeWithText("30").assertIsDisplayed()
        composeRule.onNodeWithTag("roll_logout_store_button").assertDoesNotExist()
        composeRule.onNodeWithText("Keluar / Logout").assertDoesNotExist()
    }

    @Test
    fun `syncWithKasirKuLogin auto registers owner store on serverol when login returns 404`() = kotlinx.coroutines.runBlocking {
        class InMemoryStorage : com.example.data.remote.RollStateStorage {
            var current = com.example.domain.model.RollServerState()
            override suspend fun load() = current
            override suspend fun save(state: com.example.domain.model.RollServerState) { current = state }
            override suspend fun clear() { current = com.example.domain.model.RollServerState() }
        }

        val paths = mutableListOf<String>()
        val transport = object : com.example.data.remote.RollHttpTransport {
            override suspend fun execute(
                method: String,
                path: String,
                bodyJson: String?,
                bearerToken: String?,
                timeoutMs: Long
            ): com.example.data.remote.RollHttpResponse {
                paths.add(path)
                return when (path) {
                    "/auth/login" -> com.example.data.remote.RollHttpResponse(
                        404,
                        """{"error":"USER_NOT_FOUND","message":"Akun belum terdaftar di Roll Server."}"""
                    )
                    "/auth/register" -> com.example.data.remote.RollHttpResponse(
                        201,
                        """{"token":"tok-reg-404","store":{"store_id":"S-404","store_code":"KSR404","store_name":"Toko Baru","is_verified":true,"roll_balance":50,"reserve_roll_balance":30,"ledger_version":1}}"""
                    )
                    else -> com.example.data.remote.RollHttpResponse(404, "{}")
                }
            }
        }
        val client = com.example.data.remote.RollServerClient(InMemoryStorage(), transport) { 1_766_500_000_000L }
        val res = client.syncWithKasirKuLogin(
            email = "ownerbaru@kasirku.id",
            password = "password123",
            storeName = "Toko Baru",
            ownerPhone = "6281234567890"
        ).getOrThrow()

        assertTrue(res.connected)
        assertTrue(res.autoRegistered)
        org.junit.Assert.assertEquals(listOf("/auth/login", "/auth/register"), paths)
        org.junit.Assert.assertEquals("tok-reg-404", res.state.token)
        org.junit.Assert.assertEquals(50, res.state.rollBalance)
        org.junit.Assert.assertEquals(30, res.state.reserveRollBalance)
    }
}
