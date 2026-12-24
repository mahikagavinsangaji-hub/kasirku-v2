package com.example.ui.components

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.TableView
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.theme.OnBrandWhite
import com.example.ui.theme.PrimaryBlue
import com.example.ui.theme.SlateBorder
import com.example.ui.theme.SlateTextMuted
import com.example.ui.theme.SuccessGreen
import com.example.ui.viewmodel.KasirViewModel
import com.example.util.ExcelManager
import com.example.util.PdfExporter
import com.example.util.ReportExcelType

private const val XLSX_MIME = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
private const val CSV_MIME = "text/csv"

private val REPORT_IMPORT_MIMES = arrayOf(
    XLSX_MIME,
    "application/vnd.ms-excel",
    CSV_MIME,
    "text/comma-separated-values",
    "*/*"
)

@Composable
fun ReportExcelActionBar(
    reportType: ReportExcelType,
    viewModel: KasirViewModel,
    onBuildExportRows: () -> List<List<String>>,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val tagKey = reportType.name.lowercase()
    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.importReportFromUri(reportType, uri)
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .testTag("report_action_single_row_$tagKey"),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedButton(
                onClick = {
                    val file = ExcelManager.createReportTemplateXlsx(context, reportType)
                    PdfExporter.shareOrOpenFile(
                        context = context,
                        file = file,
                        mimeType = XLSX_MIME,
                        title = "Template ${reportType.title} (.xlsx)"
                    )
                },
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, SlateBorder),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("report_template_$tagKey")
            ) {
                Icon(Icons.Default.Download, contentDescription = "Unduh Template", modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(4.dp))
                Text(
                    text = "Template",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Button(
                onClick = {
                    val rows = onBuildExportRows()
                    val file = ExcelManager.exportReportRowsXlsx(context, reportType, rows)
                    PdfExporter.shareOrOpenFile(
                        context = context,
                        file = file,
                        mimeType = XLSX_MIME,
                        title = "Ekspor ${reportType.title} (.xlsx)"
                    )
                },
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(containerColor = SuccessGreen, contentColor = OnBrandWhite),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("report_export_$tagKey")
            ) {
                Icon(Icons.Default.TableView, contentDescription = "Ekspor Excel XLSX", modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(4.dp))
                Text(
                    text = "Ekspor XLSX",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }

            OutlinedButton(
                onClick = {
                    val rows = onBuildExportRows()
                    val file = ExcelManager.exportReportRowsCsv(context, reportType, rows)
                    PdfExporter.shareOrOpenFile(
                        context = context,
                        file = file,
                        mimeType = CSV_MIME,
                        title = "Ekspor ${reportType.title} (.csv)"
                    )
                },
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, SuccessGreen.copy(alpha = 0.55f)),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("report_export_csv_$tagKey")
            ) {
                Icon(Icons.Default.Description, contentDescription = "Ekspor CSV", tint = SuccessGreen, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(4.dp))
                Text(
                    text = "CSV",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = SuccessGreen,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }

            OutlinedButton(
                onClick = { importLauncher.launch(REPORT_IMPORT_MIMES) },
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, PrimaryBlue.copy(alpha = 0.5f)),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("report_import_$tagKey")
            ) {
                Icon(Icons.Default.UploadFile, contentDescription = "Impor Excel atau CSV", tint = PrimaryBlue, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(4.dp))
                Text(
                    text = "Impor",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = PrimaryBlue,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Text(
            text = "Format Ekonom Pro (.xlsx & .csv) — geser ke samping jika layar sempit.",
            style = MaterialTheme.typography.labelSmall,
            color = SlateTextMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
