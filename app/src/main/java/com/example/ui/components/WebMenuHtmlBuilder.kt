package com.example.ui.components

import com.example.data.local.WebMenuConfig
import com.example.data.local.WebMenuTheme
import com.example.domain.model.Product
import com.example.domain.model.StoreSettings
import org.json.JSONArray
import org.json.JSONObject

/**
 * Membangun halaman HTML5 menu pelanggan yang simpel, berkelas, dan modern.
 * Seluruh teks pengguna/produk di-escape ketat & URL gambar hanya mengizinkan HTTPS.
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

    private fun safeHttpsUrl(raw: String): String {
        val trimmed = raw.trim()
        return if (trimmed.startsWith("https://", ignoreCase = true)) {
            escapeHtml(trimmed)
        } else {
            ""
        }
    }

    fun buildPreviewHtml(
        storeSettings: StoreSettings,
        webConfig: WebMenuConfig,
        products: List<Product>,
        isWidePreview: Boolean = false
    ): String {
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
                }
            )
        }
        // Hindari penutupan tag script yang tidak disengaja
        val safeJson = dataArray.toString().replace("</", "<\\/")

        val categoriesJson = JSONArray().apply {
            categories.forEach { put(it) }
        }.toString().replace("</", "<\\/")

        val modeButtonsHtml = buildString {
            if (webConfig.allowDineIn) {
                append("""<button class="mode-btn active" data-mode="Dine-In" type="button">Makan di Tempat</button>""")
            }
            if (webConfig.allowTakeAway) {
                val activeClass = if (!webConfig.allowDineIn) " active" else ""
                append("""<button class="mode-btn$activeClass" data-mode="Take Away" type="button">Take Away</button>""")
            }
        }

        val containerMaxWidth = if (isWidePreview) "1040px" else "430px"
        val gridCols = if (isWidePreview) "repeat(2, minmax(0, 1fr))" else "1fr"

        return """
<!DOCTYPE html>
<html lang="id">
<head>
<meta charset="utf-8" />
<meta name="viewport" content="width=device-width, initial-scale=1.0" />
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
  }
  * { box-sizing: border-box; -webkit-tap-highlight-color: transparent; }
  html, body {
    margin: 0;
    padding: 0;
    background: var(--bg);
    color: var(--ink);
    font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, "Helvetica Neue", Arial, sans-serif;
    line-height: 1.45;
  }
  .shell {
    max-width: $containerMaxWidth;
    margin: 0 auto;
    min-height: 100vh;
    background: var(--bg);
    padding-bottom: 104px;
  }
  .hero {
    padding: 28px 20px 18px;
    border-bottom: 1px solid var(--border);
    background: linear-gradient(180deg, var(--surface) 0%, var(--bg) 100%);
  }
  .eyebrow {
    display: inline-flex;
    align-items: center;
    gap: 6px;
    font-size: 11px;
    letter-spacing: 0.14em;
    text-transform: uppercase;
    font-weight: 700;
    color: var(--muted);
    margin-bottom: 8px;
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
    font-size: 30px;
    line-height: 1.15;
    font-weight: 700;
    letter-spacing: -0.02em;
    margin: 0 0 8px;
    color: var(--ink);
  }
  .tagline {
    margin: 0;
    font-size: 14px;
    color: var(--muted);
    max-width: 520px;
  }
  .meta-row {
    display: flex;
    flex-wrap: wrap;
    gap: 8px;
    margin-top: 14px;
    font-size: 12px;
    color: var(--muted);
  }
  .meta-pill {
    background: var(--surface-alt);
    border: 1px solid var(--border);
    padding: 5px 10px;
    border-radius: 999px;
    font-weight: 500;
  }
  .mode-row {
    display: flex;
    flex-wrap: wrap;
    align-items: center;
    gap: 8px;
    margin-top: 16px;
  }
  .mode-switch {
    display: inline-flex;
    flex-wrap: wrap;
    background: var(--surface-alt);
    padding: 4px;
    border-radius: 999px;
    border: 1px solid var(--border);
    gap: 4px;
  }
  .mode-btn {
    border: none;
    background: transparent;
    color: var(--muted);
    font-size: 12.5px;
    font-weight: 600;
    padding: 8px 14px;
    border-radius: 999px;
    cursor: pointer;
    transition: all 0.18s ease;
    white-space: nowrap;
  }
  .mode-btn.active {
    background: var(--accent);
    color: var(--accent-ink);
    box-shadow: 0 2px 8px rgba(0, 0, 0, 0.12);
  }
  .header-cart-btn {
    display: inline-flex;
    align-items: center;
    gap: 6px;
    border: 1px solid var(--accent);
    background: var(--surface);
    color: var(--accent);
    font-size: 12.5px;
    font-weight: 700;
    padding: 8px 14px;
    border-radius: 999px;
    cursor: pointer;
    white-space: nowrap;
    box-shadow: 0 2px 8px rgba(0, 0, 0, 0.06);
  }
  .header-cart-btn.has-items {
    background: var(--accent);
    color: var(--accent-ink);
  }
  .cart-badge-pill {
    display: inline-flex;
    align-items: center;
    justify-content: center;
    min-width: 20px;
    height: 20px;
    padding: 0 6px;
    border-radius: 999px;
    background: rgba(255, 255, 255, 0.22);
    font-size: 11px;
    font-weight: 800;
  }
  .header-cart-btn:not(.has-items) .cart-badge-pill {
    background: var(--surface-alt);
    color: var(--accent);
  }
  .inline-cart {
    display: none;
    margin: 12px 20px 0;
    background: var(--surface);
    border: 1.5px solid var(--accent);
    border-radius: 18px;
    padding: 16px;
    box-shadow: 0 8px 24px rgba(0, 0, 0, 0.08);
  }
  .inline-cart.show { display: block; }
  .inline-cart-head {
    display: flex;
    justify-content: space-between;
    align-items: center;
    margin-bottom: 8px;
    gap: 8px;
  }
  .inline-cart-head h3 {
    margin: 0;
    font-family: Georgia, serif;
    font-size: 18px;
    color: var(--ink);
  }
  .inline-cart-sub {
    font-size: 12px;
    color: var(--muted);
    margin-bottom: 10px;
  }
  .cart-item-row {
    display: flex;
    align-items: center;
    justify-content: space-between;
    gap: 10px;
    padding: 9px 0;
    border-bottom: 1px solid var(--border);
  }
  .cart-item-info {
    flex: 1;
    min-width: 0;
  }
  .cart-item-name {
    font-size: 13.5px;
    font-weight: 700;
    color: var(--ink);
  }
  .cart-item-price {
    font-size: 12px;
    color: var(--muted);
  }
  .cart-total-row {
    display: flex;
    justify-content: space-between;
    align-items: center;
    padding-top: 12px;
    font-size: 15.5px;
    font-weight: 800;
    color: var(--ink);
  }
  .cart-actions {
    display: flex;
    gap: 8px;
    margin-top: 12px;
  }
  .btn-outline-sm {
    border: 1px solid var(--border);
    background: var(--surface-alt);
    color: var(--ink);
    border-radius: 10px;
    padding: 9px 12px;
    font-size: 12.5px;
    font-weight: 600;
    cursor: pointer;
  }
  .btn-primary-sm {
    flex: 1;
    border: none;
    background: var(--accent);
    color: var(--accent-ink);
    border-radius: 10px;
    padding: 10px 14px;
    font-size: 13px;
    font-weight: 700;
    cursor: pointer;
  }
  .toolbar {
    position: sticky;
    top: 0;
    z-index: 20;
    background: rgba(250, 247, 242, 0.92);
    background: var(--bg);
    backdrop-filter: blur(12px);
    padding: 12px 20px 10px;
    border-bottom: 1px solid var(--border);
  }
  .search-wrap {
    position: relative;
    margin-bottom: 10px;
  }
  .search-input {
    width: 100%;
    border: 1px solid var(--border);
    background: var(--surface);
    color: var(--ink);
    border-radius: 12px;
    padding: 11px 14px;
    font-size: 13.5px;
    outline: none;
  }
  .search-input:focus {
    border-color: var(--accent);
  }
  .cats {
    display: flex;
    gap: 8px;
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
    font-size: 12.5px;
    font-weight: 600;
    padding: 7px 14px;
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
    padding: 14px 20px 6px;
    font-size: 12px;
    font-weight: 600;
    letter-spacing: 0.04em;
    text-transform: uppercase;
    color: var(--muted);
  }
  .grid {
    display: grid;
    grid-template-columns: $gridCols;
    gap: 12px;
    padding: 6px 20px 20px;
  }
  @media (min-width: 680px) {
    .grid {
      grid-template-columns: repeat(2, minmax(0, 1fr));
    }
  }
  .card {
    display: flex;
    gap: 14px;
    background: var(--surface);
    border: 1px solid var(--border);
    border-radius: 18px;
    padding: 12px;
    transition: transform 0.15s ease, box-shadow 0.15s ease;
  }
  .card.sold { opacity: 0.62; }
  .thumb {
    width: 82px;
    height: 82px;
    border-radius: 14px;
    flex: 0 0 82px;
    background: var(--surface-alt);
    display: flex;
    align-items: center;
    justify-content: center;
    text-align: center;
    padding: 6px;
    overflow: hidden;
    font-family: Georgia, serif;
    font-size: 22px;
    font-weight: 700;
    color: var(--accent);
    letter-spacing: 0.02em;
    border: 1px solid var(--border);
    line-height: 1.15;
    word-break: break-word;
  }
  .thumb.text-name {
    font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif;
    font-size: 11px;
    font-weight: 700;
    letter-spacing: 0;
  }
  .thumb img {
    width: 100%;
    height: 100%;
    object-fit: cover;
  }
  .body {
    flex: 1;
    min-width: 0;
    display: flex;
    flex-direction: column;
    justify-content: space-between;
  }
  .title-row {
    display: flex;
    align-items: flex-start;
    justify-content: space-between;
    gap: 8px;
  }
  .name {
    font-size: 15px;
    font-weight: 700;
    color: var(--ink);
    margin: 0;
    line-height: 1.25;
  }
  .badge {
    display: inline-block;
    font-size: 10px;
    font-weight: 700;
    letter-spacing: 0.04em;
    text-transform: uppercase;
    padding: 3px 8px;
    border-radius: 999px;
    background: var(--badge-bg);
    color: var(--badge-ink);
    margin-bottom: 4px;
  }
  .badge.sold {
    background: #F4E2E2;
    color: #9A2C2C;
  }
  .desc {
    font-size: 12.5px;
    color: var(--muted);
    margin: 4px 0 0;
    display: -webkit-box;
    -webkit-line-clamp: 2;
    -webkit-box-orient: vertical;
    overflow: hidden;
  }
  .footer {
    display: flex;
    align-items: center;
    justify-content: space-between;
    gap: 8px;
    margin-top: 10px;
  }
  .price {
    font-size: 15px;
    font-weight: 800;
    color: var(--ink);
  }
  .unit {
    font-size: 11px;
    font-weight: 500;
    color: var(--muted);
  }
  .add-btn {
    border: 1px solid var(--accent);
    background: var(--accent);
    color: var(--accent-ink);
    font-size: 12px;
    font-weight: 700;
    padding: 7px 14px;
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
    gap: 8px;
    background: var(--surface-alt);
    border: 1px solid var(--border);
    border-radius: 999px;
    padding: 3px 4px;
  }
  .qty-btn {
    width: 26px;
    height: 26px;
    border-radius: 50%;
    border: none;
    background: var(--surface);
    color: var(--ink);
    font-weight: 700;
    font-size: 15px;
    cursor: pointer;
  }
  .qty-val {
    font-size: 13px;
    font-weight: 700;
    min-width: 16px;
    text-align: center;
  }
  .empty {
    text-align: center;
    padding: 48px 20px;
    color: var(--muted);
    font-size: 14px;
    background: var(--surface);
    border: 1px dashed var(--border);
    border-radius: 18px;
    margin: 8px 20px;
  }
  .note-footer {
    text-align: center;
    font-size: 11px;
    color: var(--muted);
    padding: 14px 20px 32px;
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
    </div>
    <div class="mode-row">
      ${if (modeButtonsHtml.isNotBlank()) """<div class="mode-switch">$modeButtonsHtml</div>""" else ""}
      <button id="headerCartBtn" class="header-cart-btn" type="button">
        <span>Keranjang</span>
        <span id="headerCartBadge" class="cart-badge-pill">0</span>
      </button>
    </div>
  </header>

  <section id="inlineCartPanel" class="inline-cart" aria-live="polite">
    <div class="inline-cart-head">
      <h3>Keranjang &amp; Rincian Pesanan</h3>
      <button id="closeCartBtn" class="btn-outline-sm" type="button">Tutup</button>
    </div>
    <div id="cartModeLabel" class="inline-cart-sub"></div>
    <div id="cartItemsList"></div>
    <div class="cart-total-row">
      <span>Estimasi Total</span>
      <span id="cartPanelTotal">Rp 0</span>
    </div>
    <div class="cart-actions">
      <button id="clearCartBtn" class="btn-outline-sm" type="button">Kosongkan</button>
      <button id="hideCartBtn" class="btn-primary-sm" type="button">Lanjut Pilih Menu</button>
    </div>
  </section>

  <div class="toolbar">
    <div class="search-wrap">
      <input id="searchInput" class="search-input" type="search" placeholder="Cari menu favorit..." />
    </div>
    <div id="catBar" class="cats"></div>
  </div>

  <div id="countLine" class="count-line"></div>
  <div id="menuGrid" class="grid"></div>
  <div id="emptyBox" class="empty" style="display:none;">Belum ada produk yang cocok atau ditampilkan di Menu Web.</div>

  <div class="note-footer">
    Pratinjau katalog fisik toko • Perubahan produk dapat diatur lewat menu <strong>Atur Produk Menu Web</strong>.
  </div>
</div>

<script>
(function() {
  var PRODUCTS = $safeJson;
  var CATS = $categoriesJson;
  var activeCat = "Semua";
  var searchQuery = "";
  var serviceMode = "${if (webConfig.allowDineIn) "Dine-In" else "Take Away"}";
  var cart = {};

  function rupiah(n) {
    var num = Math.max(0, Math.round(Number(n) || 0));
    return "Rp " + num.toString().replace(/\B(?=(\d{3})+(?!\d))/g, ".");
  }

  function makeEl(tag, cls, text) {
    var el = document.createElement(tag);
    if (cls) el.className = cls;
    if (typeof text === "string") el.textContent = text;
    return el;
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

    countLine.textContent = filtered.length + " Menu Tersedia • Mode " + serviceMode;
    if (filtered.length === 0) {
      empty.style.display = "block";
      return;
    }
    empty.style.display = "none";

    filtered.forEach(function(item) {
      var card = makeEl("article", "card" + (item.soldOut ? " sold" : ""));
      var thumb = makeEl("div", "thumb");
      function applyThumbText() {
        thumb.innerHTML = "";
        if (item.name && item.name.length <= 22) {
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
      if (item.desc) {
        top.appendChild(makeEl("p", "desc", item.desc));
      }
      body.appendChild(top);

      var footer = makeEl("div", "footer");
      var priceWrap = makeEl("div");
      priceWrap.appendChild(makeEl("span", "price", rupiah(item.price)));
      if (item.unit) {
        priceWrap.appendChild(makeEl("span", "unit", " / " + item.unit));
      }
      footer.appendChild(priceWrap);

      var qty = cart[item.id] || 0;
      if (item.soldOut) {
        var offBtn = makeEl("button", "add-btn", "Habis");
        offBtn.disabled = true;
        footer.appendChild(offBtn);
      } else if (qty <= 0) {
        var addBtn = makeEl("button", "add-btn", "+ Tambah");
        addBtn.type = "button";
        addBtn.addEventListener("click", function() {
          cart[item.id] = 1;
          renderGrid();
          renderCart();
        });
        footer.appendChild(addBtn);
      } else {
        var qBox = makeEl("div", "qty-box");
        var minus = makeEl("button", "qty-btn", "−");
        minus.type = "button";
        minus.addEventListener("click", function() {
          cart[item.id] = Math.max(0, (cart[item.id] || 0) - 1);
          if (cart[item.id] === 0) delete cart[item.id];
          renderGrid();
          renderCart();
        });
        var val = makeEl("span", "qty-val", String(qty));
        var plus = makeEl("button", "qty-btn", "+");
        plus.type = "button";
        plus.addEventListener("click", function() {
          cart[item.id] = (cart[item.id] || 0) + 1;
          renderGrid();
          renderCart();
        });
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

  var cartOpen = false;

  function renderCart() {
    var totalItems = 0;
    var totalPrice = 0;
    var listEl = document.getElementById("cartItemsList");
    listEl.innerHTML = "";

    Object.keys(cart).forEach(function(id) {
      var prod = PRODUCTS.find(function(p) { return p.id === id; });
      if (!prod) return;
      var qty = cart[id];
      var sub = qty * prod.price;
      totalItems += qty;
      totalPrice += sub;

      var row = makeEl("div", "cart-item-row");
      var info = makeEl("div", "cart-item-info");
      info.appendChild(makeEl("div", "cart-item-name", prod.name));
      info.appendChild(makeEl("div", "cart-item-price", rupiah(prod.price) + " × " + qty + " = " + rupiah(sub)));
      row.appendChild(info);

      var qBox = makeEl("div", "qty-box");
      var minus = makeEl("button", "qty-btn", "−");
      minus.type = "button";
      minus.addEventListener("click", function() {
        cart[id] = Math.max(0, (cart[id] || 0) - 1);
        if (cart[id] === 0) delete cart[id];
        renderGrid();
        renderCart();
      });
      var val = makeEl("span", "qty-val", String(qty));
      var plus = makeEl("button", "qty-btn", "+");
      plus.type = "button";
      plus.addEventListener("click", function() {
        cart[id] = (cart[id] || 0) + 1;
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
      listEl.appendChild(makeEl("div", "inline-cart-sub", "Keranjang masih kosong. Klik '+ Tambah' pada produk di bawah."));
    }

    var badge = document.getElementById("headerCartBadge");
    var headerBtn = document.getElementById("headerCartBtn");
    badge.textContent = String(totalItems);
    if (totalItems > 0) {
      headerBtn.classList.add("has-items");
    } else {
      headerBtn.classList.remove("has-items");
    }

    document.getElementById("cartModeLabel").textContent = "Mode Layanan: " + serviceMode + " • " + totalItems + " item";
    document.getElementById("cartPanelTotal").textContent = rupiah(totalPrice);

    var panel = document.getElementById("inlineCartPanel");
    if (cartOpen) {
      panel.classList.add("show");
    } else {
      panel.classList.remove("show");
    }
  }

  document.getElementById("searchInput").addEventListener("input", function(e) {
    searchQuery = e.target.value || "";
    renderGrid();
  });

  var modeButtons = document.querySelectorAll(".mode-btn");
  modeButtons.forEach(function(btn) {
    btn.addEventListener("click", function() {
      serviceMode = btn.getAttribute("data-mode") || "Dine-In";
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
      var panel = document.getElementById("inlineCartPanel");
      if (panel && panel.scrollIntoView) {
        panel.scrollIntoView({ behavior: "smooth", block: "start" });
      }
    }
  });

  document.getElementById("closeCartBtn").addEventListener("click", function() {
    cartOpen = false;
    renderCart();
  });

  document.getElementById("hideCartBtn").addEventListener("click", function() {
    cartOpen = false;
    renderCart();
  });

  document.getElementById("clearCartBtn").addEventListener("click", function() {
    cart = {};
    renderGrid();
    renderCart();
  });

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
