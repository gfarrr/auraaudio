package com.example.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.example.model.Song
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class MonetPalette(
    val backgroundColor: Color,
    val surfaceColor: Color,
    val primaryAccent: Color,
    val textColorPrimary: Color,
    val textColorSecondary: Color,
    val sliderTrackColor: Color,
    val isDarkBg: Boolean
)

object MonetColorExtractor {

    // Default Monet Palettes
    val DefaultPalette = MonetPalette(
        backgroundColor = Color(0xFF1E1B2E),
        surfaceColor = Color(0xFF2A2640),
        primaryAccent = Color(0xFFD0BCFF),
        textColorPrimary = Color(0xFFF5EFFE),
        textColorSecondary = Color(0xFFCCC2DC),
        sliderTrackColor = Color(0x66D0BCFF),
        isDarkBg = true
    )

    fun extractPaletteFromSong(context: Context, song: Song?): MonetPalette {
        if (song == null) return DefaultPalette

        val artUri = song.albumArtUri
        if (!artUri.isNullOrBlank()) {
            try {
                val uri = Uri.parse(artUri)
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    val options = BitmapFactory.Options().apply { inSampleSize = 8 }
                    val bitmap = BitmapFactory.decodeStream(stream, null, options)
                    if (bitmap != null) {
                        return extractPaletteFromBitmap(bitmap)
                    }
                }
            } catch (e: Exception) {
                // Fallback to MediaMetadataRetriever
            }
        }

        // Try extracting embedded artwork from song path or uri using MediaMetadataRetriever
        try {
            val retriever = android.media.MediaMetadataRetriever()
            val target = song.path.ifBlank { song.uri }
            if (target.isNotBlank()) {
                if (target.startsWith("content://")) {
                    retriever.setDataSource(context, Uri.parse(target))
                } else {
                    retriever.setDataSource(target)
                }
                val bytes = retriever.embeddedPicture
                retriever.release()
                if (bytes != null && bytes.isNotEmpty()) {
                    val options = BitmapFactory.Options().apply { inSampleSize = 8 }
                    val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
                    if (bitmap != null) {
                        return extractPaletteFromBitmap(bitmap)
                    }
                }
            }
        } catch (e: Exception) {
            // Ignore failure
        }

        // Generate dynamic palette deterministically from song title and artist hash
        return generatePaletteFromHash(song.title + song.artist)
    }

    fun extractPaletteFromBitmap(bitmap: Bitmap): MonetPalette {
        return try {
            val scaled = Bitmap.createScaledBitmap(bitmap, 4, 4, false)
            var redSum = 0L
            var greenSum = 0L
            var blueSum = 0L
            for (x in 0 until 4) {
                for (y in 0 until 4) {
                    val pixel = scaled.getPixel(x, y)
                    redSum += (pixel shr 16) and 0xFF
                    greenSum += (pixel shr 8) and 0xFF
                    blueSum += pixel and 0xFF
                }
            }
            scaled.recycle()

            val avgR = (redSum / 16).toInt().coerceIn(0, 255)
            val avgG = (greenSum / 16).toInt().coerceIn(0, 255)
            val avgB = (blueSum / 16).toInt().coerceIn(0, 255)

            val luminance = (0.299 * avgR + 0.587 * avgG + 0.114 * avgB) / 255.0
            val isDark = luminance < 0.55

            createHarmonizedPalette(avgR, avgG, avgB, isDark)
        } catch (e: Exception) {
            DefaultPalette
        }
    }

    private fun generatePaletteFromHash(input: String): MonetPalette {
        val hash = input.hashCode()
        val r = (hash and 0xFF0000 shr 16).coerceIn(40, 220)
        val g = (hash and 0x00FF00 shr 8).coerceIn(40, 220)
        val b = (hash and 0x0000FF).coerceIn(40, 220)

        val luminance = (0.299 * r + 0.587 * g + 0.114 * b) / 255.0
        val isDark = luminance < 0.55

        return createHarmonizedPalette(r, g, b, isDark)
    }

    private fun createHarmonizedPalette(r: Int, g: Int, b: Int, isDark: Boolean): MonetPalette {
        return if (isDark) {
            // Dark album -> dark saturated background
            val bgR = (r * 0.35f).toInt().coerceIn(15, 60)
            val bgG = (g * 0.35f).toInt().coerceIn(15, 60)
            val bgB = (b * 0.35f).toInt().coerceIn(20, 75)

            val surfaceR = (bgR + 20).coerceIn(30, 90)
            val surfaceG = (bgG + 20).coerceIn(30, 90)
            val surfaceB = (bgB + 25).coerceIn(35, 100)

            val accentR = (r + 80).coerceIn(160, 255)
            val accentG = (g + 80).coerceIn(160, 255)
            val accentB = (b + 80).coerceIn(160, 255)

            MonetPalette(
                backgroundColor = Color(bgR, bgG, bgB),
                surfaceColor = Color(surfaceR, surfaceG, surfaceB),
                primaryAccent = Color(accentR, accentG, accentB),
                textColorPrimary = Color(0xFFF5F5F5),
                textColorSecondary = Color(0xFFD1D1D1),
                sliderTrackColor = Color(accentR, accentG, accentB, 100),
                isDarkBg = true
            )
        } else {
            // Bright album -> softer tinted background
            val bgR = (r + 140).coerceIn(200, 245)
            val bgG = (g + 140).coerceIn(200, 245)
            val bgB = (b * 0.5f + 160).toInt().coerceIn(210, 250)

            val surfaceR = (bgR - 15).coerceIn(180, 235)
            val surfaceG = (bgG - 15).coerceIn(180, 235)
            val surfaceB = (bgB - 15).coerceIn(190, 240)

            val accentR = (r * 0.8f).toInt().coerceIn(20, 120)
            val accentG = (g * 0.8f).toInt().coerceIn(20, 120)
            val accentB = (b * 0.8f).toInt().coerceIn(30, 140)

            MonetPalette(
                backgroundColor = Color(bgR, bgG, bgB),
                surfaceColor = Color(surfaceR, surfaceG, surfaceB),
                primaryAccent = Color(accentR, accentG, accentB),
                textColorPrimary = Color(0xFF1A1A1A),
                textColorSecondary = Color(0xFF4A4A4A),
                sliderTrackColor = Color(accentR, accentG, accentB, 80),
                isDarkBg = false
            )
        }
    }
}
