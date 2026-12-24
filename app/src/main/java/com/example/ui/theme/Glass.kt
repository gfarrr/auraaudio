package com.example.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp

/**
 * Senja Cyan Liquid Glass material (fake glass, no realtime blur so it stays
 * smooth on low-end devices): translucent tint + diagonal specular sheen +
 * duotone cyan-to-orange border, over a cyan/orange backdrop glow.
 */

/** Cyan (top-left) to sunset orange (bottom-right) accent gradient. */
val SenjaGradientBrush: Brush
    get() = Brush.linearGradient(
        listOf(SenjaCyan, SenjaCyanLight, SenjaOrange)
    )

/** Duotone glass edge: cyan light catching one corner, orange the other. */
val GlassBorderBrush: Brush
    get() = Brush.linearGradient(
        listOf(
            Color.White.copy(alpha = 0.38f),
            SenjaCyan.copy(alpha = 0.42f),
            Color.White.copy(alpha = 0.08f),
            SenjaOrange.copy(alpha = 0.38f)
        )
    )

/** Softer edge for rows/chips that should stay calm. */
val GlassBorderBrushSoft: Brush
    get() = Brush.linearGradient(
        listOf(
            Color.White.copy(alpha = 0.20f),
            SenjaCyan.copy(alpha = 0.22f),
            Color.White.copy(alpha = 0.05f),
            SenjaOrange.copy(alpha = 0.20f)
        )
    )

/**
 * Full-screen Senja backdrop: deep navy base, cyan glow top-left,
 * sunset-orange glow bottom-right. Drawn once at the app root;
 * screens stay transparent so the glow shows through their glass.
 */
fun Modifier.senjaBackdrop(): Modifier = this.drawBehind {
    drawRect(
        brush = Brush.linearGradient(
            colors = listOf(
                Color(0xFF0A1622),
                Color(0xFF070B12),
                Color(0xFF120E14)
            ),
            start = Offset.Zero,
            end = Offset(size.width, size.height)
        )
    )
    val glowRadius = size.maxDimension * 0.75f
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(SenjaCyan.copy(alpha = 0.20f), Color.Transparent),
            center = Offset(size.width * 0.08f, size.height * 0.04f),
            radius = glowRadius
        ),
        radius = glowRadius,
        center = Offset(size.width * 0.08f, size.height * 0.04f)
    )
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(SenjaOrange.copy(alpha = 0.16f), Color.Transparent),
            center = Offset(size.width * 0.96f, size.height * 0.98f),
            radius = glowRadius
        ),
        radius = glowRadius,
        center = Offset(size.width * 0.96f, size.height * 0.98f)
    )
}

/**
 * Frosted glass surface: translucent tint, specular sheen from the
 * top-left, duotone border. Apply before padding/content modifiers.
 */
@Composable
fun Modifier.senjaGlass(
    shape: Shape = RoundedCornerShape(20.dp),
    tintAlpha: Float = 0.55f,
    borderBrush: Brush = GlassBorderBrushSoft
): Modifier {
    // Dark Senja glass by default; in the light theme the tint flips to a
    // pale frost so dark text stays readable (light theme itself unpolished).
    val isLight = LocalAuraThemeColors.current.background.luminance() > 0.5f
    val tint = if (isLight) Color.White.copy(alpha = 0.55f)
    else Color(0xFF0D1620).copy(alpha = tintAlpha)
    return this
        .clip(shape)
        .background(
            Brush.linearGradient(
                listOf(
                    Color.White.copy(alpha = 0.10f),
                    SenjaCyan.copy(alpha = 0.05f),
                    tint,
                    SenjaOrange.copy(alpha = 0.04f)
                )
            )
        )
        .border(1.dp, borderBrush, shape)
}

/** Convenience wrapper for a glass panel with content. */
@Composable
fun GlassPanel(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(20.dp),
    tintAlpha: Float = 0.55f,
    content: @Composable () -> Unit
) {
    Box(modifier = modifier.senjaGlass(shape, tintAlpha)) {
        content()
    }
}

/** Backdrop layer composable for screens that own their full background. */
@Composable
fun SenjaBackdrop(modifier: Modifier = Modifier) {
    Box(modifier = modifier.fillMaxSize().senjaBackdrop())
}
