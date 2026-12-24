package com.example.model

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.ui.graphics.vector.ImageVector

data class EqPreset(
    val name: String,
    val bandGains: List<Float>, // 10 band gains in dB (-12.0 to +12.0)
    val isPinned: Boolean = false,
    val isFavorite: Boolean = false,
    val lastUsedTimestamp: Long = 0L
) {
    val isCustom: Boolean
        get() = !DEFAULT_PRESETS.any { it.name.equals(name, ignoreCase = true) }

    fun getCategoryIcon(): ImageVector {
        val lowerName = name.lowercase()
        return when {
            lowerName.contains("bit-perfect") || lowerName.contains("lossless") -> Icons.Default.HighQuality
            lowerName.contains("bass") -> Icons.Default.GraphicEq
            lowerName.contains("vocal") || lowerName.contains("sing") -> Icons.Default.Mic
            lowerName.contains("rock") || lowerName.contains("metal") -> Icons.Default.ElectricBolt
            lowerName.contains("pop") || lowerName.contains("dance") -> Icons.Default.MusicNote
            lowerName.contains("jazz") || lowerName.contains("blues") -> Icons.Default.Headphones
            lowerName.contains("acoustic") || lowerName.contains("piano") -> Icons.Default.Piano
            lowerName.contains("electronic") || lowerName.contains("edm") -> Icons.Default.Speed
            lowerName.contains("game") || lowerName.contains("gaming") -> Icons.Default.SportsEsports
            lowerName.contains("flat") || lowerName.contains("neutral") -> Icons.Default.Tune
            isCustom -> Icons.Default.Bookmark
            else -> Icons.Default.Equalizer
        }
    }

    companion object {
        val FREQUENCIES = listOf("31Hz", "62Hz", "125Hz", "250Hz", "500Hz", "1kHz", "2kHz", "4kHz", "8kHz", "16kHz")

        val DEFAULT_PRESETS = listOf(
            EqPreset("Flat", listOf(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f)),
            EqPreset("Bit-Perfect Lossless", listOf(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f)),
            EqPreset("Bass Booster", listOf(7f, 8f, 6f, 3f, 1f, 0f, 0f, 0f, 0f, 0f)),
            EqPreset("Rock", listOf(5f, 4f, 2f, -1f, -2f, 0f, 2f, 3f, 4f, 5f)),
            EqPreset("Pop", listOf(-1f, 1f, 3f, 4f, 4f, 3f, 1f, -1f, 2f, 3f)),
            EqPreset("Jazz", listOf(3f, 2f, 1f, 2f, -1f, -1f, 0f, 1f, 2f, 3f)),
            EqPreset("Vocal Boost", listOf(-2f, -1f, 1f, 3f, 5f, 5f, 4f, 2f, 0f, -1f)),
            EqPreset("Acoustic", listOf(2f, 3f, 2f, 1f, 2f, 2f, 3f, 3f, 2f, 1f)),
            EqPreset("Electronic", listOf(6f, 5f, 2f, 0f, -2f, 2f, 1f, 3f, 5f, 6f))
        )
    }
}
