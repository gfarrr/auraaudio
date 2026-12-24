package com.example.data

import android.content.Context
import android.content.SharedPreferences
import com.example.model.EqPreset
import org.json.JSONArray
import org.json.JSONObject

class CustomEqManager(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("aura_custom_eq_prefs", Context.MODE_PRIVATE)

    companion object {
        private const val KEY_CUSTOM_PRESETS = "custom_presets_json"
        private const val KEY_PINNED_PRESETS = "pinned_preset_names"
        private const val KEY_FAVORITE_PRESETS = "favorite_preset_names"
        private const val KEY_KNOWN_DEVICES = "known_device_ids"
        private const val KEY_DEVICE_PRESET_MAP = "device_preset_map_json"
    }

    fun getFavoritePresetNames(): Set<String> {
        return prefs.getStringSet(KEY_FAVORITE_PRESETS, emptySet()) ?: emptySet()
    }

    fun isPresetFavorite(name: String): Boolean {
        return getFavoritePresetNames().contains(name.lowercase())
    }

    fun toggleFavoritePreset(name: String): Boolean {
        val currentFavs = getFavoritePresetNames().toMutableSet()
        val lowerName = name.lowercase()
        val isNowFav = if (currentFavs.contains(lowerName)) {
            currentFavs.remove(lowerName)
            false
        } else {
            currentFavs.add(lowerName)
            true
        }
        prefs.edit().putStringSet(KEY_FAVORITE_PRESETS, currentFavs).apply()

        val customPresets = getCustomPresets().toMutableList()
        val index = customPresets.indexOfFirst { it.name.equals(name, ignoreCase = true) }
        if (index >= 0) {
            customPresets[index] = customPresets[index].copy(isFavorite = isNowFav)
            saveAll(customPresets)
        }
        return isNowFav
    }

    fun getKnownDevices(): Set<String> {
        return prefs.getStringSet(KEY_KNOWN_DEVICES, emptySet()) ?: emptySet()
    }

    fun markDeviceKnown(deviceId: String) {
        val known = getKnownDevices().toMutableSet()
        known.add(deviceId.lowercase())
        prefs.edit().putStringSet(KEY_KNOWN_DEVICES, known).apply()
    }

    fun isDeviceKnown(deviceId: String): Boolean {
        return getKnownDevices().contains(deviceId.lowercase())
    }

    fun getDevicePresetMapping(deviceId: String): String? {
        val jsonString = prefs.getString(KEY_DEVICE_PRESET_MAP, "{}") ?: "{}"
        return try {
            val obj = JSONObject(jsonString)
            if (obj.has(deviceId.lowercase())) obj.getString(deviceId.lowercase()) else null
        } catch (e: Exception) {
            null
        }
    }

    fun saveDevicePresetMapping(deviceId: String, presetName: String) {
        markDeviceKnown(deviceId)
        val jsonString = prefs.getString(KEY_DEVICE_PRESET_MAP, "{}") ?: "{}"
        try {
            val obj = JSONObject(jsonString)
            obj.put(deviceId.lowercase(), presetName)
            prefs.edit().putString(KEY_DEVICE_PRESET_MAP, obj.toString()).apply()
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun getPinnedPresetNames(): Set<String> {
        return prefs.getStringSet(KEY_PINNED_PRESETS, emptySet()) ?: emptySet()
    }

    fun isPresetPinned(name: String): Boolean {
        return getPinnedPresetNames().contains(name.lowercase())
    }

    fun togglePinPreset(name: String): Boolean {
        val currentPinned = getPinnedPresetNames().toMutableSet()
        val lowerName = name.lowercase()
        val isNowPinned = if (currentPinned.contains(lowerName)) {
            currentPinned.remove(lowerName)
            false
        } else {
            currentPinned.add(lowerName)
            true
        }
        prefs.edit().putStringSet(KEY_PINNED_PRESETS, currentPinned).apply()

        // If custom preset, update its isPinned flag as well
        val customPresets = getCustomPresets().toMutableList()
        val index = customPresets.indexOfFirst { it.name.equals(name, ignoreCase = true) }
        if (index >= 0) {
            customPresets[index] = customPresets[index].copy(isPinned = isNowPinned)
            saveAll(customPresets)
        }
        return isNowPinned
    }

    fun getCustomPresets(): List<EqPreset> {
        val jsonString = prefs.getString(KEY_CUSTOM_PRESETS, null) ?: return emptyList()
        val pinnedNames = getPinnedPresetNames()
        val favNames = getFavoritePresetNames()
        val presets = mutableListOf<EqPreset>()
        try {
            val jsonArray = JSONArray(jsonString)
            for (i in 0 until jsonArray.length()) {
                val obj = jsonArray.getJSONObject(i)
                val name = obj.getString("name")
                val isPinned = pinnedNames.contains(name.lowercase()) || obj.optBoolean("isPinned", false)
                val isFav = favNames.contains(name.lowercase()) || obj.optBoolean("isFavorite", false)
                val lastUsedTimestamp = obj.optLong("lastUsedTimestamp", 0L)
                val gainsArray = obj.getJSONArray("gains")
                val gains = mutableListOf<Float>()
                for (j in 0 until gainsArray.length()) {
                    gains.add(gainsArray.getDouble(j).toFloat())
                }
                presets.add(EqPreset(name, gains, isPinned, isFav, lastUsedTimestamp))
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        return presets
    }

    fun saveCustomPreset(preset: EqPreset) {
        val current = getCustomPresets().toMutableList()
        val index = current.indexOfFirst { it.name.equals(preset.name, ignoreCase = true) }
        val pinnedNames = getPinnedPresetNames()
        val favNames = getFavoritePresetNames()
        val isPinned = pinnedNames.contains(preset.name.lowercase()) || preset.isPinned
        val isFav = favNames.contains(preset.name.lowercase()) || preset.isFavorite

        val updatedPreset = preset.copy(isPinned = isPinned, isFavorite = isFav)
        if (index >= 0) {
            current[index] = updatedPreset
        } else {
            current.add(updatedPreset)
        }
        saveAll(current)
    }

    fun renameCustomPreset(oldName: String, newName: String): EqPreset? {
        val current = getCustomPresets().toMutableList()
        val index = current.indexOfFirst { it.name.equals(oldName, ignoreCase = true) }
        if (index >= 0) {
            val oldPreset = current[index]
            val renamedPreset = oldPreset.copy(name = newName)
            current[index] = renamedPreset
            saveAll(current)

            // Update pinned names set if old name was pinned
            val pinned = getPinnedPresetNames().toMutableSet()
            if (pinned.remove(oldName.lowercase())) {
                pinned.add(newName.lowercase())
                prefs.edit().putStringSet(KEY_PINNED_PRESETS, pinned).apply()
            }
            return renamedPreset
        }
        return null
    }

    fun duplicatePreset(preset: EqPreset): EqPreset {
        val current = getCustomPresets()
        var copyName = "${preset.name} (Copy)"
        var counter = 2
        while (current.any { it.name.equals(copyName, ignoreCase = true) } || EqPreset.DEFAULT_PRESETS.any { it.name.equals(copyName, ignoreCase = true) }) {
            copyName = "${preset.name} (Copy $counter)"
            counter++
        }
        val duplicate = EqPreset(copyName, preset.bandGains, isPinned = false, lastUsedTimestamp = System.currentTimeMillis())
        saveCustomPreset(duplicate)
        return duplicate
    }

    fun deleteCustomPreset(name: String) {
        val current = getCustomPresets().filterNot { it.name.equals(name, ignoreCase = true) }
        saveAll(current)

        // Remove from pinned names if present
        val pinned = getPinnedPresetNames().toMutableSet()
        if (pinned.remove(name.lowercase())) {
            prefs.edit().putStringSet(KEY_PINNED_PRESETS, pinned).apply()
        }
    }

    private fun saveAll(presets: List<EqPreset>) {
        try {
            val jsonArray = JSONArray()
            for (preset in presets) {
                val obj = JSONObject()
                obj.put("name", preset.name)
                obj.put("isPinned", preset.isPinned)
                obj.put("isFavorite", preset.isFavorite)
                obj.put("lastUsedTimestamp", preset.lastUsedTimestamp)
                val gainsArray = JSONArray()
                preset.bandGains.forEach { gainsArray.put(it.toDouble()) }
                obj.put("gains", gainsArray)
                jsonArray.put(obj)
            }
            prefs.edit().putString(KEY_CUSTOM_PRESETS, jsonArray.toString()).apply()
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }
}
