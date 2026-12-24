package com.example.model

data class Song(
    val id: Long,
    val title: String,
    val artist: String,
    val album: String,
    val duration: Long, // in milliseconds
    val uri: String,
    val path: String,
    val format: String, // e.g. FLAC, MP3, WAV, AAC, ALAC, OGG
    val sampleRate: Int = 44100, // Hz e.g. 96000, 44100
    val bitrate: Int = 320, // kbps e.g. 1411, 320
    val bitDepth: Int = 16, // bit depth e.g. 16 or 24 or 32
    val fileSize: Long = 0L, // size in bytes
    val dateAdded: Long = System.currentTimeMillis(), // epoch timestamp in ms
    val isLossless: Boolean = false,
    val genre: String = "Pop",
    val albumArtUri: String? = null,
    val isFavorite: Boolean = false,
    val lyrics: String? = null
) {
    val folderPath: String
        get() = if (path.startsWith("http")) "Online Demo" else path.substringBeforeLast('/', "Penyimpanan Internal")

    val folderName: String
        get() = if (path.startsWith("http")) "Online Demo" else path.substringBeforeLast('/').substringAfterLast('/', "Folder Musik")

    val durationFormatted: String
        get() {
            val totalSeconds = duration / 1000
            val minutes = totalSeconds / 60
            val seconds = totalSeconds % 60
            return String.format("%d:%02d", minutes, seconds)
        }

    val fileSizeFormatted: String
        get() {
            if (fileSize <= 0) return "2.5 MB"
            val mb = fileSize / (1024f * 1024f)
            return String.format("%.2f MB", mb)
        }

    val dateAddedFormatted: String
        get() {
            if (dateAdded <= 0) return "Terbaru"
            val sdf = java.text.SimpleDateFormat("dd MMM yyyy, HH:mm", java.util.Locale("id", "ID"))
            return sdf.format(java.util.Date(if (dateAdded < 10000000000L) dateAdded * 1000 else dateAdded))
        }

    val audioQualityLabel: String
        get() = if (isLossless) {
            val srKhz = if (sampleRate % 1000 == 0) "${sampleRate / 1000}" else String.format(java.util.Locale.US, "%.1f", sampleRate / 1000f)
            "$format ${srKhz}kHz / ${bitDepth}-bit"
        } else {
            "$format $bitrate kbps"
        }
}
