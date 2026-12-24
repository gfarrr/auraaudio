package com.example.data

import android.content.Context
import android.media.AudioDeviceInfo
import android.os.Build
import com.example.model.EqPreset
import com.example.player.AudioOutputDeviceModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.abs

data class AutoLearnSuggestion(
    val deviceName: String,
    val presetName: String,
    val bandGains: List<Float>
)

data class EarCalibrationResult(
    val bassRating: Int, // -1: Kurang, 0: Pas, 1: Terlalu Banyak
    val midRating: Int,  // -1: Kurang Jelas, 0: Pas, 1: Terlalu Tajam
    val trebleRating: Int, // -1: Kurang, 0: Pas, 1: Terlalu Tajam
    val subBassRating: Int, // -1: Kurang, 0: Pas, 1: Terlalu Banyak
    val voiceRating: Int // -1: Kurang Jelas, 0: Pas, 1: Terlalu Tajam
)

class SmartAutoPresetManager(
    private val context: Context,
    private val customEqManager: CustomEqManager
) {
    private val prefs = context.getSharedPreferences("aura_smart_auto_preset_prefs", Context.MODE_PRIVATE)

    private val _newDeviceDetectedEvent = MutableStateFlow<AudioOutputDeviceModel?>(null)
    val newDeviceDetectedEvent: StateFlow<AudioOutputDeviceModel?> = _newDeviceDetectedEvent.asStateFlow()

    private val _autoSwitchNotification = MutableStateFlow<String?>(null)
    val autoSwitchNotification: StateFlow<String?> = _autoSwitchNotification.asStateFlow()

    private val _autoLearnSuggestion = MutableStateFlow<AutoLearnSuggestion?>(null)
    val autoLearnSuggestion: StateFlow<AutoLearnSuggestion?> = _autoLearnSuggestion.asStateFlow()

    private val _manualOverride = MutableStateFlow(false)
    val manualOverride: StateFlow<Boolean> = _manualOverride.asStateFlow()

    private var currentDeviceId: String = ""

    fun clearNewDeviceEvent() {
        _newDeviceDetectedEvent.value = null
    }

    fun clearAutoSwitchNotification() {
        _autoSwitchNotification.value = null
    }

    fun clearAutoLearnSuggestion() {
        _autoLearnSuggestion.value = null
    }

    fun setManualOverride(override: Boolean) {
        _manualOverride.value = override
    }

    /**
     * Called when a new audio output device is connected/selected.
     */
    fun onAudioDeviceConnected(
        device: AudioOutputDeviceModel,
        currentPreset: EqPreset,
        onApplyPreset: (EqPreset) -> Unit
    ) {
        val deviceKey = device.getDeviceKey()
        currentDeviceId = deviceKey

        val isKnown = customEqManager.isDeviceKnown(deviceKey)
        val mappedPresetName = customEqManager.getDevicePresetMapping(deviceKey)

        if (mappedPresetName != null) {
            _manualOverride.value = true
            val allPresets = EqPreset.DEFAULT_PRESETS + customEqManager.getCustomPresets()
            val targetPreset = allPresets.firstOrNull { it.name.equals(mappedPresetName, ignoreCase = true) }
            if (targetPreset != null) {
                onApplyPreset(targetPreset)
                _autoSwitchNotification.value = "${device.getFormattedBadge()} tersambung • Preset '${targetPreset.name}' aktif"
            }
        } else {
            _manualOverride.value = false
            if (!isKnown && device.isExternal) {
                // First time device detected
                _newDeviceDetectedEvent.value = device
            }
        }
    }

    /**
     * Handle first time device user decision
     */
    fun onNewDeviceUserDecision(
        device: AudioOutputDeviceModel,
        chosenAction: String, // "flat", "preset", "later"
        rememberChoice: Boolean,
        presetToMap: EqPreset?,
        onApplyPreset: (EqPreset) -> Unit
    ) {
        val deviceKey = device.getDeviceKey()
        if (rememberChoice) {
            customEqManager.markDeviceKnown(deviceKey)
        }

        when (chosenAction) {
            "flat" -> {
                val flatPreset = EqPreset.DEFAULT_PRESETS[0]
                onApplyPreset(flatPreset)
                if (rememberChoice) {
                    customEqManager.saveDevicePresetMapping(deviceKey, flatPreset.name)
                }
            }
            "preset" -> {
                val p = presetToMap ?: EqPreset.DEFAULT_PRESETS[0]
                onApplyPreset(p)
                if (rememberChoice) {
                    customEqManager.saveDevicePresetMapping(deviceKey, p.name)
                }
            }
            "later" -> {
                // Do nothing
            }
        }
        _newDeviceDetectedEvent.value = null
    }

    /**
     * AI Genre Detection and Auto Switching
     */
    fun onSongChanged(
        genre: String?,
        title: String?,
        artist: String?,
        currentPreset: EqPreset,
        device: AudioOutputDeviceModel? = null,
        onApplyPreset: (EqPreset) -> Unit
    ) {
        // DO NOT auto-switch if user manually set a preset OR if active device has a saved preset mapping!
        if (_manualOverride.value) return

        val activeDevice = device
        val devKey = activeDevice?.getDeviceKey() ?: currentDeviceId
        if (devKey != null && customEqManager.getDevicePresetMapping(devKey) != null) {
            // Output device (e.g. Speaker HP or Bluetooth) has a saved preset mapping, keep it locked
            return
        }

        if (genre.isNullOrBlank() && title.isNullOrBlank()) return

        val detectedGenrePresetName = matchGenreToPresetName(genre, title, artist)
        if (detectedGenrePresetName != null) {
            val allPresets = EqPreset.DEFAULT_PRESETS + customEqManager.getCustomPresets()
            val target = allPresets.firstOrNull { it.name.equals(detectedGenrePresetName, ignoreCase = true) }
            if (target != null && !target.name.equals(currentPreset.name, ignoreCase = true)) {
                onApplyPreset(target)
                _autoSwitchNotification.value = "Genre terpindai: ${genre ?: "Auto"} • Preset '${target.name}' aktif"
            }
        }
    }

    private fun matchGenreToPresetName(genre: String?, title: String?, artist: String?): String? {
        val combined = "${genre ?: ""} ${title ?: ""} ${artist ?: ""}".lowercase()
        return when {
            combined.contains("edm") || combined.contains("dance") || combined.contains("electronic") || combined.contains("house") || combined.contains("techno") || combined.contains("dubstep") -> "Electronic"
            combined.contains("rock") || combined.contains("metal") || combined.contains("punk") || combined.contains("alternative") || combined.contains("hard rock") -> "Rock"
            combined.contains("podcast") || combined.contains("talk") || combined.contains("speech") || combined.contains("audiobook") || combined.contains("voice") -> "Vocal Boost"
            combined.contains("anime") || combined.contains("vocaloid") || combined.contains("j-pop") || combined.contains("jpop") -> "Vocal Boost"
            combined.contains("classical") || combined.contains("symphony") || combined.contains("orchestra") || combined.contains("piano") || combined.contains("instrumental") -> "Acoustic"
            combined.contains("pop") || combined.contains("indie pop") || combined.contains("r&b") || combined.contains("hip hop") || combined.contains("rap") -> "Pop"
            combined.contains("jazz") || combined.contains("blues") || combined.contains("soul") -> "Jazz"
            else -> null
        }
    }

    /**
     * Track user manual EQ band usage per device to offer Auto-Learn suggestions
     */
    fun trackUserEqUsage(device: AudioOutputDeviceModel?, preset: EqPreset) {
        if (device == null) return
        val deviceKey = device.getDeviceKey()
        val countKey = "usage_count_${deviceKey}_${preset.name.lowercase()}"
        val currentCount = prefs.getInt(countKey, 0) + 1
        prefs.edit().putInt(countKey, currentCount).apply()

        // If user used this preset/custom setup 4+ times on this device, suggest auto-learning it!
        if (currentCount >= 4) {
            val currentMapping = customEqManager.getDevicePresetMapping(deviceKey)
            if (!preset.name.equals(currentMapping, ignoreCase = true)) {
                _autoLearnSuggestion.value = AutoLearnSuggestion(
                    deviceName = device.name,
                    presetName = preset.name,
                    bandGains = preset.bandGains
                )
            }
        }
    }

    /**
     * Generate Smart Recommendation string
     */
    fun getSmartRecommendation(device: AudioOutputDeviceModel?, currentPreset: EqPreset): String {
        val devName = device?.name ?: "Perangkat"
        val mappedName = if (device != null) customEqManager.getDevicePresetMapping(device.getDeviceKey()) else null
        return if (mappedName != null) {
            "Perangkat $devName dikonfigurasi dengan preset '$mappedName'."
        } else {
            "Anda sedang memakai $devName. Kami menyarankan preset 'Vocal Boost' atau 'Bass Booster' sesuai preferensi Anda."
        }
    }

    /**
     * Ear Calibration Calculation Engine
     */
    fun generateCalibratedPreset(deviceName: String, result: EarCalibrationResult): EqPreset {
        // Base 10 band gains
        val gains = FloatArray(10) { 0f }

        // Sub Bass (31Hz, 62Hz)
        when (result.subBassRating) {
            -1 -> { gains[0] += 5f; gains[1] += 4f } // Kurang
            1  -> { gains[0] -= 4f; gains[1] -= 3f } // Terlalu banyak
        }

        // Bass (125Hz, 250Hz)
        when (result.bassRating) {
            -1 -> { gains[1] += 4f; gains[2] += 5f; gains[3] += 3f }
            1  -> { gains[1] -= 3f; gains[2] -= 4f; gains[3] -= 2f }
        }

        // Mid / Voice (500Hz, 1kHz, 2kHz)
        when (result.voiceRating) {
            -1 -> { gains[4] += 4f; gains[5] += 5f; gains[6] += 4f } // Kurang jelas
            1  -> { gains[4] -= 3f; gains[5] -= 4f; gains[6] -= 3f } // Terlalu tajam
        }

        // Treble (4kHz, 8kHz, 16kHz)
        when (result.trebleRating) {
            -1 -> { gains[7] += 3f; gains[8] += 5f; gains[9] += 4f } // Kurang
            1  -> { gains[7] -= 3f; gains[8] -= 4f; gains[9] -= 4f } // Terlalu tajam
        }

        val calibratedName = "Kalibrasi - $deviceName"
        return EqPreset(calibratedName, gains.toList(), isPinned = true, isFavorite = true, lastUsedTimestamp = System.currentTimeMillis())
    }
}

fun AudioOutputDeviceModel.getDeviceKey(): String {
    return name.lowercase().replace(" ", "_").trim()
}

fun AudioOutputDeviceModel.getFormattedBadge(): String {
    val prefix = when {
        typeName.contains("Bluetooth", ignoreCase = true) -> "🎧"
        typeName.contains("Kabel", ignoreCase = true) || typeName.contains("Earphone", ignoreCase = true) -> "🎧"
        typeName.contains("USB", ignoreCase = true) -> "🔌"
        else -> "🔊"
    }
    return "$prefix $name"
}
