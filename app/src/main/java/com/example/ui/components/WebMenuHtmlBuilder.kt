package com.example.ui.components

import com.example.data.local.ProductVariantGroup
import com.example.data.local.StorePaymentQrConfig
import com.example.data.local.WebMenuConfig
import com.example.data.local.WebMenuTheme
import com.example.domain.model.Product
import com.example.domain.model.StoreSettings
import org.json.JSONArray
import org.json.JSONObject

/**
 * Membangun halaman HTML5 menu pelanggan yang simpel, berkelas, responsif, dan modern.
 * Seluruh teks pengguna/produk di-escape ketat & URL gambar hanya mengizinkan HTTPS
 * (kecuali data URI base64 lokal untuk pratinjau QRIS milik toko sendiri).
 */
object WebMenuHtmlBuilder {

    private data class Palette(
        val bg: String,
        val surface: String,
        val surfaceAlt: String,
        val ink: String,
        val muted: String,
        val accent: String,
        val accentInk: String,
        val border: String,
        val badgeBg: String,
        val badgeInk: String
    )

    private fun paletteFor(theme: WebMenuTheme): Palette = when (theme) {
        WebMenuTheme.ESPRESSO_IVORY -> Palette(
            bg = "#FAF7F2",
            surface = "#FFFFFF",
            surfaceAlt = "#F2ECE1",
            ink = "#1F1B18",
            muted = "#6F645B",
            accent = "#2C221E",
            accentInk = "#FAF7F2",
            border = "#E6DDD0",
            badgeBg = "#EFE3D2",
            badgeInk = "#6B4423"
        )
        WebMenuTheme.EMERALD_BISTRO -> Palette(
            bg = "#F5F7F5",
            surface = "#FFFFFF",
            surfaceAlt = "#E9EFEA",
            ink = "#14221C",
            muted = "#566860",
            accent = "#144534",
            accentInk = "#F5F7F5",
            border = "#D6E0D9",
            badgeBg = "#DDECE4",
            badgeInk = "#114B36"
        )
        WebMenuTheme.NOIR_MINIMAL -> Palette(
            bg = "#F6F6F7",
            surface = "#FFFFFF",
            surfaceAlt = "#ECECEF",
            ink = "#111215",
            muted = "#5C606B",
            accent = "#111215",
            accentInk = "#FFFFFF",
            border = "#E2E4E9",
            badgeBg = "#111215",
            badgeInk = "#FFFFFF"
        )
        WebMenuTheme.WARM_TERRACOTTA -> Palette(
            bg = "#FCF8F5",
            surface = "#FFFFFF",
            surfaceAlt = "#F6EAE2",
            ink = "#241814",
            muted = "#7A6056",
            accent = "#9E472A",
            accentInk = "#FFFFFF",
            border = "#EADBD1",
            badgeBg = "#FBE6DC",
            badgeInk = "#8F3B1F"
        )
    }

    private fun escapeHtml(raw: String): String = buildString(raw.length) {
        for (ch in raw) {
            when (ch) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                '\'' -> append("&#39;")
                else -> append(ch)
            }
        }
    }

    fun buildPreviewHtml(
        storeSettings: StoreSettings,
        webConfig: WebMenuConfig,
        products: List<Product>,
        isWidePreview: Boolean = false,
        paymentQrConfig: StorePaymentQrConfig = StorePaymentQrConfig(),
        qrisPreviewDataUri: String = "",
        estimatedPrepMinutes: Int = 15,
        variantsByProduct: Map<String, List<ProductVariantGroup>> = emptyMap()
    ): String {
        val safePrepMinutes = estimatedPrepMinutes.coerceIn(5, 120)
        val theme = WebMenuTheme.fromId(webConfig.themeId)
        val p = paletteFor(theme)
        val storeName = escapeHtml(storeSettings.namaWarung.ifBlank { "Kasir KU" })
        val tagline = escapeHtml(webConfig.tagline.ifBlank { "Menu pilihan terbaik untuk Anda." })
        val openHours = escapeHtml(webConfig.openHours.trim())
        val address = escapeHtml(storeSettings.alamat.trim())

        val visibleProducts = products
            .mapNotNull { product ->
                val ov = webConfig.resolveOverride(product.id)
                if (!ov.visibleOnWeb) null else Pair(product, ov)
            }
            .sortedWith(compareBy({ it.second.sortOrder }, { it.first.kategori.lowercase() }, { it.first.namaProduk.lowercase() }))

        val categories = listOf("Semua") + visibleProducts
            .map { it.first.kategori.ifBlank { "Menu Lainnya" } }
            .distinctBy { it.lowercase() }

        val dataArray = JSONArray()
        visibleProducts.forEach { (prod, ov) ->
            val displayName = ov.webName.trim().ifBlank { prod.namaProduk }
            val displayPrice = ov.webPrice ?: prod.hargaJual
            val category = prod.kategori.ifBlank { "Menu Lainnya" }
            val initials = displayName
                .split(" ")
                .filter { it.isNotBlank() }
                .take(2)
                .joinToString("") { it.take(1).uppercase() }
                .ifBlank { "M" }

            val groupsJson = JSONArray()
            variantsByProduct[prod.id].orEmpty().filter { it.options.isNotEmpty() }.forEach { grp ->
                groupsJson.put(
                    JSONObject().apply {
                        put("name", grp.name)
                        put("isRequired", grp.isRequired)
                        put("allowMultiple", grp.allowMultiple)
                        put("options", JSONArray().apply {
                            grp.options.forEach { opt ->
                                put(
                                    JSONObject().apply {
                                        put("id", opt.id)
                                        put("label", opt.label)
                                        put("extraPrice", opt.extraPrice.coerceAtLeast(0L))
                                    }
                                )
                            }
                        })
                    }
                )
            }

            dataArray.put(
                JSONObject().apply {
                    put("id", prod.id)
                    put("name", displayName)
                    put("cat", category)
                    put("price", displayPrice)
                    put("unit", prod.satuan.ifBlank { "pcs" })
                    put("desc", ov.webDescription.trim())
                    put("badge", ov.badge.trim())
                    put("soldOut", ov.soldOut || (!prod.isUnlimitedStock && prod.stok <= 0))
                    put("img", if (prod.fotoUrl.trim().startsWith("https://", ignoreCase = true)) prod.fotoUrl.trim() else "")
                    put("initials", initials)
                    put("variantGroups", groupsJson)
                }
            )
        }
        val safeJson = dataArray.toString().replace("</", "<\\/")

        val categoriesJson = JSONArray().apply {
            categories.forEach { put(it) }
        }.toString().replace("</", "<\\/")

        val paymentsArray = JSONArray().apply {
            put(
                JSONObject().apply {
                    put("type", "QRIS")
                    put("label", paymentQrConfig.qrisLabel.ifBlank { "QRIS Toko" })
                    put("instructions", paymentQrConfig.qrisInstructions.ifBlank { "Scan QRIS toko setelah pesanan diterima penjual." })
                    put("qrisImg", if (qrisPreviewDataUri.startsWith("data:image/")) qrisPreviewDataUri else "")
                }
            )
            paymentQrConfig.bankAccounts.filter { it.isActive }.forEach { bank ->
                put(
                    JSONObject().apply {
                        put("type", "BANK_TRANSFER")
                        put("label", "Transfer ${bank.bankName}")
                        put("bankName", bank.bankName)
                        put("accountNumber", bank.accountNumber)
                        put("accountHolder", bank.accountHolder)
                        put("instructions", bank.instructions)
                    }
                )
            }
            put(
                JSONObject().apply {
                    put("type", "TUNAI")
                    put("label", "Tunai di Kasir")
                    put("instructions", "Bayar langsung saat pesanan diterima / di kasir.")
                }
            )
        }
        val safePaymentsJson = paymentsArray.toString().replace("</", "<\\/")

        val modeButtonsHtml = buildString {
            if (webConfig.allowDineIn) {
                append("""<button class="mode-btn active" data-mode="DINE_IN" type="button">Makan di Tempat</button>""")
            }
            if (webConfig.allowTakeAway) {
                val activeClass = if (!webConfig.allowDineIn) " active" else ""
                append("""<button class="mode-btn$activeClass" data-mode="TAKE_AWAY" type="button">Take Away</button>""")
            }
        }

        val containerMaxWidth = if (isWidePreview) "1120px" else "100%"

        return """
<!DOCTYPE html>
<html lang="id">
<head>
<meta charset="utf-8" />
<meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0" />
<title>$storeName — Menu Pelanggan</title>
<style>
  :root {
    --bg: ${p.bg};
    --surface: ${p.surface};
    --surface-alt: ${p.surfaceAlt};
    --ink: ${p.ink};
    --muted: ${p.muted};
    --accent: ${p.accent};
    --accent-ink: ${p.accentInk};
    --border: ${p.border};
    --badge-bg: ${p.badgeBg};
    --badge-ink: ${p.badgeInk};
    --ok: #15803D;
    --ok-bg: #DCFCE7;
    --err: #B91C1C;
    --err-bg: #FEE2E2;
  }
  * { box-sizing: border-box; -webkit-tap-highlight-color: transparent; }
  html, body {
    margin: 0;
    padding: 0;
    width: 100%;
    overflow-x: hidden;
    background: var(--bg);
    color: var(--ink);
    font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, "Helvetica Neue", Arial, sans-serif;
    line-height: 1.45;
  }
  .shell {
    width: 100%;
    max-width: $containerMaxWidth;
    margin: 0 auto;
    min-height: 100vh;
    background: var(--bg);
    padding-bottom: 56px;
  }
  .hero {
    padding: 20px 16px 16px;
    border-bottom: 1px solid var(--border);
    background: linear-gradient(180deg, var(--surface) 0%, var(--bg) 100%);
  }
  .eyebrow {
    display: inline-flex;
    align-items: center;
    gap: 6px;
    font-size: 10.5px;
    letter-spacing: 0.12em;
    text-transform: uppercase;
    font-weight: 700;
    color: var(--muted);
    margin-bottom: 6px;
  }
  .dot {
    width: 6px;
    height: 6px;
    border-radius: 50%;
    background: #1F8A5B;
    display: inline-block;
  }
  h1 {
    font-family: Georgia, "Times New Roman", serif;
    font-size: clamp(22px, 5vw, 30px);
    line-height: 1.15;
    font-weight: 700;
    letter-spacing: -0.02em;
    margin: 0 0 6px;
    color: var(--ink);
    word-break: break-word;
  }
  .tagline {
    margin: 0;
    font-size: 13.5px;
    color: var(--muted);
    max-width: 560px;
  }
  .meta-row {
    display: flex;
    flex-wrap: wrap;
    gap: 6px;
    margin-top: 12px;
    font-size: 11.5px;
    color: var(--muted);
  }
  .meta-pill {
    background: var(--surface-alt);
    border: 1px solid var(--border);
    padding: 4px 10px;
    border-radius: 999px;
    font-weight: 500;
  }
  .mode-row {
    display: flex;
    flex-wrap: wrap;
    align-items: center;
    gap: 8px;
    margin-top: 14px;
  }
  .mode-switch {
    display: inline-flex;
    flex-wrap: wrap;
    background: var(--surface-alt);
    padding: 3px;
    border-radius: 999px;
    border: 1px solid var(--border);
    gap: 3px;
  }
  .mode-btn {
    border: none;
    background: transparent;
    color: var(--muted);
    font-size: 12px;
    font-weight: 600;
    padding: 8px 12px;
    border-radius: 999px;
    cursor: pointer;
    white-space: nowrap;
  }
  .mode-btn.active {
    background: var(--accent);
    color: var(--accent-ink);
    box-shadow: 0 2px 6px rgba(0, 0, 0, 0.12);
  }
  .header-cart-btn {
    display: inline-flex;
    align-items: center;
    gap: 6px;
    border: 1.5px solid var(--accent);
    background: var(--surface);
    color: var(--accent);
    font-size: 12px;
    font-weight: 700;
    padding: 8px 13px;
    border-radius: 999px;
    cursor: pointer;
    white-space: nowrap;
  }
  .header-cart-btn.has-items {
    background: var(--accent);
    color: var(--accent-ink);
  }
  .cart-badge-pill {
    display: inline-flex;
    align-items: center;
    justify-content: center;
    min-width: 19px;
    height: 19px;
    padding: 0 5px;
    border-radius: 999px;
    background: rgba(255, 255, 255, 0.24);
    font-size: 10.5px;
    font-weight: 800;
  }
  .header-cart-btn:not(.has-items) .cart-badge-pill {
    background: var(--surface-alt);
    color: var(--accent);
  }
  .panel-card {
    display: none;
    margin: 12px 16px 0;
    background: var(--surface);
    border: 1.5px solid var(--accent);
    border-radius: 16px;
    padding: 14px;
    box-shadow: 0 8px 22px rgba(0, 0, 0, 0.08);
  }
  .panel-card.show { display: block; }
  .panel-head {
    display: flex;
    justify-content: space-between;
    align-items: center;
    gap: 8px;
    margin-bottom: 6px;
  }
  .panel-head h3 {
    margin: 0;
    font-family: Georgia, serif;
    font-size: 16.5px;
    color: var(--ink);
  }
  .panel-sub {
    font-size: 12px;
    color: var(--muted);
    margin-bottom: 10px;
  }
  .cart-item-row {
    display: flex;
    align-items: center;
    justify-content: space-between;
    gap: 8px;
    padding: 8px 0;
    border-bottom: 1px solid var(--border);
  }
  .cart-item-info { flex: 1; min-width: 0; }
  .cart-item-name { font-size: 13px; font-weight: 700; color: var(--ink); word-break: break-word; }
  .cart-item-price { font-size: 11.5px; color: var(--muted); }
  .cart-total-row {
    display: flex;
    justify-content: space-between;
    align-items: center;
    padding: 10px 0;
    font-size: 15px;
    font-weight: 800;
    color: var(--ink);
  }
  .form-block {
    border-top: 1px solid var(--border);
    padding-top: 12px;
    display: flex;
    flex-direction: column;
    gap: 8px;
  }
  .field-label {
    font-size: 11.5px;
    font-weight: 700;
    color: var(--ink);
    margin-bottom: -4px;
  }
  .field {
    width: 100%;
    border: 1px solid var(--border);
    background: var(--surface);
    color: var(--ink);
    border-radius: 10px;
    padding: 10px 12px;
    font-size: 13px;
    outline: none;
  }
  .field:focus { border-color: var(--accent); }
  .pay-box {
    background: var(--surface-alt);
    border: 1px solid var(--border);
    border-radius: 12px;
    padding: 10px 12px;
    font-size: 12px;
    color: var(--ink);
  }
  .qris-preview {
    margin-top: 8px;
    display: flex;
    flex-direction: column;
    align-items: center;
    gap: 6px;
    background: #FFFFFF;
    border: 1px solid var(--border);
    border-radius: 12px;
    padding: 10px;
    text-align: center;
  }
  .qris-preview img {
    max-width: 180px;
    width: 100%;
    height: auto;
    border-radius: 8px;
    border: 1px solid var(--border);
  }
  .qris-placeholder {
    width: 140px;
    height: 140px;
    border-radius: 12px;
    border: 1.5px dashed var(--accent);
    display: flex;
    flex-direction: column;
    align-items: center;
    justify-content: center;
    font-size: 11px;
    font-weight: 700;
    color: var(--accent);
    padding: 8px;
    background: var(--surface-alt);
  }
  .cart-actions {
    display: flex;
    flex-wrap: wrap;
    gap: 8px;
    margin-top: 6px;
  }
  .btn-outline-sm {
    border: 1px solid var(--border);
    background: var(--surface-alt);
    color: var(--ink);
    border-radius: 10px;
    padding: 9px 12px;
    font-size: 12px;
    font-weight: 600;
    cursor: pointer;
  }
  .btn-primary-sm {
    flex: 1 1 160px;
    border: none;
    background: var(--accent);
    color: var(--accent-ink);
    border-radius: 10px;
    padding: 10px 14px;
    font-size: 12.5px;
    font-weight: 700;
    cursor: pointer;
  }
  .msg {
    margin-top: 8px;
    padding: 9px 11px;
    border-radius: 10px;
    font-size: 12px;
    font-weight: 600;
  }
  .msg.ok { background: var(--ok-bg); color: var(--ok); }
  .msg.err { background: var(--err-bg); color: var(--err); }
  .status-steps {
    display: flex;
    flex-direction: column;
    gap: 8px;
    margin: 10px 0;
  }
  .step-item {
    display: flex;
    align-items: flex-start;
    gap: 8px;
    font-size: 12px;
    color: var(--muted);
  }
  .step-dot {
    width: 18px;
    height: 18px;
    border-radius: 50%;
    flex: 0 0 18px;
    border: 2px solid var(--border);
    display: flex;
    align-items: center;
    justify-content: center;
    font-size: 10px;
    font-weight: 800;
    margin-top: 1px;
    background: var(--surface);
  }
  .step-item.done { color: var(--ink); }
  .step-item.done .step-dot {
    background: var(--ok);
    border-color: var(--ok);
    color: #fff;
  }
  .step-item.active { color: var(--ink); font-weight: 700; }
  .step-item.active .step-dot {
    background: var(--accent);
    border-color: var(--accent);
    color: var(--accent-ink);
  }
  .toolbar {
    position: sticky;
    top: 0;
    z-index: 20;
    background: var(--bg);
    padding: 10px 16px 8px;
    border-bottom: 1px solid var(--border);
  }
  .search-input {
    width: 100%;
    border: 1px solid var(--border);
    background: var(--surface);
    color: var(--ink);
    border-radius: 12px;
    padding: 10px 12px;
    font-size: 13px;
    margin-bottom: 8px;
    outline: none;
  }
  .search-input:focus { border-color: var(--accent); }
  .cats {
    display: flex;
    gap: 6px;
    overflow-x: auto;
    scrollbar-width: none;
    padding-bottom: 2px;
  }
  .cats::-webkit-scrollbar { display: none; }
  .cat-pill {
    flex: 0 0 auto;
    border: 1px solid var(--border);
    background: var(--surface);
    color: var(--muted);
    font-size: 12px;
    font-weight: 600;
    padding: 6px 12px;
    border-radius: 999px;
    cursor: pointer;
    white-space: nowrap;
  }
  .cat-pill.active {
    background: var(--accent);
    color: var(--accent-ink);
    border-color: var(--accent);
  }
  .count-line {
    padding: 12px 16px 6px;
    font-size: 11px;
    font-weight: 700;
    letter-spacing: 0.04em;
    text-transform: uppercase;
    color: var(--muted);
  }
  .grid {
    display: grid;
    grid-template-columns: minmax(0, 1fr);
    gap: 10px;
    padding: 6px 16px 18px;
  }
  @media (min-width: 640px) {
    .grid { grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 12px; }
  }
  @media (min-width: 960px) {
    .grid { grid-template-columns: repeat(3, minmax(0, 1fr)); }
  }
  .card {
    display: flex;
    gap: 12px;
    background: var(--surface);
    border: 1px solid var(--border);
    border-radius: 16px;
    padding: 11px;
    min-width: 0;
  }
  .card.sold { opacity: 0.62; }
  .thumb {
    width: 72px;
    height: 72px;
    border-radius: 12px;
    flex: 0 0 72px;
    background: var(--surface-alt);
    display: flex;
    align-items: center;
    justify-content: center;
    text-align: center;
    padding: 5px;
    overflow: hidden;
    font-family: Georgia, serif;
    font-size: 19px;
    font-weight: 700;
    color: var(--accent);
    border: 1px solid var(--border);
    line-height: 1.15;
    word-break: break-word;
  }
  .thumb.text-name {
    font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif;
    font-size: 10.5px;
    font-weight: 700;
  }
  .thumb img { width: 100%; height: 100%; object-fit: cover; }
  .body {
    flex: 1;
    min-width: 0;
    display: flex;
    flex-direction: column;
    justify-content: space-between;
  }
  .name {
    font-size: 14px;
    font-weight: 700;
    color: var(--ink);
    margin: 0;
    line-height: 1.25;
    word-break: break-word;
  }
  .badge {
    display: inline-block;
    font-size: 9.5px;
    font-weight: 700;
    letter-spacing: 0.04em;
    text-transform: uppercase;
    padding: 2px 7px;
    border-radius: 999px;
    background: var(--badge-bg);
    color: var(--badge-ink);
    margin-bottom: 3px;
  }
  .badge.sold { background: #F4E2E2; color: #9A2C2C; }
  .desc {
    font-size: 12px;
    color: var(--muted);
    margin: 3px 0 0;
    display: -webkit-box;
    -webkit-line-clamp: 2;
    -webkit-box-orient: vertical;
    overflow: hidden;
  }
  .footer {
    display: flex;
    align-items: center;
    justify-content: space-between;
    flex-wrap: wrap;
    gap: 6px;
    margin-top: 8px;
  }
  .price { font-size: 14px; font-weight: 800; color: var(--ink); }
  .unit { font-size: 10.5px; font-weight: 500; color: var(--muted); }
  .add-btn {
    border: 1px solid var(--accent);
    background: var(--accent);
    color: var(--accent-ink);
    font-size: 11.5px;
    font-weight: 700;
    padding: 6px 12px;
    border-radius: 999px;
    cursor: pointer;
    white-space: nowrap;
  }
  .add-btn:disabled {
    background: var(--surface-alt);
    border-color: var(--border);
    color: var(--muted);
    cursor: not-allowed;
  }
  .qty-box {
    display: inline-flex;
    align-items: center;
    gap: 6px;
    background: var(--surface-alt);
    border: 1px solid var(--border);
    border-radius: 999px;
    padding: 2px 4px;
  }
  .qty-btn {
    width: 26px;
    height: 26px;
    border-radius: 50%;
    border: none;
    background: var(--surface);
    color: var(--ink);
    font-weight: 700;
    font-size: 14px;
    cursor: pointer;
  }
  .qty-val { font-size: 12.5px; font-weight: 700; min-width: 15px; text-align: center; }
  .empty {
    text-align: center;
    padding: 36px 16px;
    color: var(--muted);
    font-size: 13px;
    background: var(--surface);
    border: 1px dashed var(--border);
    border-radius: 16px;
    margin: 8px 16px;
  }
  .note-footer {
    text-align: center;
    font-size: 11px;
    color: var(--muted);
    padding: 12px 16px 28px;
  }
  .amount-box { background: #fff; border: 1.5px solid var(--accent); border-radius: 12px; padding: 10px 12px; width: 100%; display: flex; flex-direction: column; align-items: center; gap: 5px; margin-bottom: 6px; }
  .amount-label { font-size: 10.5px; font-weight: 700; color: var(--muted); text-transform: uppercase; letter-spacing: .04em; }
  .amount-val { font-size: 20px; font-weight: 900; color: var(--ink); }
  .copy-btn { border: 1px solid var(--accent); background: var(--surface-alt); color: var(--accent); border-radius: 8px; padding: 6px 12px; font-size: 11.5px; font-weight: 700; cursor: pointer; }
  .copy-btn.copied { border-color: #15803D; background: #DCFCE7; color: #15803D; }
  .var-hint { display: inline-block; font-size: 10.5px; font-weight: 600; color: var(--accent); background: var(--surface-alt); border-radius: 6px; padding: 2px 6px; margin-top: 3px; }
  .cart-note { font-size: 11px; color: var(--muted); font-style: italic; }
  .modal-backdrop { display: none; position: fixed; inset: 0; z-index: 60; background: rgba(15,23,42,.48); padding: 16px; align-items: center; justify-content: center; }
  .modal-backdrop.show { display: flex; }
  .modal-card { width: 100%; max-width: 400px; max-height: 86vh; overflow-y: auto; background: var(--surface); border-radius: 18px; padding: 16px; border: 1px solid var(--border); }
  .modal-title { margin: 0 0 4px; font-size: 16px; font-weight: 800; color: var(--ink); }
  .var-group { display: flex; flex-direction: column; gap: 6px; padding: 8px 0; border-bottom: 1px solid var(--border); }
  .var-group-head { display: flex; justify-content: space-between; align-items: center; gap: 6px; }
  .var-group-title { font-size: 12.5px; font-weight: 800; color: var(--ink); }
  .var-group-badge { font-size: 10px; font-weight: 700; color: var(--muted); background: var(--surface-alt); border-radius: 999px; padding: 2px 7px; }
  .var-group-badge.req { background: #FEE2E2; color: #B91C1C; }
  .var-opt { display: flex; align-items: center; justify-content: space-between; gap: 8px; border: 1.5px solid var(--border); background: var(--surface); border-radius: 10px; padding: 9px 11px; cursor: pointer; width: 100%; text-align: left; }
  .var-opt.selected { border-color: var(--accent); background: var(--surface-alt); }
  .var-opt-left { display: flex; align-items: center; gap: 7px; }
  .var-check { width: 15px; height: 15px; border: 2px solid var(--muted); border-radius: 50%; display: inline-flex; align-items: center; justify-content: center; font-size: 9px; font-weight: 900; color: #fff; }
  .var-check.multi { border-radius: 4px; }
  .var-opt.selected .var-check { background: var(--accent); border-color: var(--accent); }
  .var-total-line { display: flex; justify-content: space-between; align-items: center; padding: 8px 10px; border-radius: 10px; background: var(--surface-alt); font-size: 13px; font-weight: 800; margin-top: 8px; }
  @media (max-width: 400px) {
    .hero { padding: 16px 12px 14px; }
    .toolbar { padding: 8px 12px 6px; }
    .grid { padding: 6px 12px 16px; }
    .panel-card { margin: 10px 12px 0; padding: 12px; }
    .thumb { width: 64px; height: 64px; flex: 0 0 64px; }
  }
</style>
</head>
<body>
<div class="shell">
  <header class="hero">
    <div class="eyebrow"><span class="dot"></span> Preview Menu Pelanggan</div>
    <h1>$storeName</h1>
    <p class="tagline">$tagline</p>
    <div class="meta-row">
      ${if (openHours.isNotBlank()) """<span class="meta-pill">$openHours</span>""" else ""}
      ${if (address.isNotBlank()) """<span class="meta-pill">$address</span>""" else ""}
      <span class="meta-pill">Estimasi siap ~$safePrepMinutes mnt</span>
    </div>
    <div class="mode-row">
      ${if (modeButtonsHtml.isNotBlank()) """<div class="mode-switch">$modeButtonsHtml</div>""" else ""}
      <button id="headerCartBtn" class="header-cart-btn" type="button">
        <span>Keranjang</span>
        <span id="headerCartBadge" class="cart-badge-pill">0</span>
      </button>
    </div>
  </header>

  <section id="statusPanel" class="panel-card" aria-live="polite">
    <div class="panel-head">
      <h3>Status Pesanan (Simulasi Preview)</h3>
      <button id="closeStatusBtn" class="btn-outline-sm" type="button">Tutup</button>
    </div>
    <div id="statusSummary" class="panel-sub"></div>
    <div id="statusSteps" class="status-steps"></div>
    <div id="statusQrisBox" class="qris-preview" style="display:none;"></div>
    <div class="cart-actions">
      <button id="nextSimStepBtn" class="btn-primary-sm" type="button">Lanjut Tahap Berikutnya</button>
      <button id="resetSimBtn" class="btn-outline-sm" type="button">Pesanan Baru</button>
    </div>
  </section>

  <section id="inlineCartPanel" class="panel-card" aria-live="polite">
    <div class="panel-head">
      <h3>Keranjang &amp; Pembayaran</h3>
      <button id="closeCartBtn" class="btn-outline-sm" type="button">Tutup</button>
    </div>
    <div id="cartModeLabel" class="panel-sub"></div>
    <div id="cartItemsList"></div>
    <div class="cart-total-row">
      <span>Estimasi Total</span>
      <span id="cartPanelTotal">Rp 0</span>
    </div>
    <div class="form-block">
      <label class="field-label" for="prevName">Nama Pemesan (wajib)</label>
      <input id="prevName" class="field" type="text" placeholder="Contoh: Budi Santoso" maxlength="100" />
      <label class="field-label" for="prevWa">No. WhatsApp Aktif (wajib)</label>
      <input id="prevWa" class="field" type="tel" placeholder="Contoh: 081234567890" maxlength="20" />
      <label class="field-label" for="prevPay">Metode Pembayaran</label>
      <select id="prevPay" class="field"></select>
      <div id="prevPayInfo" class="pay-box"></div>
      <div id="prevMsg"></div>
      <div class="cart-actions">
        <button id="clearCartBtn" class="btn-outline-sm" type="button">Kosongkan</button>
        <button id="simulateOrderBtn" class="btn-primary-sm" type="button">Simulasi Kirim Pesanan</button>
      </div>
    </div>
  </section>

  <div class="toolbar">
    <input id="searchInput" class="search-input" type="search" placeholder="Cari menu favorit..." />
    <div id="catBar" class="cats"></div>
  </div>

  <div id="countLine" class="count-line"></div>
  <div id="menuGrid" class="grid"></div>
  <div id="emptyBox" class="empty" style="display:none;">Belum ada produk yang cocok atau ditampilkan di Menu Web.</div>

  <div class="note-footer">
    Pratinjau katalog interaktif • Alur pembayaran &amp; status disimulasikan lokal tanpa mengirim transaksi sungguhan.
  </div>
</div>

<div id="prevVarModal" class="modal-backdrop" role="dialog" aria-modal="true">
  <div class="modal-card">
    <h3 id="prevVarTitle" class="modal-title">Pilih Varian</h3>
    <div id="prevVarList"></div>
    <label class="field-label" for="prevVarNote">Catatan Item (opsional)</label>
    <input id="prevVarNote" class="field" type="text" placeholder="Contoh: less sugar, ekstra pedas..." maxlength="120" />
    <div id="prevVarErr" class="msg err" style="display:none;margin-top:6px;"></div>
    <div class="var-total-line"><span>Subtotal Item</span><span id="prevVarTotal">Rp 0</span></div>
    <div class="cart-actions" style="margin-top:10px;">
      <button id="prevVarCancel" class="btn-outline-sm" type="button">Batal</button>
      <button id="prevVarAdd" class="btn-primary-sm" type="button">Tambah ke Keranjang</button>
    </div>
  </div>
</div>

<script>
(function() {
  var PRODUCTS = $safeJson;
  var CATS = $categoriesJson;
  var PAYMENTS = $safePaymentsJson;
  var PREP_MINUTES = $safePrepMinutes;
  var activeCat = "Semua";
  var searchQuery = "";
  var serviceMode = "${if (webConfig.allowDineIn) "DINE_IN" else "TAKE_AWAY"}";
  var cart = {};
  var cartOpen = false;
  var simOrder = null;
  var modalProd = null;
  var modalSel = {};

  function copyPreviewText(text, btn, label) {
    function flash() {
      btn.classList.add("copied");
      btn.textContent = "Tersalin ✓";
      setTimeout(function() { btn.classList.remove("copied"); btn.textContent = label; }, 1600);
    }
    if (navigator.clipboard && navigator.clipboard.writeText) {
      navigator.clipboard.writeText(text).then(flash).catch(flash);
    } else {
      flash();
    }
  }
  function productQty(pid) {
    var s = 0;
    Object.keys(cart).forEach(function(k) { if (cart[k] && cart[k].product_id === pid) s += cart[k].qty; });
    return s;
  }
  function addCartItem(prod, picks, note) {
    var extra = 0;
    var labels = [];
    var ids = [];
    (picks || []).forEach(function(pk) {
      extra += Number(pk.extraPrice || 0);
      labels.push(pk.groupName + ": " + pk.label);
      ids.push(pk.id);
    });
    ids.sort();
    var cleanNote = (note || "").trim();
    var key = prod.id + "|" + ids.join(",") + "|" + cleanNote;
    if (!cart[key]) {
      cart[key] = { product_id: prod.id, variant_label: labels.join(", "), unit_price: prod.price + extra, note: cleanNote, qty: 1 };
    } else {
      cart[key].qty += 1;
    }
    renderGrid();
    renderCart();
  }
  function getModalPicks() {
    var out = [];
    if (!modalProd) return out;
    (modalProd.variantGroups || []).forEach(function(g) {
      var arr = modalSel[g.name] || [];
      (g.options || []).forEach(function(opt) {
        if (arr.indexOf(opt.id) >= 0) out.push({ id: opt.id, groupName: g.name, label: opt.label, extraPrice: opt.extraPrice });
      });
    });
    return out;
  }
  function renderPrevVarModal() {
    var list = document.getElementById("prevVarList");
    list.innerHTML = "";
    if (!modalProd) return;
    (modalProd.variantGroups || []).forEach(function(g) {
      var wrap = makeEl("div", "var-group");
      var head = makeEl("div", "var-group-head");
      head.appendChild(makeEl("div", "var-group-title", g.name));
      var bText = (g.isRequired ? "Wajib • " : "Opsional • ") + (g.allowMultiple ? "Bisa lebih dari 1" : "Pilih 1");
      head.appendChild(makeEl("span", "var-group-badge" + (g.isRequired ? " req" : ""), bText));
      wrap.appendChild(head);
      var cur = modalSel[g.name] || [];
      (g.options || []).forEach(function(opt) {
        var sel = cur.indexOf(opt.id) >= 0;
        var b = makeEl("button", "var-opt" + (sel ? " selected" : ""));
        b.type = "button";
        var left = makeEl("div", "var-opt-left");
        left.appendChild(makeEl("span", "var-check" + (g.allowMultiple ? " multi" : ""), sel ? "✓" : ""));
        left.appendChild(makeEl("span", "", opt.label));
        b.appendChild(left);
        b.appendChild(makeEl("span", "", Number(opt.extraPrice || 0) > 0 ? ("+" + rupiah(opt.extraPrice)) : "Gratis"));
        b.addEventListener("click", function() {
          document.getElementById("prevVarErr").style.display = "none";
          var next = (modalSel[g.name] || []).slice();
          if (g.allowMultiple) {
            var idx = next.indexOf(opt.id);
            if (idx >= 0) next.splice(idx, 1); else next.push(opt.id);
          } else {
            next = (!g.isRequired && next.length === 1 && next[0] === opt.id) ? [] : [opt.id];
          }
          modalSel[g.name] = next;
          renderPrevVarModal();
        });
        wrap.appendChild(b);
      });
      list.appendChild(wrap);
    });
    var total = modalProd.price;
    getModalPicks().forEach(function(pk) { total += Number(pk.extraPrice || 0); });
    document.getElementById("prevVarTotal").textContent = rupiah(total);
  }
  function openPrevVarModal(prod) {
    modalProd = prod;
    modalSel = {};
    (prod.variantGroups || []).forEach(function(g) {
      modalSel[g.name] = (g.isRequired && g.options && g.options.length > 0) ? [g.options[0].id] : [];
    });
    document.getElementById("prevVarTitle").textContent = prod.name;
    document.getElementById("prevVarNote").value = "";
    document.getElementById("prevVarErr").style.display = "none";
    renderPrevVarModal();
    document.getElementById("prevVarModal").classList.add("show");
  }

  function rupiah(n) {
    var num = Math.max(0, Math.round(Number(n) || 0));
    return "Rp " + num.toString().replace(/\B(?=(\d{3})+(?!\d))/g, ".");
  }

  function modeLabel() {
    return serviceMode === "DINE_IN" ? "Makan di Tempat (Dine-In)" : "Take Away";
  }

  function readyLabel(mode) {
    return mode === "DINE_IN" ? "Pesanan Siap" : "Pesanan Siap Diambil";
  }

  function makeEl(tag, cls, text) {
    var el = document.createElement(tag);
    if (cls) el.className = cls;
    if (typeof text === "string") el.textContent = text;
    return el;
  }

  function renderPayOptions() {
    var sel = document.getElementById("prevPay");
    sel.innerHTML = "";
    PAYMENTS.forEach(function(pm, idx) {
      var opt = document.createElement("option");
      opt.value = String(idx);
      opt.textContent = pm.label;
      sel.appendChild(opt);
    });
    renderPayInfo();
  }

  function renderPayInfo() {
    var sel = document.getElementById("prevPay");
    var box = document.getElementById("prevPayInfo");
    var pm = PAYMENTS[Number(sel.value) || 0] || PAYMENTS[0];
    box.innerHTML = "";
    if (!pm) return;
    if (pm.type === "QRIS") {
      box.appendChild(makeEl("div", "", pm.instructions || "Scan QRIS toko setelah pesanan diterima penjual."));
      var wrap = makeEl("div", "qris-preview");
      if (pm.qrisImg && pm.qrisImg.indexOf("data:image/") === 0) {
        var img = document.createElement("img");
        img.src = pm.qrisImg;
        img.alt = "QRIS Toko";
        wrap.appendChild(img);
      } else {
        wrap.appendChild(makeEl("div", "qris-placeholder", "QRIS Toko akan tampil setelah penjual menerima pesanan."));
      }
      box.appendChild(wrap);
    } else if (pm.type === "BANK_TRANSFER") {
      var lines = [];
      if (pm.bankName) lines.push(pm.bankName);
      if (pm.accountNumber) lines.push(pm.accountNumber);
      if (pm.accountHolder) lines.push("a.n. " + pm.accountHolder);
      box.appendChild(makeEl("div", "", lines.join(" • ")));
      if (pm.instructions) box.appendChild(makeEl("div", "", pm.instructions));
    } else {
      box.appendChild(makeEl("div", "", pm.instructions || "Bayar tunai langsung di kasir."));
    }
  }

  function renderCats() {
    var bar = document.getElementById("catBar");
    bar.innerHTML = "";
    CATS.forEach(function(cat) {
      var btn = makeEl("button", "cat-pill" + (activeCat === cat ? " active" : ""), cat);
      btn.type = "button";
      btn.addEventListener("click", function() {
        activeCat = cat;
        renderCats();
        renderGrid();
      });
      bar.appendChild(btn);
    });
  }

  function renderGrid() {
    var grid = document.getElementById("menuGrid");
    var empty = document.getElementById("emptyBox");
    var countLine = document.getElementById("countLine");
    grid.innerHTML = "";

    var filtered = PRODUCTS.filter(function(item) {
      var okCat = activeCat === "Semua" || item.cat.toLowerCase() === activeCat.toLowerCase();
      var q = searchQuery.trim().toLowerCase();
      var okSearch = !q || item.name.toLowerCase().indexOf(q) >= 0 || (item.desc || "").toLowerCase().indexOf(q) >= 0;
      return okCat && okSearch;
    });

    countLine.textContent = filtered.length + " Menu Tersedia • " + modeLabel();
    empty.style.display = filtered.length === 0 ? "block" : "none";

    filtered.forEach(function(item) {
      var card = makeEl("article", "card" + (item.soldOut ? " sold" : ""));
      var thumb = makeEl("div", "thumb");
      function applyThumbText() {
        thumb.innerHTML = "";
        if (item.name && item.name.length <= 20) {
          thumb.classList.add("text-name");
          thumb.textContent = item.name;
        } else {
          thumb.classList.remove("text-name");
          thumb.textContent = item.initials;
        }
      }
      if (item.img && item.img.indexOf("https://") === 0) {
        var img = document.createElement("img");
        img.src = item.img;
        img.alt = item.name;
        img.onerror = applyThumbText;
        thumb.appendChild(img);
      } else {
        applyThumbText();
      }
      card.appendChild(thumb);

      var body = makeEl("div", "body");
      var top = makeEl("div");
      if (item.soldOut) {
        top.appendChild(makeEl("span", "badge sold", "Habis"));
      } else if (item.badge) {
        top.appendChild(makeEl("span", "badge", item.badge));
      }
      top.appendChild(makeEl("h2", "name", item.name));
      var groups = Array.isArray(item.variantGroups) ? item.variantGroups : [];
      if (groups.length > 0) {
        top.appendChild(makeEl("span", "var-hint", groups.length + " grup varian"));
      }
      if (item.desc) top.appendChild(makeEl("p", "desc", item.desc));
      body.appendChild(top);

      var footer = makeEl("div", "footer");
      var priceWrap = makeEl("div");
      priceWrap.appendChild(makeEl("span", "price", rupiah(item.price)));
      if (item.unit) priceWrap.appendChild(makeEl("span", "unit", " / " + item.unit));
      footer.appendChild(priceWrap);

      var qty = productQty(item.id);
      if (item.soldOut) {
        var offBtn = makeEl("button", "add-btn", "Habis");
        offBtn.disabled = true;
        footer.appendChild(offBtn);
      } else if (groups.length > 0) {
        var pickBtn = makeEl("button", "add-btn", qty > 0 ? ("+ Varian (" + qty + ")") : "+ Pilih");
        pickBtn.type = "button";
        pickBtn.addEventListener("click", function() { openPrevVarModal(item); });
        footer.appendChild(pickBtn);
      } else if (qty <= 0) {
        var addBtn = makeEl("button", "add-btn", "+ Tambah");
        addBtn.type = "button";
        addBtn.addEventListener("click", function() { addCartItem(item, [], ""); });
        footer.appendChild(addBtn);
      } else {
        var sKey = item.id + "||";
        var qBox = makeEl("div", "qty-box");
        var minus = makeEl("button", "qty-btn", "−");
        minus.type = "button";
        minus.addEventListener("click", function() {
          if (!cart[sKey]) return;
          cart[sKey].qty = Math.max(0, cart[sKey].qty - 1);
          if (cart[sKey].qty === 0) delete cart[sKey];
          renderGrid();
          renderCart();
        });
        var val = makeEl("span", "qty-val", String(qty));
        var plus = makeEl("button", "qty-btn", "+");
        plus.type = "button";
        plus.addEventListener("click", function() { addCartItem(item, [], ""); });
        qBox.appendChild(minus);
        qBox.appendChild(val);
        qBox.appendChild(plus);
        footer.appendChild(qBox);
      }
      body.appendChild(footer);
      card.appendChild(body);
      grid.appendChild(card);
    });
  }

  function renderCart() {
    var totalItems = 0;
    var totalPrice = 0;
    var listEl = document.getElementById("cartItemsList");
    listEl.innerHTML = "";

    Object.keys(cart).forEach(function(key) {
      var entry = cart[key];
      if (!entry || entry.qty <= 0) return;
      var prod = PRODUCTS.find(function(p) { return p.id === entry.product_id; });
      if (!prod) return;
      var sub = entry.qty * entry.unit_price;
      totalItems += entry.qty;
      totalPrice += sub;

      var row = makeEl("div", "cart-item-row");
      var info = makeEl("div", "cart-item-info");
      info.appendChild(makeEl("div", "cart-item-name", prod.name + (entry.variant_label ? (" • " + entry.variant_label) : "")));
      info.appendChild(makeEl("div", "cart-item-price", rupiah(entry.unit_price) + " × " + entry.qty + " = " + rupiah(sub)));
      if (entry.note) info.appendChild(makeEl("div", "cart-note", "Catatan: " + entry.note));
      row.appendChild(info);

      var qBox = makeEl("div", "qty-box");
      var minus = makeEl("button", "qty-btn", "−");
      minus.type = "button";
      minus.addEventListener("click", function() {
        if (!cart[key]) return;
        cart[key].qty = Math.max(0, cart[key].qty - 1);
        if (cart[key].qty === 0) delete cart[key];
        renderGrid();
        renderCart();
      });
      var val = makeEl("span", "qty-val", String(entry.qty));
      var plus = makeEl("button", "qty-btn", "+");
      plus.type = "button";
      plus.addEventListener("click", function() {
        if (!cart[key]) return;
        cart[key].qty += 1;
        renderGrid();
        renderCart();
      });
      qBox.appendChild(minus);
      qBox.appendChild(val);
      qBox.appendChild(plus);
      row.appendChild(qBox);
      listEl.appendChild(row);
    });

    if (totalItems === 0) {
      listEl.appendChild(makeEl("div", "panel-sub", "Keranjang masih kosong. Klik '+ Tambah' pada produk di bawah."));
    }

    document.getElementById("headerCartBadge").textContent = String(totalItems);
    document.getElementById("headerCartBtn").classList.toggle("has-items", totalItems > 0);
    document.getElementById("cartModeLabel").textContent = "Layanan: " + modeLabel() + " • " + totalItems + " item";
    document.getElementById("cartPanelTotal").textContent = rupiah(totalPrice);
    document.getElementById("inlineCartPanel").classList.toggle("show", cartOpen);
  }

  function renderSimStatus() {
    var panel = document.getElementById("statusPanel");
    if (!simOrder) {
      panel.classList.remove("show");
      return;
    }
    panel.classList.add("show");
    document.getElementById("statusSummary").textContent =
      simOrder.name + " • " + simOrder.wa + " • " + (simOrder.mode === "DINE_IN" ? "Makan di Tempat" : "Take Away") + " • " + simOrder.payLabel + " • " + rupiah(simOrder.total) + " • Estimasi siap ~" + PREP_MINUTES + " mnt";

    var steps = simOrder.payType === "TUNAI"
      ? ["Pesanan dikirim ke penjual", "Diterima & sedang diproses", readyLabel(simOrder.mode), "Selesai (masuk Riwayat Transaksi)"]
      : ["Pesanan dikirim ke penjual", "Diterima penjual — Silakan bayar & upload bukti", "Bukti dikirim — Menunggu verifikasi", "Pembayaran valid — Sedang diproses", readyLabel(simOrder.mode), "Selesai (masuk Riwayat Transaksi)"];

    var list = document.getElementById("statusSteps");
    list.innerHTML = "";
    steps.forEach(function(label, idx) {
      var cls = "step-item" + (idx < simOrder.step ? " done" : (idx === simOrder.step ? " active" : ""));
      var row = makeEl("div", cls);
      row.appendChild(makeEl("span", "step-dot", idx < simOrder.step ? "✓" : String(idx + 1)));
      row.appendChild(makeEl("span", "", label));
      list.appendChild(row);
    });

    var qBox = document.getElementById("statusQrisBox");
    if (simOrder.payType !== "TUNAI" && simOrder.step === 1) {
      qBox.style.display = "flex";
      qBox.innerHTML = "";
      var exact = Math.max(0, Math.round(Number(simOrder.total) || 0));
      var amtBox = makeEl("div", "amount-box");
      amtBox.appendChild(makeEl("div", "amount-label", "Total Bayar Tepat"));
      amtBox.appendChild(makeEl("div", "amount-val", rupiah(exact)));
      var cBtn = makeEl("button", "copy-btn", "Salin Nominal");
      cBtn.type = "button";
      cBtn.addEventListener("click", function() { copyPreviewText(String(exact), cBtn, "Salin Nominal"); });
      amtBox.appendChild(cBtn);
      qBox.appendChild(amtBox);
      if (simOrder.accountNumber) {
        var rBtn = makeEl("button", "copy-btn", "Salin No. Rekening");
        rBtn.type = "button";
        rBtn.addEventListener("click", function() { copyPreviewText(String(simOrder.accountNumber).replace(/\s+/g, ""), rBtn, "Salin No. Rekening"); });
        qBox.appendChild(rBtn);
      }
      if (simOrder.qrisImg && simOrder.qrisImg.indexOf("data:image/") === 0) {
        var img = document.createElement("img");
        img.src = simOrder.qrisImg;
        img.alt = "QRIS Pembayaran";
        qBox.appendChild(img);
      } else {
        qBox.appendChild(makeEl("div", "qris-placeholder", "Tampilan QRIS / Rekening Toko"));
      }
      qBox.appendChild(makeEl("div", "", "Di halaman asli, pelanggan dapat langsung mengunduh QRIS & mengunggah foto bukti transfer pada tahap ini."));
    } else {
      qBox.style.display = "none";
    }

    var nextBtn = document.getElementById("nextSimStepBtn");
    if (simOrder.step >= steps.length - 1) {
      nextBtn.style.display = "none";
    } else {
      nextBtn.style.display = "inline-block";
    }
  }

  document.getElementById("searchInput").addEventListener("input", function(e) {
    searchQuery = e.target.value || "";
    renderGrid();
  });

  document.getElementById("prevPay").addEventListener("change", renderPayInfo);

  var modeButtons = document.querySelectorAll(".mode-btn");
  modeButtons.forEach(function(btn) {
    btn.addEventListener("click", function() {
      serviceMode = btn.getAttribute("data-mode") || "DINE_IN";
      modeButtons.forEach(function(b) { b.classList.remove("active"); });
      btn.classList.add("active");
      renderGrid();
      renderCart();
    });
  });

  document.getElementById("headerCartBtn").addEventListener("click", function() {
    cartOpen = !cartOpen;
    renderCart();
    if (cartOpen) {
      document.getElementById("inlineCartPanel").scrollIntoView({ behavior: "smooth", block: "start" });
    }
  });

  document.getElementById("closeCartBtn").addEventListener("click", function() {
    cartOpen = false;
    renderCart();
  });

  document.getElementById("closeStatusBtn").addEventListener("click", function() {
    document.getElementById("statusPanel").classList.remove("show");
  });

  document.getElementById("clearCartBtn").addEventListener("click", function() {
    cart = {};
    renderGrid();
    renderCart();
  });

  document.getElementById("prevVarCancel").addEventListener("click", function() {
    modalProd = null;
    document.getElementById("prevVarModal").classList.remove("show");
  });
  document.getElementById("prevVarAdd").addEventListener("click", function() {
    if (!modalProd) return;
    var errEl = document.getElementById("prevVarErr");
    var groups = modalProd.variantGroups || [];
    for (var i = 0; i < groups.length; i++) {
      var g = groups[i];
      if (g.isRequired && (!modalSel[g.name] || modalSel[g.name].length === 0)) {
        errEl.textContent = "Pilih opsi wajib pada grup: " + g.name;
        errEl.style.display = "block";
        return;
      }
    }
    addCartItem(modalProd, getModalPicks(), document.getElementById("prevVarNote").value || "");
    modalProd = null;
    document.getElementById("prevVarModal").classList.remove("show");
  });

  document.getElementById("simulateOrderBtn").addEventListener("click", function() {
    var msg = document.getElementById("prevMsg");
    msg.innerHTML = "";
    var total = 0;
    Object.keys(cart).forEach(function(k) {
      var entry = cart[k];
      if (entry && entry.qty > 0) total += entry.unit_price * entry.qty;
    });
    if (total <= 0) {
      msg.appendChild(makeEl("div", "msg err", "Keranjang masih kosong."));
      return;
    }
    var name = (document.getElementById("prevName").value || "").trim();
    var wa = (document.getElementById("prevWa").value || "").trim();
    if (!name) {
      msg.appendChild(makeEl("div", "msg err", "Nama pemesan wajib diisi."));
      return;
    }
    if (!wa || wa.replace(/\D/g, "").length < 9) {
      msg.appendChild(makeEl("div", "msg err", "No. WhatsApp aktif wajib diisi."));
      return;
    }
    var pm = PAYMENTS[Number(document.getElementById("prevPay").value) || 0] || PAYMENTS[0];
    simOrder = {
      name: name,
      wa: wa,
      mode: serviceMode,
      payType: pm.type,
      payLabel: pm.label,
      qrisImg: pm.qrisImg || "",
      accountNumber: pm.accountNumber || "",
      total: total,
      step: 0
    };
    cart = {};
    cartOpen = false;
    renderGrid();
    renderCart();
    renderSimStatus();
    document.getElementById("statusPanel").scrollIntoView({ behavior: "smooth", block: "start" });
  });

  document.getElementById("nextSimStepBtn").addEventListener("click", function() {
    if (!simOrder) return;
    simOrder.step += 1;
    renderSimStatus();
  });

  document.getElementById("resetSimBtn").addEventListener("click", function() {
    simOrder = null;
    renderSimStatus();
  });

  renderPayOptions();
  renderCats();
  renderGrid();
  renderCart();
})();
</script>
</body>
</html>
        """.trimIndent()
    }
}
