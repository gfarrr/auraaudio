package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "songs")
data class SongEntity(
    @PrimaryKey val id: Long,
    val title: String,
    val artist: String,
    val album: String,
    val duration: Long,
    val uri: String,
    val path: String,
    val format: String,
    val sampleRate: Int,
    val bitrate: Int,
    val bitDepth: Int = 16,
    val fileSize: Long = 0L,
    val isLossless: Boolean,
    val albumArtUri: String?,
    val lyrics: String? = null,
    val dateAdded: Long = System.currentTimeMillis()
)
