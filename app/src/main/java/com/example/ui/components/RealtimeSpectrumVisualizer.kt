package com.example.ui.components

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.theme.*
import kotlin.math.*

/**
 * Real-time Multi-Band Spectrum Visualizer with Bass, Vocal, and Treble rhythm separation.
 * Features peak-hold gravity physics and logarithmic frequency distribution.
 */
@Composable
fun RealtimeSpectrumVisualizer(
    isPlaying: Boolean,
    fftBands: FloatArray = FloatArray(32) { 0f },
    bandGains: List<Float> = List(10) { 0f },
    bassBoost: Int = 0,
    trebleBoost: Int = 0,
    barCount: Int = 32,
    height: Dp = 50.dp,
    showGroupHeader: Boolean = true,
    modifier: Modifier = Modifier
) {
    val pink = NeonPink
    val purple = PrimaryPurple
    val purpleGlow = PrimaryPurpleGlow
    val cyan = NeonCyan

    // State for animated bar heights (Smooth Attack & Release)
    val animHeights = remember(barCount) { FloatArray(barCount) { 0f } }

    // State for peak-hold caps (gravity physics simulation)
    val peakHeights = remember(barCount) { FloatArray(barCount) { 0f } }
    val peakVelocities = remember(barCount) { FloatArray(barCount) { 0f } }

    // Frame trigger state to invalidate Compose Canvas draw phase on each animation frame
    var drawFrame by remember { mutableIntStateOf(0) }

    val currentFftBands by rememberUpdatedState(fftBands)
    val currentIsPlaying by rememberUpdatedState(isPlaying)
    val currentBandGains by rememberUpdatedState(bandGains)
    val currentBassBoost by rememberUpdatedState(bassBoost)
    val currentTrebleBoost by rememberUpdatedState(trebleBoost)

    // ~30 FPS animation ticker for Attack, Release, Gravity Physics & Noise Gate.
    // Only runs while this composable is on screen and playback is active.
    LaunchedEffect(currentIsPlaying) {
        if (!currentIsPlaying) {
            animHeights.fill(0f)
            peakHeights.fill(0f)
            peakVelocities.fill(0f)
            drawFrame++
            return@LaunchedEffect
        }
        var lastTimeNanos = System.nanoTime()
        while (true) {
            withFrameNanos { frameTimeNanos ->
                // Pace to ~30fps: ignore display frames that arrive too soon
                if (frameTimeNanos - lastTimeNanos < 33_000_000L) return@withFrameNanos
                val dt = ((frameTimeNanos - lastTimeNanos) / 1_000_000f).coerceIn(1f, 66f) / 1000f
                lastTimeNanos = frameTimeNanos

                // Ultra-fast attack (~8ms) for sharp beat transients, smooth natural decay (~90ms)
                val attackAlpha = (1f - kotlin.math.exp(-dt * 55f)).coerceIn(0.40f, 0.92f)
                val releaseAlpha = (1f - kotlin.math.exp(-dt * 15f)).coerceIn(0.05f, 0.35f)

                val secBassEnd = barCount * 0.33f
                val secVocalEnd = barCount * 0.66f

                val fft = currentFftBands
                val gains = currentBandGains
                val bBoost = currentBassBoost
                val tBoost = currentTrebleBoost

                for (i in 0 until barCount) {
                    val rawFft = if (currentIsPlaying && i < fft.size) fft[i] else 0f

                    // EQ Gain & Boost multipliers
                    val eqIndex = ((i.toFloat() / barCount) * 10).toInt().coerceIn(0, 9)
                    val eqGain = gains.getOrElse(eqIndex) { 0f }
                    val gainNorm = ((eqGain + 12f) / 24f).coerceIn(0.5f, 1.4f)

                    val isBass = i < secBassEnd
                    val isTreble = i >= secVocalEnd

                    val boostFactor = when {
                        isBass -> 1f + (bBoost / 100f) * 0.45f
                        isTreble -> 1f + (tBoost / 100f) * 0.45f
                        else -> 1f
                    }

                    val targetNorm = (rawFft * gainNorm * boostFactor).coerceIn(0f, 1f)
                    val current = animHeights[i]

                    val next = if (targetNorm > current) {
                        current + (targetNorm - current) * attackAlpha
                    } else {
                        current + (targetNorm - current) * releaseAlpha
                    }

                    animHeights[i] = if (!currentIsPlaying || next < 0.005f) 0f else next

                    // Peak gravity simulation
                    val currentBarVal = animHeights[i]
                    val prevPeak = peakHeights[i]
                    if (currentBarVal >= prevPeak) {
                        peakVelocities[i] = 0f
                        peakHeights[i] = currentBarVal
                    } else {
                        peakVelocities[i] += dt * 2.2f
                        val fallenPeak = prevPeak - peakVelocities[i] * dt * 3.2f
                        peakHeights[i] = if (!currentIsPlaying) 0f else fallenPeak.coerceAtLeast(currentBarVal).coerceAtLeast(0f)
                    }
                }

                drawFrame++
            }
        }
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .senjaGlass(RoundedCornerShape(16.dp), tintAlpha = 0.45f),
        color = Color.Transparent,
        shadowElevation = 0.dp
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            if (showGroupHeader) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "SPEKTRUM FREKUENSI",
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = TextMuted,
                            fontWeight = FontWeight.Bold,
                            fontSize = 9.sp,
                            letterSpacing = 0.5.sp
                        )
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("BASS", style = MaterialTheme.typography.labelSmall.copy(color = NeonPink, fontSize = 8.5.sp, fontWeight = FontWeight.Bold))
                        Text("VOKAL", style = MaterialTheme.typography.labelSmall.copy(color = PrimaryPurpleGlow, fontSize = 8.5.sp, fontWeight = FontWeight.Bold))
                        Text("TREBLE", style = MaterialTheme.typography.labelSmall.copy(color = NeonCyan, fontSize = 8.5.sp, fontWeight = FontWeight.Bold))
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
            }

            // Cached static brushes to eliminate per-frame allocations
            val bassBrush = remember(pink) { Brush.verticalGradient(listOf(SenjaAmber, pink, SenjaOrangeDeep)) }
            val vocalBrush = remember(purpleGlow, purple) { Brush.verticalGradient(listOf(purpleGlow, SenjaCyan, SenjaCyanDeep)) }
            val trebleBrush = remember(cyan) { Brush.verticalGradient(listOf(SenjaCyanLight, cyan, SenjaOrange)) }

            SpectrumBarsCanvas(
                barCount = barCount,
                animHeights = animHeights,
                peakHeights = peakHeights,
                bassBrush = bassBrush,
                vocalBrush = vocalBrush,
                trebleBrush = trebleBrush,
                pink = pink,
                purpleGlow = purpleGlow,
                cyan = cyan,
                drawFrame = drawFrame,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(height)
                    .testTag("realtime_spectrum_canvas")
            )
        }
    }
}

@Composable
private fun SpectrumBarsCanvas(
    barCount: Int,
    animHeights: FloatArray,
    peakHeights: FloatArray,
    bassBrush: Brush,
    vocalBrush: Brush,
    trebleBrush: Brush,
    pink: Color,
    purpleGlow: Color,
    cyan: Color,
    drawFrame: Int,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        @Suppress("UNUSED_VARIABLE")
        val frameTrigger = drawFrame

        val width = size.width
        val canvasHeight = size.height
        val spacing = width / barCount
        val barWidth = (spacing * 0.72f).coerceAtLeast(3f)

        val secBassEnd = barCount * 0.33f
        val secVocalEnd = barCount * 0.66f

        for (i in 0 until barCount) {
            val isBass = i < secBassEnd
            val isVocal = i >= secBassEnd && i < secVocalEnd

            val normAmp = animHeights[i]
            val targetBarHeight = if (normAmp > 0f) {
                (canvasHeight * normAmp).coerceIn(3f, canvasHeight * 0.96f)
            } else {
                0f
            }

            val x = i * spacing + (spacing - barWidth) / 2f
            val y = canvasHeight - targetBarHeight

            if (targetBarHeight > 0f) {
                val barBrush = when {
                    isBass -> bassBrush
                    isVocal -> vocalBrush
                    else -> trebleBrush
                }

                // Draw Rounded Bar
                drawRoundRect(
                    brush = barBrush,
                    topLeft = Offset(x, y),
                    size = Size(barWidth, targetBarHeight),
                    cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
                )
            }

            // Peak-hold indicator floating dot
            val normPeak = peakHeights[i]
            if (normPeak > 0.02f) {
                val peakBarHeight = (canvasHeight * normPeak).coerceIn(3f, canvasHeight * 0.98f)
                val peakY = canvasHeight - peakBarHeight - 2f
                if (peakY >= 0f && peakY < canvasHeight - 1f) {
                    val peakColor = when {
                        isBass -> pink
                        isVocal -> purpleGlow
                        else -> cyan
                    }
                    drawRoundRect(
                        color = peakColor,
                        topLeft = Offset(x, peakY),
                        size = Size(barWidth, 2.5f),
                        cornerRadius = CornerRadius(1.25f, 1.25f)
                    )
                }
            }
        }
    }
}


/**
 * Leaf entry point: collects [fftBandsFlow] here so frame-rate FFT updates
 * recompose only the visualizer, never the screen or app around it.
 * When the visualizer leaves composition, collection stops with it.
 */
@Composable
fun RealtimeSpectrumVisualizerLeaf(
    isPlaying: Boolean,
    fftBandsFlow: kotlinx.coroutines.flow.StateFlow<FloatArray>,
    bandGains: List<Float> = List(10) { 0f },
    bassBoost: Int = 0,
    trebleBoost: Int = 0,
    height: Dp = 50.dp,
    showGroupHeader: Boolean = true,
    onVisibilityChange: ((Boolean) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    DisposableEffect(onVisibilityChange) {
        onVisibilityChange?.invoke(true)
        onDispose { onVisibilityChange?.invoke(false) }
    }
    val fftBands by fftBandsFlow.collectAsStateWithLifecycle()
    RealtimeSpectrumVisualizer(
        isPlaying = isPlaying,
        fftBands = fftBands,
        bandGains = bandGains,
        bassBoost = bassBoost,
        trebleBoost = trebleBoost,
        height = height,
        showGroupHeader = showGroupHeader,
        modifier = modifier
    )
}
