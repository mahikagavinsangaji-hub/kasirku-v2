package com.example.ui.screens

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.TableRestaurant
import androidx.compose.material.icons.filled.TakeoutDining
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.LocalPosExtrasStore
import com.example.data.local.OutletTableItem
import com.example.ui.theme.DangerRed
import com.example.ui.theme.PrimaryBlue
import com.example.ui.theme.PrimaryBlueContainer
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SlateBackground
import com.example.ui.theme.SlateBorder
import com.example.ui.theme.SlateTextMuted
import com.example.ui.theme.SlateTextPrimary
import com.example.ui.theme.SlateTextSecondary
import com.example.ui.viewmodel.KasirViewModel
import com.example.util.BarcodeGenerator
import java.io.File
import java.net.URLEncoder

/**
 * Manajemen, Unduh PNG, dan Cetak / Bagikan Kartu QR Code untuk:
 * - Meja 1, Meja 2, dst. (Dine-In)
 * - Take Away (Bawa Pulang)
 *
 * Penyimpanan ke galeri menggunakan MediaStore (tanpa izin penyimpanan luas).
 */
@Composable
fun TableQrManagerScreen(viewModel: KasirViewModel) {
    val context = LocalContext.current
    val storeSettings by viewModel.storeSettings.collectAsStateWithLifecycle()
    val apiBaseUrl by viewModel.apiBaseUrl.collectAsStateWithLifecycle()
    val hostingStoreIdFromToken by viewModel.hostingStoreIdFromToken.collectAsStateWithLifecycle()
    val rollState by viewModel.rollState.collectAsStateWithLifecycle()

    var tables by remember { mutableStateOf(LocalPosExtrasStore.getTables(context)) }
    var showAddDialog by remember { mutableStateOf(false) }

    val baseOrderUrl = remember(apiBaseUrl) {
        apiBaseUrl.trim().trimEnd('/').ifBlank { "https://mahika.mitraweb.it/kasirku" }
    }
    val storeName = storeSettings.namaWarung.ifBlank { "Kasir KU" }
    val outletSlug = remember(storeName) {
        storeName.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-').ifBlank { "outlet" }
    }
    val hostingStoreId = remember(context) { LocalPosExtrasStore.getHostingStoreId(context) }
    val outletKey = remember(hostingStoreId, hostingStoreIdFromToken, rollState.storeId, outletSlug) {
        hostingStoreId
            .ifBlank { hostingStoreIdFromToken.trim() }
            .ifBlank { rollState.storeId.orEmpty().trim() }
            .ifBlank { outletSlug }
    }
    val takeAwayUrl = remember(baseOrderUrl, outletKey) {
        "$baseOrderUrl/order?outlet=${URLEncoder.encode(outletKey, "UTF-8")}&mode=TAKE_AWAY"
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(SlateBackground)
            .navigationBarsPadding(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "QR Code Meja & Take Away",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = SlateTextPrimary
                    )
                    Text(
                        text = "Unduh PNG atau bagikan/cetak kartu QR untuk ditempel di meja & kasir.",
                        style = MaterialTheme.typography.bodySmall,
                        color = SlateTextSecondary
                    )
                }
                Button(
                    onClick = { showAddDialog = true },
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("table_qr_add_btn")
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Meja", maxLines = 1)
                }
            }
        }

        // Kartu QR Khusus Take Away
        item(key = "qr_take_away") {
            QrCardTile(
                storeName = storeName,
                badgeLabel = "TAKE AWAY",
                title = "QR Code Take Away (Bawa Pulang)",
                subtitle = "Scan untuk pesan tanpa memilih meja",
                qrUrl = takeAwayUrl,
                isTakeAway = true,
                isActive = true,
                onToggleActive = null,
                onDelete = null,
                onDownload = { bmp ->
                    val ok = saveQrCardToGallery(context, bmp, "QR_KasirKU_TakeAway")
                    viewModel.emitMessage(
                        if (ok) "QR Take Away tersimpan di Galeri (Pictures/KasirKU)."
                        else "Gagal menyimpan QR Take Away."
                    )
                },
                onSharePrint = { bmp ->
                    shareQrCard(context, bmp, "QR_KasirKU_TakeAway", "QR Code Take Away - $storeName")
                }
            )
        }

        // Daftar Meja 1, Meja 2, dst.
        items(tables, key = { it.tableCode }) { table ->
            val tableUrl = table.serverQrUrl.ifBlank {
                "$baseOrderUrl/order?outlet=${URLEncoder.encode(outletKey, "UTF-8")}&mode=DINE_IN&table=${URLEncoder.encode(table.tableCode, "UTF-8")}&v=${table.tokenVersion}"
            }
            QrCardTile(
                storeName = storeName,
                badgeLabel = table.tableName.uppercase(),
                title = "${table.tableName} (${table.tableCode})",
                subtitle = "Kapasitas ${table.capacity} tamu • Versi Token v${table.tokenVersion}",
                qrUrl = tableUrl,
                isTakeAway = false,
                isActive = table.isActive,
                onToggleActive = { active ->
                    val next = tables.map {
                        if (it.tableCode == table.tableCode) it.copy(isActive = active) else it
                    }
                    tables = next
                    LocalPosExtrasStore.saveTables(context, next)
                },
                onDelete = {
                    val next = tables.filterNot { it.tableCode == table.tableCode }
                    tables = next
                    LocalPosExtrasStore.saveTables(context, next)
                },
                onDownload = { bmp ->
                    val safeName = "QR_KasirKU_${table.tableCode}"
                    val ok = saveQrCardToGallery(context, bmp, safeName)
                    viewModel.emitMessage(
                        if (ok) "QR ${table.tableName} tersimpan di Galeri (Pictures/KasirKU)."
                        else "Gagal menyimpan QR ${table.tableName}."
                    )
                },
                onSharePrint = { bmp ->
                    shareQrCard(context, bmp, "QR_KasirKU_${table.tableCode}", "QR Code ${table.tableName} - $storeName")
                }
            )
        }
    }

    if (showAddDialog) {
        val suggestedNum = tables.size + 1
        var tableName by remember { mutableStateOf("Meja $suggestedNum") }
        var tableCode by remember { mutableStateOf("M%02d".format(suggestedNum)) }
        var capacity by remember { mutableStateOf("4") }

        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text("Tambah Meja Baru") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = tableName,
                        onValueChange = { tableName = it },
                        label = { Text("Nama Meja (mis. Meja 5)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = tableCode,
                        onValueChange = { tableCode = it.uppercase().filter { ch -> ch.isLetterOrDigit() || ch == '_' || ch == '-' } },
                        label = { Text("Kode Meja (unik, mis. M05)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = capacity,
                        onValueChange = { capacity = it.filter { ch -> ch.isDigit() } },
                        label = { Text("Kapasitas Tamu") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val cleanCode = tableCode.trim().uppercase()
                        if (cleanCode.isNotBlank() && tables.none { it.tableCode.equals(cleanCode, true) }) {
                            val next = tables + OutletTableItem(
                                tableCode = cleanCode,
                                tableName = tableName.trim().ifBlank { cleanCode },
                                capacity = (capacity.toIntOrNull() ?: 4).coerceAtLeast(1)
                            )
                            tables = next
                            LocalPosExtrasStore.saveTables(context, next)
                            showAddDialog = false
                            viewModel.emitMessage("$tableName ditambahkan.")
                        } else {
                            viewModel.emitMessage("Kode meja sudah dipakai atau kosong.")
                        }
                    },
                    enabled = tableCode.isNotBlank()
                ) { Text("Simpan Meja") }
            },
            dismissButton = {
                TextButton(onClick = { showAddDialog = false }) { Text("Batal") }
            }
        )
    }
}

@Composable
private fun QrCardTile(
    storeName: String,
    badgeLabel: String,
    title: String,
    subtitle: String,
    qrUrl: String,
    isTakeAway: Boolean,
    isActive: Boolean,
    onToggleActive: ((Boolean) -> Unit)?,
    onDelete: (() -> Unit)?,
    onDownload: (Bitmap) -> Unit,
    onSharePrint: (Bitmap) -> Unit
) {
    val qrCardBitmap = remember(storeName, badgeLabel, qrUrl) {
        renderPrintableQrCard(storeName = storeName, label = badgeLabel, qrContent = qrUrl)
    }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = PureWhite),
        border = BorderStroke(1.dp, if (isTakeAway) PrimaryBlue.copy(alpha = 0.5f) else SlateBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        color = if (isTakeAway) PrimaryBlueContainer else SlateBackground,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.size(40.dp)
                    ) {
                        Icon(
                            imageVector = if (isTakeAway) Icons.Default.TakeoutDining else Icons.Default.TableRestaurant,
                            contentDescription = null,
                            tint = if (isTakeAway) PrimaryBlue else SlateTextSecondary,
                            modifier = Modifier.padding(8.dp)
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = SlateTextPrimary)
                        Text(subtitle, style = MaterialTheme.typography.labelSmall, color = SlateTextMuted)
                    }
                }
                if (onToggleActive != null) {
                    Switch(checked = isActive, onCheckedChange = onToggleActive)
                }
                if (onDelete != null) {
                    IconButton(onClick = onDelete) {
                        Icon(Icons.Default.DeleteOutline, contentDescription = "Hapus meja", tint = DangerRed)
                    }
                }
            }

            if (qrCardBitmap != null) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, SlateBorder),
                    color = PureWhite,
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .size(180.dp)
                ) {
                    Image(
                        bitmap = qrCardBitmap.asImageBitmap(),
                        contentDescription = "Kartu QR $title",
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(4.dp)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { onDownload(qrCardBitmap) },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Download PNG", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = { onSharePrint(qrCardBitmap) },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Cetak / Kirim", maxLines = 1)
                    }
                }
            }
            Spacer(Modifier.height(2.dp))
        }
    }
}

private fun renderPrintableQrCard(storeName: String, label: String, qrContent: String): Bitmap? {
    val qr = BarcodeGenerator.generateQrBitmap(qrContent, 520) ?: return null
    val width = 680
    val height = 840
    val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    canvas.drawColor(Color.WHITE)

    val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#1D4ED8")
        style = Paint.Style.STROKE
        strokeWidth = 10f
    }
    canvas.drawRoundRect(20f, 20f, width - 20f, height - 20f, 28f, 28f, borderPaint)

    val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#0F172A")
        textSize = 36f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        textAlign = Paint.Align.CENTER
    }
    val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#475569")
        textSize = 24f
        textAlign = Paint.Align.CENTER
    }
    val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#1D4ED8")
        textSize = 48f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        textAlign = Paint.Align.CENTER
    }

    canvas.drawText(storeName.take(26), width / 2f, 92f, titlePaint)
    canvas.drawText("SCAN UNTUK PESAN", width / 2f, 134f, subPaint)
    canvas.drawBitmap(qr, (width - qr.width) / 2f, 165f, null)
    canvas.drawText(label.take(20), width / 2f, 745f, badgePaint)
    canvas.drawText("Powered by Kasir KU", width / 2f, 790f, subPaint)
    return bmp
}

private fun saveQrCardToGallery(context: Context, bitmap: Bitmap, fileNameNoExt: String): Boolean {
    return runCatching {
        val fileName = "$fileNameNoExt.png"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/KasirKU")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return false
            resolver.openOutputStream(uri)?.use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            } ?: return false
            values.clear()
            values.put(MediaStore.Images.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            true
        } else {
            shareQrCard(context, bitmap, fileNameNoExt, fileNameNoExt)
            true
        }
    }.getOrDefault(false)
}

private fun shareQrCard(context: Context, bitmap: Bitmap, fileNameNoExt: String, title: String) {
    runCatching {
        val cacheDir = File(context.cacheDir, "qr_cards").apply { mkdirs() }
        val file = File(cacheDir, "$fileNameNoExt.png")
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, title)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Cetak / Bagikan $title"))
    }
}
