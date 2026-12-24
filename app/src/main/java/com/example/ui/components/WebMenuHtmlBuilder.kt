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
                    put("soldOut", ov.soldOut || prod.stok <= 0.0)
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
  .mode-switch {
    display: inline-flex;
    background: var(--surface-alt);
    padding: 4px;
    border-radius: 999px;
    border: 1px solid var(--border);
    margin-top: 16px;
    gap: 4px;
  }
  .mode-btn {
    border: none;
    background: transparent;
    color: var(--muted);
    font-size: 12.5px;
    font-weight: 600;
    padding: 8px 16px;
    border-radius: 999px;
    cursor: pointer;
    transition: all 0.18s ease;
  }
  .mode-btn.active {
    background: var(--accent);
    color: var(--accent-ink);
    box-shadow: 0 2px 8px rgba(0, 0, 0, 0.12);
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
    overflow: hidden;
    font-family: Georgia, serif;
    font-size: 22px;
    font-weight: 700;
    color: var(--accent);
    letter-spacing: 0.03em;
    border: 1px solid var(--border);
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
  .cart-bar {
    position: fixed;
    left: 50%;
    transform: translateX(-50%);
    bottom: 14px;
    width: calc(100% - 28px);
    max-width: ${if (isWidePreview) "620px" else "402px"};
    background: var(--accent);
    color: var(--accent-ink);
    border-radius: 18px;
    padding: 13px 18px;
    display: none;
    align-items: center;
    justify-content: space-between;
    box-shadow: 0 12px 28px rgba(0, 0, 0, 0.22);
    z-index: 40;
  }
  .cart-bar.show { display: flex; }
  .cart-meta { display: flex; flex-direction: column; }
  .cart-count { font-size: 11px; opacity: 0.8; letter-spacing: 0.04em; text-transform: uppercase; }
  .cart-total { font-size: 16px; font-weight: 800; }
  .cart-cta {
    background: rgba(255, 255, 255, 0.16);
    border: 1px solid rgba(255, 255, 255, 0.28);
    color: var(--accent-ink);
    padding: 8px 14px;
    border-radius: 12px;
    font-size: 12.5px;
    font-weight: 700;
    cursor: pointer;
  }
  .note-footer {
    text-align: center;
    font-size: 11px;
    color: var(--muted);
    padding: 14px 20px 26px;
  }
  .modal-bg {
    position: fixed;
    inset: 0;
    background: rgba(0, 0, 0, 0.45);
    display: none;
    align-items: flex-end;
    justify-content: center;
    z-index: 50;
  }
  .modal-bg.show { display: flex; }
  .modal {
    width: 100%;
    max-width: 480px;
    background: var(--surface);
    color: var(--ink);
    border-radius: 22px 22px 0 0;
    padding: 20px;
    max-height: 75vh;
    overflow-y: auto;
  }
  .modal h3 { margin: 0 0 12px; font-family: Georgia, serif; font-size: 20px; }
  .summary-row {
    display: flex;
    justify-content: space-between;
    padding: 8px 0;
    border-bottom: 1px solid var(--border);
    font-size: 13.5px;
  }
  .close-btn {
    width: 100%;
    margin-top: 14px;
    padding: 12px;
    border-radius: 12px;
    border: none;
    background: var(--accent);
    color: var(--accent-ink);
    font-weight: 700;
    cursor: pointer;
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
    ${if (modeButtonsHtml.isNotBlank()) """<div class="mode-switch">$modeButtonsHtml</div>""" else ""}
  </header>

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

<div id="cartBar" class="cart-bar">
  <div class="cart-meta">
    <span id="cartCount" class="cart-count">0 item</span>
    <span id="cartTotal" class="cart-total">Rp 0</span>
  </div>
  <button id="viewCartBtn" class="cart-cta" type="button">Ringkasan</button>
</div>

<div id="modalBg" class="modal-bg">
  <div class="modal">
    <h3>Ringkasan Pesanan</h3>
    <div id="modalMode" style="font-size:12px;color:var(--muted);margin-bottom:8px;"></div>
    <div id="modalList"></div>
    <div class="summary-row" style="font-weight:800;border:none;font-size:15px;">
      <span>Estimasi Total</span>
      <span id="modalTotal">Rp 0</span>
    </div>
    <button id="closeModalBtn" class="close-btn" type="button">Tutup Pratinjau</button>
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
      if (item.img && item.img.indexOf("https://") === 0) {
        var img = document.createElement("img");
        img.src = item.img;
        img.alt = item.name;
        img.onerror = function() {
          thumb.innerHTML = "";
          thumb.textContent = item.initials;
        };
        thumb.appendChild(img);
      } else {
        thumb.textContent = item.initials;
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

  function renderCart() {
    var totalItems = 0;
    var totalPrice = 0;
    Object.keys(cart).forEach(function(id) {
      var prod = PRODUCTS.find(function(p) { return p.id === id; });
      if (prod) {
        totalItems += cart[id];
        totalPrice += cart[id] * prod.price;
      }
    });
    var bar = document.getElementById("cartBar");
    if (totalItems > 0) {
      bar.classList.add("show");
      document.getElementById("cartCount").textContent = totalItems + " item • " + serviceMode;
      document.getElementById("cartTotal").textContent = rupiah(totalPrice);
    } else {
      bar.classList.remove("show");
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

  document.getElementById("viewCartBtn").addEventListener("click", function() {
    var list = document.getElementById("modalList");
    list.innerHTML = "";
    var total = 0;
    Object.keys(cart).forEach(function(id) {
      var prod = PRODUCTS.find(function(p) { return p.id === id; });
      if (!prod) return;
      var sub = prod.price * cart[id];
      total += sub;
      var row = makeEl("div", "summary-row");
      row.appendChild(makeEl("span", "", cart[id] + "× " + prod.name));
      row.appendChild(makeEl("strong", "", rupiah(sub)));
      list.appendChild(row);
    });
    document.getElementById("modalMode").textContent = "Mode Layanan: " + serviceMode;
    document.getElementById("modalTotal").textContent = rupiah(total);
    document.getElementById("modalBg").classList.add("show");
  });

  document.getElementById("closeModalBtn").addEventListener("click", function() {
    document.getElementById("modalBg").classList.remove("show");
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
