package com.example.ui.components

import com.example.util.Formatters
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AllInclusive
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Store
import androidx.compose.material.icons.filled.SupportAgent
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.domain.model.RollConnectionStatus
import com.example.domain.model.RollServerConfig
import com.example.domain.model.RollServerState
import com.example.ui.theme.DangerRed
import com.example.ui.theme.DangerRedContainer
import com.example.ui.theme.OnBrandWhite
import com.example.ui.theme.OnDangerRedContainer
import com.example.ui.theme.OnPrimaryBlueContainer
import com.example.ui.theme.OnSuccessGreenContainer
import com.example.ui.theme.OnWarningAmberContainer
import com.example.ui.theme.PrimaryBlue
import com.example.ui.theme.PrimaryBlueContainer
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SlateBackground
import com.example.ui.theme.SlateBorder
import com.example.ui.theme.SlateTextMuted
import com.example.ui.theme.SlateTextPrimary
import com.example.ui.theme.SlateTextSecondary
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.SuccessGreenContainer
import com.example.ui.theme.WarningAmber
import com.example.ui.theme.WarningAmberContainer

private val RollGoldLight = Color(0xFFFACC15)
private val RollGoldMid = Color(0xFFF59E0B)
private val RollGoldDark = Color(0xFFB45309)
private val RollInnerRing = Color(0xFFFEF08A)
private val RollNavyGlyph = Color(0xFF0F294A)

@Composable
fun RollBadgeLogo(
    size: Dp = 20.dp,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.size(size)) {
        val diameter = this.size.minDimension
        val radius = diameter / 2f
        val center = Offset(this.size.width / 2f, this.size.height / 2f)

        // Metallic gold gradient coin background
        drawCircle(
            brush = Brush.linearGradient(
                colors = listOf(RollGoldLight, RollGoldMid, RollGoldDark),
                start = Offset(0f, 0f),
                end = Offset(diameter, diameter)
            ),
            radius = radius,
            center = center
        )

        // Thin inner ring highlight
        drawCircle(
            color = RollInnerRing,
            radius = radius * 0.84f,
            center = center,
            style = Stroke(width = (diameter * 0.065f).coerceAtLeast(1f))
        )

        // Crisp geometric bold "R" glyph in #0F294A
        val strokeW = (diameter * 0.135f).coerceAtLeast(1.8f)
        val leftX = center.x - radius * 0.28f
        val topY = center.y - radius * 0.36f
        val bottomY = center.y + radius * 0.38f
        val midY = center.y + radius * 0.03f
        val rightEdge = center.x + radius * 0.28f

        val rPath = Path().apply {
            // Vertical stem
            moveTo(leftX, bottomY)
            lineTo(leftX, topY)
            // Top loop to right & back to middle
            lineTo(center.x + radius * 0.06f, topY)
            cubicTo(
                rightEdge + radius * 0.06f, topY,
                rightEdge + radius * 0.06f, midY,
                center.x + radius * 0.06f, midY
            )
            lineTo(leftX, midY)
            // Diagonal leg
            moveTo(center.x + radius * 0.03f, midY)
            lineTo(rightEdge, bottomY)
        }
        drawPath(
            path = rPath,
            color = RollNavyGlyph,
            style = Stroke(
                width = strokeW,
                cap = StrokeCap.Round,
                join = StrokeJoin.Round
            )
        )
    }
}

@Composable
fun RollOtpInfoLinkCard(
    modifier: Modifier = Modifier
) {
    val uriHandler = LocalUriHandler.current
    val context = LocalContext.current
    val promoAnnotated = remember {
        buildAnnotatedString {
            withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) {
                append("Kelola kasir makin cepat, laporan otomatis rapi, & tersedia paket Rol super hemat! ")
            }
            append("Lihat keunggulan lengkapnya:")
        }
    }
    Surface(
        color = PrimaryBlueContainer.copy(alpha = 0.55f),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, PrimaryBlue.copy(alpha = 0.45f)),
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(role = Role.Button) {
                runCatching {
                    uriHandler.openUri(RollServerConfig.ROLL_INFO_URL)
                }.onFailure {
                    runCatching {
                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(RollServerConfig.ROLL_INFO_URL)).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                        context.startActivity(intent)
                    }
                }
            }
            .testTag("otp_roll_info_link_card")
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Info,
                    contentDescription = "Informasi Rol di Kasir KU",
                    tint = PrimaryBlue,
                    modifier = Modifier.padding(top = 2.dp).size(18.dp)
                )
                Text(
                    text = promoAnnotated,
                    style = MaterialTheme.typography.bodySmall,
                    color = OnPrimaryBlueContainer
                )
            }
            Text(
                text = RollServerConfig.ROLL_INFO_URL,
                fontSize = 15.sp,
                fontWeight = FontWeight.ExtraBold,
                color = PrimaryBlue,
                textDecoration = TextDecoration.Underline,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 2.dp)
            )
        }
    }
}

@Composable
fun TopBarRollBalanceChip(
    rollState: RollServerState,
    isSyncing: Boolean,
    onSyncClick: () -> Unit,
    onOpenAuthModal: (initialTab: Int) -> Unit,
    onLogoutRoll: () -> Unit,
    onContactCustomerService: () -> Unit = {},
    onNotify: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var menuExpanded by remember { mutableStateOf(false) }
    @Suppress("DEPRECATION")
    val clipboard = LocalClipboardManager.current

    val connectionStatus = rollState.connectionStatus()
    val isExpiredOrDeleted = connectionStatus == RollConnectionStatus.ACCOUNT_EXPIRED_OR_DELETED
    val isLoggedIn = rollState.isLoggedIn()
    if (!isLoggedIn && !isExpiredOrDeleted) return
    val isUnlimited = isLoggedIn && rollState.isUnlimitedValid()
    val isMaintenance = isLoggedIn && rollState.maintenanceMode
    val remaining = rollState.getEffectiveRemainingRolls()
    val outboxCount = rollState.outbox.size
    val isLowRoll = isLoggedIn && !isUnlimited && remaining in 1..RollServerConfig.LOW_ROLL_WARNING_THRESHOLD

    val chipBg = when {
        isExpiredOrDeleted -> DangerRedContainer
        isMaintenance -> WarningAmberContainer
        isUnlimited -> SuccessGreenContainer
        remaining <= 0 -> DangerRedContainer
        isLowRoll -> WarningAmberContainer
        else -> SlateBackground
    }
    val chipBorder = when {
        isExpiredOrDeleted -> DangerRed.copy(alpha = 0.65f)
        isMaintenance -> WarningAmber.copy(alpha = 0.75f)
        isUnlimited -> SuccessGreen.copy(alpha = 0.55f)
        remaining <= 0 -> DangerRed.copy(alpha = 0.55f)
        isLowRoll -> WarningAmber.copy(alpha = 0.55f)
        else -> SlateBorder
    }
    val chipTextColor = when {
        isExpiredOrDeleted -> DangerRed
        isMaintenance -> OnWarningAmberContainer
        isUnlimited -> OnSuccessGreenContainer
        remaining <= 0 -> DangerRed
        isLowRoll -> OnWarningAmberContainer
        else -> SlateTextPrimary
    }

    val mainRolls = rollState.rollBalance.coerceAtLeast(0)
    val reserveRolls = rollState.reserveRollBalance.coerceAtLeast(0)
    val compactLabel = when {
        isExpiredOrDeleted -> stringResource(R.string.roll_chip_login_short)
        isUnlimited -> stringResource(R.string.roll_chip_unlimited_short)
        else -> "${Formatters.number(mainRolls)} + ${Formatters.number(reserveRolls)}"
    }

    Box(modifier = modifier) {
        Box(
            modifier = Modifier
                .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                .clip(RoundedCornerShape(14.dp))
                .clickable(role = Role.Button) { menuExpanded = true }
                .padding(vertical = 4.dp, horizontal = 2.dp)
                .testTag("topbar_roll_balance_chip"),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                color = chipBg,
                border = BorderStroke(1.dp, chipBorder),
                shape = RoundedCornerShape(12.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    RollBadgeLogo(size = 18.dp)
                    if (isMaintenance) {
                        Icon(
                            imageVector = Icons.Default.WarningAmber,
                            contentDescription = stringResource(R.string.roll_maintenance_banner, outboxCount),
                            tint = WarningAmber,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                    Text(
                        text = compactLabel,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = chipTextColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (outboxCount > 0) {
                        Surface(
                            color = WarningAmber,
                            shape = CircleShape
                        ) {
                            Text(
                                text = outboxCount.toString(),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = OnBrandWhite,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                            )
                        }
                    }
                    Icon(
                        imageVector = Icons.Default.KeyboardArrowDown,
                        contentDescription = stringResource(R.string.roll_dropdown_cd),
                        tint = chipTextColor,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }

        DropdownMenu(
            expanded = menuExpanded,
            onDismissRequest = { menuExpanded = false },
            containerColor = PureWhite,
            modifier = Modifier
                .widthIn(min = 276.dp, max = 330.dp)
                .testTag("roll_balance_dropdown")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        RollBadgeLogo(size = 28.dp)
                        Column {
                            Text(
                                text = stringResource(R.string.roll_title),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = SlateTextPrimary
                            )
                            Text(
                                text = when (connectionStatus) {
                                    RollConnectionStatus.ACCOUNT_EXPIRED_OR_DELETED -> "Sesi / Akun Berakhir"
                                    RollConnectionStatus.MAINTENANCE -> "Mode Maintenance"
                                    RollConnectionStatus.CONNECTED,
                                    RollConnectionStatus.DISCONNECTED -> "Akun Aktif"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = when (connectionStatus) {
                                    RollConnectionStatus.ACCOUNT_EXPIRED_OR_DELETED -> DangerRed
                                    RollConnectionStatus.MAINTENANCE -> WarningAmber
                                    RollConnectionStatus.CONNECTED,
                                    RollConnectionStatus.DISCONNECTED -> SuccessGreen
                                }
                            )
                        }
                    }
                    if (isLoggedIn) {
                        Icon(
                            imageVector = Icons.Default.VerifiedUser,
                            contentDescription = "Terhubung",
                            tint = SuccessGreen,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                HorizontalDivider(color = SlateBorder)

                if (isLoggedIn) {
                    // Store name & code + copy
                    Surface(
                        color = SlateBackground,
                        border = BorderStroke(1.dp, SlateBorder),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = rollState.storeName?.takeIf { it.isNotBlank() } ?: "Toko Terhubung",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = SlateTextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "Kode Toko: ${rollState.storeCode.orEmpty().ifBlank { "-" }}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SlateTextSecondary
                                )
                            }
                            if (!rollState.storeCode.isNullOrBlank()) {
                                IconButton(
                                    onClick = {
                                        clipboard.setText(AnnotatedString(rollState.storeCode))
                                        onNotify("Kode toko ${rollState.storeCode} disalin.")
                                    },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("roll_copy_store_code_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.ContentCopy,
                                        contentDescription = "Salin Kode Toko",
                                        tint = PrimaryBlue,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }

                    if (isUnlimited) {
                        Surface(
                            color = SuccessGreenContainer,
                            border = BorderStroke(1.dp, SuccessGreen.copy(alpha = 0.5f)),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.AllInclusive,
                                    contentDescription = null,
                                    tint = SuccessGreen,
                                    modifier = Modifier.size(20.dp)
                                )
                                Column {
                                    Text(
                                        text = stringResource(R.string.roll_unlimited_active),
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = OnSuccessGreenContainer
                                    )
                                    val untilLabel = rollState.unlimitedUntilWib
                                        ?.takeIf { it.isNotBlank() }
                                        ?: rollState.unlimitedUntil.orEmpty()
                                    if (untilLabel.isNotBlank()) {
                                        Text(
                                            text = "Berlaku s/d $untilLabel",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = OnSuccessGreenContainer
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Dual Wallet summary (centered Rol & Reserve Rol counts)
                    Surface(
                        color = SlateBackground,
                        border = BorderStroke(1.dp, SlateBorder),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceEvenly,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(
                                        text = "Rol Utama",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = SlateTextSecondary,
                                        textAlign = TextAlign.Center
                                    )
                                    Text(
                                        text = Formatters.number(rollState.rollBalance),
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = PrimaryBlue,
                                        textAlign = TextAlign.Center
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .width(1.dp)
                                        .height(34.dp)
                                        .background(SlateBorder)
                                )
                                Column(
                                    modifier = Modifier.weight(1f),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(
                                        text = "Rol Cadangan",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = SlateTextSecondary,
                                        textAlign = TextAlign.Center
                                    )
                                    Text(
                                        text = Formatters.number(rollState.reserveRollBalance),
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = SlateTextPrimary,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                            if (!rollState.reserveResetWib.isNullOrBlank()) {
                                Text(
                                    text = "Reset cadangan: ${rollState.reserveResetWib}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SlateTextMuted,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                            HorizontalDivider(color = SlateBorder)
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = "Sisa Tersedia",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = SlateTextSecondary,
                                    textAlign = TextAlign.Center
                                )
                                Text(
                                    text = if (isUnlimited) "UNLIMITED" else "${Formatters.number(remaining)} Rol",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = if (isUnlimited) SuccessGreen else if (remaining > 0) PrimaryBlue else DangerRed,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }

                    if (isMaintenance) {
                        Surface(
                            color = WarningAmberContainer,
                            border = BorderStroke(1.dp, WarningAmber.copy(alpha = 0.6f)),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("roll_maintenance_badge")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.WarningAmber,
                                    contentDescription = null,
                                    tint = WarningAmber,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = stringResource(R.string.roll_maintenance_banner, outboxCount),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = OnWarningAmberContainer
                                )
                            }
                        }
                    } else if (outboxCount > 0) {
                        Surface(
                            color = WarningAmberContainer,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.CloudOff,
                                    contentDescription = null,
                                    tint = WarningAmber,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "${Formatters.number(outboxCount)} transaksi di antrean offline",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = OnWarningAmberContainer
                                )
                            }
                        }
                    }

                    if (isLowRoll || remaining <= 0) {
                        Surface(
                            color = WarningAmberContainer,
                            border = BorderStroke(1.dp, WarningAmber.copy(alpha = 0.65f)),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("roll_low_balance_dropdown_warning")
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = RollServerConfig.LOW_ROLL_WARNING_MESSAGE,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = OnWarningAmberContainer
                                )
                                CustomerServiceGradientButton(
                                    text = stringResource(R.string.roll_action_contact_cs),
                                    onClick = {
                                        menuExpanded = false
                                        onContactCustomerService()
                                    },
                                    cornerRadius = 10.dp,
                                    compact = true,
                                    modifier = Modifier.testTag("roll_dropdown_contact_cs_button")
                                )
                            }
                        }
                    }

                    OutlinedButton(
                        onClick = {
                            onSyncClick()
                        },
                        enabled = !isSyncing,
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("roll_sync_saldo_button")
                    ) {
                        if (isSyncing) {
                            CircularProgressIndicator(
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(16.dp),
                                color = PrimaryBlue
                            )
                        } else {
                            Icon(Icons.Default.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.roll_action_sync_balance), fontWeight = FontWeight.SemiBold)
                    }

                    TextButton(
                        onClick = {
                            menuExpanded = false
                            onLogoutRoll()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("roll_logout_store_button")
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.Logout,
                            contentDescription = null,
                            tint = DangerRed,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.roll_action_logout), color = DangerRed, fontWeight = FontWeight.SemiBold)
                    }
                } else {
                    if (!rollState.authRequiredReason.isNullOrBlank()) {
                        Surface(
                            color = DangerRedContainer,
                            border = BorderStroke(1.dp, DangerRed.copy(alpha = 0.45f)),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("roll_auth_required_banner")
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.WarningAmber,
                                    contentDescription = null,
                                    tint = DangerRed,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = rollState.authRequiredReason,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = OnDangerRedContainer
                                )
                            }
                        }
                    }

                    Button(
                        onClick = {
                            menuExpanded = false
                            onOpenAuthModal(0)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("roll_relogin_button")
                    ) {
                        Text("Login Ulang", fontWeight = FontWeight.Bold)
                    }

                    OutlinedButton(
                        onClick = {
                            menuExpanded = false
                            onOpenAuthModal(1)
                        },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("roll_register_new_account_button")
                    ) {
                        Text("Daftar Akun Baru", fontWeight = FontWeight.SemiBold)
                    }

                    CustomerServiceGradientButton(
                        text = stringResource(R.string.roll_action_contact_cs),
                        onClick = {
                            menuExpanded = false
                            onContactCustomerService()
                        },
                        cornerRadius = 10.dp,
                        compact = true,
                        modifier = Modifier.testTag("roll_expired_contact_cs_button")
                    )
                }
            }
        }
    }
}

@Composable
fun RollMaintenanceHeaderBadge(
    rollState: RollServerState,
    modifier: Modifier = Modifier
) {
    if (!rollState.isLoggedIn() || !rollState.maintenanceMode) return
    val isUnlimited = rollState.isUnlimitedValid()
    val remaining = rollState.getEffectiveRemainingRolls()
    val balanceLabel = if (isUnlimited) "UNLIMITED" else "${Formatters.number(remaining)} Rol"

    Surface(
        color = WarningAmberContainer,
        border = BorderStroke(1.dp, WarningAmber.copy(alpha = 0.5f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("roll_maintenance_header_badge")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = Icons.Default.WarningAmber,
                    contentDescription = null,
                    tint = WarningAmber,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = stringResource(R.string.roll_maintenance_banner, rollState.outbox.size),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = OnWarningAmberContainer,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(8.dp))
            Text(
                text = "Sisa: $balanceLabel",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.ExtraBold,
                color = OnWarningAmberContainer,
                maxLines = 1
            )
        }
    }
}

@Composable
fun FrozenHeaderStoreAndRollStrip(
    rollState: RollServerState,
    modifier: Modifier = Modifier
) {
    val isLoggedIn = rollState.isLoggedIn()
    val storeCode = rollState.storeCode?.trim().orEmpty()
    if (!isLoggedIn && storeCode.isEmpty()) return

    val isUnlimited = isLoggedIn && rollState.isUnlimitedValid()
    val mainRolls = rollState.rollBalance.coerceAtLeast(0)
    val reserveRolls = rollState.reserveRollBalance.coerceAtLeast(0)
    val totalRemaining = rollState.getEffectiveRemainingRolls()
    val isLowMainOrTotal = isLoggedIn && !isUnlimited && totalRemaining <= RollServerConfig.LOW_ROLL_WARNING_THRESHOLD

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("frozen_header_store_roll_strip")
    ) {
        HorizontalDivider(color = SlateBorder.copy(alpha = 0.55f))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(SlateBackground.copy(alpha = 0.72f))
                .padding(horizontal = 12.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                modifier = Modifier
                    .weight(1f, fill = false)
                    .padding(end = 8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Store,
                    contentDescription = null,
                    tint = PrimaryBlue,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = if (storeCode.isNotEmpty()) "Kode Toko: $storeCode" else "Kode Toko: -",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = SlateTextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("header_store_code_text")
                )
            }

            if (isLoggedIn) {
                if (isUnlimited) {
                    Surface(
                        color = SuccessGreenContainer,
                        border = BorderStroke(1.dp, SuccessGreen.copy(alpha = 0.45f)),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = "Rol: UNLIMITED",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = OnSuccessGreenContainer,
                            maxLines = 1,
                            modifier = Modifier
                                .padding(horizontal = 8.dp, vertical = 2.dp)
                                .testTag("header_roll_unlimited_text")
                        )
                    }
                } else {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Surface(
                            color = if (mainRolls <= 0) DangerRedContainer else PrimaryBlueContainer.copy(alpha = 0.65f),
                            border = BorderStroke(
                                1.dp,
                                if (mainRolls <= 0) DangerRed.copy(alpha = 0.45f) else PrimaryBlue.copy(alpha = 0.35f)
                            ),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = "Rol: ${Formatters.number(mainRolls)}",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (mainRolls <= 0) DangerRed else OnPrimaryBlueContainer,
                                maxLines = 1,
                                modifier = Modifier
                                    .padding(horizontal = 7.dp, vertical = 2.dp)
                                    .testTag("header_main_roll_badge")
                            )
                        }
                        Text(
                            text = "+",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = SlateTextSecondary
                        )
                        Surface(
                            color = if (isLowMainOrTotal) WarningAmberContainer else PureWhite,
                            border = BorderStroke(
                                1.dp,
                                if (isLowMainOrTotal) WarningAmber.copy(alpha = 0.55f) else SlateBorder
                            ),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = "Cadangan: ${Formatters.number(reserveRolls)}",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (isLowMainOrTotal) OnWarningAmberContainer else SlateTextPrimary,
                                maxLines = 1,
                                modifier = Modifier
                                    .padding(horizontal = 7.dp, vertical = 2.dp)
                                    .testTag("header_reserve_roll_badge")
                            )
                        }
                    }
                }
            }
        }
    }
}
