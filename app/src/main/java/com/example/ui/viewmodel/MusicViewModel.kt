package com.example.ui.viewmodel

import android.app.Application
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.graphics.Bitmap
import android.net.Uri
import android.os.IBinder
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.CustomFolder
import com.example.data.CustomFolderManager
import com.example.data.MusicDatabase
import com.example.data.MusicRepository
import com.example.data.MusicScanner
import com.example.data.getDeviceKey
import com.example.data.getFormattedBadge
import com.example.model.*
import com.example.network.LrcLibClient
import com.example.player.AudioEngine
import com.example.player.AudioOutputDeviceModel
import com.example.player.AudioOutputManager
import com.example.service.MusicService
import com.example.util.extractAudioArtworkBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class RepeatMode { OFF, ALL, ONE }

enum class PlaybackMode(val title: String, val description: String) {
    SEQUENTIAL("Putar Berurutan", "Memutar semua lagu di antrean secara berurutan"),
    SHUFFLE("Putar Acak", "Memutar lagu secara acak dari antrean"),
    REPEAT_ONE("Putar Terus-Menerus", "Mengulang 1 lagu ini tanpa henti"),
    REPEAT_OFF("Putar Sekali", "Memutar antrean sekali hingga selesai lalu berhenti")
}

class MusicViewModel(application: Application) : AndroidViewModel(application) {

    private val db = MusicDatabase.getDatabase(application)
    private val scanner = MusicScanner(application)
    private val lrcClient = LrcLibClient()
    val repository = MusicRepository(db.musicDao(), scanner, lrcClient)

    val audioEngine = AudioEngine(application)
    val audioOutputManager = AudioOutputManager(application)

    val hasExternalAudioDevice: StateFlow<Boolean> = audioOutputManager.hasExternalDevice
    val connectedAudioDevices: StateFlow<List<AudioOutputDeviceModel>> = audioOutputManager.connectedDevices
    val selectedAudioDevice: StateFlow<AudioOutputDeviceModel?> = audioOutputManager.selectedDevice

    fun selectAudioOutputDevice(device: AudioOutputDeviceModel) {
        audioOutputManager.selectDevice(device)
        audioEngine.setOutputDevice(device)
    }

    val customFolderManager = CustomFolderManager(application)
    private val customEqManager = com.example.data.CustomEqManager(application)
    val smartAutoPresetManager = com.example.data.SmartAutoPresetManager(application, customEqManager)

    private val _customFolders = MutableStateFlow<List<CustomFolder>>(customFolderManager.getCustomFolders())
    val customFolders: StateFlow<List<CustomFolder>> = _customFolders.asStateFlow()

    private val _customEqPresets = MutableStateFlow<List<EqPreset>>(customEqManager.getCustomPresets())
    val customEqPresets: StateFlow<List<EqPreset>> = _customEqPresets.asStateFlow()

    private val _pinnedPresetNames = MutableStateFlow<Set<String>>(customEqManager.getPinnedPresetNames())
    val pinnedPresetNames: StateFlow<Set<String>> = _pinnedPresetNames.asStateFlow()

    private val _favoritePresetNames = MutableStateFlow<Set<String>>(customEqManager.getFavoritePresetNames())
    val favoritePresetNames: StateFlow<Set<String>> = _favoritePresetNames.asStateFlow()

    val newDeviceDetectedEvent = smartAutoPresetManager.newDeviceDetectedEvent
    val autoSwitchNotification = smartAutoPresetManager.autoSwitchNotification
    val autoLearnSuggestion = smartAutoPresetManager.autoLearnSuggestion
    val manualOverride = smartAutoPresetManager.manualOverride

    fun selectAudioDevice(device: AudioOutputDeviceModel) {
        audioOutputManager.selectDevice(device)
        audioEngine.setOutputDevice(device)
    }

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    fun addCustomFolderPath(path: String) {
        customFolderManager.addCustomFolderPath(path)
        _customFolders.value = customFolderManager.getCustomFolders()
        scanDeviceSongs()
    }

    fun addCustomFolderUri(uri: Uri) {
        customFolderManager.addCustomFolderUri(uri)
        _customFolders.value = customFolderManager.getCustomFolders()
        scanDeviceSongs()
    }

    fun removeCustomFolder(id: String) {
        customFolderManager.removeCustomFolder(id)
        _customFolders.value = customFolderManager.getCustomFolders()
        scanDeviceSongs()
    }

    private var musicService: MusicService? = null
    private var isBound = false

    private val serviceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            val binder = service as? MusicService.MusicBinder
            musicService = binder?.getService()
            isBound = true
            updateNotificationState()
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            musicService = null
            isBound = false
        }
    }

    // State flows
    val allSongs: StateFlow<List<Song>> = repository.allSongs.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val playlists: StateFlow<List<Playlist>> = repository.playlists.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    private val _currentSong = MutableStateFlow<Song?>(null)
    val currentSong: StateFlow<Song?> = _currentSong.asStateFlow()

    private val _queue = MutableStateFlow<List<Song>>(emptyList())
    val queue: StateFlow<List<Song>> = _queue.asStateFlow()

    private val _currentIndex = MutableStateFlow(0)
    val currentIndex: StateFlow<Int> = _currentIndex.asStateFlow()

    val isPlaying: StateFlow<Boolean> = audioEngine.isPlaying
    val fftBands: StateFlow<FloatArray> = audioEngine.fftBands

    private var fftConsumerCount = 0

    /** Called by visualizer leaves as they enter/leave composition. */
    fun setFftVisible(visible: Boolean) {
        synchronized(this) {
            fftConsumerCount = (fftConsumerCount + if (visible) 1 else -1).coerceAtLeast(0)
            audioEngine.isFftVisible = fftConsumerCount > 0
        }
    }
    val currentPosition: StateFlow<Long> = audioEngine.currentPosition
    val duration: StateFlow<Long> = audioEngine.duration

    private val _repeatMode = MutableStateFlow(RepeatMode.OFF)
    val repeatMode: StateFlow<RepeatMode> = _repeatMode.asStateFlow()

    private val _isShuffle = MutableStateFlow(false)
    val isShuffle: StateFlow<Boolean> = _isShuffle.asStateFlow()

    private val _sleepTimerRemainingMs = MutableStateFlow<Long?>(null)
    val sleepTimerRemainingMs: StateFlow<Long?> = _sleepTimerRemainingMs.asStateFlow()

    private var sleepTimerJob: Job? = null

    val currentPlaybackMode: StateFlow<PlaybackMode> = combine(_repeatMode, _isShuffle) { repeat, shuffle ->
        when {
            repeat == RepeatMode.ONE -> PlaybackMode.REPEAT_ONE
            shuffle -> PlaybackMode.SHUFFLE
            repeat == RepeatMode.ALL -> PlaybackMode.SEQUENTIAL
            else -> PlaybackMode.REPEAT_OFF
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), PlaybackMode.SEQUENTIAL)

    private val _isFullPlayerVisible = MutableStateFlow(false)
    val isFullPlayerVisible: StateFlow<Boolean> = _isFullPlayerVisible.asStateFlow()

    private val _selectedTab = MutableStateFlow(0) // 0: Songs, 1: Playlist, 2: EQ, 3: Lyrics, 4: Settings
    val selectedTab: StateFlow<Int> = _selectedTab.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _selectedFormatFilter = MutableStateFlow("Semua")
    val selectedFormatFilter: StateFlow<String> = _selectedFormatFilter.asStateFlow()

    private val _selectedFolderFilter = MutableStateFlow("Semua Folder")
    val selectedFolderFilter: StateFlow<String> = _selectedFolderFilter.asStateFlow()

    val availableFolders: StateFlow<List<String>> = allSongs.map { songs ->
        listOf("Semua Folder") + songs.map { it.folderName }.distinct().sorted()
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = listOf("Semua Folder")
    )

    // Theme State
    private val prefs by lazy { application.getSharedPreferences("aura_audio_prefs", Context.MODE_PRIVATE) }
    private val _isLightTheme = MutableStateFlow(false)
    val isLightTheme: StateFlow<Boolean> = _isLightTheme.asStateFlow()

    fun toggleLightTheme(isLight: Boolean) {
        _isLightTheme.value = isLight
        viewModelScope.launch(Dispatchers.IO) {
            prefs.edit().putBoolean("is_light_theme", isLight).apply()
        }
    }

    // EQ & Sound State
    val audioEngineMode: StateFlow<com.example.player.AudioOutputEngineMode> = audioEngine.audioEngineMode
    val isBitPerfect: StateFlow<Boolean> = audioEngine.isBitPerfect
    val bandGains: StateFlow<List<Float>> = audioEngine.bandGains
    val bassBoost: StateFlow<Int> = audioEngine.bassBoostLevel
    val trebleBoost: StateFlow<Int> = audioEngine.trebleBoostLevel
    val playbackSpeed: StateFlow<Float> = audioEngine.playbackSpeed
    val playbackPitch: StateFlow<Float> = audioEngine.playbackPitch

    fun setPlaybackSpeed(speed: Float) {
        audioEngine.setPlaybackSpeed(speed)
        viewModelScope.launch(Dispatchers.IO) {
            prefs.edit().putFloat("playback_speed", speed).apply()
        }
    }

    fun setPlaybackPitch(pitch: Float) {
        audioEngine.setPlaybackPitch(pitch)
    }

    fun setAudioEngineMode(mode: com.example.player.AudioOutputEngineMode) {
        audioEngine.setAudioEngineMode(mode)
    }

    private val _currentPreset = MutableStateFlow(EqPreset.DEFAULT_PRESETS[0])
    val currentPreset: StateFlow<EqPreset> = _currentPreset.asStateFlow()

    // Lyrics State
    private val _translationLanguage = MutableStateFlow("id")
    val translationLanguage: StateFlow<String> = _translationLanguage.asStateFlow()

    private val _lyricsLines = MutableStateFlow<List<LrcLine>>(emptyList())
    val lyricsLines: StateFlow<List<LrcLine>> = _lyricsLines.asStateFlow()

    private val _isFetchingLyrics = MutableStateFlow(false)
    val isFetchingLyrics: StateFlow<Boolean> = _isFetchingLyrics.asStateFlow()

    private var lyricsTranslationJob: Job? = null

    // App Loading / Startup state
    private val _loadingState = MutableStateFlow(com.example.ui.screens.AppLoadingState(0f, "Initializing...", false))
    val loadingState: StateFlow<com.example.ui.screens.AppLoadingState> = _loadingState.asStateFlow()

    private var progressJob: Job? = null

    init {
        val vmStartTime = System.currentTimeMillis()
        android.util.Log.d("StartupTiming", "[MusicViewModel.init] ViewModel initialized synchronously on Main Thread at $vmStartTime ms")

        MusicService.onServiceAction = { action, extra ->
            when (action) {
                MusicService.ACTION_PLAY_PAUSE -> togglePlayPause()
                MusicService.ACTION_NEXT -> nextSong()
                MusicService.ACTION_PREVIOUS -> previousSong()
                MusicService.ACTION_SEEK_TO -> extra?.let { seekTo(it) }
            }
        }

        audioEngine.onCompletionListener = {
            onSongCompleted()
        }

        startProgressJob()

        // Asynchronous non-blocking pipeline: Keep Main Thread clear for instant Frame 1 render (<50ms)
        viewModelScope.launch(Dispatchers.IO) {
            val bgStart = System.currentTimeMillis()
            android.util.Log.d("StartupTiming", "[MusicViewModel.AsyncInit] Starting background pipeline at +${bgStart - vmStartTime} ms")

            _loadingState.value = com.example.ui.screens.AppLoadingState(0.15f, "Inisialisasi Preferensi...", false)

            // 1. Read SharedPreferences off the Main Thread
            val isLight = prefs.getBoolean("is_light_theme", false)
            _isLightTheme.value = isLight
            val lang = prefs.getString("lyrics_translation_lang", "id") ?: "id"
            _translationLanguage.value = lang

            val customFoldersList = customFolderManager.getCustomFolders()
            _customFolders.value = customFoldersList

            val customPresetsList = customEqManager.getCustomPresets()
            _customEqPresets.value = customPresetsList

            val pinnedList = customEqManager.getPinnedPresetNames()
            _pinnedPresetNames.value = pinnedList

            val favList = customEqManager.getFavoritePresetNames()
            _favoritePresetNames.value = favList

            android.util.Log.d("StartupTiming", "[MusicViewModel.AsyncInit] Preferences loaded in ${System.currentTimeMillis() - bgStart} ms")

            _loadingState.value = com.example.ui.screens.AppLoadingState(0.40f, "Menyiapkan Player & Audio Engine...", false)

            // 2. Restore Audio Settings off Main Thread
            val savedShuffle = prefs.getBoolean("is_shuffle", false)
            _isShuffle.value = savedShuffle

            val savedRepeatStr = prefs.getString("repeat_mode", RepeatMode.OFF.name) ?: RepeatMode.OFF.name
            _repeatMode.value = try { RepeatMode.valueOf(savedRepeatStr) } catch(e: Exception) { RepeatMode.OFF }

            val savedBitPerfect = prefs.getBoolean("is_bit_perfect", false)
            audioEngine.setBitPerfectMode(savedBitPerfect)

            val savedBass = prefs.getInt("bass_boost_level", 50)
            val savedTreble = prefs.getInt("treble_boost_level", 50)
            audioEngine.setBassBoost(savedBass)
            audioEngine.setTrebleBoost(savedTreble)

            val savedSpeed = prefs.getFloat("playback_speed", 1.0f)
            audioEngine.setPlaybackSpeed(savedSpeed)

            val savedGainsStr = prefs.getString("eq_band_gains", null)
            val savedGains = if (!savedGainsStr.isNullOrEmpty()) {
                savedGainsStr.split(",").mapNotNull { it.toFloatOrNull() }
            } else null

            val savedPresetName = prefs.getString("eq_preset_name", EqPreset.DEFAULT_PRESETS[0].name) ?: EqPreset.DEFAULT_PRESETS[0].name

            if (savedGains != null && savedGains.size == 10) {
                audioEngine.setBandGains(savedGains)
                _currentPreset.value = EqPreset(savedPresetName, savedGains)
            } else {
                val presetToApply = (EqPreset.DEFAULT_PRESETS + customPresetsList)
                    .find { it.name.equals(savedPresetName, ignoreCase = true) }
                    ?: EqPreset.DEFAULT_PRESETS[0]
                audioEngine.applyPreset(presetToApply)
                _currentPreset.value = presetToApply
            }

            android.util.Log.d("StartupTiming", "[MusicViewModel.AsyncInit] AudioEngine configured at +${System.currentTimeMillis() - vmStartTime} ms")

            // 3. Start Foreground MusicService asynchronously off Main Thread
            try {
                val serviceIntent = Intent(application, MusicService::class.java)
                androidx.core.content.ContextCompat.startForegroundService(application, serviceIntent)
                application.bindService(serviceIntent, serviceConnection, Context.BIND_AUTO_CREATE)
            } catch (e: Exception) {
                android.util.Log.e("StartupTiming", "Error starting MusicService: ${e.message}")
            }

            // Mark loading as complete immediately so Main UI displays instantly without waiting for song scan
            _loadingState.value = com.example.ui.screens.AppLoadingState(1.00f, "Siap", true)
            android.util.Log.d("StartupTiming", "[MusicViewModel.AsyncInit] Startup sequence complete in ${System.currentTimeMillis() - vmStartTime} ms")

            // 4. Restore last playback state immediately from database
            launch(Dispatchers.IO) {
                try {
                    val songs = allSongs.first { it.isNotEmpty() }
                    if (_currentSong.value == null && songs.isNotEmpty()) {
                        val savedSongId = prefs.getLong("last_song_id", -1L)
                        val savedPath = prefs.getString("last_song_path", null)
                        val savedTitle = prefs.getString("last_song_title", null)
                        val savedPos = prefs.getLong("last_position_ms", 0L)

                        val targetSong = if (savedSongId != -1L || !savedPath.isNullOrEmpty() || !savedTitle.isNullOrEmpty()) {
                            songs.find { it.id == savedSongId }
                                ?: songs.find { !savedPath.isNullOrEmpty() && it.path == savedPath }
                                ?: songs.find { !savedTitle.isNullOrEmpty() && it.title == savedTitle }
                                ?: songs.firstOrNull()
                        } else {
                            songs.firstOrNull()
                        }

                        if (targetSong != null) {
                            val targetIndex = songs.indexOfFirst { it.id == targetSong.id }.coerceAtLeast(0)
                            withContext(Dispatchers.Main) {
                                _queue.value = songs
                                _currentIndex.value = targetIndex
                                _currentSong.value = targetSong
                                parseLyricsForSong(targetSong)
                                updateNotificationState()
                                if (savedPos > 0) {
                                    audioEngine.seekTo(savedPos)
                                }
                            }
                        }
                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }

            // 5. Scan & Sync Device Songs silently in background
            launch(Dispatchers.IO) {
                val scanStart = System.currentTimeMillis()
                android.util.Log.d("StartupTiming", "[MusicViewModel.AsyncInit] Silent background MediaStore scan started")
                val scannedCount = repository.scanAndSyncDeviceSongs()
                android.util.Log.d("StartupTiming", "[MusicViewModel.AsyncInit] Silent background scan finished: $scannedCount songs in ${System.currentTimeMillis() - scanStart} ms")
            }
        }

        // Observe audio device changes for Smart Auto Switch & First Time Detection
        viewModelScope.launch {
            selectedAudioDevice.collect { device ->
                if (device != null) {
                    smartAutoPresetManager.onAudioDeviceConnected(device, _currentPreset.value) { preset ->
                        applyPreset(preset, isManual = false)
                    }
                }
            }
        }

        // Observe track changes for AI Genre Detection, Notification update & Playback state saving
        viewModelScope.launch {
            currentSong.collect { song ->
                if (song != null) {
                    savePlaybackState()
                    updateNotificationState()
                    smartAutoPresetManager.onSongChanged(
                        song.genre,
                        song.title,
                        song.artist,
                        _currentPreset.value,
                        selectedAudioDevice.value
                    ) { preset ->
                        applyPreset(preset, isManual = false)
                    }
                }
            }
        }
    }


    private fun savePlaybackState() {
        val song = _currentSong.value ?: return
        try {
            prefs.edit()
                .putLong("last_song_id", song.id)
                .putString("last_song_path", song.path)
                .putString("last_song_title", song.title)
                .putLong("last_position_ms", audioEngine.currentPosition.value)
                .apply()
        } catch (e: Exception) {
            // Ignore
        }
    }

    private fun startProgressJob() {
        progressJob?.cancel()
        progressJob = viewModelScope.launch {
            var saveCounter = 0
            while (true) {
                if (audioEngine.isPlaying.value) {
                    audioEngine.updateProgress()
                    saveCounter++
                    if (saveCounter % 10 == 0) { // Save every ~3 seconds during playback
                        savePlaybackState()
                    }
                }
                delay(300)
            }
        }
    }

    fun playPlaylist(songs: List<Song>, startIndex: Int = 0) {
        if (songs.isEmpty()) return
        val index = startIndex.coerceIn(0, songs.size - 1)
        val songToPlay = songs[index]
        _queue.value = songs
        _currentIndex.value = index
        _currentSong.value = songToPlay

        audioEngine.playSong(songToPlay)
        parseLyricsForSong(songToPlay)
        updateNotificationState()
        savePlaybackState()

        android.widget.Toast.makeText(
            getApplication(),
            "Memutar ${songs.size} lagu khusus dari playlist ini",
            android.widget.Toast.LENGTH_SHORT
        ).show()
    }

    fun playSong(song: Song, songList: List<Song> = allSongs.value) {
        val list = if (songList.isNotEmpty()) songList else listOf(song)
        _queue.value = list
        val index = list.indexOfFirst { it.id == song.id }.coerceAtLeast(0)
        _currentIndex.value = index
        _currentSong.value = song

        audioEngine.playSong(song)
        parseLyricsForSong(song)
        updateNotificationState()
        savePlaybackState()
    }

    fun togglePlayPause() {
        val current = _currentSong.value ?: return
        if (audioEngine.isPlaying.value) {
            audioEngine.pause()
        } else {
            audioEngine.resume(current)
        }
        updateNotificationState()
        savePlaybackState()
    }

    fun nextSong() {
        val list = _queue.value
        if (list.isEmpty()) return

        if (_repeatMode.value == RepeatMode.ONE && _currentSong.value != null) {
            playSong(_currentSong.value!!, list)
            return
        }

        val nextIndex = if (_isShuffle.value) {
            if (list.size > 1) {
                var rand = (0 until list.size).random()
                while (rand == _currentIndex.value) {
                    rand = (0 until list.size).random()
                }
                rand
            } else 0
        } else {
            (_currentIndex.value + 1) % list.size
        }

        _currentIndex.value = nextIndex
        val nextSong = list[nextIndex]
        _currentSong.value = nextSong
        audioEngine.playSong(nextSong)
        parseLyricsForSong(nextSong)
        updateNotificationState()
        savePlaybackState()
    }

    fun previousSong() {
        val list = _queue.value
        if (list.isEmpty()) return

        // If played more than 3 seconds, restart current song
        if (currentPosition.value > 3000) {
            seekTo(0)
            return
        }

        val prevIndex = if (_currentIndex.value - 1 < 0) list.size - 1 else _currentIndex.value - 1
        _currentIndex.value = prevIndex
        val prevSong = list[prevIndex]
        _currentSong.value = prevSong
        audioEngine.playSong(prevSong)
        parseLyricsForSong(prevSong)
        updateNotificationState()
        savePlaybackState()
    }

    private fun onSongCompleted() {
        when {
            _repeatMode.value == RepeatMode.ONE -> {
                _currentSong.value?.let { audioEngine.playSong(it) }
            }
            _isShuffle.value -> {
                nextSong()
            }
            _repeatMode.value == RepeatMode.ALL -> {
                nextSong()
            }
            _repeatMode.value == RepeatMode.OFF -> {
                if (_currentIndex.value < _queue.value.size - 1) {
                    nextSong()
                } else {
                    audioEngine.pause()
                }
            }
        }
        updateNotificationState()
    }

    fun seekTo(positionMs: Long) {
        audioEngine.seekTo(positionMs)
        updateNotificationState()
        savePlaybackState()
    }

    fun toggleRepeatMode() {
        _repeatMode.value = when (_repeatMode.value) {
            RepeatMode.OFF -> RepeatMode.ALL
            RepeatMode.ALL -> RepeatMode.ONE
            RepeatMode.ONE -> RepeatMode.OFF
        }
        prefs.edit().putString("repeat_mode", _repeatMode.value.name).apply()
        updateNotificationState()
    }

    fun toggleShuffle() {
        _isShuffle.value = !_isShuffle.value
        prefs.edit().putBoolean("is_shuffle", _isShuffle.value).apply()
        updateNotificationState()
    }

    fun setPlaybackMode(mode: PlaybackMode) {
        when (mode) {
            PlaybackMode.SEQUENTIAL -> {
                _repeatMode.value = RepeatMode.ALL
                _isShuffle.value = false
            }
            PlaybackMode.SHUFFLE -> {
                _isShuffle.value = true
                _repeatMode.value = RepeatMode.ALL
            }
            PlaybackMode.REPEAT_ONE -> {
                _repeatMode.value = RepeatMode.ONE
                _isShuffle.value = false
            }
            PlaybackMode.REPEAT_OFF -> {
                _repeatMode.value = RepeatMode.OFF
                _isShuffle.value = false
            }
        }
        prefs.edit()
            .putString("repeat_mode", _repeatMode.value.name)
            .putBoolean("is_shuffle", _isShuffle.value)
            .apply()
        updateNotificationState()
    }

    fun setSleepTimerInMinutes(totalMinutes: Int) {
        sleepTimerJob?.cancel()
        val clampedMinutes = totalMinutes.coerceIn(1, 12 * 60) // Max 12 hours (720 minutes)
        val durationMs = clampedMinutes * 60 * 1000L
        val endTime = System.currentTimeMillis() + durationMs

        sleepTimerJob = viewModelScope.launch {
            while (true) {
                val remain = endTime - System.currentTimeMillis()
                if (remain <= 0) {
                    _sleepTimerRemainingMs.value = null
                    audioEngine.pause()
                    updateNotificationState()
                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                        android.widget.Toast.makeText(
                            getApplication(),
                            "Timer Tidur Selesai: Pemutaran Musik Dihentikan",
                            android.widget.Toast.LENGTH_LONG
                        ).show()
                    }
                    break
                } else {
                    _sleepTimerRemainingMs.value = remain
                }
                delay(1000)
            }
        }
        val hours = clampedMinutes / 60
        val mins = clampedMinutes % 60
        val timeLabel = if (hours > 0) "$hours Jam $mins Menit" else "$mins Menit"
        android.widget.Toast.makeText(
            getApplication(),
            "Timer Tidur Diaktifkan: $timeLabel",
            android.widget.Toast.LENGTH_SHORT
        ).show()
    }

    fun cancelSleepTimer() {
        sleepTimerJob?.cancel()
        sleepTimerJob = null
        _sleepTimerRemainingMs.value = null
        android.widget.Toast.makeText(getApplication(), "Timer Tidur Dibatalkan", android.widget.Toast.LENGTH_SHORT).show()
    }

    fun toggleFavorite(song: Song) {
        viewModelScope.launch {
            repository.toggleFavorite(song.id, song.isFavorite)
            // Update local current song state if matched
            if (_currentSong.value?.id == song.id) {
                _currentSong.value = _currentSong.value?.copy(isFavorite = !song.isFavorite)
            }
        }
    }

    fun setFullPlayerVisible(visible: Boolean) {
        _isFullPlayerVisible.value = visible
    }

    fun setSelectedTab(tab: Int) {
        _selectedTab.value = tab
    }

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun setFormatFilter(format: String) {
        _selectedFormatFilter.value = format
    }

    fun setFolderFilter(folder: String) {
        _selectedFolderFilter.value = folder
    }

    // EQ Functions
    fun applyPreset(preset: EqPreset, isManual: Boolean = true) {
        val updatedPreset = preset.copy(lastUsedTimestamp = System.currentTimeMillis())
        _currentPreset.value = updatedPreset
        audioEngine.applyPreset(updatedPreset)
        prefs.edit()
            .putString("eq_preset_name", updatedPreset.name)
            .putString("eq_band_gains", updatedPreset.bandGains.joinToString(","))
            .apply()
        if (updatedPreset.isCustom) {
            customEqManager.saveCustomPreset(updatedPreset)
            _customEqPresets.value = customEqManager.getCustomPresets()
        }
        if (isManual) {
            smartAutoPresetManager.setManualOverride(true)
            selectedAudioDevice.value?.let { device ->
                customEqManager.saveDevicePresetMapping(device.getDeviceKey(), updatedPreset.name)
            }
            smartAutoPresetManager.trackUserEqUsage(selectedAudioDevice.value, updatedPreset)
        }
    }

    fun toggleFavoritePreset(presetName: String) {
        customEqManager.toggleFavoritePreset(presetName)
        _favoritePresetNames.value = customEqManager.getFavoritePresetNames()
        _customEqPresets.value = customEqManager.getCustomPresets()
    }

    fun onNewDeviceUserDecision(
        device: AudioOutputDeviceModel,
        choice: String,
        remember: Boolean,
        presetToMap: EqPreset?
    ) {
        smartAutoPresetManager.onNewDeviceUserDecision(device, choice, remember, presetToMap) { preset ->
            applyPreset(preset, isManual = false)
        }
    }

    fun saveAutoLearnedPreset(suggestion: com.example.data.AutoLearnSuggestion) {
        val device = selectedAudioDevice.value
        val preset = EqPreset(suggestion.presetName, suggestion.bandGains, isPinned = true, isFavorite = true)
        customEqManager.saveCustomPreset(preset)
        if (device != null) {
            customEqManager.saveDevicePresetMapping(device.getDeviceKey(), suggestion.presetName)
        }
        _customEqPresets.value = customEqManager.getCustomPresets()
        applyPreset(preset, isManual = false)
        smartAutoPresetManager.clearAutoLearnSuggestion()
        android.widget.Toast.makeText(getApplication(), "Preset '${suggestion.presetName}' berhasil dipetakan ke ${suggestion.deviceName}", android.widget.Toast.LENGTH_SHORT).show()
    }

    fun saveEarCalibrationPreset(result: com.example.data.EarCalibrationResult) {
        val devName = selectedAudioDevice.value?.name ?: "Perangkat"
        val calibratedPreset = smartAutoPresetManager.generateCalibratedPreset(devName, result)
        customEqManager.saveCustomPreset(calibratedPreset)
        selectedAudioDevice.value?.let { dev ->
            customEqManager.saveDevicePresetMapping(dev.getDeviceKey(), calibratedPreset.name)
        }
        _customEqPresets.value = customEqManager.getCustomPresets()
        applyPreset(calibratedPreset, isManual = false)
        android.widget.Toast.makeText(getApplication(), "Hasil kalibrasi disimpan sebagai '${calibratedPreset.name}'", android.widget.Toast.LENGTH_SHORT).show()
    }

    fun clearNewDeviceEvent() {
        smartAutoPresetManager.clearNewDeviceEvent()
    }

    fun clearAutoSwitchNotification() {
        smartAutoPresetManager.clearAutoSwitchNotification()
    }

    fun clearAutoLearnSuggestion() {
        smartAutoPresetManager.clearAutoLearnSuggestion()
    }

    fun setBandGain(index: Int, gainDb: Float) {
        val gains = audioEngine.bandGains.value.toMutableList()
        if (index in gains.indices) {
            gains[index] = gainDb
            audioEngine.setBandGains(gains)
            prefs.edit()
                .putString("eq_band_gains", gains.joinToString(","))
                .apply()
        }
    }

    fun saveCustomPreset(presetName: String) {
        val gains = audioEngine.bandGains.value
        val newPreset = EqPreset(presetName, gains, lastUsedTimestamp = System.currentTimeMillis())
        customEqManager.saveCustomPreset(newPreset)
        _customEqPresets.value = customEqManager.getCustomPresets()
        _currentPreset.value = newPreset
        prefs.edit()
            .putString("eq_preset_name", newPreset.name)
            .putString("eq_band_gains", gains.joinToString(","))
            .apply()
        smartAutoPresetManager.setManualOverride(true)
        selectedAudioDevice.value?.let { device ->
            customEqManager.saveDevicePresetMapping(device.getDeviceKey(), newPreset.name)
        }
        android.widget.Toast.makeText(getApplication(), "Preset '$presetName' disimpan & terkunci untuk ${selectedAudioDevice.value?.name ?: "perangkat"}", android.widget.Toast.LENGTH_SHORT).show()
    }

    fun updateCustomPresetGains(presetName: String) {
        val gains = audioEngine.bandGains.value
        val newPreset = EqPreset(presetName, gains, lastUsedTimestamp = System.currentTimeMillis())
        customEqManager.saveCustomPreset(newPreset)
        _customEqPresets.value = customEqManager.getCustomPresets()
        _currentPreset.value = newPreset
        prefs.edit()
            .putString("eq_preset_name", newPreset.name)
            .putString("eq_band_gains", gains.joinToString(","))
            .apply()
        smartAutoPresetManager.setManualOverride(true)
        selectedAudioDevice.value?.let { device ->
            customEqManager.saveDevicePresetMapping(device.getDeviceKey(), newPreset.name)
        }
        android.widget.Toast.makeText(getApplication(), "Perubahan preset '$presetName' disimpan & terkunci", android.widget.Toast.LENGTH_SHORT).show()
    }

    fun renameCustomPreset(oldName: String, newName: String) {
        val renamed = customEqManager.renameCustomPreset(oldName, newName)
        if (renamed != null) {
            _customEqPresets.value = customEqManager.getCustomPresets()
            if (_currentPreset.value.name.equals(oldName, ignoreCase = true)) {
                _currentPreset.value = renamed
                prefs.edit().putString("eq_preset_name", newName).apply()
            }
            android.widget.Toast.makeText(getApplication(), "Preset diubah nama menjadi '$newName'", android.widget.Toast.LENGTH_SHORT).show()
        }
    }

    fun duplicatePreset(preset: EqPreset) {
        val duplicate = customEqManager.duplicatePreset(preset)
        _customEqPresets.value = customEqManager.getCustomPresets()
        applyPreset(duplicate)
        android.widget.Toast.makeText(getApplication(), "Preset '${duplicate.name}' dibuat", android.widget.Toast.LENGTH_SHORT).show()
    }

    fun deleteCustomPreset(presetName: String) {
        customEqManager.deleteCustomPreset(presetName)
        _customEqPresets.value = customEqManager.getCustomPresets()
        _pinnedPresetNames.value = customEqManager.getPinnedPresetNames()
        if (_currentPreset.value.name.equals(presetName, ignoreCase = true)) {
            applyPreset(EqPreset.DEFAULT_PRESETS[0])
        }
        android.widget.Toast.makeText(getApplication(), "Preset '$presetName' telah dihapus", android.widget.Toast.LENGTH_SHORT).show()
    }

    fun togglePinPreset(presetName: String) {
        val isNowPinned = customEqManager.togglePinPreset(presetName)
        _pinnedPresetNames.value = customEqManager.getPinnedPresetNames()
        _customEqPresets.value = customEqManager.getCustomPresets()
        val msg = if (isNowPinned) "Preset '$presetName' dipin ke depan" else "Pin preset '$presetName' dilepas"
        android.widget.Toast.makeText(getApplication(), msg, android.widget.Toast.LENGTH_SHORT).show()
    }

    fun resetToFlat() {
        val flatPreset = EqPreset.DEFAULT_PRESETS[0]
        applyPreset(flatPreset)
        android.widget.Toast.makeText(getApplication(), "Equalizer di-reset ke Flat", android.widget.Toast.LENGTH_SHORT).show()
    }

    fun setBassBoost(level: Int) {
        audioEngine.setBassBoost(level)
        prefs.edit().putInt("bass_boost_level", level).apply()
    }

    fun setTrebleBoost(level: Int) {
        audioEngine.setTrebleBoost(level)
        prefs.edit().putInt("treble_boost_level", level).apply()
    }

    fun setBitPerfectMode(enabled: Boolean) {
        audioEngine.setBitPerfectMode(enabled)
        prefs.edit().putBoolean("is_bit_perfect", enabled).apply()
    }

    // Lyrics Functions
    fun setTranslationLanguage(langCode: String) {
        _translationLanguage.value = langCode
        prefs.edit().putString("lyrics_translation_lang", langCode).apply()
        _currentSong.value?.let { parseLyricsForSong(it) }
    }

    private fun parseLyricsForSong(song: Song) {
        if (!song.lyrics.isNullOrEmpty()) {
            val parsed = LrcParser.parse(song.lyrics)
            _lyricsLines.value = parsed
            triggerLyricsTranslation(parsed, song.id)
        } else {
            lyricsTranslationJob?.cancel()
            _lyricsLines.value = emptyList()
            // Automatically fetch online lyrics from LRCLIB if available
            fetchOnlineLyrics(song)
        }
    }

    private fun triggerLyricsTranslation(parsed: List<LrcLine>, songId: Long) {
        lyricsTranslationJob?.cancel()
        val lang = _translationLanguage.value
        if (lang == "none" || parsed.isEmpty()) return

        lyricsTranslationJob = viewModelScope.launch {
            try {
                val translated = com.example.util.LyricsTranslator.translateLyrics(parsed, lang)
                if (_currentSong.value?.id == songId && _translationLanguage.value == lang) {
                    _lyricsLines.value = translated
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    fun fetchOnlineLyrics(song: Song? = _currentSong.value) {
        val target = song ?: return
        viewModelScope.launch {
            _isFetchingLyrics.value = true
            val lyricsText = repository.fetchAndSyncOnlineLyrics(target)
            if (!lyricsText.isNullOrEmpty()) {
                val updatedSong = target.copy(lyrics = lyricsText)
                if (_currentSong.value?.id == target.id) {
                    _currentSong.value = updatedSong
                    val parsed = LrcParser.parse(lyricsText)
                    _lyricsLines.value = parsed
                    triggerLyricsTranslation(parsed, target.id)
                }
            }
            _isFetchingLyrics.value = false
        }
    }

    fun updateManualLyrics(songId: Long, newLyrics: String) {
        viewModelScope.launch {
            repository.updateSongLyrics(songId, newLyrics)
            if (_currentSong.value?.id == songId) {
                _currentSong.value = _currentSong.value?.copy(lyrics = newLyrics)
                val parsed = LrcParser.parse(newLyrics)
                _lyricsLines.value = parsed
                triggerLyricsTranslation(parsed, songId)
            }
        }
    }

    // Playlists
    fun createPlaylist(name: String) {
        viewModelScope.launch {
            repository.createPlaylist(name)
        }
    }

    fun deletePlaylist(playlistId: Long) {
        viewModelScope.launch {
            repository.deletePlaylist(playlistId)
        }
    }

    fun addSongToPlaylist(playlistId: Long, songId: Long) {
        viewModelScope.launch {
            repository.addSongToPlaylist(playlistId, songId)
        }
    }

    fun removeSongFromPlaylist(playlistId: Long, songId: Long) {
        viewModelScope.launch {
            repository.removeSongFromPlaylist(playlistId, songId)
        }
    }

    fun scanDeviceSongs() {
        if (_isScanning.value) return
        _isScanning.value = true
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            try {
                val count = repository.scanAndSyncDeviceSongs()
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                    _isScanning.value = false
                    android.widget.Toast.makeText(
                        getApplication(),
                        if (count > 0) "Berhasil memindai $count lagu" else "Pemindaian selesai: Tidak ada lagu ditemukan di folder/penyimpanan yang dipilih",
                        android.widget.Toast.LENGTH_SHORT
                    ).show()
                }
            } catch (e: Exception) {
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                    _isScanning.value = false
                    android.widget.Toast.makeText(
                        getApplication(),
                        "Gagal memindai lagu: ${e.message}",
                        android.widget.Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }
    }

    fun deleteSong(song: Song, deletePhysicalFile: Boolean = true) {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            if (deletePhysicalFile) {
                try {
                    if (song.path.isNotBlank()) {
                        val file = java.io.File(song.path)
                        if (file.exists()) {
                            file.delete()
                        }
                    }
                    if (song.uri.isNotBlank()) {
                        try {
                            val uri = android.net.Uri.parse(song.uri)
                            getApplication<Application>().contentResolver.delete(uri, null, null)
                        } catch (e: Exception) {
                            android.util.Log.w("MusicViewModel", "ContentResolver delete: ${e.message}")
                        }
                    }
                } catch (e: Exception) {
                    android.util.Log.e("MusicViewModel", "Physical file delete failed: ${e.message}")
                }
            }

            repository.deleteSong(song.id)

            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                if (_currentSong.value?.id == song.id) {
                    if (_queue.value.size > 1) {
                        nextSong()
                    } else {
                        audioEngine.pause()
                        _currentSong.value = null
                    }
                }
                _queue.value = _queue.value.filter { it.id != song.id }
                android.widget.Toast.makeText(
                    getApplication(),
                    if (deletePhysicalFile) "File '${song.title}' berhasil dihapus dari perangkat!" else "Lagu '${song.title}' dihapus dari aplikasi",
                    android.widget.Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    private var cachedNotificationBitmap: Bitmap? = null
    private var cachedNotificationSongId: Long? = null

    private fun updateNotificationState() {
        val song = _currentSong.value ?: return
        val service = musicService ?: return

        // 1. Immediately check LRU cache for 0ms artwork availability
        val memoryCached = com.example.util.getAudioArtworkCached(song.id) ?: if (cachedNotificationSongId == song.id) cachedNotificationBitmap else null

        if (memoryCached != null) {
            cachedNotificationBitmap = memoryCached
            cachedNotificationSongId = song.id
            dispatchNotification(song, service, memoryCached)
        } else {
            // Dispatch text immediately so media session updates without delay
            dispatchNotification(song, service, null)

            // Asynchronously fetch/extract artwork on IO thread and immediately update notification
            cachedNotificationSongId = song.id
            viewModelScope.launch(Dispatchers.IO) {
                val bitmap = extractAudioArtworkBitmap(getApplication(), song)
                if (cachedNotificationSongId == song.id && bitmap != null) {
                    cachedNotificationBitmap = bitmap
                    withContext(Dispatchers.Main) {
                        dispatchNotification(song, service, bitmap)
                    }
                }
            }
        }

        // Pre-cache next song artwork in queue for seamless immediate next notification updates
        val nextIdx = _currentIndex.value + 1
        val q = _queue.value
        if (nextIdx < q.size) {
            val nextSong = q[nextIdx]
            viewModelScope.launch(Dispatchers.IO) {
                if (com.example.util.getAudioArtworkCached(nextSong.id) == null) {
                    extractAudioArtworkBitmap(getApplication(), nextSong)
                }
            }
        }
    }

    private fun dispatchNotification(song: Song, service: MusicService, bitmap: Bitmap?) {
        val songDuration = if (song.duration > 0) song.duration else duration.value
        service.updateNotification(
            title = song.title,
            artist = song.artist,
            album = if (song.album.isNotBlank()) song.album else "AuraAudio Album",
            durationMs = songDuration,
            currentPosMs = currentPosition.value,
            isPlaying = audioEngine.isPlaying.value,
            artworkBitmap = bitmap
        )
    }

    override fun onCleared() {
        super.onCleared()
        progressJob?.cancel()
        audioOutputManager.unregister()
        if (isBound) {
            try {
                getApplication<Application>().unbindService(serviceConnection)
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
        audioEngine.releasePlayer()
    }
}
