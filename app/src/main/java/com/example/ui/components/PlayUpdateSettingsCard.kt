package com.example.ui.components

import android.app.Activity
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.BuildConfig
import com.example.R
import com.example.sync.QueueV2SyncManager
import com.example.ui.theme.PrimaryBlue
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SlateBorder
import com.example.ui.theme.SlateTextMuted
import com.example.ui.theme.SlateTextPrimary
import com.example.ui.theme.SlateTextSecondary
import com.example.util.PlayInAppUpdateHelper

/**
 * Kartu pembaruan aplikasi resmi melalui Google Play In-App Update.
 * Tidak mengunduh atau memasang APK dari luar Play Store.
 */
@Composable
fun PlayUpdateSettingsCard(
    onStatusMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val releaseInfo by QueueV2SyncManager.releaseInfo.collectAsStateWithLifecycle()
    var lastCheckText by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        QueueV2SyncManager.refreshReleaseInfo(context)
    }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = PureWhite),
        border = BorderStroke(1.dp, SlateBorder),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("settings_play_update_card")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.SystemUpdate, contentDescription = null, tint = PrimaryBlue)
                Spacer(Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.settings_update_card_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = SlateTextPrimary
                )
            }
            Text(
                text = "Versi terpasang: v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})",
                style = MaterialTheme.typography.bodySmall,
                color = SlateTextSecondary
            )
            releaseInfo?.let { rel ->
                Text(
                    text = "Versi terbaru server: v${rel.latestVersionName} (Build ${rel.latestVersionCode})",
                    style = MaterialTheme.typography.bodySmall,
                    color = PrimaryBlue
                )
                if (rel.changelogMd.isNotBlank()) {
                    Text(
                        text = rel.changelogMd,
                        style = MaterialTheme.typography.bodySmall,
                        color = SlateTextMuted
                    )
                }
            }
            if (lastCheckText.isNotBlank()) {
                Text(
                    text = lastCheckText,
                    style = MaterialTheme.typography.labelSmall,
                    color = SlateTextMuted
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = {
                        val activity = context as? Activity
                        if (activity != null) {
                            PlayInAppUpdateHelper.checkAndStartUpdate(
                                activity = activity,
                                currentVersionCode = BuildConfig.VERSION_CODE,
                                releaseInfo = releaseInfo
                            ) { msg ->
                                lastCheckText = msg
                                onStatusMessage(msg)
                            }
                        } else {
                            PlayInAppUpdateHelper.openPlayStoreListing(context)
                        }
                    },
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("settings_check_play_update_btn")
                ) {
                    Text(stringResource(R.string.settings_update_check_btn), maxLines = 1)
                }
                OutlinedButton(
                    onClick = {
                        val url = releaseInfo?.playStoreUrl
                            ?: com.example.data.remote.AppReleaseInfo.DEFAULT_PLAY_STORE_URL
                        PlayInAppUpdateHelper.openPlayStoreListing(context, url)
                    },
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("settings_open_play_store_btn")
                ) {
                    Text("Play Store", maxLines = 1)
                }
            }
        }
    }
}

@Composable
fun PlayUpdatePromptDialog(
    currentVersionName: String,
    currentVersionCode: Int,
    latestVersionName: String,
    latestVersionCode: Int,
    changelog: String,
    isForceUpdate: Boolean,
    onUpdateNow: () -> Unit,
    onDismiss: () -> Unit
) {
    androidx.compose.material3.AlertDialog(
        onDismissRequest = {
            if (!isForceUpdate) onDismiss()
        },
        icon = {
            Icon(
                imageVector = Icons.Default.SystemUpdate,
                contentDescription = "Pembaruan Aplikasi Tersedia",
                tint = PrimaryBlue
            )
        },
        title = {
            Text(
                text = if (isForceUpdate) "Pembaruan Wajib Tersedia" else "Update Aplikasi Tersedia",
                style = MaterialTheme.typography.titleMedium,
                color = SlateTextPrimary
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Versi baru Kasir KU tersedia di Google Play Store. Silakan perbarui aplikasi untuk mendapatkan fitur terbaru dan peningkatan stabilitas.",
                    style = MaterialTheme.typography.bodySmall,
                    color = SlateTextSecondary
                )
                androidx.compose.material3.Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "Versi terpasang: v$currentVersionName (Build $currentVersionCode)",
                            style = MaterialTheme.typography.labelSmall,
                            color = SlateTextMuted
                        )
                        Text(
                            text = if (latestVersionName.isNotBlank()) {
                                "Versi terbaru: v$latestVersionName (Build $latestVersionCode)"
                            } else {
                                "Build terbaru: $latestVersionCode"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = PrimaryBlue
                        )
                    }
                }
                if (changelog.isNotBlank()) {
                    Text(
                        text = changelog.trim(),
                        style = MaterialTheme.typography.bodySmall,
                        color = SlateTextPrimary
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onUpdateNow,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("play_update_dialog_confirm_btn")
            ) {
                Text("Perbarui di Play Store")
            }
        },
        dismissButton = {
            if (!isForceUpdate) {
                androidx.compose.material3.TextButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("play_update_dialog_later_btn")
                ) {
                    Text("Nanti")
                }
            }
        },
        modifier = Modifier.testTag("play_update_prompt_dialog")
    )
}

