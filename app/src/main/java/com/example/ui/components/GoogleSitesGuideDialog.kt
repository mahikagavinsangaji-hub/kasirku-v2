package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Language
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.SessionPreferences
import com.example.ui.theme.OnBrandWhite
import com.example.ui.theme.PrimaryBlue
import com.example.ui.theme.SlateBackground
import com.example.ui.theme.SlateBorder
import com.example.ui.theme.SlateTextPrimary
import com.example.ui.theme.SlateTextSecondary

fun buildGoogleSitesEmbedHtml(webAppUrl: String): String {
    val trimmed = webAppUrl.trim()
    val cleanUrl = trimmed
        .takeIf { SessionPreferences.isValidPublicWebUrl(it) }
        ?: SessionPreferences.DEFAULT_WEB_APP_URL
            .let { if (it.startsWith("http://") || it.startsWith("https://")) it else "https://$it" }
    return """
        <div style="width:100%;max-width:100%;height:88vh;min-height:680px;border-radius:14px;overflow:hidden;border:1px solid #E2E8F0;background:#F8FAFC;">
          <iframe
            src="$cleanUrl"
            style="width:100%;height:100%;border:0;"
            allow="camera; clipboard-read; clipboard-write"
            allowfullscreen
            loading="lazy"
            title="Kasir KU Web POS">
          </iframe>
        </div>
    """.trimIndent()
}

@Composable
fun GoogleSitesEmbedGuideDialog(
    embedHtml: String,
    onCopyHtml: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Default.Language, contentDescription = null, tint = PrimaryBlue) },
        title = {
            Text(
                text = "Panduan Lengkap Embed Google Sites",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Ikuti langkah berikut agar tampilan Web Kasir KU tampil penuh dan responsif di Google Sites:",
                    style = MaterialTheme.typography.bodySmall,
                    color = SlateTextSecondary
                )
                GoogleSitesStepRow(
                    step = "1",
                    title = "Buka Editor Google Sites",
                    detail = "Masuk ke sites.google.com lalu buka halaman situs Anda."
                )
                GoogleSitesStepRow(
                    step = "2",
                    title = "Pilih Menu Sisipkan -> Sematkan (Embed)",
                    detail = "Di panel kanan pilih 'Sisipkan' (Insert), klik 'Sematkan' (Embed), lalu pilih tab 'Sematkan Kode' (Embed Code)."
                )
                GoogleSitesStepRow(
                    step = "3",
                    title = "Tempel Kode HTML Responsif",
                    detail = "Klik 'Salin Kode HTML' di aplikasi ini, lalu tempel kode <iframe> ke kotak Google Sites."
                )
                GoogleSitesStepRow(
                    step = "4",
                    title = "Tarik Lebar & Tinggi Frame",
                    detail = "Klik 'Berikutnya' -> 'Sisipkan', lalu tarik sudut frame hingga selebar halaman agar menu POS & tombol nyaman dipakai."
                )
                GoogleSitesStepRow(
                    step = "5",
                    title = "Publikasikan & Uji",
                    detail = "Klik tombol 'Publikasikan' (Publish) di kanan atas Google Sites dan buka link situs untuk mulai bertransaksi."
                )
                HorizontalDivider(color = SlateBorder)
                Text(
                    text = "Pratinjau Kode HTML:",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = PrimaryBlue
                )
                Surface(
                    color = SlateBackground,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, SlateBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = embedHtml,
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                        color = SlateTextPrimary,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onCopyHtml,
                colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue),
                modifier = Modifier.testTag("google_sites_guide_copy_button")
            ) {
                Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Salin Kode HTML")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Tutup")
            }
        }
    )
}

@Composable
private fun GoogleSitesStepRow(step: String, title: String, detail: String) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.Top,
        modifier = Modifier.fillMaxWidth()
    ) {
        Surface(
            color = PrimaryBlue,
            shape = CircleShape,
            modifier = Modifier.size(22.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = step,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = OnBrandWhite
                )
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = SlateTextPrimary
            )
            Text(
                text = detail,
                style = MaterialTheme.typography.bodySmall,
                color = SlateTextSecondary
            )
        }
    }
}
