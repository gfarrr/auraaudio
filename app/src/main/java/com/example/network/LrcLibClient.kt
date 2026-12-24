package com.example.network

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class LrcLibResult(
    val syncedLyrics: String?,
    val plainLyrics: String?
)

class LrcLibClient {
    private val client = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(6, TimeUnit.SECONDS)
        .build()

    private fun cleanString(input: String): String {
        return input
            .replace(Regex("(?i)\\(official video\\)"), "")
            .replace(Regex("(?i)\\(official music video\\)"), "")
            .replace(Regex("(?i)\\(lyric video\\)"), "")
            .replace(Regex("(?i)\\(audio\\)"), "")
            .replace(Regex("(?i)\\[official video\\]"), "")
            .replace(Regex("(?i)\\[4k\\]"), "")
            .replace(Regex("(?i)\\(remastered.*\\)"), "")
            .replace(Regex("(?i)\\[remastered.*\\]"), "")
            .replace(Regex("(?i)ft\\..*"), "")
            .replace(Regex("(?i)feat\\..*"), "")
            .trim()
    }

    suspend fun fetchLyrics(artist: String, title: String): LrcLibResult? = withContext(Dispatchers.IO) {
        val rawArtist = artist.trim()
        val rawTitle = title.trim()
        val cleanedArtist = cleanString(artist)
        val cleanedTitle = cleanString(title)

        // 1. Try exact LRCLIB match with raw parameters
        fetchFromLrcLibGet(rawArtist, rawTitle)?.let { return@withContext it }

        // 2. Try exact LRCLIB match with cleaned parameters
        if (cleanedArtist != rawArtist || cleanedTitle != rawTitle) {
            fetchFromLrcLibGet(cleanedArtist, cleanedTitle)?.let { return@withContext it }
        }

        // 3. Try LRCLIB search query with raw title + artist
        fetchFromLrcLibSearch("$rawArtist $rawTitle")?.let { return@withContext it }

        // 4. Try LRCLIB search query with cleaned title + artist
        fetchFromLrcLibSearch("$cleanedArtist $cleanedTitle")?.let { return@withContext it }

        // 5. Try LRCLIB search query with cleaned title ONLY
        if (cleanedTitle.length > 2) {
            fetchFromLrcLibSearch(cleanedTitle)?.let { return@withContext it }
        }

        // 6. Secondary Lyrics Source: Lyrics.ovh API fallback
        fetchFromLyricsOvh(cleanedArtist, cleanedTitle)?.let { return@withContext it }

        return@withContext null
    }

    private fun fetchFromLrcLibGet(artist: String, title: String): LrcLibResult? {
        if (artist.isBlank() || title.isBlank()) return null
        try {
            val encodedArtist = URLEncoder.encode(artist, "UTF-8")
            val encodedTitle = URLEncoder.encode(title, "UTF-8")
            val url = "https://lrclib.net/api/get?artist_name=$encodedArtist&track_name=$encodedTitle"
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", "AuraAudioPlayer/2.0 (Android Music Player)")
                .build()

            client.newCall(request).execute().use { response ->
                if (response.isSuccessful) {
                    val bodyString = response.body?.string()
                    if (!bodyString.isNullOrEmpty()) {
                        val json = JSONObject(bodyString)
                        val synced = json.optString("syncedLyrics", null)
                        val plain = json.optString("plainLyrics", null)
                        if (!synced.isNullOrEmpty() && synced != "null") {
                            return LrcLibResult(syncedLyrics = synced, plainLyrics = plain)
                        } else if (!plain.isNullOrEmpty() && plain != "null") {
                            return LrcLibResult(syncedLyrics = null, plainLyrics = plain)
                        }
                    }
                }
            }
        } catch (_: Exception) {}
        return null
    }

    private fun fetchFromLrcLibSearch(query: String): LrcLibResult? {
        if (query.isBlank()) return null
        try {
            val encodedQuery = URLEncoder.encode(query, "UTF-8")
            val url = "https://lrclib.net/api/search?q=$encodedQuery"
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", "AuraAudioPlayer/2.0 (Android Music Player)")
                .build()

            client.newCall(request).execute().use { response ->
                if (response.isSuccessful) {
                    val bodyString = response.body?.string()
                    if (!bodyString.isNullOrEmpty()) {
                        val array = JSONArray(bodyString)
                        if (array.length() > 0) {
                            // Prioritize synced lyrics in search results
                            for (i in 0 until array.length()) {
                                val item = array.getJSONObject(i)
                                val synced = item.optString("syncedLyrics", null)
                                val plain = item.optString("plainLyrics", null)
                                if (!synced.isNullOrEmpty() && synced != "null") {
                                    return LrcLibResult(syncedLyrics = synced, plainLyrics = plain)
                                }
                            }
                            // Return first available plain lyrics
                            for (i in 0 until array.length()) {
                                val item = array.getJSONObject(i)
                                val plain = item.optString("plainLyrics", null)
                                if (!plain.isNullOrEmpty() && plain != "null") {
                                    return LrcLibResult(syncedLyrics = null, plainLyrics = plain)
                                }
                            }
                        }
                    }
                }
            }
        } catch (_: Exception) {}
        return null
    }

    private fun fetchFromLyricsOvh(artist: String, title: String): LrcLibResult? {
        if (artist.isBlank() || title.isBlank()) return null
        try {
            val encodedArtist = URLEncoder.encode(artist, "UTF-8")
            val encodedTitle = URLEncoder.encode(title, "UTF-8")
            val url = "https://api.lyrics.ovh/v1/$encodedArtist/$encodedTitle"
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", "AuraAudioPlayer/2.0")
                .build()

            client.newCall(request).execute().use { response ->
                if (response.isSuccessful) {
                    val bodyString = response.body?.string()
                    if (!bodyString.isNullOrEmpty()) {
                        val json = JSONObject(bodyString)
                        val lyrics = json.optString("lyrics", null)
                        if (!lyrics.isNullOrEmpty() && lyrics != "null") {
                            return LrcLibResult(syncedLyrics = null, plainLyrics = lyrics)
                        }
                    }
                }
            }
        } catch (_: Exception) {}
        return null
    }
}
