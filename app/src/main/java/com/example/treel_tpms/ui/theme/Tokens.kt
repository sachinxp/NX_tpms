package com.example.treel_tpms.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Centralized design tokens.
 *
 * Goal: one source of truth for type, icon, spacing and radius so every screen
 * is consistent (Corrective #4) and the Apple-aligned restyle (Feature #2) is a
 * token swap rather than per-screen edits.
 *
 * Typography here follows Apple's San Francisco style by using the platform
 * default (system) font family with the iOS text-style size ramp, instead of the
 * previous monospace look.
 */

// Use the platform/system font (SF on iOS-style devices, Roboto on Android) for a
// clean, HIG-aligned look. A single family keeps everything consistent.
object AppFont {
    val family = FontFamily.Default
}

/** iOS-style text size ramp (in sp). */
object FontSize {
    val caption2 = 11.sp
    val caption = 12.sp
    val footnote = 13.sp
    val subhead = 15.sp
    val body = 17.sp
    val headline = 17.sp
    val title3 = 20.sp
    val title2 = 22.sp
    val title1 = 28.sp
    val largeTitle = 34.sp

    // Dashboard metric readouts
    val metric = 30.sp
    val metricSm = 18.sp
}

/** Consistent icon sizing. */
object IconSize {
    val sm = 16.dp
    val md = 20.dp
    val lg = 24.dp
    val xl = 28.dp
}

/** 4pt spacing grid. */
object Spacing {
    val xxs = 2.dp
    val xs = 4.dp
    val sm = 8.dp
    val md = 12.dp
    val lg = 16.dp
    val xl = 20.dp
    val xxl = 24.dp
}

/** Corner radii. */
object Radii {
    val card = 18.dp
    val field = 12.dp
    val chip = 10.dp
    val pill = 100.dp
}

/**
 * Apple-aligned semantic colors layered on top of the existing dark palette.
 * Kept additive so existing screens keep working while new/updated UI adopts them.
 */
object AppColors {
    val accent = Color(0xFF0A84FF)        // iOS system blue (dark)
    val accentDim = Color(0xFF0A84FF)
    val surface = Color(0x14FFFFFF)        // elevated card fill
    val surfaceStrong = Color(0x1FFFFFFF)
    val separator = Color(0x26FFFFFF)
    val labelPrimary = Color(0xFFFFFFFF)
    val labelSecondary = Color(0xB3FFFFFF) // 70%
    val labelTertiary = Color(0x80FFFFFF)  // 50%
    val labelQuaternary = Color(0x4DFFFFFF)// 30%
    val success = Color(0xFF30D158)        // iOS system green
    val warning = Color(0xFFFFD60A)        // iOS system yellow
    val danger = Color(0xFFFF453A)         // iOS system red
}
