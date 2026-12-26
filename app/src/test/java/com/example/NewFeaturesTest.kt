package com.example

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.BankAccountOption
import com.example.data.local.ProductVariantGroup
import com.example.data.local.ProductVariantOption
import com.example.data.local.StorePaymentQrConfig
import com.example.data.local.WebMenuConfig
import com.example.domain.model.CartItem
import com.example.domain.model.Product
import com.example.domain.model.StoreSettings
import com.example.sync.OrderNotifSettings
import com.example.sync.OrderNotifTone
import com.example.sync.OrderNotificationHelper
import com.example.sync.PendingWebSyncStore
import com.example.ui.components.WebMenuHtmlBuilder
import com.example.util.CustomerDisplayLanServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class NewFeaturesTest {

    private val context: Context
        get() = ApplicationProvider.getApplicationContext()

    @Test
    fun `order notification settings round trip clamps values and separates push fallback channel`() {
        assertNotEquals(
            OrderNotificationHelper.CHANNEL_ID,
            OrderNotificationHelper.PUSH_FALLBACK_CHANNEL_ID
        )

        OrderNotificationHelper.saveOrderNotifSettings(
            context,
            OrderNotifSettings(
                soundEnabled = false,
                vibrateEnabled = true,
                volume = 180,
                tone = OrderNotifTone.ALARM_LOUD,
                estimatedPrepMinutes = 2
            )
        )
        val savedHighVolLowPrep = OrderNotificationHelper.getOrderNotifSettings(context)
        assertFalse(savedHighVolLowPrep.soundEnabled)
        assertTrue(savedHighVolLowPrep.vibrateEnabled)
        assertEquals(100, savedHighVolLowPrep.volume)
        assertEquals(OrderNotifTone.ALARM_LOUD, savedHighVolLowPrep.tone)
        assertEquals(5, savedHighVolLowPrep.estimatedPrepMinutes)

        OrderNotificationHelper.saveOrderNotifSettings(
            context,
            OrderNotifSettings(
                soundEnabled = true,
                vibrateEnabled = false,
                volume = -10,
                tone = OrderNotifTone.CHIME_POS,
                estimatedPrepMinutes = 240
            )
        )
        val savedLowVolHighPrep = OrderNotificationHelper.getOrderNotifSettings(context)
        assertTrue(savedLowVolHighPrep.soundEnabled)
        assertFalse(savedLowVolHighPrep.vibrateEnabled)
        assertEquals(10, savedLowVolHighPrep.volume)
        assertEquals(OrderNotifTone.CHIME_POS, savedLowVolHighPrep.tone)
        assertEquals(120, savedLowVolHighPrep.estimatedPrepMinutes)
    }

    @Test
    fun `pending web sync store tracks queued prep time and product variants`() {
        assertFalse(PendingWebSyncStore.hasPending(context))

        PendingWebSyncStore.enqueuePrepMinutes(context, 25)
        assertTrue(PendingWebSyncStore.hasPending(context))
        assertEquals(1, PendingWebSyncStore.pendingCount.value)

        PendingWebSyncStore.enqueueProductVariants(context, "prod-1", 15000L)
        assertEquals(2, PendingWebSyncStore.pendingCount.value)

        // Updating same product id overwrites instead of duplicating outbox entry
        PendingWebSyncStore.enqueueProductVariants(context, "prod-1", 18000L)
        assertEquals(2, PendingWebSyncStore.pendingCount.value)

        PendingWebSyncStore.enqueueProductVariants(context, "prod-2", 22000L)
        assertEquals(3, PendingWebSyncStore.pendingCount.value)
    }

    @Test
    fun `web menu preview html includes prep time copy actions and variant groups`() {
        val product = Product(
            id = "p-kopi",
            kodeBarcode = "8990001",
            namaProduk = "Kopi Susu Gula Aren",
            kategori = "Minuman",
            hargaBeli = 8000L,
            hargaJual = 18000L,
            stok = 20
        )
        val groups = listOf(
            ProductVariantGroup(
                id = "g-size",
                name = "Ukuran",
                isRequired = true,
                allowMultiple = false,
                options = listOf(
                    ProductVariantOption(id = "o-reg", label = "Regular", extraPrice = 0L),
                    ProductVariantOption(id = "o-lrg", label = "Large", extraPrice = 5000L)
                )
            )
        )
        val paymentCfg = StorePaymentQrConfig(
            bankAccounts = listOf(
                BankAccountOption(
                    id = "bank-bca",
                    bankName = "BCA",
                    accountNumber = "1234567890",
                    accountHolder = "Kasir KU",
                    isActive = true
                )
            )
        )

        val html = WebMenuHtmlBuilder.buildPreviewHtml(
            storeSettings = StoreSettings(namaWarung = "Kedai Uji"),
            webConfig = WebMenuConfig(),
            products = listOf(product),
            paymentQrConfig = paymentCfg,
            estimatedPrepMinutes = 20,
            variantsByProduct = mapOf(product.id to groups)
        )

        assertTrue(html.contains("Estimasi siap ~20 mnt"))
        assertTrue(html.contains("Salin Nominal"))
        assertTrue(html.contains("Salin No. Rekening"))
        assertTrue(html.contains("variantGroups"))
        assertTrue(html.contains("Ukuran"))
        assertTrue(html.contains("Large"))
        assertTrue(html.contains("prevVarModal"))
    }

    @Test
    fun `customer display lan server builds live json html and access url`() {
        val cart = listOf(
            CartItem(
                productId = "p-es",
                kodeBarcode = "8991234",
                namaProduk = "Es Kopi Susu",
                hargaJual = 14000L,
                qty = 2,
                satuan = "cup",
                hargaAsli = 15000L,
                diskonPerUnit = 1000L,
                catatanKhusus = "Less sugar"
            )
        )
        val qrCfg = StorePaymentQrConfig(
            qrisEnabled = true,
            qrisLabel = "QRIS Kasir KU",
            bankAccounts = listOf(
                BankAccountOption("b1", "BCA", "11223344", "Toko Uji", isActive = true),
                BankAccountOption("b2", "BRI", "99887766", "Nonaktif", isActive = false)
            )
        )
        val snapshot = CustomerDisplayLanServer.createSnapshot(
            storeSettings = StoreSettings(namaWarung = "Kedai Test", alamat = "Jl. Mawar 1", noTelepon = "0812345"),
            cart = cart,
            paymentQrConfig = qrCfg,
            qrisDataUri = "data:image/png;base64,AAAA"
        )
        val json = CustomerDisplayLanServer.buildStateJson(snapshot)
        assertTrue(json.contains("Kedai Test"))
        assertTrue(json.contains("Es Kopi Susu"))
        assertTrue(json.contains("\"totalItems\":2"))
        assertTrue(json.contains("\"totalDiscountSaved\":2000"))
        assertTrue(json.contains("\"grandTotal\":28000"))
        assertTrue(json.contains("BCA"))
        assertFalse(json.contains("Nonaktif"))

        val html = CustomerDisplayLanServer.buildCustomerDisplayHtml()
        assertTrue(html.contains("/api/state"))
        assertTrue(html.contains("QRIS Toko"))
        assertTrue(html.contains("setInterval(poll, 1200)"))

        val url = CustomerDisplayLanServer.buildAccessUrl(8765, "192.168.1.5")
        assertTrue(url.endsWith("://192.168.1.5:8765"))
    }
}
