package com.example.ui.components

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.R
import com.example.data.local.LocalPosExtrasStore
import com.example.data.local.ReceiptExtraSettings
import com.example.domain.model.RECEIPT_PROMO_FOOTER
import com.example.domain.model.StoreSettings
import com.example.domain.model.TransactionRecord
import com.example.ui.theme.PrimaryBlue
import com.example.ui.theme.PrimaryBlueContainer
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SlateBackground
import com.example.ui.theme.SlateBorder
import com.example.ui.theme.SlateTextMuted
import com.example.ui.theme.SlateTextPrimary
import com.example.ui.theme.SlateTextSecondary
import com.example.ui.theme.SuccessGreen
import com.example.util.BarcodeGenerator
import com.example.util.EscPosPrinterManager
import com.example.util.Formatters
import com.example.util.WhatsAppManager
import java.io.File

/**
 * Thermal Receipt Preview Dialog (58mm / 80mm simulation + Print & WhatsApp action)
 */
@Composable
fun ReceiptPreviewDialog(
    transaction: TransactionRecord,
    settings: StoreSettings,
    onDismiss: () -> Unit,
    onPrintClick: (() -> Unit)? = null,
    extraSettings: ReceiptExtraSettings? = null
) {
    val context = LocalContext.current
    val resolvedExtra = extraSettings ?: remember(context) {
        LocalPosExtrasStore.getReceiptExtraSettings(context)
    }
    val paymentConfig = remember(context) {
        LocalPosExtrasStore.getPaymentQrConfig(context)
    }
    val is80mm = settings.kertasUkuran == "80mm"
    var waPhone by remember(transaction.idTransaksi) {
        mutableStateOf(transaction.parseCustomerPhone())
    }
    var waStatusMsg by remember { mutableStateOf<String?>(null) }

    val printBtPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { granted ->
        if (granted.values.all { it }) {
            onPrintClick?.invoke()
        } else {
            waStatusMsg = "Izin Bluetooth diperlukan untuk mencetak struk."
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = SlateBackground),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Pratinjau Struk (${settings.kertasUkuran})", style = MaterialTheme.typography.titleMedium)
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Tutup")
                    }
                }

                Spacer(Modifier.height(8.dp))

                Surface(
                    color = PureWhite,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, SlateBorder),
                    shadowElevation = 2.dp,
                    modifier = Modifier.fillMaxWidth(if (is80mm) 1f else 0.88f)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        if (settings.tampilLogo) {
                            val cleanLogo = settings.logoUrl.trim()
                            if (cleanLogo.isNotBlank()) {
                                val logoModel: Any = when {
                                    cleanLogo.startsWith("/") -> File(cleanLogo)
                                    cleanLogo.startsWith("file://", ignoreCase = true) -> {
                                        Uri.parse(cleanLogo).path?.let { File(it) } ?: cleanLogo
                                    }
                                    else -> cleanLogo
                                }
                                AsyncImage(
                                    model = ImageRequest.Builder(LocalContext.current)
                                        .data(logoModel)
                                        .crossfade(true)
                                        .build(),
                                    contentDescription = "Logo Toko",
                                    placeholder = painterResource(R.drawable.ic_launcher_logo),
                                    error = painterResource(R.drawable.ic_launcher_logo),
                                    fallback = painterResource(R.drawable.ic_launcher_logo),
                                    modifier = Modifier
                                        .widthIn(max = 140.dp)
                                        .heightIn(max = 68.dp)
                                        .clip(RoundedCornerShape(10.dp)),
                                    contentScale = ContentScale.Fit
                                )
                            } else {
                                Image(
                                    painter = painterResource(R.drawable.ic_launcher_logo),
                                    contentDescription = "Logo Kasir KU",
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(RoundedCornerShape(10.dp)),
                                    contentScale = ContentScale.Fit
                                )
                            }
                            Spacer(Modifier.height(6.dp))
                        }

                        Text(
                            text = settings.namaWarung.ifBlank { "KASIR KU" },
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp,
                            color = SlateTextPrimary,
                            textAlign = TextAlign.Center
                        )
                        if (resolvedExtra.headerSubtitle.isNotBlank()) {
                            Text(
                                text = resolvedExtra.headerSubtitle,
                                fontSize = 11.sp,
                                color = SlateTextSecondary,
                                textAlign = TextAlign.Center
                            )
                        }
                        if (settings.tampilAlamat && settings.alamat.isNotBlank()) {
                            Text(
                                text = settings.alamat,
                                fontSize = 11.sp,
                                color = SlateTextSecondary,
                                textAlign = TextAlign.Center
                            )
                        }
                        if (settings.tampilTelp && settings.noTelepon.isNotBlank()) {
                            Text(
                                text = "Telp: ${settings.noTelepon}",
                                fontSize = 11.sp,
                                color = SlateTextSecondary,
                                textAlign = TextAlign.Center
                            )
                        }

                        Spacer(Modifier.height(8.dp))
                        DashedDivider()
                        Spacer(Modifier.height(8.dp))

                        ReceiptMetaLine("No. Trx", transaction.idTransaksi.takeLast(14))
                        ReceiptMetaLine("Tanggal", "${transaction.tanggal} ${transaction.waktu}")
                        ReceiptMetaLine(transaction.resolveKasirRoleLabel(), transaction.kasir)
                        val customer = transaction.parseCustomerName().replace(Regex("\\s+"), " ").trim()
                        if (customer.isNotBlank()) {
                            ReceiptMetaLine("Pelanggan", customer)
                        }
                        val customerPhone = transaction.parseCustomerPhone().trim()
                        if (resolvedExtra.tampilNoWaPelanggan && customerPhone.isNotBlank()) {
                            ReceiptMetaLine("No. WA", customerPhone)
                        }
                        val customerNote = transaction.parseCustomerNote().replace(Regex("\\s+"), " ").trim()
                        if (customerNote.isNotBlank()) {
                            ReceiptMetaLine("Ket.", customerNote)
                        }
                        val specialLabel = transaction.parseSpecialPriceLabel()
                        if (resolvedExtra.tampilModeLayanan &&
                            (specialLabel.isNotBlank() || transaction.metodePesanan.isNotBlank())
                        ) {
                            ReceiptMetaLine("Layanan", transaction.metodePesanan.ifBlank { "Harga Khusus ($specialLabel)" })
                        }
                        ReceiptMetaLine("Status", transaction.status)

                        Spacer(Modifier.height(8.dp))
                        DashedDivider()
                        Spacer(Modifier.height(8.dp))

                        val splits = transaction.parseSplitPayments()
                        val splitMeta = transaction.parseSplitOrderMeta()
                        val hasItemizedSplit = splits.any {
                            it.items.isNotEmpty() || it.discountShare > 0L || it.serviceShare > 0L || it.taxShare > 0L
                        }
                        val totalDiskon = transaction.parseTotalDiscount()

                        val voucherCode = transaction.parseVoucherCode()
                        val voucherDisc = transaction.parseVoucherDiscount()
                        val tierName = transaction.parseMemberTierName()
                        val tierDisc = transaction.parseMemberTierDiscount()
                        val ptsRedeemed = transaction.parsePointsRedeemed()
                        val ptsDisc = transaction.parsePointsDiscount()
                        val creditUsed = transaction.parseCreditUsed()
                        val ptsEarned = transaction.parsePointsEarned()

                        if (hasItemizedSplit) {
                            Text(
                                text = "RINCIAN PER PEMESAN (${Formatters.number(splits.size)} Orang)",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace,
                                color = PrimaryBlue,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(Modifier.height(6.dp))

                            splits.forEachIndexed { idx, sp ->
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(SlateBackground.copy(alpha = 0.65f))
                                        .padding(horizontal = 8.dp, vertical = 6.dp)
                                ) {
                                    ReceiptLine(
                                        left = "${idx + 1}. ${sp.payerName}",
                                        right = if (splitMeta.paymentMode == "SINGLE") "" else "[${sp.method}]",
                                        bold = true
                                    )
                                    sp.items.forEach { spItem ->
                                        ReceiptLine(
                                            left = "  ${spItem.displayQtyLabel} ${spItem.namaProduk}",
                                            right = Formatters.rupiah(spItem.subtotal)
                                        )
                                    }
                                    if (sp.discountShare > 0L || sp.serviceShare > 0L || sp.taxShare > 0L) {
                                        ReceiptLine("  Subtotal", Formatters.rupiah(sp.subtotalItems))
                                        if (sp.discountShare > 0L) {
                                            ReceiptLine("  Diskon", "-${Formatters.rupiah(sp.discountShare)}")
                                        }
                                        if (sp.serviceShare > 0L) {
                                            ReceiptLine("  ${splitMeta.serviceLabel}", "+${Formatters.rupiah(sp.serviceShare)}")
                                        }
                                        if (sp.taxShare > 0L) {
                                            ReceiptLine("  ${splitMeta.taxLabel}", "+${Formatters.rupiah(sp.taxShare)}")
                                        }
                                    }
                                    ReceiptLine(
                                        left = "  Total ${sp.payerName}",
                                        right = Formatters.rupiah(sp.amount),
                                        bold = true
                                    )
                                }
                                if (idx < splits.lastIndex) Spacer(Modifier.height(6.dp))
                            }

                            Spacer(Modifier.height(6.dp))
                            DashedDivider()
                            Spacer(Modifier.height(8.dp))

                            val itemsSubTotal = splits.sumOf { it.subtotalItems }
                            if (totalDiskon > 0L || splitMeta.serviceFee > 0L || splitMeta.taxAmount > 0L) {
                                ReceiptLine("Subtotal Item", Formatters.rupiah(itemsSubTotal))
                                if (totalDiskon > 0L) {
                                    ReceiptLine("Total Diskon", "-${Formatters.rupiah(totalDiskon)}")
                                }
                                if (splitMeta.serviceFee > 0L) {
                                    ReceiptLine(splitMeta.serviceLabel, "+${Formatters.rupiah(splitMeta.serviceFee)}")
                                }
                                if (splitMeta.taxAmount > 0L) {
                                    ReceiptLine("${splitMeta.taxLabel} (${Formatters.percent(splitMeta.taxPercent, 2)})", "+${Formatters.rupiah(splitMeta.taxAmount)}")
                                }
                            }
                            ReceiptLine("GRAND TOTAL", Formatters.rupiah(transaction.totalHarga), bold = true)
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "RINCIAN PEMBAYARAN",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace,
                                color = SlateTextSecondary,
                                modifier = Modifier.fillMaxWidth()
                            )
                            if (splitMeta.paymentMode == "SINGLE") {
                                ReceiptLine("Metode (${transaction.metodeBayar})", Formatters.rupiah(transaction.bayar))
                                ReceiptLine("Kembalian", Formatters.rupiah(transaction.kembalian))
                            } else {
                                splits.forEach { sp ->
                                    val detail = if (sp.change > 0L) {
                                        "${Formatters.rupiah(sp.paid)} (Kmb ${Formatters.rupiah(sp.change)})"
                                    } else {
                                        Formatters.rupiah(sp.paid)
                                    }
                                    ReceiptLine("• ${sp.payerName} [${sp.method}]", detail)
                                }
                                ReceiptLine("Total Dibayar", Formatters.rupiah(transaction.bayar), bold = true)
                                ReceiptLine("Total Kembali", Formatters.rupiah(transaction.kembalian))
                            }
                        } else {
                            val parsedItems = transaction.parseItems()
                            parsedItems.forEach { item ->
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    Text(
                                        text = item.namaProduk,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium,
                                        fontFamily = FontFamily.Monospace,
                                        color = SlateTextPrimary
                                    )
                                    if (resolvedExtra.tampilCatatanItem &&
                                        item.catatanKhusus.isNotBlank() &&
                                        item.catatanKhusus != "Produk Custom"
                                    ) {
                                        Text(
                                            text = "  Catatan: ${item.catatanKhusus}",
                                            fontSize = 10.5.sp,
                                            fontFamily = FontFamily.Monospace,
                                            color = PrimaryBlue
                                        )
                                    }
                                    if (item.diskonPerUnit > 0L && item.hargaAsli > item.hargaJual) {
                                        ReceiptLine(
                                            "  ${Formatters.number(item.qty)} ${item.satuan} x ${Formatters.rupiah(item.hargaAsli)}",
                                            Formatters.rupiah(item.hargaAsli * item.qty)
                                        )
                                        ReceiptLine(
                                            "  Diskon (-${Formatters.rupiah(item.diskonPerUnit)}/ut)",
                                            "-${Formatters.rupiah(item.diskonSubtotal)}"
                                        )
                                    } else {
                                        ReceiptLine(
                                            "  ${Formatters.number(item.qty)} ${item.satuan} x ${Formatters.rupiah(item.hargaJual)}",
                                            Formatters.rupiah(item.subtotal)
                                        )
                                    }
                                }
                                Spacer(Modifier.height(4.dp))
                            }

                            Spacer(Modifier.height(4.dp))
                            DashedDivider()
                            Spacer(Modifier.height(8.dp))

                            val itemDisc = parsedItems.sumOf { it.diskonSubtotal }
                            val promoDisc = tierDisc + voucherDisc + ptsDisc
                            val subtotalBeforeAdj = (transaction.totalHarga + creditUsed + totalDiskon - splitMeta.serviceFee - splitMeta.taxAmount).coerceAtLeast(0L)
                            if (totalDiskon > 0L || splitMeta.serviceFee > 0L || splitMeta.taxAmount > 0L || creditUsed > 0L) {
                                ReceiptLine("Subtotal", Formatters.rupiah(subtotalBeforeAdj))
                                if (promoDisc == 0L) {
                                    if (totalDiskon > 0L) {
                                        ReceiptLine("Total Diskon", "-${Formatters.rupiah(totalDiskon)}")
                                    }
                                } else {
                                    if (itemDisc > 0L) {
                                        ReceiptLine("Diskon Produk", "-${Formatters.rupiah(itemDisc)}")
                                    }
                                    if (tierDisc > 0L) {
                                        ReceiptLine("Diskon ${tierName.ifBlank { "Member" }}", "-${Formatters.rupiah(tierDisc)}")
                                    }
                                    if (voucherDisc > 0L) {
                                        ReceiptLine("Voucher ($voucherCode)", "-${Formatters.rupiah(voucherDisc)}")
                                    }
                                    if (ptsDisc > 0L) {
                                        ReceiptLine("Tukar ${Formatters.number(ptsRedeemed)} Poin", "-${Formatters.rupiah(ptsDisc)}")
                                    }
                                }
                                if (splitMeta.serviceFee > 0L) {
                                    ReceiptLine(splitMeta.serviceLabel, "+${Formatters.rupiah(splitMeta.serviceFee)}")
                                }
                                if (splitMeta.taxAmount > 0L) {
                                    ReceiptLine("${splitMeta.taxLabel} (${Formatters.percent(splitMeta.taxPercent, 2)})", "+${Formatters.rupiah(splitMeta.taxAmount)}")
                                }
                                if (creditUsed > 0L) {
                                    ReceiptLine("Saldo Kredit", "-${Formatters.rupiah(creditUsed)}")
                                }
                            }
                            ReceiptLine("TOTAL", Formatters.rupiah(transaction.totalHarga), bold = true)
                            ReceiptLine("Bayar (${transaction.metodeBayar})", Formatters.rupiah(transaction.bayar))
                            ReceiptLine("Kembalian", Formatters.rupiah(transaction.kembalian))

                            if (splits.isNotEmpty()) {
                                Spacer(Modifier.height(8.dp))
                                DashedDivider()
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = "Bayar Terpisah (${Formatters.number(splits.size)} Orang)",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FontFamily.Monospace,
                                    color = PrimaryBlue,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Spacer(Modifier.height(4.dp))
                                splits.forEach { sp ->
                                    val title = if (sp.note.isNotBlank()) "${sp.payerName} (${sp.note})" else sp.payerName
                                    ReceiptLine("• $title [${sp.method}]", Formatters.rupiah(sp.amount))
                                    ReceiptLine(
                                        "  Bayar: ${Formatters.rupiah(sp.paid)}",
                                        "Kembali: ${Formatters.rupiah(sp.change)}"
                                    )
                                }
                            }
                        }

                        if (resolvedExtra.tampilInfoNonTunai &&
                            transaction.metodeBayar.contains("Non-Tunai", ignoreCase = true)
                        ) {
                            val activeBanks = paymentConfig.bankAccounts.filter { it.isActive }
                            if (activeBanks.isNotEmpty()) {
                                Spacer(Modifier.height(6.dp))
                                DashedDivider()
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = "Info Transfer Non-Tunai:",
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FontFamily.Monospace,
                                    color = SlateTextSecondary,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                activeBanks.forEach { bank ->
                                    Text(
                                        text = "• ${bank.bankName} ${bank.accountNumber} a.n. ${bank.accountHolder}",
                                        fontSize = 10.5.sp,
                                        fontFamily = FontFamily.Monospace,
                                        color = SlateTextPrimary,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                        }

                        if (resolvedExtra.tampilInfoLoyalty && (ptsEarned > 0 || tierName.isNotBlank())) {
                            Spacer(Modifier.height(6.dp))
                            Surface(
                                color = PrimaryBlueContainer.copy(alpha = 0.6f),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                val loyaltySummary = buildString {
                                    if (tierName.isNotBlank()) append("Member $tierName")
                                    if (ptsEarned > 0) {
                                        if (isNotEmpty()) append(" • ")
                                        append("+${Formatters.number(ptsEarned)} Poin Loyalty")
                                    }
                                }
                                Text(
                                    text = loyaltySummary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    fontFamily = FontFamily.Monospace,
                                    color = PrimaryBlue,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }

                        if (resolvedExtra.tampilQrTransaksi) {
                            val qrBmp = remember(transaction.idTransaksi) {
                                BarcodeGenerator.generateQrBitmap(transaction.idTransaksi, 160)
                            }
                            if (qrBmp != null) {
                                Spacer(Modifier.height(8.dp))
                                Image(
                                    bitmap = qrBmp.asImageBitmap(),
                                    contentDescription = "QR Kode Transaksi",
                                    modifier = Modifier.size(88.dp)
                                )
                                Text(
                                    text = transaction.idTransaksi.takeLast(14),
                                    fontSize = 9.5.sp,
                                    fontFamily = FontFamily.Monospace,
                                    color = SlateTextMuted,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }

                        Spacer(Modifier.height(10.dp))
                        DashedDivider()
                        Spacer(Modifier.height(10.dp))

                        if (settings.catatanStruk.isNotBlank()) {
                            Text(
                                text = settings.catatanStruk,
                                fontSize = 11.sp,
                                color = SlateTextSecondary,
                                textAlign = TextAlign.Center
                            )
                            Spacer(Modifier.height(4.dp))
                        }
                        if (resolvedExtra.tampilFooterPromo) {
                            Text(
                                text = RECEIPT_PROMO_FOOTER,
                                fontSize = 10.5.sp,
                                color = SlateTextMuted,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))

                Surface(
                    color = PureWhite,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, SlateBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Kirim Struk via WhatsApp",
                            style = MaterialTheme.typography.titleSmall,
                            color = SuccessGreen
                        )
                        OutlinedTextField(
                            value = waPhone,
                            onValueChange = { waPhone = it.filter { ch -> ch.isDigit() || ch == '+' } },
                            label = { Text("Nomor WA Pelanggan (Opsional)") },
                            placeholder = { Text("081234567890") },
                            leadingIcon = { Icon(Icons.Default.Phone, contentDescription = null) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("receipt_wa_phone_input"),
                            shape = RoundedCornerShape(10.dp)
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    WhatsAppManager.sendReceiptText(
                                        context = context,
                                        transaction = transaction,
                                        settings = settings,
                                        customerPhone = waPhone
                                    ).onSuccess { waStatusMsg = it }
                                        .onFailure { waStatusMsg = "Gagal: ${it.message}" }
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("receipt_send_wa_text_button"),
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = SuccessGreen)
                            ) {
                                Icon(Icons.Default.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("WA Teks", maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = {
                                    WhatsAppManager.sendReceiptImage(
                                        context = context,
                                        transaction = transaction,
                                        settings = settings,
                                        customerPhone = waPhone
                                    ).onSuccess { waStatusMsg = it }
                                        .onFailure { waStatusMsg = "Gagal: ${it.message}" }
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("receipt_send_wa_image_button"),
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.2.dp, SuccessGreen)
                            ) {
                                Icon(Icons.Default.Image, contentDescription = null, tint = SuccessGreen, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("WA Gambar", color = SuccessGreen, maxLines = 1)
                            }
                        }
                        waStatusMsg?.let { statusText ->
                            Text(
                                text = statusText,
                                style = MaterialTheme.typography.bodySmall,
                                color = SlateTextSecondary
                            )
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f).height(48.dp),
                        shape = RoundedCornerShape(12.dp)
                    ) { Text("Tutup") }
                    if (onPrintClick != null) {
                        Button(
                            onClick = {
                                val requiredPerms = EscPosPrinterManager.requiredBluetoothPermissions()
                                if (settings.printerTipe.equals("Bluetooth", ignoreCase = true) &&
                                    requiredPerms.isNotEmpty() &&
                                    !EscPosPrinterManager.hasBluetoothConnectPermission(context)
                                ) {
                                    printBtPermissionLauncher.launch(requiredPerms)
                                } else {
                                    onPrintClick()
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("print_receipt_button"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.Print, contentDescription = "Cetak Struk", modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Cetak Struk")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DashedDivider() {
    HorizontalDivider(color = SlateBorder, thickness = 1.dp)
}

@Composable
private fun ReceiptMetaLine(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            fontSize = 11.5.sp,
            lineHeight = 15.sp,
            fontFamily = FontFamily.Monospace,
            color = SlateTextPrimary,
            maxLines = 1,
            softWrap = false
        )
        Text(
            text = value,
            fontSize = 11.5.sp,
            lineHeight = 15.sp,
            fontFamily = FontFamily.Monospace,
            color = SlateTextPrimary,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun ReceiptLine(left: String, right: String, bold: Boolean = false) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = left,
            fontSize = if (bold) 13.sp else 11.5.sp,
            lineHeight = if (bold) 17.sp else 15.sp,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
            fontFamily = FontFamily.Monospace,
            color = SlateTextPrimary,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = right,
            fontSize = if (bold) 13.sp else 11.5.sp,
            lineHeight = if (bold) 17.sp else 15.sp,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
            fontFamily = FontFamily.Monospace,
            color = SlateTextPrimary,
            textAlign = TextAlign.End
        )
    }
}
