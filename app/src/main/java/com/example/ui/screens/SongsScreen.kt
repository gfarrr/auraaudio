package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.CustomFolder
import com.example.model.Playlist
import com.example.model.Song
import com.example.ui.components.ManageFoldersDialog
import com.example.ui.theme.*
import com.example.util.toCoverModel

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import java.util.Locale
import kotlinx.coroutines.launch

private val SORT_TRACK_NUM_REGEX = Regex("""^(\d{1,3}[\.\s\-_]+|\[\d{1,3}\][\.\s\-_]*|\(\d{1,3}\)[\.\s\-_]*|\[[^\]]+\]\s*|\([^\)]+\)\s*)""")
private val SORT_PUNCTUATION_REGEX = Regex("""^[^\p{L}\p{N}]+""")

private fun cleanSortTitle(title: String): String {
    var s = title.trim()
    var prev = ""
    while (s != prev && s.isNotEmpty()) {
        prev = s
        s = s.replace(SORT_TRACK_NUM_REGEX, "").trim()
        s = s.replace(SORT_PUNCTUATION_REGEX, "").trim()
    }
    if (s.isBlank()) s = title.trim()
    return s
}

private fun getSortLetter(title: String): String {
    val clean = cleanSortTitle(title)
    val firstChar = clean.uppercase(Locale.ROOT).firstOrNull() ?: '#'
    return if (firstChar in 'A'..'Z') firstChar.toString() else "#"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SongsScreen(
    songs: List<Song>,
    currentSong: Song?,
    isPlaying: Boolean,
    searchQuery: String,
    selectedFilter: String,
    availableFolders: List<String> = listOf("Semua Folder"),
    selectedFolder: String = "Semua Folder",
    playlists: List<Playlist>,
    onSearchQueryChange: (String) -> Unit,
    onFilterChange: (String) -> Unit,
    onFolderChange: (String) -> Unit = {},
    onSongClick: (Song) -> Unit,
    onToggleFavorite: (Song) -> Unit,
    onAddSongToPlaylist: (playlistId: Long, songId: Long) -> Unit,
    onDeleteSong: (song: Song, deletePhysicalFile: Boolean) -> Unit = { _, _ -> },
    onRescanClick: () -> Unit,
    onOpenLyricsForSong: (Song) -> Unit,
    customFolders: List<CustomFolder> = emptyList(),
    onAddCustomFolderPath: (String) -> Unit = {},
    onAddCustomFolderUri: (android.net.Uri) -> Unit = {},
    onRemoveCustomFolder: (String) -> Unit = {},
    durationMs: Long = 0L,
    selectedAudioDevice: com.example.player.AudioOutputDeviceModel? = null,
    connectedAudioDevices: List<com.example.player.AudioOutputDeviceModel> = emptyList(),
    onSelectAudioDevice: (com.example.player.AudioOutputDeviceModel) -> Unit = {},
    onPlayPauseClick: () -> Unit = {},
    onNextClick: () -> Unit = {},
    onPreviousClick: () -> Unit = {},
    onSeekTo: (Long) -> Unit = {},
    modifier: Modifier = Modifier
) {
    var isMediaNotificationVisible by remember { mutableStateOf(true) }
    var showAddToPlaylistDialog by remember { mutableStateOf<Song?>(null) }
    var showDetailDialog by remember { mutableStateOf<Song?>(null) }
    var showDeleteConfirmDialog by remember { mutableStateOf<Song?>(null) }
    var showManageFoldersDialog by remember { mutableStateOf(false) }

    val listState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()
    val alphabet = remember { listOf("#") + ('A'..'Z').map { it.toString() } }
    var activeLetter by remember { mutableStateOf<String?>(null) }
    var isDraggingScroller by remember { mutableStateOf(false) }

    // Storage permissions launcher
    val permissionsToRequest = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        arrayOf(
            Manifest.permission.READ_MEDIA_AUDIO,
            Manifest.permission.READ_EXTERNAL_STORAGE
        )
    } else {
        arrayOf(
            Manifest.permission.READ_EXTERNAL_STORAGE
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        onRescanClick()
    }

    // Optimized filter songs based on search query, format filter, & folder filter
    val filteredSongs = remember(songs, searchQuery, selectedFilter, selectedFolder) {
        if (searchQuery.isBlank() && (selectedFilter == "Semua" || selectedFilter == "Semua Filter") && selectedFolder == "Semua Folder") {
            songs
        } else {
            val query = searchQuery.trim().lowercase(Locale.ROOT)
            val isFilterAll = selectedFilter == "Semua" || selectedFilter == "Semua Filter"
            val isFolderAll = selectedFolder == "Semua Folder"

            songs.filter { song ->
                val matchesSearch = if (query.isEmpty()) true else {
                    song.title.lowercase(Locale.ROOT).contains(query) ||
                    song.artist.lowercase(Locale.ROOT).contains(query) ||
                    song.album.lowercase(Locale.ROOT).contains(query)
                }

                val matchesFilter = if (isFilterAll) true else when (selectedFilter) {
                    "FLAC", "FLAC Lossless" -> {
                        song.format.equals("FLAC", ignoreCase = true) &&
                        !song.path.lowercase().endsWith(".mp3") &&
                        !song.path.lowercase().endsWith(".wav") &&
                        !song.path.lowercase().endsWith(".m4a")
                    }
                    "WAV" -> song.format.equals("WAV", ignoreCase = true)
                    "MP3" -> song.format.equals("MP3", ignoreCase = true)
                    "M4A / AAC" -> song.format.equals("M4A", ignoreCase = true) || song.format.equals("AAC", ignoreCase = true)
                    "OGG" -> song.format.equals("OGG", ignoreCase = true) || song.path.lowercase().endsWith(".ogg")
                    else -> true
                }

                val matchesFolder = if (isFolderAll) true else {
                    song.folderName.equals(selectedFolder, ignoreCase = true) ||
                    song.folderPath.endsWith("/$selectedFolder", ignoreCase = true) ||
                    song.path.contains(selectedFolder, ignoreCase = true)
                }

                matchesSearch && matchesFilter && matchesFolder
            }
        }
    }

    // Strict A to Z sorting: strips track numbers, brackets, punctuation prefixes
    val sortedSongs = remember(filteredSongs) {
        filteredSongs.map { song ->
            val clean = cleanSortTitle(song.title)
            val firstChar = clean.uppercase(Locale.ROOT).firstOrNull() ?: '#'
            val letter = if (firstChar in 'A'..'Z') firstChar.toString() else "#"
            val sortKey = if (letter == "#") "000_${clean.lowercase(Locale.ROOT)}" else "111_${letter}_${clean.lowercase(Locale.ROOT)}"
            Triple(song, sortKey, clean)
        }.sortedWith(
            compareBy<Triple<Song, String, String>> { it.second }
                .thenBy(String.CASE_INSENSITIVE_ORDER) { it.third }
                .thenBy(String.CASE_INSENSITIVE_ORDER) { it.first.title }
        ).map { it.first }
    }

    // Pre-computed alphabet index map for O(1) fast scroller lookup with strict fallbacks
    val alphabetIndexMap = remember(sortedSongs, alphabet) {
        val map = mutableMapOf<String, Int>()
        sortedSongs.forEachIndexed { index, song ->
            val letter = getSortLetter(song.title)
            if (!map.containsKey(letter)) {
                map[letter] = index
            }
        }
        var lastValidIndex = 0
        alphabet.forEach { letter ->
            if (map.containsKey(letter)) {
                lastValidIndex = map[letter]!!
            } else {
                val nextExistingLetter = alphabet.dropWhile { it <= letter }.firstOrNull { map.containsKey(it) }
                if (nextExistingLetter != null) {
                    map[letter] = map[nextExistingLetter]!!
                } else {
                    map[letter] = lastValidIndex
                }
            }
        }
        map
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(AmoledBackground)
            .padding(horizontal = 16.dp)
            .testTag("songs_screen")
    ) {
        Spacer(modifier = Modifier.height(16.dp))

        // Header Title & Permission/Scan Button
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "AuraAudio",
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary
                    )
                )
                Text(
                    text = "${sortedSongs.size} Lagu • Bit-Perfect",
                    style = MaterialTheme.typography.bodySmall.copy(color = TextSecondary)
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (currentSong != null) {
                    IconButton(
                        onClick = {
                            val playingIndex = sortedSongs.indexOfFirst { it.id == currentSong.id }
                            if (playingIndex >= 0) {
                                coroutineScope.launch {
                                    listState.scrollToItem(index = playingIndex, scrollOffset = -150)
                                }
                            }
                        },
                        modifier = Modifier
                            .size(32.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(PrimaryPurpleGlow.copy(alpha = 0.25f))
                            .border(1.dp, NeonCyan.copy(alpha = 0.6f), RoundedCornerShape(10.dp))
                            .testTag("locate_current_song_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.GpsFixed,
                            contentDescription = "Lompat ke Lagu Diputar",
                            tint = NeonCyan,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }

                Button(
                    onClick = { showManageFoldersDialog = true },
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryPurpleGlow.copy(alpha = 0.3f)),
                    border = androidx.compose.foundation.BorderStroke(1.dp, NeonCyan.copy(alpha = 0.5f)),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.testTag("manage_folders_btn")
                ) {
                    Icon(
                        imageVector = Icons.Default.FolderSpecial,
                        contentDescription = null,
                        tint = NeonCyan,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Folder", color = TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                }

                Button(
                    onClick = {
                        permissionLauncher.launch(permissionsToRequest)
                        onRescanClick()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CardSurface),
                    border = androidx.compose.foundation.BorderStroke(1.dp, BorderSubtle),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.testTag("scan_storage_btn")
                ) {
                    Icon(
                        imageVector = Icons.Default.Sync,
                        contentDescription = null,
                        tint = NeonCyan,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Pindai", color = TextPrimary, fontSize = 11.sp)
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Search Bar
        OutlinedTextField(
            value = searchQuery,
            onValueChange = onSearchQueryChange,
            placeholder = { Text("Cari judul, artis, atau format...", color = TextMuted, fontSize = 13.sp) },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = TextMuted) },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(onClick = { onSearchQueryChange("") }) {
                        Icon(Icons.Default.Clear, contentDescription = "Hapus", tint = TextMuted)
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = CardSurface,
                unfocusedContainerColor = CardSurface,
                focusedBorderColor = PrimaryPurple,
                unfocusedBorderColor = BorderSubtle,
                focusedTextColor = TextPrimary,
                unfocusedTextColor = TextPrimary
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("search_song_input")
        )

        Spacer(modifier = Modifier.height(12.dp))

        // Format Filter Chips
        val filterOptions = listOf("Semua", "FLAC", "WAV", "MP3", "M4A / AAC", "OGG")
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            items(filterOptions) { filter ->
                val isSelected = filter == selectedFilter
                FilterChip(
                    selected = isSelected,
                    onClick = { onFilterChange(filter) },
                    label = { Text(filter, fontSize = 12.sp) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = PrimaryPurple,
                        selectedLabelColor = TextPrimary,
                        containerColor = CardSurface,
                        labelColor = TextSecondary
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        borderColor = if (isSelected) PrimaryPurpleGlow else BorderSubtle,
                        enabled = true,
                        selected = isSelected
                    )
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        // Folder Selector Chips Bar
        if (availableFolders.size > 1) {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(availableFolders) { folder ->
                    val isSelected = folder == selectedFolder
                    FilterChip(
                        selected = isSelected,
                        onClick = { onFolderChange(folder) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.Folder,
                                contentDescription = null,
                                tint = if (isSelected) NeonCyan else TextMuted,
                                modifier = Modifier.size(14.dp)
                            )
                        },
                        label = { Text(folder, fontSize = 11.sp, fontWeight = FontWeight.SemiBold) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = NeonCyan.copy(alpha = 0.25f),
                            selectedLabelColor = NeonCyan,
                            containerColor = CardSurface,
                            labelColor = TextSecondary
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            borderColor = if (isSelected) NeonCyan else BorderSubtle,
                            enabled = true,
                            selected = isSelected
                        ),
                        modifier = Modifier.testTag("folder_chip_$folder")
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Songs List
        if (sortedSongs.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.Default.MusicOff,
                        contentDescription = null,
                        tint = TextMuted,
                        modifier = Modifier.size(56.dp)
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "Tidak Ada Lagu Ditemukan",
                        style = MaterialTheme.typography.titleMedium.copy(color = TextSecondary, fontWeight = FontWeight.Bold)
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Gunakan 'Kelola Folder' untuk memilih lokasi folder lagu kamu, lalu tekan 'Pindai'",
                        style = MaterialTheme.typography.bodySmall.copy(color = TextMuted),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 24.dp)
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { showManageFoldersDialog = true },
                            colors = ButtonDefaults.buttonColors(containerColor = PrimaryPurpleGlow),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Default.FolderSpecial, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Kelola Folder", fontSize = 12.sp)
                        }
                        OutlinedButton(
                            onClick = {
                                permissionLauncher.launch(permissionsToRequest)
                                onRescanClick()
                            },
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Default.Sync, contentDescription = null, modifier = Modifier.size(16.dp), tint = NeonCyan)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Pindai Ulang", fontSize = 12.sp, color = TextPrimary)
                        }
                    }
                }
            }
        } else {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(end = 26.dp),
                    contentPadding = PaddingValues(bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(sortedSongs, key = { it.id }) { song ->
                        val isCurrent = song.id == currentSong?.id

                        SongItemRow(
                            song = song,
                            isCurrent = isCurrent,
                            isPlaying = isCurrent && isPlaying,
                            onClick = { onSongClick(song) },
                            onToggleFavorite = { onToggleFavorite(song) },
                            onAddToPlaylist = { showAddToPlaylistDialog = song },
                            onViewLyrics = { onOpenLyricsForSong(song) },
                            onShowDetail = { showDetailDialog = song },
                            onDeleteClick = { showDeleteConfirmDialog = song }
                        )
                    }
                }

                // A-Z Alphabet Fast Scroller Index Rail
                Column(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .fillMaxHeight()
                        .width(22.dp)
                        .padding(vertical = 4.dp)
                        .background(CardSurface.copy(alpha = 0.9f), shape = RoundedCornerShape(12.dp))
                        .border(0.5.dp, BorderSubtle, RoundedCornerShape(12.dp))
                        .pointerInput(alphabetIndexMap) {
                            detectVerticalDragGestures(
                                onDragStart = { offset ->
                                    val fraction = (offset.y / size.height).coerceIn(0f, 1f)
                                    val letterIndex = (fraction * alphabet.size).toInt().coerceIn(0, alphabet.size - 1)
                                    val selectedChar = alphabet[letterIndex]
                                    activeLetter = selectedChar
                                    isDraggingScroller = true

                                    val targetIndex = alphabetIndexMap[selectedChar]
                                    if (targetIndex != null) {
                                        coroutineScope.launch { listState.scrollToItem(targetIndex) }
                                    }
                                },
                                onDragEnd = { isDraggingScroller = false },
                                onDragCancel = { isDraggingScroller = false },
                                onVerticalDrag = { change, _ ->
                                    val fraction = (change.position.y / size.height).coerceIn(0f, 1f)
                                    val letterIndex = (fraction * alphabet.size).toInt().coerceIn(0, alphabet.size - 1)
                                    val selectedChar = alphabet[letterIndex]
                                    activeLetter = selectedChar
                                    isDraggingScroller = true

                                    val targetIndex = alphabetIndexMap[selectedChar]
                                    if (targetIndex != null) {
                                        coroutineScope.launch { listState.scrollToItem(targetIndex) }
                                    }
                                }
                            )
                        }
                        .pointerInput(alphabetIndexMap) {
                            detectTapGestures { offset ->
                                val fraction = (offset.y / size.height).coerceIn(0f, 1f)
                                val letterIndex = (fraction * alphabet.size).toInt().coerceIn(0, alphabet.size - 1)
                                val selectedChar = alphabet[letterIndex]
                                activeLetter = selectedChar

                                val targetIndex = alphabetIndexMap[selectedChar]
                                if (targetIndex != null) {
                                    coroutineScope.launch { listState.scrollToItem(targetIndex) }
                                }
                            }
                        },
                    verticalArrangement = Arrangement.SpaceEvenly,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    alphabet.forEach { letter ->
                        val isSelected = activeLetter == letter
                        Text(
                            text = letter,
                            fontSize = 8.sp,
                            fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.Medium,
                            color = if (isSelected) PrimaryPurpleGlow else TextMuted
                        )
                    }
                }

                // Floating Center Bubble for Active Letter Preview
                if (isDraggingScroller && activeLetter != null) {
                    Surface(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .size(68.dp)
                            .testTag("fast_scroller_bubble"),
                        shape = CircleShape,
                        color = PrimaryPurpleGlow,
                        shadowElevation = 10.dp
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = activeLetter!!,
                                fontSize = 32.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }
                    }
                }
            }
        }
    }

    // Add to Playlist Modal Dialog
    showAddToPlaylistDialog?.let { targetSong ->
        AlertDialog(
            onDismissRequest = { showAddToPlaylistDialog = null },
            title = { Text("Tambah ke Playlist", color = TextPrimary) },
            text = {
                if (playlists.isEmpty()) {
                    Text("Belum ada playlist. Buat di tab Playlist terlebih dahulu.", color = TextSecondary)
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        playlists.forEach { playlist ->
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        onAddSongToPlaylist(playlist.id, targetSong.id)
                                        showAddToPlaylistDialog = null
                                    },
                                color = CardSurfaceElevated
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Default.QueueMusic, contentDescription = null, tint = PrimaryPurpleGlow)
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Text(playlist.name, color = TextPrimary, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showAddToPlaylistDialog = null }) {
                    Text("Batal", color = TextSecondary)
                }
            },
            containerColor = CardSurface
        )
    }

    // Detailed Song Information Dialog (Identitas Keaslian File)
    showDetailDialog?.let { song ->
        AlertDialog(
            onDismissRequest = { showDetailDialog = null },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Info, contentDescription = null, tint = NeonCyan, modifier = Modifier.size(24.dp))
                    Spacer(modifier = Modifier.width(10.dp))
                    Text("Identitas Keaslian File", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    DetailRow("Judul Lagu", song.title)
                    DetailRow("Artis / Penyanyi", song.artist)
                    DetailRow("Album", song.album)
                    DetailRow("Lokasi / Asal File", song.folderPath)
                    DetailRow("Path Lengkap", song.path)
                    DetailRow("Tanggal Ditambahkan", song.dateAddedFormatted)
                    DetailRow("Ukuran File", song.fileSizeFormatted)
                    DetailRow("Format Audio", song.format)
                    val srText = if (song.sampleRate % 1000 == 0) "${song.sampleRate / 1000}" else String.format(Locale.US, "%.1f", song.sampleRate / 1000f)
                    DetailRow("Kedalaman Bit & Sampling", "${song.bitDepth}-bit / $srText kHz")
                    DetailRow("Bitrate Presisi", "${song.bitrate} kbps")
                    DetailRow("Status Kualitas", if (song.isLossless) "Lossless Hi-Res Audio" else "Standard Compressed")
                }
            },
            confirmButton = {
                Button(
                    onClick = { showDetailDialog = null },
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryPurple)
                ) {
                    Text("Tutup", color = TextPrimary)
                }
            },
            containerColor = CardSurface
        )
    }

    // Delete Song Confirmation Dialog with Warning
    showDeleteConfirmDialog?.let { song ->
        var deleteFromDevice by remember { mutableStateOf(true) }

        AlertDialog(
            onDismissRequest = { showDeleteConfirmDialog = null },
            icon = {
                Icon(
                    imageVector = Icons.Default.Warning,
                    contentDescription = null,
                    tint = NeonPink,
                    modifier = Modifier.size(32.dp)
                )
            },
            title = { Text("Konfirmasi Hapus Lagu", color = TextPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Lagu: \"${song.title}\"",
                        color = TextPrimary,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.sp
                    )
                    Text(
                        text = "Path: ${song.path.ifBlank { song.uri }}",
                        color = TextMuted,
                        fontSize = 11.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )

                    Spacer(modifier = Modifier.height(4.dp))

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0x22EC4899),
                        border = androidx.compose.foundation.BorderStroke(1.dp, NeonPink.copy(alpha = 0.5f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .clickable { deleteFromDevice = !deleteFromDevice }
                                .padding(12.dp)
                        ) {
                            Checkbox(
                                checked = deleteFromDevice,
                                onCheckedChange = { deleteFromDevice = it },
                                colors = CheckboxDefaults.colors(
                                    checkedColor = NeonPink,
                                    uncheckedColor = TextSecondary
                                )
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = "Hapus file fisik dari penyimpanan HP",
                                    color = TextPrimary,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp
                                )
                                Text(
                                    text = if (deleteFromDevice) "⚠️ File audio akan dihapus permanen dari memori HP!" else "Hanya menghapus lagu dari daftar playlist/aplikasi.",
                                    color = if (deleteFromDevice) NeonPink else TextSecondary,
                                    fontSize = 11.sp
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteSong(song, deleteFromDevice)
                        showDeleteConfirmDialog = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = NeonPink)
                ) {
                    Text(if (deleteFromDevice) "Hapus Permanen" else "Hapus dari Daftar", color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirmDialog = null }) {
                    Text("Batal", color = TextSecondary)
                }
            },
            containerColor = CardSurface
        )
    }

    if (showManageFoldersDialog) {
        ManageFoldersDialog(
            customFolders = customFolders,
            onAddCustomFolderPath = onAddCustomFolderPath,
            onAddCustomFolderUri = onAddCustomFolderUri,
            onRemoveCustomFolder = onRemoveCustomFolder,
            onRescanClick = onRescanClick,
            onDismissRequest = { showManageFoldersDialog = false }
        )
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    Column {
        Text(text = label, style = MaterialTheme.typography.labelSmall.copy(color = TextMuted, fontSize = 10.sp))
        Text(text = value, style = MaterialTheme.typography.bodyMedium.copy(color = TextPrimary, fontWeight = FontWeight.Medium, fontSize = 12.sp))
    }
}

@Composable
fun SongItemRow(
    song: Song,
    isCurrent: Boolean,
    isPlaying: Boolean,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onViewLyrics: () -> Unit,
    onShowDetail: () -> Unit = {},
    onDeleteClick: () -> Unit = {}
) {
    var showMenu by remember { mutableStateOf(false) }

    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val rowScale by animateFloatAsState(
        targetValue = when {
            isPressed -> 0.94f
            isCurrent -> 1.02f
            else -> 1.0f
        },
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "song_item_scale"
    )

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = rowScale
                scaleY = rowScale
            }
            .clip(RoundedCornerShape(14.dp))
            .clickable(
                interactionSource = interactionSource,
                indication = null
            ) { onClick() }
            .testTag("song_item_${song.id}"),
        color = if (isCurrent) CardSurfaceElevated else CardSurface,
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            if (isCurrent) PrimaryPurple else BorderSubtle
        )
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Thumbnail / Icon
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (isCurrent) PrimaryPurple.copy(alpha = 0.3f) else CardSurfaceElevated),
                contentAlignment = Alignment.Center
            ) {
                val artModel = remember(song.id, song.path, song.uri, song.albumArtUri) { song.toCoverModel() }
                AsyncImage(
                    model = artModel,
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                    error = rememberVectorPainter(if (isCurrent && isPlaying) Icons.Default.GraphicEq else Icons.Default.MusicNote)
                )

                // Playing Overlay Equalizer Bar Badge
                if (isCurrent && isPlaying) {
                    val infiniteTransition = rememberInfiniteTransition(label = "eq_bars")
                    val bar1 by infiniteTransition.animateFloat(
                        initialValue = 0.3f, targetValue = 1.0f,
                        animationSpec = infiniteRepeatable(tween(400, easing = LinearEasing), RepeatMode.Reverse),
                        label = "b1"
                    )
                    val bar2 by infiniteTransition.animateFloat(
                        initialValue = 1.0f, targetValue = 0.2f,
                        animationSpec = infiniteRepeatable(tween(550, easing = LinearEasing), RepeatMode.Reverse),
                        label = "b2"
                    )
                    val bar3 by infiniteTransition.animateFloat(
                        initialValue = 0.5f, targetValue = 0.9f,
                        animationSpec = infiniteRepeatable(tween(480, easing = LinearEasing), RepeatMode.Reverse),
                        label = "b3"
                    )

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.5f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                            verticalAlignment = Alignment.Bottom,
                            modifier = Modifier.height(18.dp)
                        ) {
                            Box(modifier = Modifier.width(3.dp).fillMaxHeight(bar1).background(NeonCyan, CircleShape))
                            Box(modifier = Modifier.width(3.dp).fillMaxHeight(bar2).background(PrimaryPurpleGlow, CircleShape))
                            Box(modifier = Modifier.width(3.dp).fillMaxHeight(bar3).background(NeonPink, CircleShape))
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            // Details
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = song.title,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.SemiBold,
                            color = if (isCurrent) PrimaryPurpleGlow else TextPrimary
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                }

                Spacer(modifier = Modifier.height(2.dp))

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "${song.artist} • ${song.durationFormatted}",
                        style = MaterialTheme.typography.bodySmall.copy(color = TextSecondary, fontSize = 11.sp),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )

                    Spacer(modifier = Modifier.width(6.dp))

                    // Quality pill badge
                    Surface(
                        shape = RoundedCornerShape(4.dp),
                        color = if (song.isLossless) LosslessGold.copy(alpha = 0.2f) else PrimaryPurple.copy(alpha = 0.15f),
                        border = androidx.compose.foundation.BorderStroke(
                            0.5.dp,
                            if (song.isLossless) LosslessGold else PrimaryPurple
                        )
                    ) {
                        Text(
                            text = song.format,
                            fontSize = 8.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (song.isLossless) LosslessGold else PrimaryPurpleGlow,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(8.dp))

            // Favorite Button
            IconButton(
                onClick = onToggleFavorite,
                modifier = Modifier
                    .size(36.dp)
                    .testTag("fav_btn_${song.id}")
            ) {
                Icon(
                    imageVector = if (song.isFavorite) Icons.Default.Favorite else Icons.Outlined.FavoriteBorder,
                    contentDescription = "Favorit",
                    tint = if (song.isFavorite) NeonPink else TextMuted,
                    modifier = Modifier.size(20.dp)
                )
            }

            // More Options Menu
            Box {
                IconButton(
                    onClick = { showMenu = true },
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.MoreVert,
                        contentDescription = "Opsi",
                        tint = TextMuted,
                        modifier = Modifier.size(20.dp)
                    )
                }

                DropdownMenu(
                    expanded = showMenu,
                    onDismissRequest = { showMenu = false },
                    modifier = Modifier.background(CardSurfaceElevated)
                ) {
                    DropdownMenuItem(
                        text = { Text("Informasi Detail Lagu", color = TextPrimary) },
                        leadingIcon = { Icon(Icons.Default.Info, contentDescription = null, tint = NeonCyan) },
                        onClick = {
                            showMenu = false
                            onShowDetail()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Tambah ke Playlist", color = TextPrimary) },
                        leadingIcon = { Icon(Icons.Default.PlaylistAdd, contentDescription = null, tint = PrimaryPurpleGlow) },
                        onClick = {
                            showMenu = false
                            onAddToPlaylist()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Lihat / Sync Lirik", color = TextPrimary) },
                        leadingIcon = { Icon(Icons.Default.Lyrics, contentDescription = null, tint = NeonCyan) },
                        onClick = {
                            showMenu = false
                            onViewLyrics()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Hapus Lagu", color = NeonPink) },
                        leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null, tint = NeonPink) },
                        onClick = {
                            showMenu = false
                            onDeleteClick()
                        }
                    )
                }
            }
        }
    }
}
