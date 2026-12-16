package com.example.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.remote.StartupDestination
import com.example.ui.theme.InfoTeal
import com.example.ui.theme.PrimaryBlue
import com.example.ui.theme.PrimaryBlueContainer
import com.example.ui.theme.PrimaryBlueDark
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SlateBackground
import com.example.ui.theme.SlateBorder
import com.example.ui.theme.SlateTextMuted
import com.example.ui.theme.SlateTextPrimary
import com.example.ui.theme.SlateTextSecondary
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun SplashScreen(
    onResolveDestination: suspend () -> StartupDestination,
    onNavigateToLogin: () -> Unit,
    onNavigateToOwnerMain: () -> Unit,
    onNavigateToKasirMain: () -> Unit
) {
    val logoScale = remember { Animatable(0.72f) }
    val logoAlpha = remember { Animatable(0f) }
    val titleAlpha = remember { Animatable(0f) }
    val titleOffsetY = remember { Animatable(18f) }
    val loaderAlpha = remember { Animatable(0f) }
    val latestResolver by rememberUpdatedState(onResolveDestination)

    val infiniteTransition = rememberInfiniteTransition(label = "splash_ambient")
    val haloRotation by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 11000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "halo_rotation"
    )
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 0.96f,
        targetValue = 1.06f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_scale"
    )
    val sheenProgress by infiniteTransition.animateFloat(
        initialValue = -0.5f,
        targetValue = 1.6f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "sheen_sweep"
    )
    val trackProgress by infiniteTransition.animateFloat(
        initialValue = -0.35f,
        targetValue = 1.15f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1350, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "loader_track"
    )

    LaunchedEffect(Unit) {
        launch {
            logoAlpha.animateTo(1f, animationSpec = tween(420, easing = FastOutSlowInEasing))
        }
        launch {
            logoScale.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMediumLow
                )
            )
        }
        delay(180)
        launch {
            titleAlpha.animateTo(1f, animationSpec = tween(420, easing = FastOutSlowInEasing))
        }
        launch {
            titleOffsetY.animateTo(0f, animationSpec = tween(460, easing = FastOutSlowInEasing))
        }
        delay(140)
        launch {
            loaderAlpha.animateTo(1f, animationSpec = tween(360))
        }
        delay(980)
        when (latestResolver()) {
            StartupDestination.LOGIN -> onNavigateToLogin()
            StartupDestination.OWNER_MAIN -> onNavigateToOwnerMain()
            StartupDestination.KASIR_MAIN -> onNavigateToKasirMain()
            else -> onNavigateToLogin()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        PureWhite,
                        SlateBackground,
                        PrimaryBlueContainer.copy(alpha = 0.34f)
                    )
                )
            )
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Ambient radial background glows
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        PrimaryBlue.copy(alpha = 0.11f),
                        Color.Transparent
                    ),
                    center = Offset(size.width * 0.82f, size.height * 0.18f),
                    radius = size.minDimension * 0.55f
                ),
                center = Offset(size.width * 0.82f, size.height * 0.18f),
                radius = size.minDimension * 0.55f
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        InfoTeal.copy(alpha = 0.08f),
                        Color.Transparent
                    ),
                    center = Offset(size.width * 0.16f, size.height * 0.82f),
                    radius = size.minDimension * 0.50f
                ),
                center = Offset(size.width * 0.16f, size.height * 0.82f),
                radius = size.minDimension * 0.50f
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 28.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Spacer(modifier = Modifier.weight(1f))

            // Animated orbital halo + floating squircle emblem
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(204.dp)
                    .scale(logoScale.value)
                    .alpha(logoAlpha.value)
            ) {
                Canvas(
                    modifier = Modifier
                        .size(196.dp)
                        .scale(pulseScale)
                ) {
                    val outerRadius = size.minDimension / 2f - 4.dp.toPx()
                    val innerRadius = outerRadius - 12.dp.toPx()

                    rotate(degrees = haloRotation) {
                        drawCircle(
                            brush = Brush.sweepGradient(
                                colors = listOf(
                                    PrimaryBlue.copy(alpha = 0.45f),
                                    InfoTeal.copy(alpha = 0.25f),
                                    Color.Transparent,
                                    PrimaryBlueDark.copy(alpha = 0.35f)
                                )
                            ),
                            radius = outerRadius,
                            style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
                        )
                    }
                    rotate(degrees = -haloRotation * 0.65f) {
                        drawCircle(
                            color = PrimaryBlue.copy(alpha = 0.18f),
                            radius = innerRadius,
                            style = Stroke(
                                width = 1.4.dp.toPx(),
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 12f), 0f)
                            )
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(32.dp),
                    color = PureWhite,
                    border = BorderStroke(1.5.dp, SlateBorder.copy(alpha = 0.9f)),
                    shadowElevation = 14.dp,
                    modifier = Modifier
                        .size(136.dp)
                        .testTag("splash_logo_card")
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        Image(
                            painter = painterResource(id = R.drawable.ic_launcher_logo),
                            contentDescription = "Logo Kasir KU",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(8.dp)
                                .clip(RoundedCornerShape(24.dp))
                                .testTag("splash_logo_image")
                        )

                        // Subtle glass sheen sweep
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val startX = size.width * sheenProgress
                            drawRect(
                                brush = Brush.linearGradient(
                                    colors = listOf(
                                        Color.Transparent,
                                        PureWhite.copy(alpha = 0.34f),
                                        Color.Transparent
                                    ),
                                    start = Offset(startX - size.width * 0.45f, 0f),
                                    end = Offset(startX, size.height)
                                )
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(26.dp))

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .offset(y = titleOffsetY.value.dp)
                    .alpha(titleAlpha.value)
            ) {
                Text(
                    text = "Kasir KU",
                    style = MaterialTheme.typography.displaySmall,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = (-0.5).sp,
                    color = SlateTextPrimary
                )
                Spacer(modifier = Modifier.height(8.dp))
                Surface(
                    color = PrimaryBlueContainer.copy(alpha = 0.72f),
                    shape = CircleShape,
                    border = BorderStroke(1.dp, PrimaryBlue.copy(alpha = 0.18f))
                ) {
                    Text(
                        text = "Point of Sale Modern untuk UMKM",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = PrimaryBlueDark,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.weight(1f))

            // Classy animated pill progress bar
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .alpha(loaderAlpha.value)
                    .padding(bottom = 12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .width(184.dp)
                        .height(5.dp)
                        .clip(CircleShape)
                        .background(SlateBorder.copy(alpha = 0.75f))
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val indicatorWidth = size.width * 0.42f
                        val startX = trackProgress * size.width
                        drawRect(
                            brush = Brush.horizontalGradient(
                                colors = listOf(
                                    PrimaryBlue.copy(alpha = 0.15f),
                                    PrimaryBlue,
                                    InfoTeal,
                                    PrimaryBlue.copy(alpha = 0.15f)
                                ),
                                startX = startX,
                                endX = startX + indicatorWidth
                            ),
                            topLeft = Offset(startX, 0f),
                            size = androidx.compose.ui.geometry.Size(indicatorWidth, size.height)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "Menyiapkan ruang kerja toko...",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    color = SlateTextSecondary
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "Sinkronisasi aman • Siap Online & Offline",
                    style = MaterialTheme.typography.labelSmall,
                    color = SlateTextMuted
                )
            }
        }
    }
}
