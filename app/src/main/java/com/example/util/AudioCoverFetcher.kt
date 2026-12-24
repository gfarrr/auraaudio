package com.example.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.drawable.BitmapDrawable
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.util.Size
import androidx.collection.LruCache
import coil.ImageLoader
import coil.decode.DataSource
import coil.fetch.DrawableResult
import coil.fetch.FetchResult
import coil.fetch.Fetcher
import coil.key.Keyer
import coil.request.Options
import com.example.model.Song
import java.io.File

data class AudioCoverModel(
    val songId: Long,
    val path: String,
    val uri: String,
    val albumArtUri: String?
)

fun Song.toCoverModel(): AudioCoverModel = AudioCoverModel(
    songId = this.id,
    path = this.path,
    uri = this.uri,
    albumArtUri = this.albumArtUri
)

// Global fast in-memory LRU cache for decoded album artworks (64 covers)
val audioArtworkMemoryCache = LruCache<Long, Bitmap>(64)

fun getAudioArtworkCached(songId: Long): Bitmap? {
    return audioArtworkMemoryCache.get(songId)
}

class AudioCoverFetcher(
    private val context: Context,
    private val model: AudioCoverModel,
    private val options: Options
) : Fetcher {

    override suspend fun fetch(): FetchResult? {
        // Fast-path: Check memory cache first
        val cached = audioArtworkMemoryCache.get(model.songId)
        if (cached != null && !cached.isRecycled) {
            return DrawableResult(
                drawable = BitmapDrawable(context.resources, cached),
                isSampled = false,
                dataSource = DataSource.MEMORY
            )
        }

        // 1. Try albumArtUri if present and not blank
        if (!model.albumArtUri.isNullOrBlank()) {
            try {
                val uri = Uri.parse(model.albumArtUri)
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    val bytes = stream.readBytes()
                    if (bytes.isNotEmpty()) {
                        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, boundsOpts)
                        var sampleSize = 1
                        val maxDim = maxOf(boundsOpts.outWidth, boundsOpts.outHeight)
                        while (maxDim / sampleSize > 512) {
                            sampleSize *= 2
                        }
                        val opts = BitmapFactory.Options().apply {
                            inSampleSize = sampleSize
                            inPreferredConfig = Bitmap.Config.ARGB_8888
                        }
                        val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
                        if (bitmap != null) {
                            audioArtworkMemoryCache.put(model.songId, bitmap)
                            return DrawableResult(
                                drawable = BitmapDrawable(context.resources, bitmap),
                                isSampled = sampleSize > 1,
                                dataSource = DataSource.DISK
                            )
                        }
                    }
                }
            } catch (e: Exception) {
                // Fall through
            }
        }

        // 2. Try contentResolver.loadThumbnail on Android 10+ (API 29+)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && model.uri.startsWith("content://")) {
            try {
                val bitmap = context.contentResolver.loadThumbnail(
                    Uri.parse(model.uri),
                    Size(512, 512),
                    null
                )
                if (bitmap != null) {
                    audioArtworkMemoryCache.put(model.songId, bitmap)
                    return DrawableResult(
                        drawable = BitmapDrawable(context.resources, bitmap),
                        isSampled = true,
                        dataSource = DataSource.DISK
                    )
                }
            } catch (e: Exception) {
                // Fall through
            }
        }

        // 3. Extract embedded picture using MediaMetadataRetriever
        var retriever: MediaMetadataRetriever? = null
        try {
            retriever = MediaMetadataRetriever()
            var loaded = false
            if (model.path.isNotBlank() && File(model.path).exists()) {
                retriever.setDataSource(model.path)
                loaded = true
            } else if (model.uri.isNotBlank()) {
                retriever.setDataSource(context, Uri.parse(model.uri))
                loaded = true
            }

            if (loaded) {
                val bytes = retriever.embeddedPicture
                if (bytes != null && bytes.isNotEmpty()) {
                    val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, boundsOpts)
                    var sampleSize = 1
                    val maxDim = maxOf(boundsOpts.outWidth, boundsOpts.outHeight)
                    while (maxDim / sampleSize > 512) {
                        sampleSize *= 2
                    }
                    val opts = BitmapFactory.Options().apply {
                        inSampleSize = sampleSize
                        inPreferredConfig = Bitmap.Config.ARGB_8888
                    }
                    val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
                    if (bitmap != null) {
                        audioArtworkMemoryCache.put(model.songId, bitmap)
                        return DrawableResult(
                            drawable = BitmapDrawable(context.resources, bitmap),
                            isSampled = sampleSize > 1,
                            dataSource = DataSource.DISK
                        )
                    }
                }
            }
        } catch (e: Exception) {
            // Ignore
        } finally {
            try {
                retriever?.release()
            } catch (_: Exception) {}
        }

        return null
    }

    class Factory(private val context: Context) : Fetcher.Factory<AudioCoverModel> {
        override fun create(data: AudioCoverModel, options: Options, imageLoader: ImageLoader): Fetcher {
            return AudioCoverFetcher(context, data, options)
        }
    }
}

class AudioCoverKeyer : Keyer<AudioCoverModel> {
    override fun key(data: AudioCoverModel, options: Options): String {
        return "audio_cover_${data.songId}_${data.path.hashCode()}"
    }
}

fun extractAudioArtworkBitmap(context: Context, song: Song): Bitmap? {
    // 0. Check in-memory LRU cache first for 0ms response
    val cached = audioArtworkMemoryCache.get(song.id)
    if (cached != null && !cached.isRecycled) {
        return cached
    }

    // 1. albumArtUri
    if (!song.albumArtUri.isNullOrBlank()) {
        try {
            val uri = Uri.parse(song.albumArtUri)
            context.contentResolver.openInputStream(uri)?.use { stream ->
                val bytes = stream.readBytes()
                if (bytes.isNotEmpty()) {
                    val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, boundsOpts)
                    var sampleSize = 1
                    val maxDim = maxOf(boundsOpts.outWidth, boundsOpts.outHeight)
                    while (maxDim / sampleSize > 384) {
                        sampleSize *= 2
                    }
                    val opts = BitmapFactory.Options().apply {
                        inSampleSize = sampleSize
                        inPreferredConfig = Bitmap.Config.ARGB_8888
                    }
                    val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
                    if (bitmap != null) {
                        audioArtworkMemoryCache.put(song.id, bitmap)
                        return bitmap
                    }
                }
            }
        } catch (e: Exception) {
            // Ignore
        }
    }
    // 2. loadThumbnail (Android 10+)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && song.uri.startsWith("content://")) {
        try {
            val b = context.contentResolver.loadThumbnail(Uri.parse(song.uri), Size(384, 384), null)
            if (b != null) {
                audioArtworkMemoryCache.put(song.id, b)
                return b
            }
        } catch (e: Exception) {
            // Ignore
        }
    }
    // 3. MediaMetadataRetriever
    try {
        val retriever = MediaMetadataRetriever()
        if (song.path.isNotBlank() && File(song.path).exists()) {
            retriever.setDataSource(song.path)
        } else if (song.uri.isNotBlank()) {
            retriever.setDataSource(context, Uri.parse(song.uri))
        }
        val bytes = retriever.embeddedPicture
        retriever.release()
        if (bytes != null && bytes.isNotEmpty()) {
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, boundsOpts)
            var sampleSize = 1
            val maxDim = maxOf(boundsOpts.outWidth, boundsOpts.outHeight)
            while (maxDim / sampleSize > 384) {
                sampleSize *= 2
            }
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
            if (bitmap != null) {
                audioArtworkMemoryCache.put(song.id, bitmap)
                return bitmap
            }
        }
    } catch (e: Exception) {
        // Ignore
    }

    return null
}
