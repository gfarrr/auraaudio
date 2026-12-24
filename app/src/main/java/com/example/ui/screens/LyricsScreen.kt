package com.example.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Lyrics
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.LrcLine
import com.example.model.Song
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.theme.*
import com.example.util.LyricsTranslator

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LyricsScreen(
    song: Song?,
    lyricsLines: List<LrcLine>,
    currentPositionFlow: kotlinx.coroutines.flow.StateFlow<Long>,
    isFetchingLyrics: Boolean,
    onSeekTo: (Long) -> Unit,
    onSyncOnlineClick: () -> Unit,
    onUpdateManualLyrics: (songId: Long, lyricsText: String) -> Unit,
    translationLanguage: String = "id",
    onTranslationLanguageChange: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    var showEditDialog by remember { mutableStateOf(false) }
    var manualLyricsInput by remember { mutableStateOf("") }
    var showLangMenu by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
            .testTag("lyrics_screen")
    ) {
        Spacer(modifier = Modifier.height(16.dp))

        // Top Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Lirik",
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary
                    )
                )
                Text(
                    text = "Sinkron otomatis.",
                    style = MaterialTheme.typography.bodySmall.copy(color = TextSecondary),
                    maxLines = 1
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Translation Language Button
                Box {
                    IconButton(
                        onClick = { showLangMenu = true },
                        modifier = Modifier.testTag("translate_lyrics_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Translate,
                            contentDescription = "Terjemahkan Lirik",
                            tint = if (translationLanguage != "none") NeonPink else TextMuted
                        )
                    }

                    DropdownMenu(
                        expanded = showLangMenu,
                        onDismissRequest = { showLangMenu = false },
                        modifier = Modifier.background(CardSurfaceElevated)
                    ) {
                        LyricsTranslator.SUPPORTED_LANGUAGES.forEach { lang ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = lang.displayName,
                                        color = if (lang.code == translationLanguage) NeonCyan else TextPrimary,
                                        fontWeight = if (lang.code == translationLanguage) FontWeight.Bold else FontWeight.Normal
                                    )
                                },
                                onClick = {
                                    showLangMenu = false
                                    onTranslationLanguageChange(lang.code)
                                }
                            )
                        }
                    }
                }

                // Online Sync Button
                IconButton(
                    onClick = onSyncOnlineClick,
                    enabled = song != null && !isFetchingLyrics,
                    modifier = Modifier.testTag("sync_online_lyrics_btn")
                ) {
                    if (isFetchingLyrics) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), color = NeonCyan, strokeWidth = 2.dp)
                    } else {
                        Icon(
                            imageVector = Icons.Default.CloudDownload,
                            contentDescription = "Sinkronkan Lirik Online",
                            tint = NeonCyan
                        )
                    }
                }

                // Edit Manual Button
                IconButton(
                    onClick = {
                        manualLyricsInput = song?.lyrics ?: ""
                        showEditDialog = true
                    },
                    enabled = song != null,
                    modifier = Modifier.testTag("edit_lyrics_btn")
                ) {
                    Icon(
                        imageVector = Icons.Default.Edit,
                        contentDescription = "Edit Lirik Manual",
                        tint = PrimaryPurpleGlow
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        if (song == null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                Text("Putar lagu untuk menampilkan lirik otomatis", color = TextSecondary)
            }
        } else if (lyricsLines.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Default.Lyrics, contentDescription = null, tint = TextMuted, modifier = Modifier.size(56.dp))
                    Spacer(modifier = Modifier.height(12.dp))
                    Text("Lirik Belum Tersedia", style = MaterialTheme.typography.titleMedium.copy(color = TextSecondary))
                    Spacer(modifier = Modifier.height(8.dp))
                    Button(
                        onClick = onSyncOnlineClick,
                        colors = ButtonDefaults.buttonColors(containerColor = PrimaryPurple),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Cari & Sinkronkan Lirik Online (LRCLIB Open Database)", color = TextPrimary)
                    }
                }
            }
        } else {
            // Synchronized lines: leaf collects position so the header and
            // surrounding screen do not recompose on every position tick.
            SyncedLyricsList(
                lyricsLines = lyricsLines,
                currentPositionFlow = currentPositionFlow,
                onSeekTo = onSeekTo,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            )
        }
    }

    // Manual Edit Lyrics Dialog
    if (showEditDialog && song != null) {
        AlertDialog(
            onDismissRequest = { showEditDialog = false },
            title = { Text("Edit / Paste Lirik (Format LRC / Text)", color = TextPrimary) },
            text = {
                OutlinedTextField(
                    value = manualLyricsInput,
                    onValueChange = { manualLyricsInput = it },
                    placeholder = { Text("[00:12.34] Lirik lagu di sini...", color = TextMuted) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(200.dp)
                        .testTag("lyrics_manual_input"),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary,
                        focusedBorderColor = PrimaryPurple,
                        unfocusedBorderColor = BorderSubtle
                    )
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onUpdateManualLyrics(song.id, manualLyricsInput)
                        showEditDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryPurple)
                ) {
                    Text("Simpan Lirik", color = TextPrimary)
                }
            },
            dismissButton = {
                TextButton(onClick = { showEditDialog = false }) {
                    Text("Batal", color = TextSecondary)
                }
            },
            containerColor = CardSurface
        )
    }
}


/** Leaf synced-lyrics list: only this composable collects playback position. */
@Composable
private fun SyncedLyricsList(
    lyricsLines: List<LrcLine>,
    currentPositionFlow: kotlinx.coroutines.flow.StateFlow<Long>,
    onSeekTo: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val currentPositionMs by currentPositionFlow.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()

    val activeIndex = remember(lyricsLines, currentPositionMs) {
        if (lyricsLines.isEmpty()) -1
        else {
            val idx = lyricsLines.indexOfLast { it.timeMs <= currentPositionMs }
            if (idx >= 0) idx else 0
        }
    }

    LaunchedEffect(activeIndex) {
        if (activeIndex >= 0 && activeIndex < lyricsLines.size) {
            listState.animateScrollToItem(
                index = activeIndex,
                scrollOffset = -220
            )
        }
    }

    LazyColumn(
        state = listState,
        modifier = modifier,
        contentPadding = PaddingValues(vertical = 120.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        itemsIndexed(lyricsLines) { index, line ->
            val isActive = index == activeIndex

            val animatedScale by animateFloatAsState(
                targetValue = if (isActive) 1.12f else 0.94f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessLow
                ),
                label = "lyricScale"
            )

            val animatedAlpha by animateFloatAsState(
                targetValue = if (isActive) 1f else 0.45f,
                animationSpec = tween(durationMillis = 300),
                label = "lyricAlpha"
            )

            val animatedColor by animateColorAsState(
                targetValue = if (isActive) SenjaCyanLight else TextSecondary,
                animationSpec = tween(durationMillis = 300),
                label = "lyricColor"
            )

            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .scale(animatedScale)
                    .alpha(animatedAlpha)
                    .then(
                        if (isActive) Modifier.senjaGlass(RoundedCornerShape(18.dp), tintAlpha = 0.42f, borderBrush = GlassBorderBrush)
                        else Modifier.clip(RoundedCornerShape(18.dp))
                    )
                    .clickable {
                        if (line.timeMs > 0) {
                            onSeekTo(line.timeMs)
                        }
                    }
                    .testTag("lyric_line_$index"),
                color = Color.Transparent,
                shadowElevation = 0.dp
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = line.text,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = if (isActive) FontWeight.ExtraBold else FontWeight.Medium,
                            color = animatedColor,
                            fontSize = if (isActive) 21.sp else 16.sp,
                            textAlign = TextAlign.Center
                        )
                    )
                    if (!line.translation.isNullOrEmpty()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = line.translation,
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontWeight = FontWeight.Normal,
                                color = if (isActive) SenjaOrange.copy(alpha = 0.95f) else TextMuted,
                                fontSize = if (isActive) 14.sp else 12.sp,
                                textAlign = TextAlign.Center
                            )
                        )
                    }
                }
            }
        }
    }
}
