package com.example.ui

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.ripple
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import kotlin.math.absoluteValue
import com.example.model.Song
import com.example.model.EqPreset
import com.example.ui.components.*
import com.example.ui.screens.*
import com.example.ui.theme.*
import com.example.ui.viewmodel.MusicViewModel

data class NavTabItem(
    val title: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AuraApp(viewModel: MusicViewModel) {
    val loadingState by viewModel.loadingState.collectAsStateWithLifecycle()
    var isSplashScreenVisible by remember { mutableStateOf(true) }

    val allSongs by viewModel.allSongs.collectAsStateWithLifecycle()
    val playlists by viewModel.playlists.collectAsStateWithLifecycle()
    val currentSong by viewModel.currentSong.collectAsStateWithLifecycle()
    val isPlaying by viewModel.isPlaying.collectAsStateWithLifecycle()
    // fftBands/currentPosition are intentionally NOT collected here: they emit
    // at frame rate and would recompose the whole UI. Leaf composables
    // (visualizer, seekbar, mini player, synced lyrics) collect the flows.
    val durationMs by viewModel.duration.collectAsStateWithLifecycle()

    val selectedTab by viewModel.selectedTab.collectAsStateWithLifecycle()
    val isFullPlayerVisible by viewModel.isFullPlayerVisible.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val selectedFormatFilter by viewModel.selectedFormatFilter.collectAsStateWithLifecycle()
    val selectedFolderFilter by viewModel.selectedFolderFilter.collectAsStateWithLifecycle()
    val availableFolders by viewModel.availableFolders.collectAsStateWithLifecycle()

    val repeatMode by viewModel.repeatMode.collectAsStateWithLifecycle()
    val isShuffle by viewModel.isShuffle.collectAsStateWithLifecycle()
    val currentPlaybackMode by viewModel.currentPlaybackMode.collectAsStateWithLifecycle()
    val sleepTimerRemainingMs by viewModel.sleepTimerRemainingMs.collectAsStateWithLifecycle()

    val isBitPerfect by viewModel.isBitPerfect.collectAsStateWithLifecycle()
    val bandGains by viewModel.bandGains.collectAsStateWithLifecycle()
    val bassBoost by viewModel.bassBoost.collectAsStateWithLifecycle()
    val trebleBoost by viewModel.trebleBoost.collectAsStateWithLifecycle()
    val currentPreset by viewModel.currentPreset.collectAsStateWithLifecycle()
    val customEqPresets by viewModel.customEqPresets.collectAsStateWithLifecycle()
    val pinnedPresetNames by viewModel.pinnedPresetNames.collectAsStateWithLifecycle()
    val favoritePresetNames by viewModel.favoritePresetNames.collectAsStateWithLifecycle()

    val newDeviceEvent by viewModel.newDeviceDetectedEvent.collectAsStateWithLifecycle()
    val autoSwitchNotification by viewModel.autoSwitchNotification.collectAsStateWithLifecycle()
    val autoLearnSuggestion by viewModel.autoLearnSuggestion.collectAsStateWithLifecycle()

    var showQuickSwitchSheet by remember { mutableStateOf(false) }
    var showEarCalibrationDialog by remember { mutableStateOf(false) }

    val hasExternalAudioDevice by viewModel.hasExternalAudioDevice.collectAsStateWithLifecycle()
    val connectedAudioDevices by viewModel.connectedAudioDevices.collectAsStateWithLifecycle()
    val selectedAudioDevice by viewModel.selectedAudioDevice.collectAsStateWithLifecycle()

    val customFolders by viewModel.customFolders.collectAsStateWithLifecycle()

    val lyricsLines by viewModel.lyricsLines.collectAsStateWithLifecycle()
    val isFetchingLyrics by viewModel.isFetchingLyrics.collectAsStateWithLifecycle()
    val isLightTheme by viewModel.isLightTheme.collectAsStateWithLifecycle()
    val translationLanguage by viewModel.translationLanguage.collectAsStateWithLifecycle()
    val audioEngineMode by viewModel.audioEngineMode.collectAsStateWithLifecycle()
    val playbackSpeed by viewModel.playbackSpeed.collectAsStateWithLifecycle()
    val playbackPitch by viewModel.playbackPitch.collectAsStateWithLifecycle()

    val navTabs = remember {
        listOf(
            NavTabItem("Lagu", Icons.Default.LibraryMusic, Icons.Outlined.LibraryMusic, "nav_tab_songs"),
            NavTabItem("Playlist", Icons.Default.QueueMusic, Icons.Outlined.QueueMusic, "nav_tab_playlist"),
            NavTabItem("Equalizer", Icons.Default.Equalizer, Icons.Outlined.Equalizer, "nav_tab_eq"),
            NavTabItem("Lirik", Icons.Default.Lyrics, Icons.Outlined.Lyrics, "nav_tab_lyrics"),
            NavTabItem("Pengaturan", Icons.Default.Settings, Icons.Outlined.Settings, "nav_tab_settings")
        )
    }

    val coroutineScope = rememberCoroutineScope()
    val pagerState = rememberPagerState(initialPage = selectedTab, pageCount = { navTabs.size })

    // Remembered stable callbacks to prevent screen recomposition loops
    val onSearchQueryChange = remember(viewModel) { { query: String -> viewModel.setSearchQuery(query) } }
    val onFilterChange = remember(viewModel) { { filter: String -> viewModel.setFormatFilter(filter) } }
    val onFolderChange = remember(viewModel) { { folder: String -> viewModel.setFolderFilter(folder) } }
    val onSongClick = remember(viewModel) { { song: Song -> viewModel.playSong(song) } }
    val onToggleFavorite = remember(viewModel) { { song: Song -> viewModel.toggleFavorite(song) } }
    val onAddSongToPlaylist = remember(viewModel) { { pId: Long, sId: Long -> viewModel.addSongToPlaylist(pId, sId) } }
    val onDeleteSong = remember(viewModel) { { song: Song, del: Boolean -> viewModel.deleteSong(song, del) } }
    val onRescanClick = remember(viewModel) { { viewModel.scanDeviceSongs() } }
    val onOpenLyricsForSong = remember(viewModel) { { song: Song ->
        viewModel.playSong(song)
        viewModel.setSelectedTab(3)
    } }
    val onAddCustomFolderPath = remember(viewModel) { { path: String -> viewModel.addCustomFolderPath(path) } }
    val onAddCustomFolderUri = remember(viewModel) { { uri: android.net.Uri -> viewModel.addCustomFolderUri(uri) } }
    val onRemoveCustomFolder = remember(viewModel) { { id: String -> viewModel.removeCustomFolder(id) } }
    val onSelectAudioDevice = remember(viewModel) { { dev: com.example.player.AudioOutputDeviceModel -> viewModel.selectAudioDevice(dev) } }
    val onPlayPauseClick = remember(viewModel) { { viewModel.togglePlayPause() } }
    val onNextClick = remember(viewModel) { { viewModel.nextSong() } }
    val onPreviousClick = remember(viewModel) { { viewModel.previousSong() } }
    val onSeekTo = remember(viewModel) { { pos: Long -> viewModel.seekTo(pos) } }

    val onCreatePlaylist = remember(viewModel) { { name: String -> viewModel.createPlaylist(name) } }
    val onDeletePlaylist = remember(viewModel) { { pId: Long -> viewModel.deletePlaylist(pId) } }
    val onRemoveSongFromPlaylist = remember(viewModel) { { pId: Long, sId: Long -> viewModel.removeSongFromPlaylist(pId, sId) } }
    val onPlayPlaylist = remember(viewModel) { { songs: List<Song>, idx: Int -> viewModel.playPlaylist(songs, idx) } }

    val onPresetSelect = remember(viewModel) { { preset: EqPreset -> viewModel.applyPreset(preset) } }
    val onBandGainChange = remember(viewModel) { { idx: Int, gain: Float -> viewModel.setBandGain(idx, gain) } }
    val onBassBoostChange = remember(viewModel) { { boost: Int -> viewModel.setBassBoost(boost) } }
    val onTrebleBoostChange = remember(viewModel) { { boost: Int -> viewModel.setTrebleBoost(boost) } }
    val onBitPerfectChange = remember(viewModel) { { bit: Boolean -> viewModel.setBitPerfectMode(bit) } }
    val onSaveCustomPreset = remember(viewModel) { { name: String -> viewModel.saveCustomPreset(name) } }
    val onUpdateCustomPresetGains = remember(viewModel) { { name: String -> viewModel.updateCustomPresetGains(name) } }
    val onRenameCustomPreset = remember(viewModel) { { oldName: String, newName: String -> viewModel.renameCustomPreset(oldName, newName) } }
    val onDuplicatePreset = remember(viewModel) { { preset: EqPreset -> viewModel.duplicatePreset(preset) } }
    val onDeleteCustomPreset = remember(viewModel) { { name: String -> viewModel.deleteCustomPreset(name) } }
    val onTogglePinPreset = remember(viewModel) { { name: String -> viewModel.togglePinPreset(name) } }
    val onToggleFavoritePreset = remember(viewModel) { { name: String -> viewModel.toggleFavoritePreset(name) } }
    val onResetToFlat = remember(viewModel) { { viewModel.resetToFlat() } }

    val onSyncOnlineClick = remember(viewModel) { { viewModel.fetchOnlineLyrics() } }
    val onUpdateManualLyrics = remember(viewModel) { { sId: Long, text: String -> viewModel.updateManualLyrics(sId, text) } }
    val onTranslationLanguageChange = remember(viewModel) { { lang: String -> viewModel.setTranslationLanguage(lang) } }

    val onSetSleepTimer = remember(viewModel) { { min: Int -> viewModel.setSleepTimerInMinutes(min) } }
    val onCancelSleepTimer = remember(viewModel) { { viewModel.cancelSleepTimer() } }
    val onToggleLightTheme = remember(viewModel) { { light: Boolean -> viewModel.toggleLightTheme(light) } }
    val onAudioEngineModeChange = remember(viewModel) { { mode: com.example.player.AudioOutputEngineMode -> viewModel.setAudioEngineMode(mode) } }
    val onSetPlaybackSpeed = remember(viewModel) { { speed: Float -> viewModel.setPlaybackSpeed(speed) } }
    val onToggleRepeat = remember(viewModel) { { viewModel.toggleRepeatMode() } }
    val onToggleShuffle = remember(viewModel) { { viewModel.toggleShuffle() } }
    val onOpenEq = remember(viewModel) { { viewModel.setSelectedTab(2) } }
    val onOpenLyrics = remember(viewModel) { { viewModel.setSelectedTab(3) } }
    val onSetPlaybackMode = remember(viewModel) { { mode: com.example.ui.viewmodel.PlaybackMode -> viewModel.setPlaybackMode(mode) } }
    val onDismissFullPlayer = remember(viewModel) { { viewModel.setFullPlayerVisible(false) } }
    val onPlayQueueSong = remember(viewModel) { { song: Song -> viewModel.playSong(song, viewModel.queue.value) } }
    val onFftVisibilityChange = remember(viewModel) { { visible: Boolean -> viewModel.setFftVisible(visible) } }
    
    // Smoothly animate to selected tab when changed externally
    LaunchedEffect(selectedTab) {
        if (pagerState.currentPage != selectedTab && !pagerState.isScrollInProgress) {
            pagerState.animateScrollToPage(selectedTab, animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing))
        }
    }

    // Sync tab state only after swipe gesture settles
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.settledPage }.collect { page ->
            if (selectedTab != page) {
                viewModel.setSelectedTab(page)
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .then(if (isLightTheme) Modifier.background(AmoledBackground) else Modifier.senjaBackdrop())
    ) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
        containerColor = Color.Transparent,
        bottomBar = {
            AnimatedVisibility(
                visible = !isFullPlayerVisible,
                enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
                exit = slideOutVertically(targetOffsetY = { it }) + fadeOut()
            ) {
                Column(
                    modifier = Modifier
                        .windowInsetsPadding(WindowInsets.navigationBars)
                ) {
                // Persistent Mini Player Floating bar at bottom
                val displaySong = currentSong ?: allSongs.firstOrNull()
                if (displaySong != null) {
                    MiniPlayer(
                        song = displaySong,
                        isPlaying = isPlaying,
                        currentPositionFlow = viewModel.currentPosition,
                        hasCurrentSong = currentSong != null,
                        durationMs = if (currentSong != null) durationMs else displaySong.duration,
                        onPlayPauseClick = {
                            if (currentSong == null) {
                                viewModel.playSong(displaySong)
                            } else {
                                viewModel.togglePlayPause()
                            }
                        },
                        onNextClick = { viewModel.nextSong() },
                        onClick = {
                            if (currentSong == null) {
                                viewModel.playSong(displaySong)
                            }
                            viewModel.setFullPlayerVisible(true)
                        }
                    )
                }

                // Minimalist Poweramp-inspired Floating Bottom Navigation Bar (No labels, compact height 66dp)
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                        .height(66.dp)
                        .senjaGlass(RoundedCornerShape(24.dp), tintAlpha = 0.62f, borderBrush = GlassBorderBrush),
                    shape = RoundedCornerShape(24.dp),
                    color = Color.Transparent,
                    shadowElevation = 0.dp,
                    tonalElevation = 0.dp
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 8.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        navTabs.forEachIndexed { index, tab ->
                            val isSelected = selectedTab == index
                            val iconScale by animateFloatAsState(
                                targetValue = if (isSelected) 1.18f else 1.0f,
                                animationSpec = spring(
                                    dampingRatio = Spring.DampingRatioMediumBouncy,
                                    stiffness = Spring.StiffnessMedium
                                ),
                                label = "nav_icon_scale"
                            )
                            val iconColor by animateColorAsState(
                                targetValue = if (isSelected) SenjaCyanLight else Color.White.copy(alpha = 0.60f),
                                animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing),
                                label = "nav_icon_color"
                            )

                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .clip(RoundedCornerShape(16.dp))
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = ripple(bounded = false, radius = 24.dp)
                                    ) {
                                        viewModel.setSelectedTab(index)
                                    }
                                    .testTag(tab.testTag),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (isSelected) {
                                            Box(
                                                modifier = Modifier
                                                    .size(38.dp)
                                                    .clip(CircleShape)
                                                    .background(Brush.linearGradient(listOf(SenjaCyan.copy(alpha = 0.30f), SenjaOrange.copy(alpha = 0.30f))))
                                            )
                                        }
                                        Icon(
                                            imageVector = if (isSelected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = tab.title,
                                            tint = iconColor,
                                            modifier = Modifier
                                                .size(24.dp)
                                                .graphicsLayer {
                                                    scaleX = iconScale
                                                    scaleY = iconScale
                                                }
                                        )
                                    }

                                    if (isSelected) {
                                        Spacer(modifier = Modifier.height(3.dp))
                                        Box(
                                            modifier = Modifier
                                                .width(12.dp)
                                                .height(2.5.dp)
                                                .clip(RoundedCornerShape(1.5.dp))
                                                .background(SenjaGradientBrush)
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
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            HorizontalPager(
                state = pagerState,
                userScrollEnabled = true,
                beyondViewportPageCount = 0,
                modifier = Modifier.fillMaxSize()
            ) { page ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val pageOffset = ((pagerState.currentPage - page) + pagerState.currentPageOffsetFraction).absoluteValue
                            val pageScale = lerp(0.985f, 1.0f, 1f - pageOffset.coerceIn(0f, 1f))
                            val pageAlpha = lerp(0.85f, 1.0f, 1f - pageOffset.coerceIn(0f, 1f))
                            scaleX = pageScale
                            scaleY = pageScale
                            alpha = pageAlpha
                        }
                ) {
                    when (page) {
                        0 -> SongsScreen(
                            songs = allSongs,
                            currentSong = currentSong,
                            isPlaying = isPlaying,
                            searchQuery = searchQuery,
                            selectedFilter = selectedFormatFilter,
                            availableFolders = availableFolders,
                            selectedFolder = selectedFolderFilter,
                            playlists = playlists,
                            onSearchQueryChange = onSearchQueryChange,
                            onFilterChange = onFilterChange,
                            onFolderChange = onFolderChange,
                            onSongClick = onSongClick,
                            onToggleFavorite = onToggleFavorite,
                            onAddSongToPlaylist = onAddSongToPlaylist,
                            onDeleteSong = onDeleteSong,
                            onRescanClick = onRescanClick,
                            onOpenLyricsForSong = onOpenLyricsForSong,
                            customFolders = customFolders,
                            onAddCustomFolderPath = onAddCustomFolderPath,
                            onAddCustomFolderUri = onAddCustomFolderUri,
                            onRemoveCustomFolder = onRemoveCustomFolder,
                            durationMs = durationMs,
                            selectedAudioDevice = selectedAudioDevice,
                            connectedAudioDevices = connectedAudioDevices,
                            onSelectAudioDevice = onSelectAudioDevice,
                            onPlayPauseClick = onPlayPauseClick,
                            onNextClick = onNextClick,
                            onPreviousClick = onPreviousClick,
                            onSeekTo = onSeekTo
                        )

                        1 -> PlaylistScreen(
                            playlists = playlists,
                            allSongs = allSongs,
                            onCreatePlaylist = onCreatePlaylist,
                            onDeletePlaylist = onDeletePlaylist,
                            onAddSongToPlaylist = onAddSongToPlaylist,
                            onRemoveSongFromPlaylist = onRemoveSongFromPlaylist,
                            onPlayPlaylist = onPlayPlaylist,
                            onSongClick = onSongClick,
                            onToggleFavorite = onToggleFavorite,
                            repository = viewModel.repository
                        )

                        2 -> EqualizerScreen(
                            currentPreset = currentPreset,
                            bandGains = bandGains,
                            bassBoost = bassBoost,
                            trebleBoost = trebleBoost,
                            isBitPerfect = isBitPerfect,
                            isPlaying = isPlaying,
                            fftBandsFlow = viewModel.fftBands,
                    onFftVisibilityChange = onFftVisibilityChange,
                            onFftVisibilityChange = onFftVisibilityChange,
                            customPresets = customEqPresets,
                            pinnedPresetNames = pinnedPresetNames,
                            favoritePresetNames = favoritePresetNames,
                            selectedAudioDevice = selectedAudioDevice,
                            onPresetSelect = onPresetSelect,
                            onBandGainChange = onBandGainChange,
                            onBassBoostChange = onBassBoostChange,
                            onTrebleBoostChange = onTrebleBoostChange,
                            onBitPerfectChange = onBitPerfectChange,
                            onSaveCustomPreset = onSaveCustomPreset,
                            onUpdateCustomPresetGains = onUpdateCustomPresetGains,
                            onRenameCustomPreset = onRenameCustomPreset,
                            onDuplicatePreset = onDuplicatePreset,
                            onDeleteCustomPreset = onDeleteCustomPreset,
                            onTogglePinPreset = onTogglePinPreset,
                            onToggleFavoritePreset = onToggleFavoritePreset,
                            onStartEarCalibration = { showEarCalibrationDialog = true },
                            onResetToFlat = onResetToFlat
                        )

                        3 -> LyricsScreen(
                            song = currentSong,
                            lyricsLines = lyricsLines,
                            currentPositionFlow = viewModel.currentPosition,
                            isFetchingLyrics = isFetchingLyrics,
                            onSeekTo = onSeekTo,
                            onSyncOnlineClick = onSyncOnlineClick,
                            onUpdateManualLyrics = onUpdateManualLyrics,
                            translationLanguage = translationLanguage,
                            onTranslationLanguageChange = onTranslationLanguageChange
                        )

                        4 -> SettingsScreen(
                            songCount = allSongs.size,
                            isBitPerfect = isBitPerfect,
                            onRescanStorage = onRescanClick,
                            sleepTimerRemainingMs = sleepTimerRemainingMs,
                            onSetSleepTimer = onSetSleepTimer,
                            onCancelSleepTimer = onCancelSleepTimer,
                            isLightTheme = isLightTheme,
                            onToggleLightTheme = onToggleLightTheme,
                            translationLanguage = translationLanguage,
                            onTranslationLanguageChange = onTranslationLanguageChange,
                            audioEngineMode = audioEngineMode,
                            onAudioEngineModeChange = onAudioEngineModeChange
                        )
                    }
                }
            }

            // Full Now Playing Overlay (Ultra-smooth slide-up transition)
            AnimatedVisibility(
                visible = isFullPlayerVisible,
                enter = slideInVertically(
                    initialOffsetY = { it },
                    animationSpec = tween(durationMillis = 300, easing = FastOutSlowInEasing)
                ) + fadeIn(animationSpec = tween(durationMillis = 250)),
                exit = slideOutVertically(
                    targetOffsetY = { it },
                    animationSpec = tween(durationMillis = 250, easing = FastOutLinearInEasing)
                ) + fadeOut(animationSpec = tween(durationMillis = 200))
            ) {
                NowPlayingScreen(
                    song = currentSong,
                    isPlaying = isPlaying,
                    currentPositionFlow = viewModel.currentPosition,
                    durationMs = durationMs,
                    repeatMode = repeatMode,
                    isShuffle = isShuffle,
                    isBitPerfect = isBitPerfect,
                    onDismiss = onDismissFullPlayer,
                    onPlayPauseClick = onPlayPauseClick,
                    onNextClick = onNextClick,
                    onPreviousClick = onPreviousClick,
                    onSeekTo = onSeekTo,
                    onToggleRepeat = onToggleRepeat,
                    onToggleShuffle = onToggleShuffle,
                    onToggleFavorite = onToggleFavorite,
                    onOpenEq = onOpenEq,
                    onOpenLyrics = onOpenLyrics,
                    hasExternalAudioDevice = hasExternalAudioDevice,
                    connectedAudioDevices = connectedAudioDevices,
                    selectedAudioDevice = selectedAudioDevice,
                    onSelectAudioDevice = onSelectAudioDevice,
                    currentPlaybackMode = currentPlaybackMode,
                    sleepTimerRemainingMs = sleepTimerRemainingMs,
                    onSetPlaybackMode = onSetPlaybackMode,
                    onSetSleepTimer = onSetSleepTimer,
                    onCancelSleepTimer = onCancelSleepTimer,
                    lyricsLines = lyricsLines,
                    isFetchingLyrics = isFetchingLyrics,
                    onSyncOnlineLyrics = onSyncOnlineClick,
                    playbackSpeed = playbackSpeed,
                    onSetPlaybackSpeed = onSetPlaybackSpeed,
                    playbackPitch = playbackPitch,
                    onSetPlaybackPitch = { pitch -> viewModel.setPlaybackPitch(pitch) },
                    fftBandsFlow = viewModel.fftBands,
                    queueFlow = viewModel.queue,
                    onPlayQueueSong = onPlayQueueSong
                )
            }
        }

        // Auto dismiss banner toast after 2 seconds
        LaunchedEffect(autoSwitchNotification) {
            if (autoSwitchNotification != null) {
                kotlinx.coroutines.delay(2000L)
                viewModel.clearAutoSwitchNotification()
            }
        }

        // Floating Auto Switch Banner Toast (Ultra-sleek spring animated pill)
        AnimatedVisibility(
            visible = autoSwitchNotification != null,
            enter = slideInVertically(
                initialOffsetY = { -it * 2 },
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMediumLow
                )
            ) + fadeIn(animationSpec = tween(300)) + scaleIn(initialScale = 0.85f, animationSpec = tween(300)),
            exit = slideOutVertically(
                targetOffsetY = { -it * 2 },
                animationSpec = tween(250, easing = FastOutLinearInEasing)
            ) + fadeOut(animationSpec = tween(200)) + scaleOut(targetScale = 0.9f, animationSpec = tween(200)),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 28.dp, start = 20.dp, end = 20.dp)
        ) {
            autoSwitchNotification?.let { msg ->
                Surface(
                    onClick = { viewModel.clearAutoSwitchNotification() },
                    shape = RoundedCornerShape(24.dp),
                    color = Color(0xE6121C28),
                    border = BorderStroke(1.dp, GlassBorderBrush),
                    shadowElevation = 12.dp,
                    modifier = Modifier.clip(RoundedCornerShape(24.dp))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(PrimaryPurpleGlow.copy(alpha = 0.22f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Tune,
                                contentDescription = null,
                                tint = PrimaryPurpleGlow,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = TextPrimary,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 12.sp
                            )
                        )
                    }
                }
            }
        }

        // 1. Bottom Sheet saat Perangkat Baru Terdeteksi
        if (newDeviceEvent != null) {
            NewDeviceDetectedBottomSheet(
                device = newDeviceEvent!!,
                onDismiss = { viewModel.clearNewDeviceEvent() },
                onDecision = { choice, rememberChoice ->
                    viewModel.onNewDeviceUserDecision(newDeviceEvent!!, choice, rememberChoice, currentPreset)
                }
            )
        }

        // 2. Auto Learn AI Suggestion Dialog
        if (autoLearnSuggestion != null) {
            AutoLearnSuggestionDialog(
                deviceName = autoLearnSuggestion!!.deviceName,
                presetName = autoLearnSuggestion!!.presetName,
                onDismiss = { viewModel.clearAutoLearnSuggestion() },
                onSave = { viewModel.saveAutoLearnedPreset(autoLearnSuggestion!!) }
            )
        }

        // 3. Auto Ear Calibration Dialog (15s Wizard)
        if (showEarCalibrationDialog) {
            AutoEarCalibrationDialog(
                deviceName = selectedAudioDevice?.name ?: "Perangkat Audio",
                onDismiss = { showEarCalibrationDialog = false },
                onComplete = { result ->
                    viewModel.saveEarCalibrationPreset(result)
                    showEarCalibrationDialog = false
                }
            )
        }

        // 4. Quick Switcher Bottom Sheet
        if (showQuickSwitchSheet) {
            QuickPresetSwitchBottomSheet(
                device = selectedAudioDevice,
                currentPreset = currentPreset,
                allPresets = EqPreset.DEFAULT_PRESETS + customEqPresets,
                favoritePresetNames = favoritePresetNames,
                onDismiss = { showQuickSwitchSheet = false },
                onSelectPreset = { viewModel.applyPreset(it) },
                onToggleFavorite = { viewModel.toggleFavoritePreset(it) },
                onCreateNew = {
                    viewModel.setSelectedTab(2) // Switch to Equalizer tab
                    showQuickSwitchSheet = false
                }
            )
        }

        if (isSplashScreenVisible) {
            LoadingScreen(
                loadingState = loadingState,
                onLoadingFinished = { isSplashScreenVisible = false }
            )
        }
    }
}
}
