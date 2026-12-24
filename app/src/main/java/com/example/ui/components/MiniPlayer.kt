package com.example.ui.components

import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.model.Song
import com.example.ui.theme.*
import com.example.util.toCoverModel

@Composable
fun MiniPlayer(
    song: Song?,
    isPlaying: Boolean,
    currentPositionFlow: kotlinx.coroutines.flow.StateFlow<Long>,
    hasCurrentSong: Boolean = true,
    durationMs: Long,
    onPlayPauseClick: () -> Unit,
    onNextClick: () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (song == null) return


    var currentRotation by remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    var currentWave1 by remember { androidx.compose.runtime.mutableFloatStateOf(0.3f) }
    var currentWave2 by remember { androidx.compose.runtime.mutableFloatStateOf(0.5f) }
    var currentWave3 by remember { androidx.compose.runtime.mutableFloatStateOf(0.4f) }

    androidx.compose.runtime.LaunchedEffect(isPlaying) {
        if (!isPlaying) {
            currentWave1 = 0.3f
            currentWave2 = 0.5f
            currentWave3 = 0.4f
            return@LaunchedEffect
        }
        var lastTimeNanos = System.nanoTime()
        var waveTimeSec = 0f
        while (isPlaying) {
            androidx.compose.runtime.withFrameNanos { time ->
                val dt = ((time - lastTimeNanos) / 1_000_000f).coerceIn(1f, 50f) / 1000f
                lastTimeNanos = time

                currentRotation = (currentRotation + dt * 45f) % 360f

                waveTimeSec += dt
                currentWave1 = (0.3f + 0.35f * (kotlin.math.sin(waveTimeSec * 15f) + 1f)).coerceIn(0.2f, 1f)
                currentWave2 = (0.2f + 0.40f * (kotlin.math.cos(waveTimeSec * 11f) + 1f)).coerceIn(0.2f, 1f)
                currentWave3 = (0.3f + 0.30f * (kotlin.math.sin(waveTimeSec * 13f) + 1f)).coerceIn(0.2f, 1f)
            }
        }
    }

    val activeRotation = if (isPlaying) currentRotation else currentRotation
    val activeWave1 = if (isPlaying) currentWave1 else 0.3f
    val activeWave2 = if (isPlaying) currentWave2 else 0.5f
    val activeWave3 = if (isPlaying) currentWave3 else 0.4f

    val playPauseScale by animateFloatAsState(
        targetValue = if (isPlaying) 1.08f else 1.0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessLow
        ),
        label = "play_pause_scale"
    )

    val albumScale by animateFloatAsState(
        targetValue = if (isPlaying) 1.0f else 0.92f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessLow
        ),
        label = "album_scale"
    )

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .senjaGlass(RoundedCornerShape(20.dp), tintAlpha = 0.62f, borderBrush = GlassBorderBrush)
            .clickable { onClick() }
            .testTag("mini_player"),
        color = Color.Transparent,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp
    ) {
        Column {
            // Gradient progress line; collects position at this leaf only
            MiniPlayerProgress(
                currentPositionFlow = currentPositionFlow,
                hasCurrentSong = hasCurrentSong,
                durationMs = durationMs
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Vinyl / Album Art Thumbnail
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .rotate(activeRotation)
                        .background(
                            Brush.sweepGradient(
                                listOf(Color(0xFF12222E), SenjaCyan, SenjaOrange, Color(0xFF12222E))
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    val artModel = song.toCoverModel()
                    AsyncImage(
                        model = artModel,
                        contentDescription = "Album Cover",
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(CircleShape),
                        contentScale = ContentScale.Crop,
                        error = rememberVectorPainter(Icons.Default.MusicNote)
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                // Song Title & Artist
                Column(
                    modifier = Modifier.weight(1f)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = song.title,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontWeight = FontWeight.Bold,
                                color = TextPrimary,
                                fontSize = 14.sp
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (isPlaying) {
                            Spacer(modifier = Modifier.width(6.dp))
                            // Animated Equalizer Waveform Indicator
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                                verticalAlignment = Alignment.Bottom,
                                modifier = Modifier.height(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(2.5.dp)
                                        .fillMaxHeight(activeWave1)
                                        .background(NeonCyan, RoundedCornerShape(1.dp))
                                )
                                Box(
                                    modifier = Modifier
                                        .width(2.5.dp)
                                        .fillMaxHeight(activeWave2)
                                        .background(PrimaryPurpleGlow, RoundedCornerShape(1.dp))
                                )
                                Box(
                                    modifier = Modifier
                                        .width(2.5.dp)
                                        .fillMaxHeight(activeWave3)
                                        .background(NeonCyan, RoundedCornerShape(1.dp))
                                )
                            }
                        }
                        if (song.isLossless) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Surface(
                                shape = RoundedCornerShape(4.dp),
                                color = LosslessGold.copy(alpha = 0.2f),
                                border = androidx.compose.foundation.BorderStroke(0.5.dp, LosslessGold)
                            ) {
                                Text(
                                    text = "HI-RES",
                                    fontSize = 8.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = LosslessGold,
                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                )
                            }
                        }
                    }

                    Text(
                        text = "${song.artist} • ${song.audioQualityLabel}",
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = TextSecondary,
                            fontSize = 11.sp
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                // Play / Pause Button with Spring Bounce Scale
                IconButton(
                    onClick = onPlayPauseClick,
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(SenjaGradientBrush)
                        .testTag("mini_player_play_pause")
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = if (isPlaying) "Jeda" else "Putar",
                        tint = Color(0xFF06202B),
                        modifier = Modifier.size(24.dp)
                    )
                }

                Spacer(modifier = Modifier.width(4.dp))

                // Next Button
                IconButton(
                    onClick = onNextClick,
                    modifier = Modifier
                        .size(36.dp)
                        .testTag("mini_player_next")
                ) {
                    Icon(
                        imageVector = Icons.Default.SkipNext,
                        contentDescription = "Lagu Selanjutnya",
                        tint = TextPrimary,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
        }
    }
}


/** Leaf progress bar: the only part of the mini player that collects position. */
@Composable
private fun MiniPlayerProgress(
    currentPositionFlow: kotlinx.coroutines.flow.StateFlow<Long>,
    hasCurrentSong: Boolean,
    durationMs: Long
) {
    val progressMs by currentPositionFlow.collectAsStateWithLifecycle()
    val fraction = if (hasCurrentSong && durationMs > 0) {
        (progressMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    } else 0f
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(3.dp)
            .background(Color.White.copy(alpha = 0.10f))
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(fraction)
                .fillMaxHeight()
                .background(SenjaGradientBrush)
        )
    }
}
