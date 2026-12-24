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
    val typeScale: Float = 1.0f
) {
    val isTabletOrWide: Boolean
        get() = windowClass == KasirWindowClass.MEDIUM || windowClass == KasirWindowClass.EXPANDED

    val isSmallPhone: Boolean
        get() = windowClass == KasirWindowClass.COMPACT_SMALL
}

val LocalResponsiveSpec = staticCompositionLocalOf { KasirResponsiveSpec() }

fun resolveKasirResponsiveSpec(maxWidth: Dp): KasirResponsiveSpec = when {
    maxWidth < 360.dp -> KasirResponsiveSpec(
        windowClass = KasirWindowClass.COMPACT_SMALL,
        horizontalPadding = 12.dp,
        cardSpacing = 8.dp,
        posGridColumns = 2,
        contentMaxWidth = 600.dp,
        typeScale = 0.94f
    )

    maxWidth < 600.dp -> KasirResponsiveSpec(
        windowClass = KasirWindowClass.COMPACT,
        horizontalPadding = 16.dp,
        cardSpacing = 10.dp,
        posGridColumns = 2,
        contentMaxWidth = 640.dp,
        typeScale = 1.0f
    )

    maxWidth < 840.dp -> KasirResponsiveSpec(
        windowClass = KasirWindowClass.MEDIUM,
        horizontalPadding = 20.dp,
        cardSpacing = 12.dp,
        posGridColumns = 3,
        contentMaxWidth = 840.dp,
        typeScale = 1.04f
    )

    else -> KasirResponsiveSpec(
        windowClass = KasirWindowClass.EXPANDED,
        horizontalPadding = 24.dp,
        cardSpacing = 14.dp,
        posGridColumns = 4,
        contentMaxWidth = 1200.dp,
        typeScale = 1.07f
    )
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
