package com.example.data

import com.example.model.Playlist
import com.example.model.Song
import com.example.network.LrcLibClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

import kotlinx.coroutines.flow.flowOn

private val DEDUP_REGEX = Regex("[^a-z0-9]")

class MusicRepository(
    private val musicDao: MusicDao,
    private val scanner: MusicScanner,
    private val lrcClient: LrcLibClient
) {

    val allSongs: Flow<List<Song>> = combine(
        musicDao.getAllSongs(),
        musicDao.getFavoriteSongIds()
    ) { entities, favIds ->
        val favSet = favIds.toSet()
        entities
            .filter { it.duration >= 60000L && it.id != 101L && it.id != 102L && it.id != 103L && !it.uri.contains("soundhelix") }
            .distinctBy { entity ->
                val titleKey = entity.title.trim().lowercase(java.util.Locale.ROOT).replace(DEDUP_REGEX, "")
                val artistKey = entity.artist.trim().lowercase(java.util.Locale.ROOT).replace(DEDUP_REGEX, "")
                val durSec = entity.duration / 1000L
                if (titleKey.isNotBlank()) {
                    "$titleKey|$artistKey|$durSec"
                } else {
                    entity.id
                }
            }
            .map { entity ->
                Song(
                    id = entity.id,
                    title = entity.title,
                    artist = entity.artist,
                    album = entity.album,
                    duration = entity.duration,
                    uri = entity.uri,
                    path = entity.path,
                    format = entity.format,
                    sampleRate = entity.sampleRate,
                    bitrate = entity.bitrate,
                    bitDepth = entity.bitDepth,
                    fileSize = entity.fileSize,
                    dateAdded = entity.dateAdded,
                    isLossless = entity.isLossless,
                    albumArtUri = entity.albumArtUri,
                    isFavorite = favSet.contains(entity.id),
                    lyrics = entity.lyrics
                )
            }
    }.flowOn(Dispatchers.Default)

    val playlists: Flow<List<Playlist>> = musicDao.getAllPlaylists().map { entities ->
        entities.map { Playlist(id = it.id, name = it.name, createdAt = it.createdAt) }
    }

    val favoriteSongIds: Flow<List<Long>> = musicDao.getFavoriteSongIds()

    suspend fun scanAndSyncDeviceSongs(): Int = withContext(Dispatchers.IO) {
        try {
            musicDao.deleteDemoSongs()

            val scanned = scanner.scanDeviceSongs()
            
            if (scanned.isNotEmpty()) {
                val entities = scanned.map { song ->
                    SongEntity(
                        id = song.id,
                        title = song.title,
                        artist = song.artist,
                        album = song.album,
                        duration = song.duration,
                        uri = song.uri,
                        path = song.path,
                        format = song.format,
                        sampleRate = song.sampleRate,
                        bitrate = song.bitrate,
                        bitDepth = song.bitDepth,
                        fileSize = song.fileSize,
                        dateAdded = song.dateAdded,
                        isLossless = song.isLossless,
                        albumArtUri = song.albumArtUri,
                        lyrics = song.lyrics
                    )
                }
                val scannedIds = scanned.map { it.id }
                musicDao.insertSongs(entities)
                musicDao.deleteSongsNotIn(scannedIds)
            }

            return@withContext scanned.size
        } catch (e: Exception) {
            android.util.Log.e("MusicRepository", "Error scanning and syncing device songs: ${e.message}", e)
            return@withContext 0
        }
    }

    suspend fun toggleFavorite(songId: Long, currentIsFavorite: Boolean) = withContext(Dispatchers.IO) {
        if (currentIsFavorite) {
            musicDao.removeFavorite(songId)
        } else {
            musicDao.addFavorite(FavoriteEntity(songId = songId))
        }
    }

    suspend fun createPlaylist(name: String): Long = withContext(Dispatchers.IO) {
        musicDao.insertPlaylist(PlaylistEntity(name = name))
    }

    suspend fun deletePlaylist(playlistId: Long) = withContext(Dispatchers.IO) {
        musicDao.deletePlaylist(playlistId)
    }

    suspend fun addSongToPlaylist(playlistId: Long, songId: Long) = withContext(Dispatchers.IO) {
        musicDao.addSongToPlaylist(PlaylistSongCrossRef(playlistId = playlistId, songId = songId))
    }

    suspend fun removeSongFromPlaylist(playlistId: Long, songId: Long) = withContext(Dispatchers.IO) {
        musicDao.removeSongFromPlaylist(playlistId, songId)
    }

    fun getSongsForPlaylist(playlistId: Long): Flow<List<Song>> {
        return musicDao.getSongsForPlaylist(playlistId).combine(musicDao.getFavoriteSongIds()) { entities, favs ->
            val favSet = favs.toSet()
            entities
                .filter { it.duration >= 60000L }
                .map { entity ->
                Song(
                    id = entity.id,
                    title = entity.title,
                    artist = entity.artist,
                    album = entity.album,
                    duration = entity.duration,
                    uri = entity.uri,
                    path = entity.path,
                    format = entity.format,
                    sampleRate = entity.sampleRate,
                    bitrate = entity.bitrate,
                    bitDepth = entity.bitDepth,
                    fileSize = entity.fileSize,
                    dateAdded = entity.dateAdded,
                    isLossless = entity.isLossless,
                    albumArtUri = entity.albumArtUri,
                    isFavorite = favSet.contains(entity.id),
                    lyrics = entity.lyrics
                )
            }
        }
    }

    suspend fun deleteSong(songId: Long): Unit = withContext(Dispatchers.IO) {
        musicDao.deleteFavoriteForSong(songId)
        musicDao.deletePlaylistCrossRefForSong(songId)
        musicDao.deleteSong(songId)
    }

    suspend fun fetchAndSyncOnlineLyrics(song: Song): String? = withContext(Dispatchers.IO) {
        val songKey = "${song.artist.trim().lowercase()}|${song.title.trim().lowercase()}"
        val cached = musicDao.getLyrics(songKey)
        if (cached != null && (!cached.syncedLyrics.isNullOrEmpty() || !cached.plainLyrics.isNullOrEmpty())) {
            return@withContext cached.syncedLyrics ?: cached.plainLyrics
        }

        // Call LRCLIB
        val onlineResult = lrcClient.fetchLyrics(song.artist, song.title)
        val lyricsText = onlineResult?.syncedLyrics ?: onlineResult?.plainLyrics

        if (!lyricsText.isNullOrEmpty()) {
            musicDao.saveLyrics(
                LyricsEntity(
                    songKey = songKey,
                    syncedLyrics = onlineResult?.syncedLyrics,
                    plainLyrics = onlineResult?.plainLyrics
                )
            )
            // Update song entity in room
            val existing = musicDao.getSongById(song.id)
            if (existing != null) {
                musicDao.insertSongs(listOf(existing.copy(lyrics = lyricsText)))
            }
        }
        return@withContext lyricsText ?: song.lyrics
    }

    suspend fun updateSongLyrics(songId: Long, newLyrics: String) = withContext(Dispatchers.IO) {
        val existing = musicDao.getSongById(songId)
        if (existing != null) {
            musicDao.insertSongs(listOf(existing.copy(lyrics = newLyrics)))
        }
    }
}
