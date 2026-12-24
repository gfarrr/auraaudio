package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.model.LrcLine
import com.example.model.Song
import com.example.player.AudioOutputDeviceModel
import com.example.ui.theme.*
import com.example.util.toCoverModel
import com.example.ui.viewmodel.PlaybackMode
import com.example.ui.viewmodel.RepeatMode

fun formatSleepTimerMs(ms: Long): String {
    val totalSec = ms / 1000
    val h = totalSec / 3600
    val m = (totalSec % 3600) / 60
    val s = totalSec % 60
    return if (h > 0) String.format("%02d:%02d:%02d", h, m, s) else String.format("%02d:%02d", m, s)
}

fun formatMs(ms: Long): String {
    val totalSec = ms / 1000
    val min = totalSec / 60
    val sec = totalSec % 60
    return String.format("%d:%02d", min, sec)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NowPlayingScreen(
    song: Song?,
    isPlaying: Boolean,
    currentPositionMs: Long,
    durationMs: Long,
    repeatMode: RepeatMode,
    isShuffle: Boolean,
    isBitPerfect: Boolean,
    onDismiss: () -> Unit,
    onPlayPauseClick: () -> Unit,
    onNextClick: () -> Unit,
    onPreviousClick: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onToggleRepeat: () -> Unit,
    onToggleShuffle: () -> Unit,
    onToggleFavorite: (Song) -> Unit,
    onOpenEq: () -> Unit,
    onOpenLyrics: () -> Unit,
    hasExternalAudioDevice: Boolean = false,
    connectedAudioDevices: List<AudioOutputDeviceModel> = emptyList(),
    selectedAudioDevice: AudioOutputDeviceModel? = null,
    onSelectAudioDevice: (AudioOutputDeviceModel) -> Unit = {},
    currentPlaybackMode: PlaybackMode = PlaybackMode.SEQUENTIAL,
    sleepTimerRemainingMs: Long? = null,
    onSetPlaybackMode: (PlaybackMode) -> Unit = {},
    onSetSleepTimer: (minutes: Int) -> Unit = {},
    onCancelSleepTimer: () -> Unit = {},
    lyricsLines: List<LrcLine> = emptyList(),
    isFetchingLyrics: Boolean = false,
    onSyncOnlineLyrics: () -> Unit = {},
    playbackSpeed: Float = 1.0f,
    onSetPlaybackSpeed: (Float) -> Unit = {},
    playbackPitch: Float = 1.0f,
    onSetPlaybackPitch: (Float) -> Unit = {},
    fftBands: FloatArray = FloatArray(32) { 0f },
    modifier: Modifier = Modifier
) {
    if (song == null) return

    var showOutputDeviceDialog by remember { mutableStateOf(false) }
    var showSleepTimerDialog by remember { mutableStateOf(false) }
    var showPlaybackModeDialog by remember { mutableStateOf(false) }
    var showPlaybackSpeedDialog by remember { mutableStateOf(false) }
    var showPlaybackPitchDialog by remember { mutableStateOf(false) }
    var sliderPosition by remember { mutableFloatStateOf(-1f) }
    val effectivePosition = if (sliderPosition >= 0f) sliderPosition.toLong() else currentPositionMs

    var showCoverLyrics by remember { mutableStateOf(false) }
    val coverLyricsListState = rememberLazyListState()

    val coverActiveIndex = remember(lyricsLines, currentPositionMs) {
        if (lyricsLines.isEmpty()) -1
        else {
            val idx = lyricsLines.indexOfLast { it.timeMs <= currentPositionMs }
            if (idx >= 0) idx else 0
        }
    }

    // Smooth auto scroll for compact cover lyrics
    LaunchedEffect(coverActiveIndex, showCoverLyrics) {
        if (showCoverLyrics && coverActiveIndex >= 0 && coverActiveIndex < lyricsLines.size) {
            coverLyricsListState.animateScrollToItem(
                index = coverActiveIndex,
                scrollOffset = 0
            )
        }
    }

    // Smooth Infinite Breathing Transition for glowing aura
    val auraTransition = rememberInfiniteTransition(label = "aura_pulse")
    val auraAlpha by auraTransition.animateFloat(
        initialValue = 0.25f,
        targetValue = 0.65f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2200, easing = FastOutSlowInEasing),
            repeatMode = androidx.compose.animation.core.RepeatMode.Reverse
        ),
        label = "aura_alpha"
    )

    // Smooth Spring Artwork Scale
    val albumCoverScale by animateFloatAsState(
        targetValue = if (isPlaying) 1.0f else 0.90f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessLow
        ),
        label = "album_cover_scale"
    )

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(
                        Color(0xFF131524),
                        AmoledBackground,
                        Color(0xFF0A0B12)
                    )
                )
            )
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 18.dp, vertical = 8.dp)
            .testTag("now_playing_screen")
    ) {
        val screenHeight = maxHeight
        val isCompactHeight = screenHeight < 720.dp
        val isVeryCompactHeight = screenHeight < 620.dp

        val albumArtSize = when {
            isVeryCompactHeight -> (screenHeight * 0.28f).coerceIn(140.dp, 190.dp)
            isCompactHeight -> (screenHeight * 0.31f).coerceIn(170.dp, 230.dp)
            else -> (screenHeight * 0.35f).coerceIn(210.dp, 270.dp)
        }
        val auraSize = albumArtSize + 10.dp

        val spacerSmall = if (isCompactHeight) 6.dp else 12.dp
        val spacerMedium = if (isCompactHeight) 10.dp else 16.dp

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // 1. Header (Top Bar)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("now_playing_close")
                ) {
                    Icon(
                        imageVector = Icons.Default.KeyboardArrowDown,
                        contentDescription = "Tutup",
                        tint = TextPrimary,
                        modifier = Modifier.size(32.dp)
                    )
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "MEMUTAR DARI PERANGKAT",
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = TextMuted,
                            letterSpacing = 1.2.sp
                        )
                    )
                    Text(
                        text = song.album,
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = TextSecondary,
                            fontWeight = FontWeight.SemiBold
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    // Output Device Button: ONLY VISIBLE WHEN EXTERNAL DEVICE (BLUETOOTH/HEADSET) IS CONNECTED!
                    if (hasExternalAudioDevice) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Surface(
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { showOutputDeviceDialog = true }
                                .testTag("now_playing_output_device"),
                            color = PrimaryPurpleGlow.copy(alpha = 0.2f),
                            border = androidx.compose.foundation.BorderStroke(0.8.dp, NeonCyan.copy(alpha = 0.4f)),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = selectedAudioDevice?.icon ?: Icons.Default.VolumeUp,
                                    contentDescription = null,
                                    tint = NeonCyan,
                                    modifier = Modifier.size(12.dp)
                                )
                                Text(
                                    text = selectedAudioDevice?.name ?: "Output Suara",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        color = TextPrimary,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                )
                                Icon(
                                    imageVector = Icons.Default.ArrowDropDown,
                                    contentDescription = null,
                                    tint = TextMuted,
                                    modifier = Modifier.size(12.dp)
                                )
                            }
                        }
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = { showSleepTimerDialog = true },
                        modifier = Modifier.testTag("now_playing_sleep_timer_icon")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Bedtime,
                            contentDescription = "Timer Tidur",
                            tint = if (sleepTimerRemainingMs != null) NeonCyan else TextSecondary
                        )
                    }

                    IconButton(
                        onClick = { onToggleFavorite(song) },
                        modifier = Modifier.testTag("now_playing_favorite")
                    ) {
                        Icon(
                            imageVector = if (song.isFavorite) Icons.Default.Favorite else Icons.Outlined.FavoriteBorder,
                            contentDescription = "Favorit",
                            tint = if (song.isFavorite) NeonPink else TextSecondary
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(spacerMedium))

            // 2. Square Album Artwork Container with Dynamic Aura Pulse & Compact Synced Lyrics Toggle
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = if (isCompactHeight) 4.dp else 8.dp)
                    .pointerInput(song.id) {
                        var dragAmountX = 0f
                        detectHorizontalDragGestures(
                            onDragStart = { dragAmountX = 0f },
                            onHorizontalDrag = { change, dragAmount ->
                                change.consume()
                                dragAmountX += dragAmount
                            },
                            onDragEnd = {
                                if (dragAmountX < -50f) {
                                    onNextClick()
                                } else if (dragAmountX > 50f) {
                                    onPreviousClick()
                                }
                            }
                        )
                    },
                contentAlignment = Alignment.Center
            ) {
                // Background Glowing Aura Ring (Active when playing)
                if (isPlaying) {
                    Box(
                        modifier = Modifier
                            .size(auraSize)
                            .graphicsLayer {
                                scaleX = albumCoverScale
                                scaleY = albumCoverScale
                                alpha = auraAlpha
                            }
                            .clip(RoundedCornerShape(28.dp))
                            .background(
                                Brush.radialGradient(
                                    colors = listOf(
                                        PrimaryPurpleGlow.copy(alpha = 0.55f),
                                        NeonCyan.copy(alpha = 0.35f),
                                        Color.Transparent
                                    )
                                )
                            )
                    )
                }

                Box(
                    modifier = Modifier
                        .size(albumArtSize)
                        .graphicsLayer {
                            scaleX = albumCoverScale
                            scaleY = albumCoverScale
                        }
                        .clip(RoundedCornerShape(24.dp))
                        .background(Color(0xFF1B1D2C))
                        .border(
                            1.dp,
                            Brush.linearGradient(
                                listOf(Color(0x66FFFFFF), Color(0x11FFFFFF), PrimaryPurple)
                            ),
                            RoundedCornerShape(24.dp)
                        )
                        .clickable { showCoverLyrics = !showCoverLyrics }
                        .testTag("now_playing_album_art_box"),
                    contentAlignment = Alignment.Center
                ) {
                    if (!showCoverLyrics) {
                        val artModel = song.toCoverModel()
                        AsyncImage(
                            model = artModel,
                            contentDescription = "Sampul Album",
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(RoundedCornerShape(24.dp)),
                            contentScale = ContentScale.Crop,
                            error = rememberVectorPainter(Icons.Default.MusicNote)
                        )

                        // Floating Glass Hint Chip
                        Surface(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = 12.dp),
                            shape = RoundedCornerShape(16.dp),
                            color = Color.Black.copy(alpha = 0.65f),
                            border = androidx.compose.foundation.BorderStroke(0.6.dp, Color.White.copy(alpha = 0.3f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Lyrics,
                                    contentDescription = null,
                                    tint = NeonCyan,
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = "Ketuk untuk Lirik",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        color = Color.White,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                )
                            }
                        }
                    } else {
                        // Compact Synchronized Lyrics Overlay
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color(0xFA0F111D))
                                .padding(12.dp)
                        ) {
                            Column(
                                modifier = Modifier.fillMaxSize(),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(bottom = 6.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Lyrics,
                                            contentDescription = null,
                                            tint = NeonCyan,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Text(
                                            text = "LIRIK SINKRON",
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                color = NeonCyan,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 10.sp,
                                                letterSpacing = 1.sp
                                            )
                                        )
                                    }

                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = Color.White.copy(alpha = 0.12f)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Image,
                                                contentDescription = null,
                                                tint = Color.White,
                                                modifier = Modifier.size(11.dp)
                                            )
                                            Text(
                                                text = "Sampul",
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    color = Color.White,
                                                    fontSize = 9.sp,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                            )
                                        }
                                    }
                                }

                                if (isFetchingLyrics) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .weight(1f),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                            CircularProgressIndicator(modifier = Modifier.size(24.dp), color = NeonCyan, strokeWidth = 2.dp)
                                            Spacer(modifier = Modifier.height(8.dp))
                                            Text("Mengunduh lirik...", fontSize = 11.sp, color = TextMuted)
                                        }
                                    }
                                } else if (lyricsLines.isEmpty()) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .weight(1f),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Text(
                                                text = "Belum Ada Lirik",
                                                style = MaterialTheme.typography.bodyMedium.copy(
                                                    color = TextSecondary,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                            )
                                            Button(
                                                onClick = { onSyncOnlineLyrics() },
                                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                                colors = ButtonDefaults.buttonColors(containerColor = PrimaryPurple),
                                                shape = RoundedCornerShape(10.dp)
                                            ) {
                                                Icon(Icons.Default.CloudDownload, contentDescription = null, modifier = Modifier.size(14.dp))
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text("Cari Lirik Online", fontSize = 11.sp, color = Color.White)
                                            }
                                        }
                                    }
                                } else {
                                    LazyColumn(
                                        state = coverLyricsListState,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .weight(1f),
                                        contentPadding = PaddingValues(vertical = 110.dp),
                                        verticalArrangement = Arrangement.spacedBy(12.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        itemsIndexed(lyricsLines) { index, line ->
                                            val isActive = index == coverActiveIndex

                                            val animatedColor by animateColorAsState(
                                                targetValue = if (isActive) NeonCyan else Color.White.copy(alpha = 0.45f),
                                                animationSpec = tween(300),
                                                label = "coverLyricColor"
                                            )

                                            val animatedScale by animateFloatAsState(
                                                targetValue = if (isActive) 1.08f else 0.92f,
                                                animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow),
                                                label = "coverLyricScale"
                                            )

                                            Column(
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .scale(animatedScale)
                                                    .clickable { onSeekTo(line.timeMs) }
                                                    .padding(horizontal = 6.dp)
                                            ) {
                                                Text(
                                                    text = line.text,
                                                    style = MaterialTheme.typography.bodyMedium.copy(
                                                        color = animatedColor,
                                                        fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                                                        fontSize = if (isActive) 14.sp else 12.sp,
                                                        textAlign = TextAlign.Center
                                                    )
                                                )
                                                if (!line.translation.isNullOrEmpty()) {
                                                    Spacer(modifier = Modifier.height(2.dp))
                                                    Text(
                                                        text = line.translation,
                                                        style = MaterialTheme.typography.labelSmall.copy(
                                                            color = if (isActive) NeonPink.copy(alpha = 0.9f) else TextMuted,
                                                            fontSize = if (isActive) 11.sp else 9.sp,
                                                            textAlign = TextAlign.Center
                                                        )
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(spacerSmall))

            // 3. Judul Lagu (Ukuran Besar, Bold) & Nama Artis (Ukuran Lebih Kecil, Opacity ~70%)
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
            ) {
                Text(
                    text = song.title,
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary,
                        textAlign = TextAlign.Center
                    ),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = song.artist,
                    style = MaterialTheme.typography.bodyLarge.copy(
                        color = TextSecondary.copy(alpha = 0.7f),
                        textAlign = TextAlign.Center
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.height(spacerSmall))

            // 4. Badge Format Audio & Info Playback (Chips/Pills)
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp)
            ) {
                // Row 1: Audio Tech Badges (Format, Bitrate, Sample Rate, Bit Depth, Size)
                Row(
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 4.dp)
                ) {
                    // Format Badge (MP3 / FLAC / WAV / M4A)
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = if (song.isLossless) LosslessGold.copy(alpha = 0.18f) else PrimaryPurple.copy(alpha = 0.18f),
                        border = androidx.compose.foundation.BorderStroke(
                            1.dp,
                            if (song.isLossless) LosslessGold else PrimaryPurpleGlow
                        )
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = if (song.isLossless) Icons.Default.HighQuality else Icons.Default.MusicNote,
                                contentDescription = null,
                                tint = if (song.isLossless) LosslessGold else PrimaryPurpleGlow,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = song.format.uppercase(),
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    color = if (song.isLossless) LosslessGold else TextPrimary,
                                    fontSize = 11.sp
                                )
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(6.dp))

                    // Bitrate • Sample Rate • Bit Depth Badge
                    val srKhz = if (song.sampleRate % 1000 == 0) "${song.sampleRate / 1000}" else String.format(java.util.Locale.US, "%.1f", song.sampleRate / 1000f)
                    val specsText = "${song.bitrate} kbps • ${srKhz} kHz • ${song.bitDepth}-bit"

                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = Color.White.copy(alpha = 0.08f),
                        border = androidx.compose.foundation.BorderStroke(0.8.dp, Color.White.copy(alpha = 0.15f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.GraphicEq,
                                contentDescription = null,
                                tint = NeonCyan,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = specsText,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = FontWeight.Medium,
                                    color = TextSecondary,
                                    fontSize = 11.sp
                                )
                            )
                        }
                    }

                    if (song.fileSize > 0) {
                        Spacer(modifier = Modifier.width(6.dp))
                        // Ukuran File Badge
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = Color.White.copy(alpha = 0.08f),
                            border = androidx.compose.foundation.BorderStroke(0.8.dp, Color.White.copy(alpha = 0.15f))
                        ) {
                            Text(
                                text = song.fileSizeFormatted,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = FontWeight.Medium,
                                    color = TextMuted,
                                    fontSize = 11.sp
                                )
                            )
                        }
                    }
                }

                // Row 2: Playback Info Badges (Kecepatan • Pitch • Bit-Perfect / Status)
                Row(
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 4.dp)
                ) {
                    // Kecepatan Pemutaran Badge
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = if (playbackSpeed != 1.0f) NeonCyan.copy(alpha = 0.25f) else Color.White.copy(alpha = 0.06f),
                        border = if (playbackSpeed != 1.0f) androidx.compose.foundation.BorderStroke(0.8.dp, NeonCyan) else null,
                        modifier = Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .clickable { showPlaybackSpeedDialog = true }
                            .testTag("now_playing_badge_speed")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Speed,
                                contentDescription = null,
                                tint = NeonCyan,
                                modifier = Modifier.size(12.dp)
                            )
                            val speedStr = String.format(java.util.Locale.US, "%.2f", playbackSpeed).removeSuffix("0").removeSuffix(".0")
                            Text(
                                text = "Kecepatan ${speedStr}×",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = if (playbackSpeed != 1.0f) NeonCyan else TextSecondary,
                                    fontWeight = if (playbackSpeed != 1.0f) FontWeight.Bold else FontWeight.Normal,
                                    fontSize = 10.sp
                                )
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(6.dp))

                    // Pitch Badge (Interactive Pitch Control)
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = if (playbackPitch != 1.0f) PrimaryPurpleGlow.copy(alpha = 0.25f) else Color.White.copy(alpha = 0.06f),
                        border = if (playbackPitch != 1.0f) androidx.compose.foundation.BorderStroke(0.8.dp, PrimaryPurpleGlow) else null,
                        modifier = Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .clickable { showPlaybackPitchDialog = true }
                            .testTag("now_playing_badge_pitch")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Tune,
                                contentDescription = null,
                                tint = PrimaryPurpleGlow,
                                modifier = Modifier.size(12.dp)
                            )
                            val pitchStr = String.format(java.util.Locale.US, "%.2f", playbackPitch).removeSuffix("0").removeSuffix(".0")
                            val pitchText = if (playbackPitch == 1.0f) "Pitch Normal" else "Pitch ${pitchStr}×"
                            Text(
                                text = pitchText,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = if (playbackPitch != 1.0f) PrimaryPurpleGlow else TextSecondary,
                                    fontWeight = if (playbackPitch != 1.0f) FontWeight.Bold else FontWeight.Normal,
                                    fontSize = 10.sp
                                )
                            )
                        }
                    }

                    if (isBitPerfect) {
                        Spacer(modifier = Modifier.width(6.dp))
                        // Bit-Perfect Badge
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = LosslessGold.copy(alpha = 0.15f),
                            border = androidx.compose.foundation.BorderStroke(0.6.dp, LosslessGold)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.CheckCircle,
                                    contentDescription = null,
                                    tint = LosslessGold,
                                    modifier = Modifier.size(12.dp)
                                )
                                Text(
                                    text = "Bit-Perfect",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        color = LosslessGold,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 10.sp
                                    )
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(spacerSmall))

            // 5. Progress Bar (Slider & Timers: Current Time -------- Total Time)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp)
            ) {
                Slider(
                    value = effectivePosition.toFloat(),
                    onValueChange = { sliderPosition = it },
                    onValueChangeFinished = {
                        if (sliderPosition >= 0f) {
                            onSeekTo(sliderPosition.toLong())
                            sliderPosition = -1f
                        }
                    },
                    valueRange = 0f..(if (durationMs > 0) durationMs.toFloat() else 1f),
                    colors = SliderDefaults.colors(
                        thumbColor = PrimaryPurpleGlow,
                        activeTrackColor = PrimaryPurple,
                        inactiveTrackColor = BorderSubtle
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("now_playing_slider")
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = formatMs(effectivePosition),
                        style = MaterialTheme.typography.bodySmall.copy(color = TextMuted)
                    )
                    Text(
                        text = formatMs(durationMs),
                        style = MaterialTheme.typography.bodySmall.copy(color = TextMuted)
                    )
                }
            }

            Spacer(modifier = Modifier.height(if (isCompactHeight) 16.dp else 28.dp))

            // 6. Kontrol Musik (Shuffle • Previous • Play/Pause • Next • Repeat)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Shuffle Button
                IconButton(
                    onClick = onToggleShuffle,
                    modifier = Modifier.testTag("now_playing_shuffle")
                ) {
                    Icon(
                        imageVector = Icons.Default.Shuffle,
                        contentDescription = "Acak",
                        tint = if (isShuffle) NeonCyan else TextMuted
                    )
                }

                // Previous Button
                IconButton(
                    onClick = onPreviousClick,
                    modifier = Modifier
                        .size(52.dp)
                        .testTag("now_playing_prev")
                ) {
                    Icon(
                        imageVector = Icons.Default.SkipPrevious,
                        contentDescription = "Sebelumnya",
                        tint = TextPrimary,
                        modifier = Modifier.size(36.dp)
                    )
                }

                // Play / Pause FAB (Tombol terbesar di tengah)
                Box(
                    modifier = Modifier
                        .size(68.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.linearGradient(
                                listOf(PrimaryPurple, NeonCyan)
                            )
                        )
                        .clickable { onPlayPauseClick() }
                        .testTag("now_playing_main_play_pause"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = if (isPlaying) "Jeda" else "Putar",
                        tint = TextPrimary,
                        modifier = Modifier.size(36.dp)
                    )
                }

                // Next Button
                IconButton(
                    onClick = onNextClick,
                    modifier = Modifier
                        .size(52.dp)
                        .testTag("now_playing_next")
                ) {
                    Icon(
                        imageVector = Icons.Default.SkipNext,
                        contentDescription = "Selanjutnya",
                        tint = TextPrimary,
                        modifier = Modifier.size(36.dp)
                    )
                }

                // Repeat Mode Button
                IconButton(
                    onClick = onToggleRepeat,
                    modifier = Modifier.testTag("now_playing_repeat")
                ) {
                    val (icon, color) = when (repeatMode) {
                        RepeatMode.OFF -> Pair(Icons.Default.Repeat, TextMuted)
                        RepeatMode.ALL -> Pair(Icons.Default.Repeat, PrimaryPurpleGlow)
                        RepeatMode.ONE -> Pair(Icons.Default.RepeatOne, NeonCyan)
                    }
                    Icon(
                        imageVector = icon,
                        contentDescription = "Ulangi",
                        tint = color
                    )
                }
            }

            Spacer(modifier = Modifier.height(if (isCompactHeight) 14.dp else 24.dp))

            // 7. Panel Fitur (Di bagian paling bawah, tepat di atas gesture/navigation bar)
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("now_playing_floating_menu"),
                shape = RoundedCornerShape(22.dp),
                color = CardSurface.copy(alpha = 0.85f),
                border = androidx.compose.foundation.BorderStroke(1.dp, PrimaryPurpleGlow.copy(alpha = 0.4f)),
                shadowElevation = 6.dp
            ) {
                Row(
                    modifier = Modifier
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Kecepatan Chip
                    Surface(
                        modifier = Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .clickable { showPlaybackSpeedDialog = true }
                            .testTag("now_playing_shortcut_speed"),
                        color = if (playbackSpeed != 1.0f) NeonCyan.copy(alpha = 0.25f) else Color.White.copy(alpha = 0.08f),
                        border = if (playbackSpeed != 1.0f) androidx.compose.foundation.BorderStroke(1.dp, NeonCyan) else null,
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Speed,
                                contentDescription = null,
                                tint = NeonCyan,
                                modifier = Modifier.size(16.dp)
                            )
                            val speedLabel = String.format(java.util.Locale.US, "%.2f", playbackSpeed).removeSuffix("0").removeSuffix(".0") + "×"
                            Text(
                                text = "Kecepatan ($speedLabel)",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = TextPrimary,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 12.sp
                                )
                            )
                        }
                    }

                    // Equalizer Chip
                    Surface(
                        modifier = Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .clickable {
                                onDismiss()
                                onOpenEq()
                            }
                            .testTag("now_playing_shortcut_eq"),
                        color = Color.White.copy(alpha = 0.08f),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Equalizer,
                                contentDescription = null,
                                tint = NeonCyan,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Equalizer",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = TextPrimary,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 12.sp
                                )
                            )
                        }
                    }

                    // Lirik Chip
                    Surface(
                        modifier = Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .clickable { showCoverLyrics = !showCoverLyrics }
                            .testTag("now_playing_shortcut_lyrics"),
                        color = if (showCoverLyrics) PrimaryPurple.copy(alpha = 0.45f) else Color.White.copy(alpha = 0.08f),
                        border = if (showCoverLyrics) androidx.compose.foundation.BorderStroke(1.dp, NeonCyan) else null,
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Lyrics,
                                contentDescription = null,
                                tint = PrimaryPurpleGlow,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Lirik",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = TextPrimary,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 12.sp
                                )
                            )
                        }
                    }

                    // Timer Tidur Chip
                    Surface(
                        modifier = Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .clickable { showSleepTimerDialog = true }
                            .testTag("now_playing_shortcut_sleep_timer"),
                        color = if (sleepTimerRemainingMs != null) NeonCyan.copy(alpha = 0.25f) else Color.White.copy(alpha = 0.08f),
                        border = if (sleepTimerRemainingMs != null) androidx.compose.foundation.BorderStroke(1.dp, NeonCyan) else null,
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Bedtime,
                                contentDescription = null,
                                tint = if (sleepTimerRemainingMs != null) NeonCyan else LosslessGold,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = if (sleepTimerRemainingMs != null) formatSleepTimerMs(sleepTimerRemainingMs) else "Timer Tidur",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = if (sleepTimerRemainingMs != null) NeonCyan else TextPrimary,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 12.sp
                                )
                            )
                        }
                    }

                    // Mode Pemutaran Chip
                    Surface(
                        modifier = Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .clickable { showPlaybackModeDialog = true }
                            .testTag("now_playing_mode_badge"),
                        color = Color.White.copy(alpha = 0.08f),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            val modeIcon = when (currentPlaybackMode) {
                                PlaybackMode.SEQUENTIAL -> Icons.Default.Repeat
                                PlaybackMode.SHUFFLE -> Icons.Default.Shuffle
                                PlaybackMode.REPEAT_ONE -> Icons.Default.RepeatOne
                                PlaybackMode.REPEAT_OFF -> Icons.Default.TrendingFlat
                            }
                            Icon(
                                imageVector = modeIcon,
                                contentDescription = null,
                                tint = NeonCyan,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = currentPlaybackMode.title,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = TextPrimary,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 12.sp
                                )
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(spacerSmall))
        }
    }

    // Audio Output Device Picker Dialog
    if (showOutputDeviceDialog) {
        AlertDialog(
            onDismissRequest = { showOutputDeviceDialog = false },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.VolumeUp,
                        contentDescription = null,
                        tint = NeonCyan,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Pilih Output Suara",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary
                        )
                    )
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    connectedAudioDevices.forEach { dev ->
                        val isSelected = dev.id == selectedAudioDevice?.id
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    onSelectAudioDevice(dev)
                                    showOutputDeviceDialog = false
                                },
                            color = if (isSelected) PrimaryPurpleGlow.copy(alpha = 0.25f) else CardSurface,
                            border = androidx.compose.foundation.BorderStroke(
                                1.dp,
                                if (isSelected) NeonCyan else BorderSubtle
                            ),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(
                                    imageVector = dev.icon,
                                    contentDescription = null,
                                    tint = if (isSelected) NeonCyan else TextSecondary,
                                    modifier = Modifier.size(22.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = dev.name,
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                            color = if (isSelected) TextPrimary else TextSecondary
                                        )
                                    )
                                    Text(
                                        text = dev.typeName,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            color = TextMuted,
                                            fontSize = 10.sp
                                        )
                                    )
                                }
                                if (isSelected) {
                                    Icon(
                                        imageVector = Icons.Default.Check,
                                        contentDescription = "Aktif",
                                        tint = NeonCyan,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showOutputDeviceDialog = false }) {
                    Text("Batal", color = TextSecondary)
                }
            },
            containerColor = CardSurface
        )
    }

    if (showSleepTimerDialog) {
        SleepTimerDialog(
            remainingMs = sleepTimerRemainingMs,
            onSetSleepTimer = onSetSleepTimer,
            onCancelSleepTimer = onCancelSleepTimer,
            onDismiss = { showSleepTimerDialog = false }
        )
    }

    if (showPlaybackModeDialog) {
        PlaybackModeDialog(
            currentMode = currentPlaybackMode,
            onSelectMode = onSetPlaybackMode,
            onDismiss = { showPlaybackModeDialog = false }
        )
    }

    if (showPlaybackSpeedDialog) {
        PlaybackSpeedDialog(
            currentSpeed = playbackSpeed,
            onSpeedSelected = onSetPlaybackSpeed,
            onDismiss = { showPlaybackSpeedDialog = false }
        )
    }

    if (showPlaybackPitchDialog) {
        PlaybackPitchDialog(
            currentPitch = playbackPitch,
            onPitchSelected = onSetPlaybackPitch,
            onDismiss = { showPlaybackPitchDialog = false }
        )
    }
}
