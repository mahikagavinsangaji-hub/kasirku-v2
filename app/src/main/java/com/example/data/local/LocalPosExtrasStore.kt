package com.example.data.local

import android.content.Context
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class BankAccountOption(
    val id: String,
    val bankName: String,
    val accountNumber: String,
    val accountHolder: String,
    val instructions: String = "",
    val isActive: Boolean = true
)

data class StorePaymentQrConfig(
    val qrisEnabled: Boolean = true,
    val showQrisOnCheckout: Boolean = false, // Default disembunyikan di Checkout Non-Tunai
    val qrisLabel: String = "QRIS Toko",
    val qrisImagePath: String = "",
    val qrisImageUrl: String = "",
    val qrisFeeType: String = "NOMINAL", // NOMINAL | PERCENT
    val qrisFeeValue: Long = 0L,
    val qrisInstructions: String = "Scan QRIS di atas untuk pembayaran barang, jasa, atau reservasi toko.",
    val bankAccounts: List<BankAccountOption> = emptyList()
)

data class OutletTableItem(
    val tableCode: String,
    val tableName: String,
    val capacity: Int = 4,
    val tokenVersion: Int = 1,
    val isActive: Boolean = true,
    val serverQrUrl: String = ""
)

enum class WebMenuTheme(val id: String, val label: String) {
    ESPRESSO_IVORY("espresso_ivory", "Espresso Ivory"),
    EMERALD_BISTRO("emerald_bistro", "Emerald Bistro"),
    NOIR_MINIMAL("noir_minimal", "Noir Minimal"),
    WARM_TERRACOTTA("warm_terracotta", "Warm Terracotta");

    companion object {
        fun fromId(raw: String): WebMenuTheme =
            entries.firstOrNull { it.id.equals(raw, ignoreCase = true) } ?: ESPRESSO_IVORY
    }
}

data class WebProductOverride(
    val productId: String,
    val visibleOnWeb: Boolean = true,
    val webName: String = "",
    val webPrice: Long? = null,
    val webDescription: String = "",
    val badge: String = "", // "", "Rekomendasi", "Terlaris", "Baru"
    val soldOut: Boolean = false,
    val sortOrder: Int = 0
)

data class WebMenuConfig(
    val tagline: String = "Pesan langsung dari meja atau bawa pulang dengan mudah.",
    val openHours: String = "Setiap hari • 08.00 – 22.00",
    val whatsappNumber: String = "",
    val themeId: String = WebMenuTheme.ESPRESSO_IVORY.id,
    val allowDineIn: Boolean = true,
    val allowTakeAway: Boolean = true,
    val defaultShowAllProducts: Boolean = true,
    val overrides: Map<String, WebProductOverride> = emptyMap()
) {
    fun resolveOverride(productId: String): WebProductOverride =
        overrides[productId] ?: WebProductOverride(
            productId = productId,
            visibleOnWeb = defaultShowAllProducts
        )
}

data class ReceiptExtraSettings(
    val headerSubtitle: String = "",
    val tampilModeLayanan: Boolean = true,
    val tampilNoWaPelanggan: Boolean = false,
    val tampilCatatanItem: Boolean = true,
    val tampilInfoLoyalty: Boolean = true,
    val tampilInfoNonTunai: Boolean = false,
    val tampilQrTransaksi: Boolean = false,
    val tampilFooterPromo: Boolean = true,
    val feedLinesMinimal: Int = 1 // 0..3 baris feed bawah sebelum potong kertas
)

data class ProductVariantOption(
    val id: String,
    val label: String,
    val extraPrice: Long = 0L
)

data class ProductVariantGroup(
    val id: String,
    val name: String,
    val isRequired: Boolean = false,
    val allowMultiple: Boolean = false,
    val options: List<ProductVariantOption> = emptyList()
)

/**
 * Penyimpanan lokal ringan (SharedPreferences + file internal) untuk:
 * 1. Sub-menu Mode Custom POS (mis. Token, Pulsa, Tagihan, Jasa)
 * 2. Konfigurasi Pembayaran Non-Tunai Toko (QRIS & Multi-Rekening)
 * 3. Daftar Meja Dine-In & versi token QR Meja
 * 4. Konfigurasi & visibilitas produk Menu Web Pelanggan
 * 5. Opsi tambahan tata letak Struk terbaru
 * 6. Varian / Topping kustom produk (mis. Level Pedas, Topping + biaya tambahan)
 */
object LocalPosExtrasStore {

    private const val PREF_NAME = "kasir_ku_pos_extras_v1"
    private const val KEY_CUSTOM_SUBMENUS = "custom_pos_submenus"
    private const val KEY_PAYMENT_CONFIG = "payment_qr_config_json"
    private const val KEY_TABLES = "outlet_tables_json"
    private const val KEY_WEB_MENU = "web_menu_config_json"
    private const val KEY_RECEIPT_EXTRA = "receipt_extra_settings_json"
    private const val KEY_PRODUCT_VARIANTS = "product_variants_map_json"
    private const val KEY_HOSTING_STORE_ID = "hosting_store_id"

    val DEFAULT_CUSTOM_SUBMENUS = listOf("Umum", "Token", "Pulsa", "Tagihan", "Jasa")

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)

    // --- 1. Sub-Menu Custom POS ---

    fun getCustomSubMenus(context: Context): List<String> {
        val raw = prefs(context).getString(KEY_CUSTOM_SUBMENUS, null) ?: return DEFAULT_CUSTOM_SUBMENUS
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val v = arr.optString(i).trim()
                    if (v.isNotBlank()) add(v)
                }
            }.ifEmpty { DEFAULT_CUSTOM_SUBMENUS }
        }.getOrDefault(DEFAULT_CUSTOM_SUBMENUS)
    }

    fun addCustomSubMenu(context: Context, label: String): List<String> {
        val clean = label.trim().take(40)
        if (clean.isBlank()) return getCustomSubMenus(context)
        val current = getCustomSubMenus(context).toMutableList()
        if (current.none { it.equals(clean, ignoreCase = true) }) {
            current.add(clean)
            saveCustomSubMenus(context, current)
        }
        return current
    }

    fun removeCustomSubMenu(context: Context, label: String): List<String> {
        if (label.equals("Umum", ignoreCase = true)) return getCustomSubMenus(context)
        val next = getCustomSubMenus(context)
            .filterNot { it.equals(label, ignoreCase = true) }
            .ifEmpty { DEFAULT_CUSTOM_SUBMENUS }
        saveCustomSubMenus(context, next)
        return next
    }

    private fun saveCustomSubMenus(context: Context, list: List<String>) {
        val arr = JSONArray()
        list.forEach { arr.put(it) }
        prefs(context).edit().putString(KEY_CUSTOM_SUBMENUS, arr.toString()).apply()
    }

    // --- 2. Konfigurasi Pembayaran Non-Tunai Toko (QRIS & Multi-Rekening) ---

    fun getPaymentQrConfig(context: Context): StorePaymentQrConfig {
        val raw = prefs(context).getString(KEY_PAYMENT_CONFIG, null) ?: return StorePaymentQrConfig()
        return runCatching {
            val o = JSONObject(raw)
            val banksArr = o.optJSONArray("bank_accounts") ?: JSONArray()
            val banks = buildList {
                for (i in 0 until banksArr.length()) {
                    val b = banksArr.optJSONObject(i) ?: continue
                    add(
                        BankAccountOption(
                            id = b.optString("id"),
                            bankName = b.optString("bank_name"),
                            accountNumber = b.optString("account_number"),
                            accountHolder = b.optString("account_holder"),
                            instructions = b.optString("instructions"),
                            isActive = b.optBoolean("is_active", true)
                        )
                    )
                }
            }
            StorePaymentQrConfig(
                qrisEnabled = o.optBoolean("qris_enabled", true),
                showQrisOnCheckout = o.optBoolean("show_qris_on_checkout", false),
                qrisLabel = o.optString("qris_label", "QRIS Toko").ifBlank { "QRIS Toko" },
                qrisImagePath = o.optString("qris_image_path", ""),
                qrisImageUrl = o.optString("qris_image_url", ""),
                qrisFeeType = o.optString("qris_fee_type", "NOMINAL").ifBlank { "NOMINAL" },
                qrisFeeValue = o.optLong("qris_fee_value", 0L),
                qrisInstructions = o.optString(
                    "qris_instructions",
                    "Scan QRIS di atas untuk pembayaran barang, jasa, atau reservasi toko."
                ),
                bankAccounts = banks
            )
        }.getOrDefault(StorePaymentQrConfig())
    }

    fun savePaymentQrConfig(context: Context, config: StorePaymentQrConfig) {
        val banksArr = JSONArray()
        config.bankAccounts.forEach { b ->
            banksArr.put(
                JSONObject().apply {
                    put("id", b.id)
                    put("bank_name", b.bankName)
                    put("account_number", b.accountNumber)
                    put("account_holder", b.accountHolder)
                    put("instructions", b.instructions)
                    put("is_active", b.isActive)
                }
            )
        }
        val root = JSONObject().apply {
            put("qris_enabled", config.qrisEnabled)
            put("show_qris_on_checkout", config.showQrisOnCheckout)
            put("qris_label", config.qrisLabel)
            put("qris_image_path", config.qrisImagePath)
            put("qris_image_url", config.qrisImageUrl)
            put("qris_fee_type", config.qrisFeeType)
            put("qris_fee_value", config.qrisFeeValue)
            put("qris_instructions", config.qrisInstructions)
            put("bank_accounts", banksArr)
        }
        prefs(context).edit().putString(KEY_PAYMENT_CONFIG, root.toString()).apply()
    }

    fun saveActiveQrisBytes(context: Context, bytes: ByteArray, ext: String = "webp"): String {
        val dir = File(context.applicationContext.filesDir, "payment_qr").apply { mkdirs() }
        // Hapus file QRIS lama agar ruang penyimpanan HP tetap hemat
        dir.listFiles()?.forEach { runCatching { it.delete() } }
        val target = File(dir, "qris_active.$ext")
        target.writeBytes(bytes)
        return target.absolutePath
    }

    fun clearActiveQrisFile(context: Context) {
        val dir = File(context.applicationContext.filesDir, "payment_qr")
        dir.listFiles()?.forEach { runCatching { it.delete() } }
    }

    // --- 3. Daftar Meja Dine-In (QR Code Meja 1, Meja 2, dst.) ---

    private fun defaultTables(): List<OutletTableItem> = listOf(
        OutletTableItem(tableCode = "M01", tableName = "Meja 1", capacity = 4),
        OutletTableItem(tableCode = "M02", tableName = "Meja 2", capacity = 4),
        OutletTableItem(tableCode = "M03", tableName = "Meja 3", capacity = 4),
        OutletTableItem(tableCode = "M04", tableName = "Meja 4", capacity = 4)
    )

    fun getTables(context: Context): List<OutletTableItem> {
        val raw = prefs(context).getString(KEY_TABLES, null) ?: return defaultTables()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val code = o.optString("table_code").trim()
                    if (code.isBlank()) continue
                    add(
                        OutletTableItem(
                            tableCode = code,
                            tableName = o.optString("table_name").ifBlank { code },
                            capacity = o.optInt("capacity", 4).coerceAtLeast(1),
                            tokenVersion = o.optInt("token_version", 1).coerceAtLeast(1),
                            isActive = o.optBoolean("is_active", true),
                            serverQrUrl = o.optString("server_qr_url", "")
                        )
                    )
                }
            }.ifEmpty { defaultTables() }
        }.getOrDefault(defaultTables())
    }

    fun saveTables(context: Context, list: List<OutletTableItem>) {
        val arr = JSONArray()
        list.forEach { t ->
            arr.put(
                JSONObject().apply {
                    put("table_code", t.tableCode)
                    put("table_name", t.tableName)
                    put("capacity", t.capacity)
                    put("token_version", t.tokenVersion)
                    put("is_active", t.isActive)
                    put("server_qr_url", t.serverQrUrl)
                }
            )
        }
        prefs(context).edit().putString(KEY_TABLES, arr.toString()).apply()
    }

    // --- 4. Manajemen Produk Menu Web Pelanggan ---

    fun getWebMenuConfig(context: Context): WebMenuConfig {
        val raw = prefs(context).getString(KEY_WEB_MENU, null) ?: return WebMenuConfig()
        return runCatching {
            val o = JSONObject(raw)
            val overridesObj = o.optJSONObject("overrides") ?: JSONObject()
            val map = linkedMapOf<String, WebProductOverride>()
            val keys = overridesObj.keys()
            while (keys.hasNext()) {
                val pid = keys.next()
                val item = overridesObj.optJSONObject(pid) ?: continue
                map[pid] = WebProductOverride(
                    productId = pid,
                    visibleOnWeb = item.optBoolean("visible", true),
                    webName = item.optString("web_name", ""),
                    webPrice = if (item.has("web_price") && !item.isNull("web_price")) {
                        item.optLong("web_price")
                    } else {
                        null
                    },
                    webDescription = item.optString("web_desc", ""),
                    badge = item.optString("badge", ""),
                    soldOut = item.optBoolean("sold_out", false),
                    sortOrder = item.optInt("sort_order", 0)
                )
            }
            WebMenuConfig(
                tagline = o.optString("tagline", "Pesan langsung dari meja atau bawa pulang dengan mudah."),
                openHours = o.optString("open_hours", "Setiap hari • 08.00 – 22.00"),
                whatsappNumber = o.optString("whatsapp_number", ""),
                themeId = o.optString("theme_id", WebMenuTheme.ESPRESSO_IVORY.id)
                    .ifBlank { WebMenuTheme.ESPRESSO_IVORY.id },
                allowDineIn = o.optBoolean("allow_dine_in", true),
                allowTakeAway = o.optBoolean("allow_take_away", true),
                defaultShowAllProducts = o.optBoolean("default_show_all", true),
                overrides = map
            )
        }.getOrDefault(WebMenuConfig())
    }

    fun saveWebMenuConfig(context: Context, config: WebMenuConfig) {
        val overridesObj = JSONObject()
        config.overrides.forEach { (pid, item) ->
            overridesObj.put(
                pid,
                JSONObject().apply {
                    put("visible", item.visibleOnWeb)
                    put("web_name", item.webName)
                    if (item.webPrice != null) {
                        put("web_price", item.webPrice)
                    } else {
                        put("web_price", JSONObject.NULL)
                    }
                    put("web_desc", item.webDescription)
                    put("badge", item.badge)
                    put("sold_out", item.soldOut)
                    put("sort_order", item.sortOrder)
                }
            )
        }
        val root = JSONObject().apply {
            put("tagline", config.tagline)
            put("open_hours", config.openHours)
            put("whatsapp_number", config.whatsappNumber)
            put("theme_id", config.themeId)
            put("allow_dine_in", config.allowDineIn)
            put("allow_take_away", config.allowTakeAway)
            put("default_show_all", config.defaultShowAllProducts)
            put("overrides", overridesObj)
        }
        prefs(context).edit().putString(KEY_WEB_MENU, root.toString()).apply()
    }

    // --- 5. Pengaturan Tambahan Tata Letak Struk ---

    fun getReceiptExtraSettings(context: Context): ReceiptExtraSettings {
        val sp = prefs(context)
        val raw = sp.getString(KEY_RECEIPT_EXTRA, null)
        val migratedKey = "receipt_qr_default_off_v1"
        val needMigration = !sp.getBoolean(migratedKey, false)
        if (raw == null) {
            if (needMigration) {
                sp.edit().putBoolean(migratedKey, true).apply()
            }
            return ReceiptExtraSettings()
        }
        return runCatching {
            val o = JSONObject(raw)
            val parsed = ReceiptExtraSettings(
                headerSubtitle = o.optString("header_subtitle", ""),
                tampilModeLayanan = o.optBoolean("tampil_mode_layanan", true),
                tampilNoWaPelanggan = o.optBoolean("tampil_no_wa_pelanggan", false),
                tampilCatatanItem = o.optBoolean("tampil_catatan_item", true),
                tampilInfoLoyalty = o.optBoolean("tampil_info_loyalty", true),
                tampilInfoNonTunai = o.optBoolean("tampil_info_non_tunai", false),
                tampilQrTransaksi = if (needMigration) false else o.optBoolean("tampil_qr_transaksi", false),
                tampilFooterPromo = o.optBoolean("tampil_footer_promo", true),
                feedLinesMinimal = o.optInt("feed_lines_minimal", 1).coerceIn(0, 3)
            )
            if (needMigration) {
                o.put("tampil_qr_transaksi", false)
                sp.edit()
                    .putString(KEY_RECEIPT_EXTRA, o.toString())
                    .putBoolean(migratedKey, true)
                    .apply()
            }
            parsed
        }.getOrDefault(ReceiptExtraSettings())
    }

    fun saveReceiptExtraSettings(context: Context, settings: ReceiptExtraSettings) {
        val root = JSONObject().apply {
            put("header_subtitle", settings.headerSubtitle)
            put("tampil_mode_layanan", settings.tampilModeLayanan)
            put("tampil_no_wa_pelanggan", settings.tampilNoWaPelanggan)
            put("tampil_catatan_item", settings.tampilCatatanItem)
            put("tampil_info_loyalty", settings.tampilInfoLoyalty)
            put("tampil_info_non_tunai", settings.tampilInfoNonTunai)
            put("tampil_qr_transaksi", settings.tampilQrTransaksi)
            put("tampil_footer_promo", settings.tampilFooterPromo)
            put("feed_lines_minimal", settings.feedLinesMinimal.coerceIn(0, 3))
        }
        prefs(context).edit().putString(KEY_RECEIPT_EXTRA, root.toString()).apply()
    }

    // --- 6. Varian / Add-on Kustom Produk (Level Pedas, Topping, dll.) ---

    fun getAllProductVariants(context: Context): Map<String, List<ProductVariantGroup>> {
        val raw = prefs(context).getString(KEY_PRODUCT_VARIANTS, null) ?: return emptyMap()
        return runCatching {
            val root = JSONObject(raw)
            val result = linkedMapOf<String, List<ProductVariantGroup>>()
            val keys = root.keys()
            while (keys.hasNext()) {
                val pid = keys.next()
                val groupsArr = root.optJSONArray(pid) ?: continue
                val groups = buildList {
                    for (i in 0 until groupsArr.length()) {
                        val g = groupsArr.optJSONObject(i) ?: continue
                        val gName = g.optString("name").trim()
                        if (gName.isBlank()) continue
                        val optsArr = g.optJSONArray("options") ?: JSONArray()
                        val opts = buildList {
                            for (j in 0 until optsArr.length()) {
                                val opt = optsArr.optJSONObject(j) ?: continue
                                val label = opt.optString("label").trim()
                                if (label.isBlank()) continue
                                add(
                                    ProductVariantOption(
                                        id = opt.optString("id").ifBlank { "opt_${i}_${j}" },
                                        label = label,
                                        extraPrice = opt.optLong("extra_price", 0L).coerceAtLeast(0L)
                                    )
                                )
                            }
                        }
                        if (opts.isNotEmpty()) {
                            add(
                                ProductVariantGroup(
                                    id = g.optString("id").ifBlank { "grp_$i" },
                                    name = gName,
                                    isRequired = g.optBoolean("is_required", false),
                                    allowMultiple = g.optBoolean("allow_multiple", false),
                                    options = opts
                                )
                            )
                        }
                    }
                }
                if (groups.isNotEmpty()) {
                    result[pid] = groups
                }
            }
            result
        }.getOrDefault(emptyMap())
    }

    fun getProductVariants(context: Context, productId: String): List<ProductVariantGroup> {
        if (productId.isBlank()) return emptyList()
        return getAllProductVariants(context)[productId].orEmpty()
    }

    fun saveProductVariants(
        context: Context,
        productId: String,
        groups: List<ProductVariantGroup>
    ) {
        if (productId.isBlank()) return
        val cleaned = groups.mapNotNull { g ->
            val gName = g.name.trim()
            val opts = g.options.mapNotNull { opt ->
                val label = opt.label.trim()
                if (label.isBlank()) null else opt.copy(
                    label = label,
                    extraPrice = opt.extraPrice.coerceAtLeast(0L)
                )
            }
            if (gName.isBlank() || opts.isEmpty()) null else g.copy(name = gName, options = opts)
        }
        val raw = prefs(context).getString(KEY_PRODUCT_VARIANTS, null)
        val root = runCatching { if (raw != null) JSONObject(raw) else JSONObject() }
            .getOrDefault(JSONObject())
        if (cleaned.isEmpty()) {
            root.remove(productId)
        } else {
            val groupsArr = JSONArray()
            cleaned.forEach { g ->
                val optsArr = JSONArray()
                g.options.forEach { opt ->
                    optsArr.put(
                        JSONObject().apply {
                            put("id", opt.id)
                            put("label", opt.label)
                            put("extra_price", opt.extraPrice.coerceAtLeast(0L))
                        }
                    )
                }
                groupsArr.put(
                    JSONObject().apply {
                        put("id", g.id)
                        put("name", g.name)
                        put("is_required", g.isRequired)
                        put("allow_multiple", g.allowMultiple)
                        put("options", optsArr)
                    }
                )
            }
            root.put(productId, groupsArr)
        }
        prefs(context).edit().putString(KEY_PRODUCT_VARIANTS, root.toString()).apply()
    }

    fun clearProductVariants(context: Context, productId: String) {
        saveProductVariants(context, productId, emptyList())
    }

    fun getHostingStoreId(context: Context): String {
        return prefs(context).getString(KEY_HOSTING_STORE_ID, "").orEmpty().trim()
    }

    fun saveHostingStoreId(context: Context, storeId: String) {
        val clean = storeId.trim()
        prefs(context).edit().putString(KEY_HOSTING_STORE_ID, clean).apply()
    }

    fun extractStoreIdFromJwt(token: String): String {
        val parts = token.trim().split('.')
        if (parts.size < 2) return ""
        return runCatching {
            val payloadBytes = Base64.decode(
                parts[1],
                Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING
            )
            val json = JSONObject(String(payloadBytes, Charsets.UTF_8))
            json.optString("store_id").trim()
        }.getOrDefault("")
    }
}
