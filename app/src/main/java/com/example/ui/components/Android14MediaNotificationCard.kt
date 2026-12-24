package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import coil.compose.AsyncImage
import com.example.model.Song
import com.example.player.AudioOutputDeviceModel
import com.example.util.MonetColorExtractor

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
fun Android14MediaNotificationCard(
    song: Song?,
    isPlaying: Boolean,
    progressMs: Long,
    durationMs: Long,
    selectedAudioDevice: AudioOutputDeviceModel?,
    connectedAudioDevices: List<AudioOutputDeviceModel> = emptyList(),
    onSelectAudioDevice: (AudioOutputDeviceModel) -> Unit = {},
    onPlayPauseClick: () -> Unit,
    onNextClick: () -> Unit,
    onPreviousClick: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onDismissClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (song == null) return

    val context = LocalContext.current
    var showDevicePicker by remember { mutableStateOf(false) }

    // Monet dynamic color extraction from artwork/song
    val palette = remember(song) {
        MonetColorExtractor.extractPaletteFromSong(context, song)
    }

    // Smooth color animation (350ms)
    val animatedBgColor by animateColorAsState(
        targetValue = palette.backgroundColor,
        animationSpec = tween(350),
        label = "animatedBgColor"
    )
    val animatedSurfaceColor by animateColorAsState(
        targetValue = palette.surfaceColor,
        animationSpec = tween(350),
        label = "animatedSurfaceColor"
    )
    val animatedAccentColor by animateColorAsState(
        targetValue = palette.primaryAccent,
        animationSpec = tween(350),
        label = "animatedAccentColor"
    )
    val animatedTextColorPrimary by animateColorAsState(
        targetValue = palette.textColorPrimary,
        animationSpec = tween(350),
        label = "animatedTextColorPrimary"
    )
    val animatedTextColorSecondary by animateColorAsState(
        targetValue = palette.textColorSecondary,
        animationSpec = tween(350),
        label = "animatedTextColorSecondary"
    )

    // Format progress & duration
    val progressSec = (progressMs / 1000).toInt()
    val durationSec = (durationMs / 1000).toInt()

    fun formatTime(sec: Int): String {
        val m = sec / 60
        val s = sec % 60
        return "%d:%02d".format(m, s)
    }

    // Modern Android 13/14 Media Notification Panel Card
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .shadow(elevation = 8.dp, shape = RoundedCornerShape(24.dp), clip = false)
            .clip(RoundedCornerShape(24.dp))
            .border(
                width = 1.dp,
                color = animatedAccentColor.copy(alpha = 0.25f),
                shape = RoundedCornerShape(24.dp)
            )
            .testTag("android_14_media_notification_card"),
        color = animatedBgColor
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            // TOP ROW: Music Player Label (left) & Output Device Pill (right)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Top-Left: Small Music Player Label (Poweramp style)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Rounded.PauseCircleFilled else Icons.Rounded.PlayCircleFilled,
                        contentDescription = null,
                        tint = animatedAccentColor,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "AuraAudio Player",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = animatedTextColorSecondary
                    )
                }

                // Top-Right: Output Device Selector Outlined Pill Button
                Surface(
                    onClick = { showDevicePicker = true },
                    shape = RoundedCornerShape(16.dp),
                    color = animatedSurfaceColor.copy(alpha = 0.6f),
                    border = androidx.compose.foundation.BorderStroke(
                        0.8.dp,
                        animatedAccentColor.copy(alpha = 0.4f)
                    ),
                    modifier = Modifier.testTag("notification_device_selector_pill")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = when {
                                selectedAudioDevice?.name?.contains("Bluetooth", ignoreCase = true) == true -> Icons.Rounded.Bluetooth
                                selectedAudioDevice?.name?.contains("Head", ignoreCase = true) == true -> Icons.Rounded.Headphones
                                else -> Icons.Rounded.Speaker
                            },
                            contentDescription = "Output Audio",
                            tint = animatedAccentColor,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = selectedAudioDevice?.name ?: "Speaker HP",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = animatedTextColorPrimary
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // MAIN ROW: Album Artwork (Left ~56x56dp) + Song Title & Artist (Right)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Artwork 56x56dp
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(animatedSurfaceColor),
                    contentAlignment = Alignment.Center
                ) {
                    val artModel = song.albumArtUri ?: song.path.ifBlank { song.uri }
                    AsyncImage(
                        model = artModel,
                        contentDescription = "Album Art",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop,
                        error = rememberVectorPainter(Icons.Default.MusicNote)
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                // Song Title (Marquee) & Artist Name
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = song.title,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = animatedTextColorPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.basicMarquee()
                    )

                    Spacer(modifier = Modifier.height(2.dp))

                    Text(
                        text = song.artist,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Normal,
                        color = animatedTextColorSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // PROGRESS ROW: Full-Width Progress Slider with Circular Thumb
            var isUserDragging by remember { mutableStateOf(false) }
            var dragPosition by remember { androidx.compose.runtime.mutableLongStateOf(0L) }

            val currentProgressValue = if (isUserDragging) dragPosition.toFloat() else progressMs.toFloat()
            val maxProgressValue = durationMs.coerceAtLeast(1L).toFloat()

            Slider(
                value = currentProgressValue.coerceIn(0f, maxProgressValue),
                onValueChange = {
                    isUserDragging = true
                    dragPosition = it.toLong()
                },
                onValueChangeFinished = {
                    onSeekTo(dragPosition)
                    isUserDragging = false
                },
                valueRange = 0f..maxProgressValue,
                colors = SliderDefaults.colors(
                    thumbColor = animatedAccentColor,
                    activeTrackColor = animatedAccentColor,
                    inactiveTrackColor = animatedAccentColor.copy(alpha = 0.25f)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(24.dp)
                    .testTag("notification_progress_slider")
            )

            // Elapsed Time (left) & Duration (right)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = formatTime((currentProgressValue / 1000).toInt()),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    color = animatedTextColorSecondary
                )
                Text(
                    text = formatTime(durationSec),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    color = animatedTextColorSecondary
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            // BOTTOM CONTROL BUTTONS ROW: Previous, Play/Pause (larger), Next, Close (X)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Dismiss / Close (X)
                IconButton(
                    onClick = onDismissClick,
                    modifier = Modifier.testTag("notification_dismiss_btn")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Tutup Panel Notifikasi",
                        tint = animatedTextColorSecondary,
                        modifier = Modifier.size(22.dp)
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // Previous
                    IconButton(
                        onClick = onPreviousClick,
                        modifier = Modifier.testTag("notification_prev_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SkipPrevious,
                            contentDescription = "Sebelumnya",
                            tint = animatedTextColorPrimary,
                            modifier = Modifier.size(32.dp)
                        )
                    }

                    // Play/Pause Button (Larger ~48dp)
                    Surface(
                        onClick = onPlayPauseClick,
                        shape = CircleShape,
                        color = animatedAccentColor,
                        shadowElevation = 4.dp,
                        modifier = Modifier
                            .size(52.dp)
                            .testTag("notification_play_pause_btn")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = if (isPlaying) "Jeda" else "Putar",
                                tint = if (palette.isDarkBg) Color(0xFF121212) else Color.White,
                                modifier = Modifier.size(32.dp)
                            )
                        }
                    }

                    // Next
                    IconButton(
                        onClick = onNextClick,
                        modifier = Modifier.testTag("notification_next_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SkipNext,
                            contentDescription = "Selanjutnya",
                            tint = animatedTextColorPrimary,
                            modifier = Modifier.size(32.dp)
                        )
                    }
                }

                // Output Device Picker Dialog Trigger Button
                IconButton(
                    onClick = { showDevicePicker = true },
                    modifier = Modifier.testTag("notification_device_dialog_btn")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Devices,
                        contentDescription = "Perangkat Audio",
                        tint = animatedTextColorSecondary,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }
    }

    // Audio Output Device Selector Dialog
    if (showDevicePicker) {
        AlertDialog(
            onDismissRequest = { showDevicePicker = false },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.SpeakerGroup, contentDescription = null, tint = animatedAccentColor)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Pilih Perangkat Audio Output", color = animatedTextColorPrimary, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val devices = if (connectedAudioDevices.isNotEmpty()) connectedAudioDevices else listOf(
                        AudioOutputDeviceModel(
                            id = "speaker_default",
                            name = "Speaker Internal Smartphone",
                            typeName = "Speaker",
                            icon = Icons.Rounded.Speaker,
                            isExternal = false
                        )
                    )

                    devices.forEach { device ->
                        val isSelected = selectedAudioDevice?.name == device.name
                        Surface(
                            onClick = {
                                onSelectAudioDevice(device)
                                showDevicePicker = false
                            },
                            shape = RoundedCornerShape(12.dp),
                            color = if (isSelected) animatedAccentColor.copy(alpha = 0.25f) else animatedSurfaceColor,
                            border = androidx.compose.foundation.BorderStroke(
                                1.dp,
                                if (isSelected) animatedAccentColor else Color.Transparent
                            )
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = when {
                                            device.name.contains("Bluetooth", true) -> Icons.Rounded.Bluetooth
                                            device.name.contains("Head", true) -> Icons.Rounded.Headphones
                                            else -> Icons.Rounded.Speaker
                                        },
                                        contentDescription = null,
                                        tint = if (isSelected) animatedAccentColor else animatedTextColorSecondary
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text(
                                        text = device.name,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                        color = animatedTextColorPrimary,
                                        fontSize = 13.sp
                                    )
                                }

                                if (isSelected) {
                                    Icon(Icons.Rounded.Check, contentDescription = "Terpilih", tint = animatedAccentColor)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showDevicePicker = false }) {
                    Text("Tutup", color = animatedAccentColor)
                }
            },
            containerColor = animatedBgColor
        )
    }
}
