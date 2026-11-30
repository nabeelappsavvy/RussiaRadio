package com.rs.russiaradio.ui.theme

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Visual identity — UI PLAYBOOK v2 (2026-11-26, fleet design standard,
 * ~/workspace/apps/UI-PLAYBOOK.md §3 + §10). This replaces the old
 * Rose & Onyx gradient system wholesale:
 *
 *  - FLAT ONLY. Zero gradient brushes anywhere — depth comes from
 *    flat surface steps (bg → surface → surface-high), never blends,
 *    never glows, never shadows-as-design.
 *  - Russia colour direction (Playbook §10): surfaces tinted toward
 *    deep blue (#090C12 / #12151D / #1B202B — near-black carrying the
 *    flag's hue), ONE accent — flag blue #0039A6 light-tuned to
 *    #4D9FFF (raw flag blue fails on near-black) — Direction B usage:
 *    the blue appears on the play disc, the playing state and the
 *    primary CTA; the tricolour ribbon + GOLD (Premium only) do the
 *    identity work in artwork and tiles.
 *  - Gold ONLY for Premium. Danger red ONLY for LIVE / destructive
 *    semantics.
 *  - Text: primary #FFFFFF, muted = a named blue-grey step of the
 *    surface hue family (#A8B3C0).
 *
 * [Palette] remains the token facade every screen reads — no screen
 * code knows a hex value.
 */
data class ThemePalette(
    /** Screen ground — tinted near-black. */
    val bg: Color,
    /** First flat surface step: rows' playing tint base, mini player, fields. */
    val surface: Color,
    /** Second flat surface step: chips, pills, raised cards. */
    val surfaceHigh: Color,
    /** The one accent (dark-tuned national colour). */
    val accent: Color,
    /** Deeper step of the accent, for filled states that need the darker cut. */
    val accentDeep: Color,
    /** Equalizer bars — the "living" colour (the accent itself). */
    val eqColor: Color,
    val textPrimary: Color,
    val textMuted: Color,
    /** Premium only. */
    val gold: Color,
    /** LIVE / destructive / heart semantics only. */
    val danger: Color,
    /** Hairline edge for the few bordered surfaces that remain (alpha baked in). */
    val glassBorder: Color,
    /** Sun motif stroke colour — always rendered at low alpha. */
    val pattern: Color,
    /** Solid composite of the accent at 14% over [bg] — the playing
     *  row's opaque surface (precomputed so swipe-reveal backgrounds
     *  never bleed through it). */
    val playingSurface: Color
) {
    /** Playing-row tint: the accent laid flat over the ground. */
    val playingTint: Color get() = accent.copy(alpha = 0.14f)
}

/**
 * RUSSIA — blue-black ladder + light-tuned flag blue (#0039A6 family),
 * gold for Premium only (Playbook §10). Heritage is carried by the
 * surface tint, the tricolour ribbon and the artwork, not by extra
 * colours.
 */
private val RussiaPalette = ThemePalette(
    bg = Color(0xFF090C12),
    surface = Color(0xFF12151D),
    surfaceHigh = Color(0xFF1B202B),
    accent = Color(0xFF4D9FFF),
    accentDeep = Color(0xFF0039A6),
    eqColor = Color(0xFF4D9FFF),
    textPrimary = Color(0xFFFFFFFF),
    textMuted = Color(0xFFA9B4C4),
    gold = Color(0xFFFCD116),
    danger = Color(0xFFE5484D),
    glassBorder = Color(0xFFFFFFFF).copy(alpha = 0.07f),
    pattern = Color(0xFF4D9FFF),
    playingSurface = Color(0xFF122133)
)

// ---------------------------------------------------------------- facade

/**
 * The token facade every screen reads. Legacy member names from the
 * Rose & Onyx era (NavyDeep, RingBlue, …) are kept so screen code
 * compiles unchanged; each now resolves to a flat Playbook token.
 * All Brush-typed tokens are GONE (Playbook §3: zero gradients).
 */
object Palette {
    val Background: Color get() = RussiaPalette.bg
    val Surface: Color get() = RussiaPalette.surface
    val SurfaceHigh: Color get() = RussiaPalette.surfaceHigh
    val NavyDeep: Color get() = RussiaPalette.bg
    val Navy: Color get() = RussiaPalette.bg
    val NavyMid: Color get() = RussiaPalette.surface
    val CardSlate: Color get() = RussiaPalette.surface
    val PillSlate: Color get() = RussiaPalette.surfaceHigh
    val RingBlue: Color get() = RussiaPalette.accentDeep
    val AccentBlue: Color get() = RussiaPalette.accent
    val AccentDeep: Color get() = RussiaPalette.accentDeep
    val TextPrimary: Color get() = RussiaPalette.textPrimary
    val TextMuted: Color get() = RussiaPalette.textMuted
    val Gold: Color get() = RussiaPalette.gold
    val Danger: Color get() = RussiaPalette.danger
    /** Favourited-heart colour: the accent (Playbook §3 heart semantics). */
    val FlagRed: Color get() = Color(0xFFD52B1E)
    val GlassBorder: Color get() = RussiaPalette.glassBorder
    val StickyHeaderBg: Color get() = RussiaPalette.bg
    /** Flat tint for the playing row's surface. */
    val PlayingTint: Color get() = RussiaPalette.playingTint
    /** Opaque playing-row surface (swipe-safe). */
    val PlayingSurface: Color get() = RussiaPalette.playingSurface

    /** Equalizer bars — the "living" colour of the identity (the accent). */
    val EqColor: Color get() = RussiaPalette.eqColor
    /** Sun motif stroke colour (render at low alpha only). */
    val Pattern: Color get() = RussiaPalette.pattern
}

// ---------------------------------------------------------------- motion

/**
 * Motion tokens (Playbook §5): springs first — medium stiffness, no
 * overshoot on utility UI. One spec factory so every screen animates
 * with the same physics.
 */
object MotionTokens {
    fun <T> springSpec(): SpringSpec<T> = spring(
        dampingRatio = 0.9f,
        stiffness = Spring.StiffnessMediumLow
    )

    fun <T> springSpecGentle(): SpringSpec<T> = spring(
        dampingRatio = 0.85f,
        stiffness = Spring.StiffnessLow
    )
}

// ---------------------------------------------------------------- material

private fun colorSchemeFor(p: ThemePalette) = darkColorScheme(
    primary = p.accent,
    onPrimary = Color.White,
    secondary = p.accent,
    background = p.bg,
    onBackground = p.textPrimary,
    surface = p.surface,
    onSurface = p.textPrimary,
    surfaceVariant = p.surfaceHigh,
    onSurfaceVariant = p.textMuted,
    error = p.danger
)

/**
 * The COMPLETE fleet type scale (Playbook §1) — every Material slot
 * defined; an undefined slot silently falling back to stock Material
 * is a scale leak and a QA fail.
 *
 * Hard floors: reading text ≥14sp (bodyMedium); 12sp absolute floor,
 * SemiBold/Medium only, for chips/badges/legal microcopy (bodySmall /
 * labelMedium / labelSmall); NOTHING below 12sp anywhere. Station
 * names are Title M — 17sp SemiBold. Weights: Regular/Medium/
 * SemiBold/Bold only.
 */
private fun appTypography(p: ThemePalette) = Typography(
    displayLarge = TextStyle(fontSize = 34.sp, lineHeight = 40.sp, fontWeight = FontWeight.Bold, color = p.textPrimary),
    displayMedium = TextStyle(fontSize = 34.sp, lineHeight = 40.sp, fontWeight = FontWeight.Bold, color = p.textPrimary),
    displaySmall = TextStyle(fontSize = 28.sp, lineHeight = 34.sp, fontWeight = FontWeight.Bold, color = p.textPrimary),
    headlineLarge = TextStyle(fontSize = 28.sp, lineHeight = 34.sp, fontWeight = FontWeight.Bold, color = p.textPrimary),
    headlineMedium = TextStyle(fontSize = 22.sp, lineHeight = 28.sp, fontWeight = FontWeight.SemiBold, color = p.textPrimary),
    headlineSmall = TextStyle(fontSize = 20.sp, lineHeight = 26.sp, fontWeight = FontWeight.SemiBold, color = p.textPrimary),
    titleLarge = TextStyle(fontSize = 20.sp, lineHeight = 26.sp, fontWeight = FontWeight.SemiBold, color = p.textPrimary),
    titleMedium = TextStyle(fontSize = 17.sp, lineHeight = 23.sp, fontWeight = FontWeight.SemiBold, color = p.textPrimary),
    titleSmall = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold, color = p.textPrimary),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 24.sp, color = p.textPrimary),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, color = p.textPrimary),
    bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium, color = p.textMuted),
    labelLarge = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold, color = p.textPrimary),
    labelMedium = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.SemiBold, color = p.textPrimary),
    labelSmall = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.SemiBold, color = p.textPrimary)
)

/** One radius family (Playbook §2): artwork 12, rows/cards 16, sheets 24. */
private val AppShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp)
)

@Composable
fun RussiaRadioTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = colorSchemeFor(RussiaPalette),
        typography = appTypography(RussiaPalette),
        shapes = AppShapes,
        content = content
    )
}
