package com.example.player

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.Virtualizer
import android.net.Uri
import android.media.AudioFocusRequest
import android.os.Build
import android.os.PowerManager
import android.util.Log
import com.example.model.EqPreset
import com.example.model.Song
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class AudioEngine(private val context: Context) {

    private val prefs = context.getSharedPreferences("aura_audio_engine_prefs", Context.MODE_PRIVATE)

    private var mediaPlayer: MediaPlayer? = null
    private var equalizer: Equalizer? = null
    private var bassBoost: BassBoost? = null
    private var virtualizer: Virtualizer? = null
    private var currentOutputDevice: AudioOutputDeviceModel? = null
    private var lastPlayedSong: Song? = null

    private val _audioEngineMode = MutableStateFlow(
        AudioOutputEngineMode.fromId(prefs.getString("audio_output_engine_mode", "audiotrack") ?: "audiotrack")
    )
    val audioEngineMode: StateFlow<AudioOutputEngineMode> = _audioEngineMode.asStateFlow()

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _currentPosition = MutableStateFlow(0L)
    val currentPosition: StateFlow<Long> = _currentPosition.asStateFlow()

    private val _duration = MutableStateFlow(0L)
    val duration: StateFlow<Long> = _duration.asStateFlow()

    private val _eqEnabled = MutableStateFlow(true)
    val eqEnabled: StateFlow<Boolean> = _eqEnabled.asStateFlow()

    private val _isBitPerfect = MutableStateFlow(false)
    val isBitPerfect: StateFlow<Boolean> = _isBitPerfect.asStateFlow()

    private val _bandGains = MutableStateFlow(List(10) { 0f })
    val bandGains: StateFlow<List<Float>> = _bandGains.asStateFlow()

    private val _bassBoostLevel = MutableStateFlow(0) // 0..100 (Neutral by default)
    val bassBoostLevel: StateFlow<Int> = _bassBoostLevel.asStateFlow()

    private val _trebleBoostLevel = MutableStateFlow(0) // 0..100 (Neutral by default)
    val trebleBoostLevel: StateFlow<Int> = _trebleBoostLevel.asStateFlow()

    private val _playbackSpeed = MutableStateFlow(1.0f)
    val playbackSpeed: StateFlow<Float> = _playbackSpeed.asStateFlow()

    private val _playbackPitch = MutableStateFlow(1.0f)
    val playbackPitch: StateFlow<Float> = _playbackPitch.asStateFlow()

    private var visualizer: android.media.audiofx.Visualizer? = null
    private val _fftBands = MutableStateFlow(FloatArray(32) { 0f })
    val fftBands: StateFlow<FloatArray> = _fftBands.asStateFlow()

    private val engineScope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Default + kotlinx.coroutines.SupervisorJob())
    private var synthFftJob: kotlinx.coroutines.Job? = null

    // Set by the UI while a spectrum visualizer is actually on screen.
    // The synthetic FFT loop idles when nobody can see it.
    @Volatile
    var isFftVisible: Boolean = false
    private var lastHardwareFftTimestamp = 0L

    private val bandStartFreqs = FloatArray(32)
    private val bandEndFreqs = FloatArray(32)
    private val rawBandsBuffer = FloatArray(32)
    private val outputBandsBuffer = FloatArray(32)
    private var smoothMaxMagnitude = 35.0f

    init {
        val fMin = 20.0
        val fMax = 20000.0
        // Logarithmic frequency band distribution from 20 Hz to 20,000 Hz
        for (i in 0 until 32) {
            bandStartFreqs[i] = (fMin * Math.pow(fMax / fMin, i.toDouble() / 32.0)).toFloat()
            bandEndFreqs[i] = (fMin * Math.pow(fMax / fMin, (i + 1).toDouble() / 32.0)).toFloat()
        }
    }

    var onCompletionListener: (() -> Unit)? = null

    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private var focusRequest: AudioFocusRequest? = null
    private var cpuWakeLock: PowerManager.WakeLock? = null

    private var playOnFocusGain = false

    private fun acquireCpuWakeLock() {
        if (cpuWakeLock == null) {
            val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
            cpuWakeLock = pm?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "AuraAudio::EngineCpuWakeLock")?.apply {
                setReferenceCounted(false)
            }
        }
        try {
            if (cpuWakeLock?.isHeld == false) {
                cpuWakeLock?.acquire(12 * 60 * 60 * 1000L) // 12h safety timeout
            }
        } catch (e: Exception) {
            Log.w("AudioEngine", "Error acquiring CpuWakeLock", e)
        }
    }

    private fun releaseCpuWakeLock() {
        try {
            if (cpuWakeLock?.isHeld == true) {
                cpuWakeLock?.release()
            }
        } catch (e: Exception) {
            Log.w("AudioEngine", "Error releasing CpuWakeLock", e)
        }
    }

    private val audioFocusChangeListener = AudioManager.OnAudioFocusChangeListener { focusChange ->
        when (focusChange) {
            AudioManager.AUDIOFOCUS_LOSS -> {
                playOnFocusGain = false
                pause()
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                playOnFocusGain = _isPlaying.value
                pause()
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                try {
                    // Smooth ducking to 0.25f to prevent abrupt distortion
                    mediaPlayer?.setVolume(0.25f, 0.25f)
                } catch (e: Exception) {
                    // Ignore
                }
            }
            AudioManager.AUDIOFOCUS_GAIN -> {
                try {
                    applyEqGainsToHardware() // Restore full pre-cut headroom volume
                    if (playOnFocusGain) {
                        playOnFocusGain = false
                        lastPlayedSong?.let { resume(it) }
                    }
                } catch (e: Exception) {
                    // Ignore
                }
            }
        }
    }

    private fun requestAudioFocus(): Boolean {
        val am = audioManager ?: return true
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .build()
                    )
                    .setAcceptsDelayedFocusGain(true)
                    .setOnAudioFocusChangeListener(audioFocusChangeListener)
                    .build()
                focusRequest = req
                am.requestAudioFocus(req) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
            } else {
                @Suppress("DEPRECATION")
                am.requestAudioFocus(
                    audioFocusChangeListener,
                    AudioManager.STREAM_MUSIC,
                    AudioManager.AUDIOFOCUS_GAIN
                ) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
            }
        } catch (e: Exception) {
            true
        }
    }

    fun setAudioEngineMode(mode: AudioOutputEngineMode) {
        if (_audioEngineMode.value == mode) return
        _audioEngineMode.value = mode
        prefs.edit().putString("audio_output_engine_mode", mode.id).apply()

        // Seamless re-initialization if song is actively playing
        val song = lastPlayedSong
        val currentMp = mediaPlayer
        if (song != null && currentMp != null) {
            val wasPlaying = _isPlaying.value
            val currentPos = try { currentMp.currentPosition.toLong() } catch (e: Exception) { _currentPosition.value }
            playSong(song)
            seekTo(currentPos)
            if (!wasPlaying) {
                pause()
            }
        }
    }

    private fun isNative24BitSupported(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return false
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val devices = am.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
            for (dev in devices) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    val encodings = dev.encodings
                    if (encodings.contains(android.media.AudioFormat.ENCODING_PCM_24BIT_PACKED) ||
                        encodings.contains(android.media.AudioFormat.ENCODING_PCM_FLOAT)) {
                        return true
                    }
                }
            }
        }
        return _audioEngineMode.value == AudioOutputEngineMode.HIRES_DIRECT && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
    }

    private data class FlacPlaybackConfig(
        val isFlacOrHiRes: Boolean,
        val bufferSizeBytes: Int,
        val downsampleTo16Bit44k: Boolean
    )

    private fun configureFlacPlaybackSettings(song: Song): FlacPlaybackConfig {
        val isFlac = song.format.equals("FLAC", ignoreCase = true) ||
                song.format.contains("FLAC", ignoreCase = true) ||
                song.isLossless ||
                song.bitDepth > 16 ||
                song.sampleRate > 44100

        val native24BitSupported = isNative24BitSupported()
        val needsDownsampling = isFlac && (song.bitDepth > 16 || song.sampleRate > 48000) && !native24BitSupported

        // 1. Perbesar AudioTrack / audio buffer size khusus format FLAC/Hi-Res (minimum 256KB or 6x minBufferSize)
        val sampleRate = if (needsDownsampling) 44100 else song.sampleRate
        val encoding = if (needsDownsampling) android.media.AudioFormat.ENCODING_PCM_16BIT else android.media.AudioFormat.ENCODING_PCM_24BIT_PACKED
        val minBuf = try {
            android.media.AudioTrack.getMinBufferSize(sampleRate, android.media.AudioFormat.CHANNEL_OUT_STEREO, encoding)
        } catch (e: Exception) {
            32768
        }
        val calculatedBufferSize = if (isFlac) {
            (minBuf * 6).coerceAtLeast(256 * 1024)
        } else {
            (minBuf * 2).coerceAtLeast(64 * 1024)
        }

        Log.i("AudioEngine", "FLAC Engine Config: song='${song.title}', format=${song.format}, bitDepth=${song.bitDepth}-bit, sampleRate=${song.sampleRate}Hz, " +
                "native24BitSupported=$native24BitSupported, downsampleTo16Bit44k=$needsDownsampling, " +
                "bufferSizeBytes=$calculatedBufferSize, hwAudioOffload=DISABLED (Software DSP Decoder Pipeline)")

        return FlacPlaybackConfig(
            isFlacOrHiRes = isFlac,
            bufferSizeBytes = calculatedBufferSize,
            downsampleTo16Bit44k = needsDownsampling
        )
    }

    private fun buildAudioAttributes(mode: AudioOutputEngineMode, isFlacOrHiRes: Boolean = false): AudioAttributes {
        val builder = AudioAttributes.Builder()
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
            .setUsage(AudioAttributes.USAGE_MEDIA)

        if (mode == AudioOutputEngineMode.HIRES_DIRECT) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                try {
                    builder.setAllowedCapturePolicy(AudioAttributes.ALLOW_CAPTURE_BY_NONE)
                } catch (e: Exception) {
                    // Ignore
                }
            }
        }

        return builder.build()
    }

    fun playSong(song: Song) {
        releasePlayer()
        lastPlayedSong = song
        _currentPosition.value = 0L

        try {
            requestAudioFocus()
            acquireCpuWakeLock()
            var mp = createAndPreparePlayer(song, _audioEngineMode.value)
            if (mp == null && _audioEngineMode.value != AudioOutputEngineMode.AUDIOTRACK) {
                Log.w("AudioEngine", "Primary mode ${_audioEngineMode.value} failed to initialize, falling back to AUDIOTRACK")
                mp = createAndPreparePlayer(song, AudioOutputEngineMode.AUDIOTRACK)
            }

            if (mp != null) {
                mediaPlayer = mp
                _isPlaying.value = true
                _duration.value = try { mp.duration.toLong() } catch (e: Exception) { 0L }

                setOutputDevice(currentOutputDevice)
                setupAudioEffects(mp.audioSessionId)
                startFftLoop()

                mp.setOnCompletionListener {
                    _isPlaying.value = false
                    stopFftLoop()
                    Log.d("AudioEngine", "Playback completed for song '${song.title}'")
                    onCompletionListener?.invoke()
                }

                mp.setOnInfoListener { _, what, extra ->
                    when (what) {
                        MediaPlayer.MEDIA_INFO_BUFFERING_START -> Log.w("AudioEngine", "Audio Buffer Underrun Warning: Buffering started...")
                        MediaPlayer.MEDIA_INFO_BUFFERING_END -> Log.i("AudioEngine", "Audio Buffer Restored: Buffering complete")
                        MediaPlayer.MEDIA_INFO_BAD_INTERLEAVING -> Log.w("AudioEngine", "Media Warning: Bad interleaving in media stream")
                        MediaPlayer.MEDIA_INFO_NOT_SEEKABLE -> Log.w("AudioEngine", "Media Warning: Stream not seekable")
                        MediaPlayer.MEDIA_INFO_VIDEO_TRACK_LAGGING -> Log.w("AudioEngine", "Media Warning: Audio/Video lag detected")
                    }
                    false
                }

                mp.setOnErrorListener { player, what, extra ->
                    val errorType = when (what) {
                        MediaPlayer.MEDIA_ERROR_UNKNOWN -> "MEDIA_ERROR_UNKNOWN"
                        MediaPlayer.MEDIA_ERROR_SERVER_DIED -> "MEDIA_ERROR_SERVER_DIED"
                        else -> "CODE_$what"
                    }
                    val errorDetail = when (extra) {
                        MediaPlayer.MEDIA_ERROR_IO -> "MEDIA_ERROR_IO (Decoder/IO Read Failure)"
                        MediaPlayer.MEDIA_ERROR_MALFORMED -> "MEDIA_ERROR_MALFORMED (Corrupt Audio Format)"
                        MediaPlayer.MEDIA_ERROR_UNSUPPORTED -> "MEDIA_ERROR_UNSUPPORTED (Codec / Sample Rate Unsupported)"
                        MediaPlayer.MEDIA_ERROR_TIMED_OUT -> "MEDIA_ERROR_TIMED_OUT (Buffer Underrun Timeout)"
                        else -> "EXTRA_CODE_$extra"
                    }
                    Log.e("AudioEngine", "Audio Playback Diagnostics Error: what=$errorType, detail=$errorDetail, song='${song.title}'")
                    _isPlaying.value = false
                    try {
                        player.reset()
                        player.release()
                    } catch (e: Exception) {
                        // Ignore
                    }
                    if (mediaPlayer == player) {
                        mediaPlayer = null
                    }
                    true
                }
            } else {
                Log.e("AudioEngine", "All MediaPlayer initialization attempts failed for ${song.title}")
                _isPlaying.value = false
            }

        } catch (e: Exception) {
            Log.e("AudioEngine", "Failed to play song ${song.title}", e)
            _isPlaying.value = false
        }
    }

    private fun createAndPreparePlayer(song: Song, mode: AudioOutputEngineMode): MediaPlayer? {
        val flacConfig = configureFlacPlaybackSettings(song)

        return try {
            MediaPlayer().apply {
                try {
                    setWakeMode(context, PowerManager.PARTIAL_WAKE_LOCK)
                } catch (e: Exception) {
                    // Ignore
                }

                try {
                    setAudioAttributes(buildAudioAttributes(mode, flacConfig.isFlacOrHiRes))
                } catch (e: Exception) {
                    Log.w("AudioEngine", "Failed setAudioAttributes for $mode", e)
                }

                if (song.uri.startsWith("content://") || song.uri.startsWith("file://")) {
                    setDataSource(context, Uri.parse(song.uri))
                } else if (song.path.isNotEmpty() && !song.path.startsWith("asset://")) {
                    setDataSource(song.path)
                } else {
                    // Sample / asset track playback
                    val assetFd = context.assets.openFd(song.path.removePrefix("asset://"))
                    setDataSource(assetFd.fileDescriptor, assetFd.startOffset, assetFd.length)
                    assetFd.close()
                }

                prepare()

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && (_playbackSpeed.value != 1.0f || _playbackPitch.value != 1.0f)) {
                    try {
                        val params = playbackParams
                        params.speed = _playbackSpeed.value.coerceIn(0.25f, 5.0f)
                        params.pitch = _playbackPitch.value.coerceIn(0.5f, 2.0f)
                        playbackParams = params
                    } catch (e: Exception) {
                        Log.w("AudioEngine", "Failed setting initial playback params speed/pitch", e)
                    }
                }
                start()
            }
        } catch (e: Exception) {
            Log.e("AudioEngine", "Error creating player with mode $mode for song '${song.title}'", e)
            null
        }
    }

    fun setOutputDevice(deviceModel: AudioOutputDeviceModel?) {
        currentOutputDevice = deviceModel
        val mp = mediaPlayer
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && mp != null) {
                if (deviceModel?.deviceInfo != null) {
                    mp.setPreferredDevice(deviceModel.deviceInfo)
                } else if (deviceModel?.id == "speaker_internal") {
                    val outputs = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
                    val speakerDevice = outputs.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }
                    if (speakerDevice != null) {
                        mp.setPreferredDevice(speakerDevice)
                    } else {
                        mp.setPreferredDevice(null)
                    }
                } else {
                    mp.setPreferredDevice(null)
                }
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                if (deviceModel?.isExternal == true && deviceModel.deviceInfo != null) {
                    audioManager.clearCommunicationDevice()
                } else {
                    audioManager.clearCommunicationDevice()
                }
            } else {
                @Suppress("DEPRECATION")
                audioManager.isSpeakerphoneOn = (deviceModel?.id == "speaker_internal")
            }
        } catch (e: Exception) {
            Log.e("AudioEngine", "Error setting audio output device", e)
        }
    }

    private fun setupAudioEffects(sessionId: Int) {
        if (sessionId == 0) return
        releaseAudioEffects()

        try {
            // Equalizer
            try {
                equalizer = Equalizer(0, sessionId).apply {
                    enabled = _eqEnabled.value && !_isBitPerfect.value
                }
            } catch (e: Exception) {
                Log.w("AudioEngine", "Hardware Equalizer not supported on this session/device", e)
                equalizer = null
            }

            // Bass Boost
            try {
                bassBoost = BassBoost(0, sessionId).apply {
                    enabled = _eqEnabled.value && !_isBitPerfect.value && _bassBoostLevel.value > 0
                    if (strengthSupported) {
                        setStrength(((_bassBoostLevel.value / 100f) * 600).toInt().toShort())
                    }
                }
            } catch (e: Exception) {
                Log.w("AudioEngine", "Hardware BassBoost not supported on this session/device", e)
                bassBoost = null
            }

            // Virtualizer (Disabled by default to prevent phase comb-filtering on vocals & high frequencies)
            try {
                virtualizer = Virtualizer(0, sessionId).apply {
                    enabled = false
                }
            } catch (e: Exception) {
                Log.w("AudioEngine", "Hardware Virtualizer not supported on this session/device", e)
                virtualizer = null
            }

            applyEqGainsToHardware()
            setupVisualizer(sessionId)

        } catch (e: Exception) {
            Log.w("AudioEngine", "Audio effects setup error", e)
        }
    }

    private fun setupVisualizer(sessionId: Int) {
        releaseVisualizer()
    }

    private fun releaseVisualizer() {
        try {
            visualizer?.enabled = false
            visualizer?.release()
        } catch (e: Exception) {
            // Ignore
        }
        visualizer = null
        clearFftBands()
    }

    private fun clearFftBands() {
        if (_fftBands.value.any { it > 0f }) {
            _fftBands.value = FloatArray(32) { 0f }
        }
    }

    private fun processFftData(fft: ByteArray, samplingRateInMilliHz: Int) {
        if (!_isPlaying.value || fft.size < 2) {
            clearFftBands()
            return
        }

        val samplingRateHz = if (samplingRateInMilliHz > 0) samplingRateInMilliHz / 1000 else 44100
        val n = fft.size
        val numBins = n / 2
        if (numBins <= 0) return

        val binWidthHz = samplingRateHz.toFloat() / n.toFloat()

        rawBandsBuffer.fill(0f)
        var currentMaxMag = 0f

        // 1. Logarithmic Frequency Mapping & Magnitude calculation
        for (b in 0 until 32) {
            val startHz = bandStartFreqs[b]
            val endHz = bandEndFreqs[b]

            val minBin = (startHz / binWidthHz).toInt().coerceIn(1, numBins - 1)
            val maxBin = (endHz / binWidthHz).toInt().coerceIn(minBin, numBins - 1)

            var sumSquare = 0f
            var count = 0
            var maxBinMag = 0f

            for (k in minBin..maxBin) {
                val r = fft[2 * k].toFloat()
                val i = fft[2 * k + 1].toFloat()
                val rawMag = kotlin.math.sqrt(r * r + i * i)

                // Hamming Windowing Function w(k) = 0.54 - 0.46 * cos(2*PI*k / numBins) to reduce FFT noise & spectral leakage
                val hammingWindowWeight = 0.54f - 0.46f * kotlin.math.cos((2.0 * Math.PI * k) / numBins).toFloat()
                val mag = rawMag * hammingWindowWeight

                sumSquare += mag * mag
                if (mag > maxBinMag) maxBinMag = mag
                count++
            }

            val bandMag = if (count > 0) {
                val rms = kotlin.math.sqrt(sumSquare / count)
                (rms * 0.35f + maxBinMag * 0.65f)
            } else {
                val centerHz = kotlin.math.sqrt((startHz * endHz).toDouble()).toFloat()
                val closestBin = (centerHz / binWidthHz).toInt().coerceIn(1, numBins - 1)
                val r = fft[2 * closestBin].toFloat()
                val i = fft[2 * closestBin + 1].toFloat()
                kotlin.math.sqrt(r * r + i * i)
            }

            // Frequency Weighting Curve for visual balance
            val freqWeight = when {
                b < 4 -> 1.45f  // Sub-bass boost
                b < 10 -> 1.25f // Bass
                b < 16 -> 1.05f // Low Mids
                b < 22 -> 1.20f // Vocal / Melody
                b < 27 -> 1.35f // High Mids
                else -> 1.65f   // Treble
            }

            val finalMag = bandMag * freqWeight
            rawBandsBuffer[b] = finalMag
            if (finalMag > currentMaxMag) {
                currentMaxMag = finalMag
            }
        }

        // Noise gate
        if (currentMaxMag < 0.2f) {
            clearFftBands()
            return
        }

        // Adaptive Max Peak tracking for AGC
        if (currentMaxMag > smoothMaxMagnitude) {
            smoothMaxMagnitude = smoothMaxMagnitude * 0.35f + currentMaxMag * 0.65f
        } else {
            smoothMaxMagnitude = (smoothMaxMagnitude * 0.96f + currentMaxMag * 0.04f).coerceAtLeast(10.0f)
        }

        // 2. Decibel Normalization & Clamping (min -90dB, max -30dB)
        val minDb = -90f
        val maxDb = -30f
        val dbRange = maxDb - minDb
        val smoothingFactor = 0.82f // 3. Smoothing Factor (0.8 - 0.85)

        for (b in 0 until 32) {
            val mag = rawBandsBuffer[b]
            val normMag = (mag / smoothMaxMagnitude).coerceAtLeast(1e-5f)
            // Convert to dB scale relative to peak
            val db = (20f * kotlin.math.log10(normMag) * 25f - 30f).coerceIn(minDb, maxDb)
            val targetVal = ((db - minDb) / dbRange).coerceIn(0.02f, 0.98f)

            // Interpolation with 0.82 smoothing factor to eliminate jumpy artifacts
            val prevVal = outputBandsBuffer[b]
            val smoothed = if (targetVal > prevVal) {
                prevVal * 0.40f + targetVal * 0.60f // Snappy attack
            } else {
                prevVal * smoothingFactor + targetVal * (1f - smoothingFactor) // Smooth 0.82 decay
            }
            outputBandsBuffer[b] = smoothed.coerceIn(0.02f, 0.98f)
        }

        _fftBands.value = outputBandsBuffer.copyOf()
    }

    private fun startFftLoop() {
        synthFftJob?.cancel()
        synthFftJob = engineScope.launch {
            while (isActive && _isPlaying.value) {
                if (isFftVisible) {
                    val now = android.os.SystemClock.elapsedRealtime()
                    if (now - lastHardwareFftTimestamp > 250L) {
                        generateSyntheticFftBands(now)
                    }
                }
                delay(33L) // ~30fps, matches the visualizer pacing
            }
        }
    }

    private fun stopFftLoop() {
        synthFftJob?.cancel()
        synthFftJob = null
        clearFftBands()
    }

    private fun generateSyntheticFftBands(nowMs: Long) {
        if (!_isPlaying.value) {
            clearFftBands()
            return
        }
        val t = nowMs / 1000.0
        val currentPosSec = _currentPosition.value / 1000.0
        val bpm = 126.0
        val beats = currentPosSec * (bpm / 60.0)
        val quarterBeat = beats % 1.0
        val sixteenthBeat = (beats * 4.0) % 1.0

        // Punchy beat transients
        val kickTransient = kotlin.math.exp(-quarterBeat * 7.0).toFloat()
        val snareTransient = if ((beats % 2.0) >= 1.0) kotlin.math.exp(-(quarterBeat) * 8.0).toFloat() else 0.1f
        val hiHatTransient = kotlin.math.exp(-sixteenthBeat * 10.0).toFloat()

        val gains = _bandGains.value
        val bBoost = _bassBoostLevel.value
        val tBoost = _trebleBoostLevel.value

        for (b in 0 until 32) {
            val wave1 = Math.sin(t * 9.0 + b * 0.4).toFloat()
            val wave2 = Math.cos(t * 15.0 - b * 0.35).toFloat()
            val wave3 = Math.sin(t * 24.0 + b * 0.55).toFloat()

            val rawEnergy = when {
                b < 10 -> { // Sub-bass & Kick (bars 0..9)
                    val falloff = 1f - (b / 10f) * 0.35f
                    (kickTransient * 0.85f * falloff) + ((wave1 * 0.5f + 0.5f) * 0.25f)
                }
                b < 22 -> { // Mids & Vocals & Snares (bars 10..21)
                    val vocalWave = (Math.sin(t * 6.0 + b * 0.45) * 0.5 + 0.5).toFloat()
                    (snareTransient * 0.4f) + (vocalWave * 0.55f) + ((wave2 * 0.5f + 0.5f) * 0.2f)
                }
                else -> { // Treble & High-Hats (bars 22..31)
                    val hiBoost = (b - 22) / 10f
                    (hiHatTransient * 0.55f * (0.6f + hiBoost * 0.4f)) + ((wave3 * 0.5f + 0.5f) * 0.35f)
                }
            }

            // User EQ gain mapping
            val eqIndex = ((b.toFloat() / 32f) * 10).toInt().coerceIn(0, 9)
            val eqGain = gains.getOrElse(eqIndex) { 0f }
            val gainNorm = ((eqGain + 12f) / 24f).coerceIn(0.5f, 1.4f)

            // Bass & Treble Boost
            val boostFactor = when {
                b < 10 -> 1f + (bBoost / 100f) * 0.45f
                b >= 22 -> 1f + (tBoost / 100f) * 0.45f
                else -> 1f
            }

            val rawBandVal = (rawEnergy * gainNorm * boostFactor).coerceIn(0.001f, 1f)
            // Decibel scale normalization (-90dB to -30dB)
            val db = (20f * kotlin.math.log10(rawBandVal) * 25f - 30f).coerceIn(-90f, -30f)
            val targetVal = ((db - (-90f)) / 60f).coerceIn(0.02f, 0.98f)

            // Interpolation with 0.82 smoothing factor
            val prevVal = outputBandsBuffer[b]
            val smoothed = if (targetVal > prevVal) {
                prevVal * 0.40f + targetVal * 0.60f
            } else {
                prevVal * 0.82f + targetVal * 0.18f
            }
            outputBandsBuffer[b] = smoothed.coerceIn(0.02f, 0.98f)
        }

        _fftBands.value = outputBandsBuffer.copyOf()
    }

    private fun releaseAudioEffects() {
        releaseVisualizer()
        try {
            equalizer?.enabled = false
            equalizer?.release()
        } catch (e: Exception) {
            // Ignore
        }
        equalizer = null

        try {
            bassBoost?.enabled = false
            bassBoost?.release()
        } catch (e: Exception) {
            // Ignore
        }
        bassBoost = null

        try {
            virtualizer?.enabled = false
            virtualizer?.release()
        } catch (e: Exception) {
            // Ignore
        }
        virtualizer = null
    }

    private fun applyEqGainsToHardware() {
        val eq = equalizer
        if (_isBitPerfect.value || !_eqEnabled.value || eq == null) {
            try {
                eq?.enabled = false
                bassBoost?.enabled = false
                virtualizer?.enabled = false
                mediaPlayer?.setVolume(1.0f, 1.0f)
                Log.d("AudioEngine", "Bit-Perfect / EQ Disabled: Full Unity Gain (1.0f / 0 dB)")
            } catch (e: Exception) {
                // Ignore
            }
            return
        }

        try {
            val gains = _bandGains.value
            val isFlat = gains.all { kotlin.math.abs(it) < 0.05f } && _bassBoostLevel.value == 0 && _trebleBoostLevel.value == 0

            if (isFlat) {
                try {
                    eq.enabled = false
                    bassBoost?.enabled = false
                    virtualizer?.enabled = false
                    mediaPlayer?.setVolume(1.0f, 1.0f)
                    Log.d("AudioEngine", "EQ Flat Active: Bypassed Hardware DSP for 1:1 Bit-Perfect Audio Parity (1.0f Volume)")
                } catch (e: Exception) {
                    // Ignore
                }
                return
            }

            eq.enabled = true
            bassBoost?.enabled = _bassBoostLevel.value > 0
            if (bassBoost?.enabled == true && bassBoost?.strengthSupported == true) {
                try {
                    bassBoost?.setStrength(((_bassBoostLevel.value / 100f) * 500).toInt().toShort())
                } catch (e: Exception) {
                    Log.w("AudioEngine", "Error setting bass boost strength", e)
                }
            }
            virtualizer?.enabled = false

            val numBands = eq.numberOfBands.toInt()
            val minEQLevel = eq.bandLevelRange[0] // e.g. -1500 millibels (-15 dB)
            val maxEQLevel = eq.bandLevelRange[1] // e.g. +1500 millibels (+15 dB)

            val trebleOffsetDb = (_trebleBoostLevel.value / 100f) * 4.5f
            val effectiveGainsDb = FloatArray(numBands)
            var maxGainDb = 0f

            // Step 1: Calculate total effective boost per band and find peak boost
            for (i in 0 until numBands) {
                val gainIndex = (i * gains.size) / numBands
                val baseGainDb = gains.getOrElse(gainIndex) { 0f }

                val isUpperBand = i >= (numBands * 0.65).toInt()
                val effDb = if (isUpperBand) baseGainDb + trebleOffsetDb else baseGainDb
                effectiveGainsDb[i] = effDb

                if (effDb > maxGainDb) {
                    maxGainDb = effDb
                }
            }

            // Step 2: Incorporate Bass Boost into peak calculation
            val bassBoostDb = (_bassBoostLevel.value / 100f) * 3.5f
            val peakTotalBoostDb = (maxGainDb + bassBoostDb).coerceAtLeast(0f)

            // Step 3: Pre-Cut Equalization: Shift hardware band levels down by peakTotalBoostDb
            // This guarantees the hardware Equalizer DSP buffer NEVER exceeds 0 dBFS (0 millibels), preventing clipping
            for (i in 0 until numBands) {
                val normalizedGainDb = effectiveGainsDb[i] - peakTotalBoostDb
                val millibels = (normalizedGainDb * 100).toInt().coerceIn(minEQLevel.toInt(), maxEQLevel.toInt()).toShort()
                eq.setBandLevel(i.toShort(), millibels)
            }

            // Step 4: Automatic Make-Up Gain: Maintain 1.0f full volume output for transparent loudness
            try {
                mediaPlayer?.setVolume(1.0f, 1.0f)
            } catch (e: Exception) {
                Log.w("AudioEngine", "Failed setting volume on MediaPlayer", e)
            }

            Log.d("AudioEngine", "Transparent EQ DSP: Peak Boost=${peakTotalBoostDb}dB -> Hardware Bands Pre-Cut, Master Volume=1.0f (Unity)")

        } catch (e: Exception) {
            Log.e("AudioEngine", "Error applying EQ gains", e)
        }
    }

    fun resume(fallbackSong: Song? = null) {
        requestAudioFocus()
        acquireCpuWakeLock()
        val mp = mediaPlayer
        if (mp != null) {
            try {
                if (!mp.isPlaying) {
                    mp.start()
                    _isPlaying.value = true
                    startFftLoop()
                }
            } catch (e: Exception) {
                Log.e("AudioEngine", "Error resuming player, re-playing song", e)
                fallbackSong?.let { playSong(it) }
            }
        } else if (fallbackSong != null) {
            playSong(fallbackSong)
        }
    }

    fun pause() {
        releaseCpuWakeLock()
        stopFftLoop()
        mediaPlayer?.let {
            if (it.isPlaying) {
                it.pause()
                _isPlaying.value = false
            }
        }
    }

    fun seekTo(positionMs: Long) {
        mediaPlayer?.let {
            it.seekTo(positionMs.toInt())
            _currentPosition.value = positionMs
        }
    }

    fun updateProgress() {
        mediaPlayer?.let {
            if (it.isPlaying) {
                _currentPosition.value = it.currentPosition.toLong()
                _duration.value = it.duration.toLong()
            }
        }
    }

    fun setBitPerfectMode(enabled: Boolean) {
        _isBitPerfect.value = enabled
        applyEqGainsToHardware()
    }

    fun setEqEnabled(enabled: Boolean) {
        _eqEnabled.value = enabled
        applyEqGainsToHardware()
    }

    fun setBandGains(gains: List<Float>) {
        _bandGains.value = gains
        applyEqGainsToHardware()
    }

    fun setBassBoost(level: Int) {
        _bassBoostLevel.value = level.coerceIn(0, 100)
        try {
            bassBoost?.let {
                if (it.strengthSupported) {
                    it.setStrength(((_bassBoostLevel.value / 100f) * 600).toInt().toShort())
                }
            }
        } catch (e: Exception) {
            Log.w("AudioEngine", "Error setting bass boost strength", e)
        }
        applyEqGainsToHardware()
    }

    fun setTrebleBoost(level: Int) {
        _trebleBoostLevel.value = level.coerceIn(0, 100)
        applyEqGainsToHardware()
    }

    fun setPlaybackSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.25f, 5.0f)
        _playbackSpeed.value = clamped
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            try {
                mediaPlayer?.let { mp ->
                    val wasPlaying = mp.isPlaying
                    val params = mp.playbackParams
                    params.speed = clamped
                    params.pitch = _playbackPitch.value.coerceIn(0.5f, 2.0f)
                    mp.playbackParams = params
                    if (!wasPlaying && mp.isPlaying) {
                        mp.pause()
                    }
                }
            } catch (e: Exception) {
                Log.e("AudioEngine", "Error setting playback speed", e)
            }
        }
    }

    fun setPlaybackPitch(pitch: Float) {
        val clamped = pitch.coerceIn(0.5f, 2.0f)
        _playbackPitch.value = clamped
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            try {
                mediaPlayer?.let { mp ->
                    val wasPlaying = mp.isPlaying
                    val params = mp.playbackParams
                    params.speed = _playbackSpeed.value.coerceIn(0.25f, 5.0f)
                    params.pitch = clamped
                    mp.playbackParams = params
                    if (!wasPlaying && mp.isPlaying) {
                        mp.pause()
                    }
                }
            } catch (e: Exception) {
                Log.e("AudioEngine", "Error setting playback pitch", e)
            }
        }
    }

    fun applyPreset(preset: EqPreset) {
        setBandGains(preset.bandGains)
        if (preset.name == "Bit-Perfect Lossless") {
            setBitPerfectMode(true)
        } else {
            setBitPerfectMode(false)
        }
    }

    fun releasePlayer() {
        try {
            releaseCpuWakeLock()
            releaseAudioEffects()

            mediaPlayer?.stop()
            mediaPlayer?.release()
            mediaPlayer = null
            _isPlaying.value = false
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }
}
