package com.example.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

enum class KasirWindowClass {
    COMPACT_SMALL,
    COMPACT,
    MEDIUM,
    EXPANDED
}

@Immutable
data class KasirResponsiveSpec(
    val windowClass: KasirWindowClass = KasirWindowClass.COMPACT,
    val horizontalPadding: Dp = 16.dp,
    val cardSpacing: Dp = 10.dp,
    val posGridColumns: Int = 2,
    val contentMaxWidth: Dp = 640.dp,
    val typeScale: Float = 1.0f,
    val isLandscape: Boolean = false,
    val windowWidthDp: Dp = 400.dp,
    val windowHeightDp: Dp = 800.dp
) {
    val isTabletOrWide: Boolean
        get() = windowClass == KasirWindowClass.MEDIUM || windowClass == KasirWindowClass.EXPANDED

    val isSmallPhone: Boolean
        get() = windowClass == KasirWindowClass.COMPACT_SMALL

    val useTwoPanePos: Boolean
        get() = isLandscape && windowWidthDp >= 560.dp
}

val LocalResponsiveSpec = staticCompositionLocalOf { KasirResponsiveSpec() }

fun resolveKasirResponsiveSpec(
    maxWidth: Dp,
    maxHeight: Dp = 800.dp
): KasirResponsiveSpec {
    val landscape = maxWidth > maxHeight && maxWidth >= 520.dp
    return when {
        maxWidth < 360.dp -> KasirResponsiveSpec(
            windowClass = KasirWindowClass.COMPACT_SMALL,
            horizontalPadding = 12.dp,
            cardSpacing = 8.dp,
            posGridColumns = 2,
            contentMaxWidth = 600.dp,
            typeScale = 0.94f,
            isLandscape = false,
            windowWidthDp = maxWidth,
            windowHeightDp = maxHeight
        )

        maxWidth < 600.dp -> KasirResponsiveSpec(
            windowClass = KasirWindowClass.COMPACT,
            horizontalPadding = if (landscape) 14.dp else 16.dp,
            cardSpacing = 10.dp,
            posGridColumns = if (landscape) 3 else 2,
            contentMaxWidth = 640.dp,
            typeScale = 1.0f,
            isLandscape = landscape,
            windowWidthDp = maxWidth,
            windowHeightDp = maxHeight
        )

        maxWidth < 840.dp -> KasirResponsiveSpec(
            windowClass = KasirWindowClass.MEDIUM,
            horizontalPadding = if (landscape) 16.dp else 20.dp,
            cardSpacing = 12.dp,
            posGridColumns = if (landscape) 2 else 3, // In 2-pane landscape POS, left pane fits 2 crisp cards
            contentMaxWidth = 840.dp,
            typeScale = if (landscape) 0.98f else 1.03f,
            isLandscape = landscape,
            windowWidthDp = maxWidth,
            windowHeightDp = maxHeight
        )

        else -> KasirResponsiveSpec(
            windowClass = KasirWindowClass.EXPANDED,
            horizontalPadding = 24.dp,
            cardSpacing = 14.dp,
            posGridColumns = if (landscape) 3 else 4,
            contentMaxWidth = 1280.dp,
            typeScale = 1.05f,
            isLandscape = landscape,
            windowWidthDp = maxWidth,
            windowHeightDp = maxHeight
        )
    }
}

private fun TextUnit.scaledSp(factor: Float): TextUnit =
    if (isSp) (value * factor).sp else this

private fun TextStyle.scaled(factor: Float): TextStyle = copy(
    fontSize = fontSize.scaledSp(factor),
    lineHeight = lineHeight.scaledSp(factor)
)

fun Typography.scaledFor(spec: KasirResponsiveSpec): Typography {
    val factor = spec.typeScale
    if (factor == 1.0f) return this
    return Typography(
        displayLarge = displayLarge.scaled(factor),
        displayMedium = displayMedium.scaled(factor),
        displaySmall = displaySmall.scaled(factor),
        headlineLarge = headlineLarge.scaled(factor),
        headlineMedium = headlineMedium.scaled(factor),
        headlineSmall = headlineSmall.scaled(factor),
        titleLarge = titleLarge.scaled(factor),
        titleMedium = titleMedium.scaled(factor),
        titleSmall = titleSmall.scaled(factor),
        bodyLarge = bodyLarge.scaled(factor),
        bodyMedium = bodyMedium.scaled(factor),
        bodySmall = bodySmall.scaled(factor),
        labelLarge = labelLarge.scaled(factor),
        labelMedium = labelMedium.scaled(factor),
        labelSmall = labelSmall.scaled(factor)
    )
}

@Composable
fun rememberResponsiveSpec(): KasirResponsiveSpec = LocalResponsiveSpec.current
