package com.example.ui.screens

import android.annotation.SuppressLint
import android.content.Intent
import android.util.Base64
import android.view.ViewGroup
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DesktopWindows
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.LocalPosExtrasStore
import com.example.ui.components.WebMenuHtmlBuilder
import com.example.ui.theme.PrimaryBlue
import com.example.ui.theme.PrimaryBlueContainer
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SlateBackground
import com.example.ui.theme.SlateBorder
import com.example.ui.theme.rememberResponsiveSpec
import com.example.ui.viewmodel.KasirViewModel
import java.io.File

/**
 * Preview interaktif Menu Web Pelanggan dengan tampilan simpel, berkelas, responsif, dan modern.
 * Menggunakan WebView yang dikunci aman (tanpa akses file/lokasi/penyimpanan/navigasi luar).
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun WebMenuPreviewScreen(
    viewModel: KasirViewModel,
    onEditProducts: () -> Unit = {}
) {
    val context = LocalContext.current
    val products by viewModel.products.collectAsStateWithLifecycle()
    val storeSettings by viewModel.storeSettings.collectAsStateWithLifecycle()
    val webConfig = remember(context) { LocalPosExtrasStore.getWebMenuConfig(context) }
    val paymentQrConfig = remember(context) { LocalPosExtrasStore.getPaymentQrConfig(context) }
    val responsiveSpec = rememberResponsiveSpec()

    var isWideMode by remember(responsiveSpec.isLandscape) { mutableStateOf(responsiveSpec.isLandscape) }

    val qrisPreviewDataUri = remember(paymentQrConfig.qrisImagePath) {
        val rawPath = paymentQrConfig.qrisImagePath.trim()
        if (rawPath.isBlank()) ""
        else runCatching {
            val file = File(rawPath)
            val appRoot = context.filesDir.canonicalPath
            val cacheRoot = context.cacheDir.canonicalPath
            val canonical = file.canonicalPath
            val insideApp = canonical.startsWith(appRoot) || canonical.startsWith(cacheRoot)
            if (insideApp && file.exists() && file.isFile && file.length() in 1L..1_500_000L) {
                val ext = file.extension.lowercase()
                val mime = when (ext) {
                    "png" -> "image/png"
                    "webp" -> "image/webp"
                    else -> "image/jpeg"
                }
                val encoded = Base64.encodeToString(file.readBytes(), Base64.NO_WRAP)
                "data:$mime;base64,$encoded"
            } else {
                ""
            }
        }.getOrDefault("")
    }

    val estimatedPrepMinutes = remember(context) {
        com.example.sync.OrderNotificationHelper.getOrderNotifSettings(context).estimatedPrepMinutes
    }
    val variantsByProduct = remember(context, products) {
        products.associate { prod ->
            prod.id to LocalPosExtrasStore.getProductVariants(context, prod.id)
        }
    }

    val previewHtml = remember(storeSettings, webConfig, paymentQrConfig, qrisPreviewDataUri, products, isWideMode, estimatedPrepMinutes, variantsByProduct) {
        WebMenuHtmlBuilder.buildPreviewHtml(
            storeSettings = storeSettings,
            webConfig = webConfig,
            products = products,
            isWidePreview = isWideMode,
            paymentQrConfig = paymentQrConfig,
            qrisPreviewDataUri = qrisPreviewDataUri,
            estimatedPrepMinutes = estimatedPrepMinutes,
            variantsByProduct = variantsByProduct
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(SlateBackground)
            .navigationBarsPadding()
    ) {
        Surface(color = PureWhite, shadowElevation = 1.dp) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChip(
                    selected = !isWideMode,
                    onClick = { isWideMode = false },
                    leadingIcon = {
                        Icon(Icons.Default.PhoneAndroid, contentDescription = null, modifier = Modifier.size(16.dp))
                    },
                    label = { Text("HP", maxLines = 1) },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("web_preview_mode_mobile"),
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = PrimaryBlueContainer,
                        selectedLabelColor = PrimaryBlue
                    )
                )
                FilterChip(
                    selected = isWideMode,
                    onClick = { isWideMode = true },
                    leadingIcon = {
                        Icon(Icons.Default.DesktopWindows, contentDescription = null, modifier = Modifier.size(16.dp))
                    },
                    label = { Text("Lebar", maxLines = 1) },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("web_preview_mode_wide"),
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = PrimaryBlueContainer,
                        selectedLabelColor = PrimaryBlue
                    )
                )
                Spacer(Modifier.width(4.dp))
                OutlinedButton(
                    onClick = onEditProducts,
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("web_preview_edit_products_btn")
                ) {
                    Icon(Icons.Default.EditNote, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Atur", maxLines = 1)
                }
                OutlinedButton(
                    onClick = {
                        runCatching {
                            val dir = File(context.cacheDir, "exports").apply { mkdirs() }
                            val htmlFile = File(dir, "menu_web_${System.currentTimeMillis()}.html")
                            htmlFile.writeText(previewHtml, Charsets.UTF_8)
                            val uri = FileProvider.getUriForFile(
                                context,
                                "${context.packageName}.fileprovider",
                                htmlFile
                            )
                            val share = Intent(Intent.ACTION_SEND).apply {
                                type = "text/html"
                                putExtra(Intent.EXTRA_STREAM, uri)
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            context.startActivity(
                                Intent.createChooser(share, "Bagikan File Menu Web (HTML)")
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        }.onFailure {
                            viewModel.emitMessage("Gagal membagikan file HTML menu web.")
                        }
                    },
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("web_preview_share_html_btn")
                ) {
                    Icon(Icons.Default.Share, contentDescription = "Bagikan HTML", modifier = Modifier.size(18.dp))
                }
            }
        }
        HorizontalDivider(color = SlateBorder)

        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = if (isWideMode) 6.dp else 8.dp, vertical = 8.dp),
            contentAlignment = Alignment.TopCenter
        ) {
            val containerModifier = if (isWideMode) {
                Modifier.fillMaxSize()
            } else {
                val targetWidth = minOf(maxWidth, 420.dp)
                Modifier
                    .width(targetWidth)
                    .fillMaxSize()
            }
            Surface(
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, SlateBorder),
                shadowElevation = 2.dp,
                color = PureWhite,
                modifier = containerModifier
            ) {
                AndroidView(
                    factory = { ctx ->
                        WebView(ctx).apply {
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                            settings.javaScriptEnabled = true // Diperlukan untuk filter, keranjang & simulasi alur QRIS preview lokal
                            settings.useWideViewPort = true
                            settings.loadWithOverviewMode = true
                            settings.layoutAlgorithm = WebSettings.LayoutAlgorithm.NORMAL
                            settings.allowFileAccess = false
                            settings.allowContentAccess = false
                            settings.domStorageEnabled = false
                            settings.databaseEnabled = false
                            settings.setGeolocationEnabled(false)
                            settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                            settings.builtInZoomControls = false
                            settings.displayZoomControls = false
                            settings.textZoom = 100
                            webViewClient = object : WebViewClient() {
                                override fun shouldOverrideUrlLoading(
                                    view: WebView?,
                                    request: WebResourceRequest?
                                ): Boolean {
                                    // Blokir seluruh navigasi keluar pada mode preview
                                    return true
                                }
                            }
                            loadDataWithBaseURL("about:blank", previewHtml, "text/html", "utf-8", null)
                            tag = previewHtml.hashCode()
                        }
                    },
                    update = { webView ->
                        val nextHash = previewHtml.hashCode()
                        if (webView.tag != nextHash) {
                            webView.tag = nextHash
                            webView.loadDataWithBaseURL("about:blank", previewHtml, "text/html", "utf-8", null)
                        }
                        webView.requestLayout()
                    },
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("web_menu_preview_webview")
                )
            }
        }
    }
}

