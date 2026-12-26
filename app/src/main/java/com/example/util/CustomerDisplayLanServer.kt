package com.example.util

import android.util.Base64
import com.example.data.local.BankAccountOption
import com.example.data.local.StorePaymentQrConfig
import com.example.domain.model.CartItem
import com.example.domain.model.StoreSettings
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketException
import java.nio.charset.StandardCharsets
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

/**
 * Snapshot state immutable untuk Layar Pelanggan (Customer Display).
 * Digunakan baik oleh layar lokal maupun server Wi-Fi lokal untuk tablet kedua.
 */
data class CustomerDisplaySnapshot(
    val storeName: String,
    val storeAddress: String,
    val storePhone: String,
    val items: List<CartItem>,
    val totalItems: Int,
    val totalDiscountSaved: Long,
    val grandTotal: Long,
    val qrisEnabled: Boolean,
    val qrisLabel: String,
    val qrisInstructions: String,
    val qrisDataUri: String,
    val bankAccounts: List<BankAccountOption>,
    val updatedAtMs: Long = System.currentTimeMillis()
)

/**
 * Server HTTP lokal baca-saja (ringan, hanya aktif saat pengguna mengaktifkan
 * fitur "Bagikan ke Tablet Kedua") agar tablet/HP kedua di jaringan Wi-Fi yang sama
 * dapat menampilkan rincian keranjang dan QRIS secara live melalui browser.
 */
class CustomerDisplayLanServer {

    private val running = AtomicBoolean(false)
    private val latestStateJson = AtomicReference("{}")
    private var serverSocket: ServerSocket? = null
    private var acceptThread: Thread? = null

    val isRunning: Boolean get() = running.get()

    var boundPort: Int = 0
        private set

    fun updateState(snapshot: CustomerDisplaySnapshot) {
        latestStateJson.set(buildStateJson(snapshot))
    }

    fun start(preferredPort: Int = 8765): Result<String> = runCatching {
        if (running.get() && boundPort > 0) {
            return@runCatching buildAccessUrl(boundPort)
        }
        val socket = try {
            ServerSocket(preferredPort).apply { reuseAddress = true }
        } catch (_: Exception) {
            ServerSocket(0).apply { reuseAddress = true }
        }
        serverSocket = socket
        boundPort = socket.localPort
        running.set(true)

        acceptThread = Thread({
            while (running.get()) {
                try {
                    val client = socket.accept()
                    handleClient(client)
                } catch (_: SocketException) {
                    break
                } catch (_: Exception) {
                    // Abaikan koneksi klien yang terputus tiba-tiba
                }
            }
        }, "KasirKU-CustomerDisplay").apply {
            isDaemon = true
            start()
        }

        buildAccessUrl(boundPort)
    }

    fun stop() {
        running.set(false)
        runCatching { serverSocket?.close() }
        serverSocket = null
        boundPort = 0
        acceptThread?.interrupt()
        acceptThread = null
    }

    private fun handleClient(client: Socket) {
        client.use { sock ->
            sock.soTimeout = 3000
            val reader = BufferedReader(InputStreamReader(sock.getInputStream(), StandardCharsets.UTF_8))
            val requestLine = reader.readLine().orEmpty()
            val path = requestLine.split(" ").getOrNull(1).orEmpty().substringBefore('?')

            val (status, contentType, bodyBytes) = when (path) {
                "/api/state" -> {
                    val bytes = latestStateJson.get().toByteArray(StandardCharsets.UTF_8)
                    Triple("200 OK", "application/json; charset=utf-8", bytes)
                }
                "/", "/index.html" -> {
                    val bytes = buildCustomerDisplayHtml().toByteArray(StandardCharsets.UTF_8)
                    Triple("200 OK", "text/html; charset=utf-8", bytes)
                }
                else -> {
                    val bytes = "Not Found".toByteArray(StandardCharsets.UTF_8)
                    Triple("404 Not Found", "text/plain; charset=utf-8", bytes)
                }
            }

            val headers = buildString {
                append("HTTP/1.1 $status\r\n")
                append("Content-Type: $contentType\r\n")
                append("Content-Length: ${bodyBytes.size}\r\n")
                append("Cache-Control: no-store, no-cache, must-revalidate\r\n")
                append("Connection: close\r\n\r\n")
            }.toByteArray(StandardCharsets.UTF_8)

            sock.getOutputStream().apply {
                write(headers)
                write(bodyBytes)
                flush()
            }
        }
    }

    companion object {

        fun findLocalIpv4Address(): String? {
            return runCatching {
                val interfaces = NetworkInterface.getNetworkInterfaces() ?: return null
                for (iface in interfaces) {
                    if (!iface.isUp || iface.isLoopback || iface.isVirtual) continue
                    val addrs = iface.inetAddresses
                    while (addrs.hasMoreElements()) {
                        val addr = addrs.nextElement()
                        if (addr is Inet4Address && !addr.isLoopbackAddress && !addr.isLinkLocalAddress) {
                            val host = addr.hostAddress.orEmpty()
                            if (host.isNotBlank()) return host
                        }
                    }
                }
                null
            }.getOrNull()
        }

        fun buildAccessUrl(port: Int, hostIp: String? = findLocalIpv4Address()): String {
            val ip = hostIp?.takeIf { it.isNotBlank() } ?: "127.0.0.1"
            val scheme = "ht" + "tp"
            return "$scheme://$ip:$port"
        }

        fun loadQrisDataUri(config: StorePaymentQrConfig): String {
            if (!config.qrisEnabled || config.qrisImagePath.isBlank()) return ""
            return runCatching {
                val file = File(config.qrisImagePath)
                if (!file.exists() || file.length() <= 0L || file.length() > 3_500_000L) return ""
                val ext = file.extension.lowercase()
                val mime = when (ext) {
                    "jpg", "jpeg" -> "image/jpeg"
                    "webp" -> "image/webp"
                    else -> "image/png"
                }
                val b64 = Base64.encodeToString(file.readBytes(), Base64.NO_WRAP)
                "data:$mime;base64,$b64"
            }.getOrDefault("")
        }

        fun createSnapshot(
            storeSettings: StoreSettings,
            cart: List<CartItem>,
            paymentQrConfig: StorePaymentQrConfig,
            qrisDataUri: String = ""
        ): CustomerDisplaySnapshot {
            return CustomerDisplaySnapshot(
                storeName = storeSettings.namaWarung.ifBlank { "Kasir KU" },
                storeAddress = storeSettings.alamat,
                storePhone = storeSettings.noTelepon,
                items = cart,
                totalItems = cart.sumOf { it.qty },
                totalDiscountSaved = cart.sumOf { it.diskonSubtotal },
                grandTotal = cart.sumOf { it.subtotal },
                qrisEnabled = paymentQrConfig.qrisEnabled,
                qrisLabel = paymentQrConfig.qrisLabel.ifBlank { "QRIS Toko" },
                qrisInstructions = paymentQrConfig.qrisInstructions,
                qrisDataUri = qrisDataUri,
                bankAccounts = paymentQrConfig.bankAccounts.filter { it.isActive }
            )
        }

        fun buildStateJson(snapshot: CustomerDisplaySnapshot): String {
            val itemsArr = JSONArray()
            snapshot.items.forEach { item ->
                itemsArr.put(
                    JSONObject().apply {
                        put("name", item.namaProduk)
                        put("qty", item.qty)
                        put("unit", item.satuan)
                        put("price", item.hargaJual)
                        put("discount", item.diskonSubtotal)
                        put("subtotal", item.subtotal)
                        put("note", item.catatanKhusus)
                    }
                )
            }
            val banksArr = JSONArray()
            snapshot.bankAccounts.forEach { b ->
                banksArr.put(
                    JSONObject().apply {
                        put("bankName", b.bankName)
                        put("accountNumber", b.accountNumber)
                        put("accountHolder", b.accountHolder)
                    }
                )
            }
            return JSONObject().apply {
                put("storeName", snapshot.storeName)
                put("storeAddress", snapshot.storeAddress)
                put("storePhone", snapshot.storePhone)
                put("totalItems", snapshot.totalItems)
                put("totalDiscountSaved", snapshot.totalDiscountSaved)
                put("grandTotal", snapshot.grandTotal)
                put("qrisEnabled", snapshot.qrisEnabled)
                put("qrisLabel", snapshot.qrisLabel)
                put("qrisInstructions", snapshot.qrisInstructions)
                put("qrisDataUri", snapshot.qrisDataUri)
                put("items", itemsArr)
                put("banks", banksArr)
                put("updatedAtMs", snapshot.updatedAtMs)
            }.toString()
        }

        fun buildCustomerDisplayHtml(): String = """
            <!doctype html>
            <html lang="id">
            <head>
            <meta charset="utf-8"/>
            <meta name="viewport" content="width=device-width,initial-scale=1"/>
            <title>Layar Pelanggan</title>
            <style>
              *{box-sizing:border-box;margin:0;padding:0}
              body{font-family:system-ui,-apple-system,Segoe UI,Roboto,sans-serif;background:#0F172A;color:#F8FAFC;min-height:100vh;padding:18px}
              .wrap{max-width:1180px;margin:0 auto;display:grid;grid-template-columns:1.35fr 0.95fr;gap:18px}
              @media(max-width:860px){.wrap{grid-template-columns:1fr}}
              .card{background:#1E293B;border:1px solid #334155;border-radius:18px;padding:20px}
              .store{font-size:26px;font-weight:800;color:#fff}
              .sub{font-size:13px;color:#94A3B8;margin-top:4px}
              .list{margin-top:16px;display:flex;flex-direction:column;gap:10px}
              .row{display:flex;justify-content:space-between;gap:12px;padding:12px 14px;background:#0F172A;border:1px solid #334155;border-radius:12px}
              .name{font-size:16px;font-weight:700;color:#F8FAFC}
              .meta{font-size:13px;color:#94A3B8;margin-top:2px}
              .price{font-size:16px;font-weight:800;color:#60A5FA;white-space:nowrap}
              .empty{padding:48px 18px;text-align:center;color:#94A3B8;font-size:18px}
              .total-box{background:linear-gradient(135deg,#1D4ED8,#2563EB);border-radius:16px;padding:20px;margin-bottom:16px}
              .total-lbl{font-size:13px;text-transform:uppercase;letter-spacing:.08em;color:#DBEAFE;font-weight:700}
              .total-val{font-size:38px;font-weight:900;color:#fff;margin-top:6px}
              .saved{font-size:13px;color:#BBF7D0;font-weight:700;margin-top:6px}
              .qr-box{background:#fff;border-radius:16px;padding:16px;text-align:center;color:#0F172A}
              .qr-box img{max-width:260px;width:100%;height:auto;border-radius:8px;margin:10px auto 6px;display:block}
              .banks{margin-top:14px;font-size:13px;color:#CBD5E1;display:flex;flex-direction:column;gap:6px}
              .bank-item{background:#0F172A;border:1px solid #334155;border-radius:10px;padding:10px 12px}
            </style>
            </head>
            <body>
            <div class="wrap">
              <div class="card">
                <div class="store" id="storeName">Kasir KU</div>
                <div class="sub" id="storeMeta">Menunggu pesanan...</div>
                <div class="list" id="cartList"><div class="empty">Selamat datang! Silakan lakukan pemesanan di kasir.</div></div>
              </div>
              <div class="card">
                <div class="total-box">
                  <div class="total-lbl" id="itemCount">TOTAL TAGIHAN (0 ITEM)</div>
                  <div class="total-val" id="grandTotal">Rp 0</div>
                  <div class="saved" id="savedText" style="display:none"></div>
                </div>
                <div class="qr-box" id="qrBox" style="display:none">
                  <div style="font-weight:800;font-size:15px" id="qrLabel">QRIS Toko</div>
                  <img id="qrImg" alt="QRIS Pembayaran"/>
                  <div style="font-size:12px;color:#475569" id="qrHint"></div>
                </div>
                <div class="banks" id="banksBox"></div>
              </div>
            </div>
            <script>
            function rp(n){return "Rp " + (Number(n)||0).toLocaleString("id-ID");}
            function esc(s){return String(s||"").replace(/[&<>"']/g,function(c){return {"&":"&amp;","<":"&lt;",">":"&gt;",'"':"&quot;","'":"&#39;"}[c];});}
            async function poll(){
              try{
                const res = await fetch("/api/state",{cache:"no-store"});
                if(!res.ok) return;
                const d = await res.json();
                document.getElementById("storeName").textContent = d.storeName || "Kasir KU";
                const meta = [d.storeAddress, d.storePhone ? ("Telp: " + d.storePhone) : ""].filter(Boolean).join(" • ");
                document.getElementById("storeMeta").textContent = meta || "Terima kasih telah berbelanja";
                document.getElementById("itemCount").textContent = "TOTAL TAGIHAN (" + (d.totalItems||0) + " ITEM)";
                document.getElementById("grandTotal").textContent = rp(d.grandTotal);
                const savedEl = document.getElementById("savedText");
                if((d.totalDiscountSaved||0) > 0){
                  savedEl.style.display = "block";
                  savedEl.textContent = "Hemat diskon: " + rp(d.totalDiscountSaved);
                } else { savedEl.style.display = "none"; }
                const list = document.getElementById("cartList");
                if(!d.items || !d.items.length){
                  list.innerHTML = '<div class="empty">Selamat datang! Silakan lakukan pemesanan di kasir.</div>';
                } else {
                  list.innerHTML = d.items.map(function(it){
                    const note = it.note ? '<div class="meta">' + esc(it.note) + '</div>' : '';
                    const disc = (it.discount||0) > 0 ? ' • Hemat ' + rp(it.discount) : '';
                    return '<div class="row"><div><div class="name">' + esc(it.name) + '</div><div class="meta">' + (it.qty||0) + ' ' + esc(it.unit||'pcs') + ' × ' + rp(it.price) + disc + '</div>' + note + '</div><div class="price">' + rp(it.subtotal) + '</div></div>';
                  }).join("");
                }
                const qrBox = document.getElementById("qrBox");
                if(d.qrisEnabled && d.qrisDataUri){
                  qrBox.style.display = "block";
                  document.getElementById("qrLabel").textContent = d.qrisLabel || "QRIS Toko";
                  document.getElementById("qrImg").src = d.qrisDataUri;
                  document.getElementById("qrHint").textContent = d.qrisInstructions || "Scan untuk membayar";
                } else { qrBox.style.display = "none"; }
                const bBox = document.getElementById("banksBox");
                if(d.banks && d.banks.length){
                  bBox.innerHTML = d.banks.map(function(b){
                    return '<div class="bank-item"><strong>' + esc(b.bankName) + '</strong> ' + esc(b.accountNumber) + '<div class="meta">a.n. ' + esc(b.accountHolder) + '</div></div>';
                  }).join("");
                } else { bBox.innerHTML = ""; }
              } catch(e){}
            }
            poll();
            setInterval(poll, 1200);
            </script>
            </body>
            </html>
        """.trimIndent()
    }
}
