package com.example.data

import android.content.ContentResolver
import android.content.ContentUris
import android.content.Context
import android.database.Cursor
import android.media.AudioFormat
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.util.Log
import androidx.documentfile.provider.DocumentFile
import com.example.model.Song
import java.io.File
import java.util.Locale

class MusicScanner(private val context: Context) {

    private val supportedExtensions = setOf(
        "mp3", "flac", "wav", "m4a", "aac", "ogg", "opus", "wma",
        "alac", "aiff", "ape", "dsf", "dff", "3gp", "amr", "mp4", "mid", "midi"
    )

    private val forbiddenFolderKeywords = listOf(
        "/dcim/", "/camera/", "/pictures/", "/photos/",
        "/whatsapp/", "/whatsapp images/", "/whatsapp media/", "/whatsapp audio/", "/whatsapp documents/", "/whatsapp video/",
        "/android/data/", "/android/obb/", "/notifications/", "/ringtones/", "/alarms/",
        "/documents/", "/kinemaster/", "/playlist backup/", "/playlist_backup/",
        "/.thumbnails/", "/.cache/", "/movies/", "/screencasts/", "/screenshots/",
        "/telegram/", "/viber/", "/signal/", "/tiktok/", "/facebook/", "/instagram/",
        "/cache/", "/temp/", "/tmp/"
    )

    fun scanDeviceSongs(): List<Song> {
        val songsMap = LinkedHashMap<String, Song>()
        val customFolders = try {
            CustomFolderManager(context).getCustomFolders()
        } catch (e: Exception) {
            Log.e("MusicScanner", "Error reading custom folders: ${e.message}", e)
            emptyList()
        }

        Log.d("MusicScanner", "=== STARTING TARGETED MUSIC SCAN (Custom Folders Count: ${customFolders.size}) ===")

        val retriever = MediaMetadataRetriever()

        try {
            if (customFolders.isNotEmpty()) {
                // 1. SCAN ONLY USER-SELECTED TARGETED FOLDERS
                for (cf in customFolders) {
                    Log.d("MusicScanner", "Scanning custom folder -> Name: '${cf.name}', isUri: ${cf.isUri}, Target: '${cf.pathOrUri}'")
                    if (cf.isUri) {
                        scanSafCustomFolder(cf, retriever, songsMap, customFolders)
                    } else {
                        scanPhysicalCustomFolder(cf, retriever, songsMap, customFolders)
                    }
                }
            } else {
                // 2. DEFAULT SCAN: ONLY STANDARD MUSIC DIRECTORIES + MEDIASTORE FILTERED BY EXCLUSIONS
                scanDefaultDirectories(retriever, songsMap, customFolders)
                scanMediaStoreGlobal(songsMap, customFolders)
            }
        } catch (e: Exception) {
            Log.e("MusicScanner", "Fatal error during music scan execution: ${e.message}", e)
        } finally {
            try {
                retriever.release()
            } catch (e: Exception) {
                Log.w("MusicScanner", "Error releasing MediaMetadataRetriever: ${e.message}")
            }
        }

        val resultList = songsMap.values.toList().sortedBy { it.title.lowercase(Locale.ROOT) }
        Log.d("MusicScanner", "=== MUSIC SCAN COMPLETE: Total unique songs found: ${resultList.size} ===")
        return resultList
    }

    private fun isPathForbidden(path: String, customFolders: List<CustomFolder>): Boolean {
        if (path.isBlank()) return false
        val lower = path.lowercase(Locale.ROOT).replace('\\', '/')

        // Check if path is inside any user-specified custom folder
        for (cf in customFolders) {
            if (!cf.isUri && cf.pathOrUri.isNotBlank()) {
                val customLower = cf.pathOrUri.lowercase(Locale.ROOT).replace('\\', '/').trimEnd('/')
                if (lower.startsWith(customLower)) {
                    return false // Explicit custom folder selection overrides forbidden keywords
                }
            }
        }

        return forbiddenFolderKeywords.any { lower.contains(it) }
    }

    private fun addSongToMap(song: Song, map: MutableMap<String, Song>) {
        if (song.fileSize <= 0 && song.duration <= 0) return
        if (song.title.isBlank()) return
        
        // Filter out songs under 60 seconds (60000 ms)
        if (song.duration < 60000L) return

        val key = getDeduplicationKey(song)

        val existing = map[key]
        if (existing == null) {
            map[key] = song
        } else {
            // Keep the better quality or physical path item when duplicates or triplicates exist
            if (shouldReplaceExistingSong(existing, song)) {
                map[key] = song
            }
        }
    }

    private fun getDeduplicationKey(song: Song): String {
        val cleanTitle = song.title.trim().lowercase(Locale.ROOT)
            .replace(Regex("[^a-z0-9]"), "")
        val cleanArtist = song.artist.trim().lowercase(Locale.ROOT)
            .replace(Regex("[^a-z0-9]"), "")
        val durSec = song.duration / 1000L

        // Deduplicate songs by clean title, clean artist, and rounded duration in seconds
        if (cleanTitle.isNotBlank()) {
            return "song:$cleanTitle|$cleanArtist|$durSec"
        }

        val cleanPath = song.path.trim().lowercase(Locale.ROOT).replace('\\', '/')
        if (cleanPath.isNotBlank()) {
            return "path:$cleanPath"
        }
        return "uri:${song.uri.trim().lowercase(Locale.ROOT)}"
    }

    private fun shouldReplaceExistingSong(existing: Song, newSong: Song): Boolean {
        // 1. Prefer physical file path over SAF/virtual URI
        if (existing.path.isBlank() && newSong.path.isNotBlank()) return true
        if (existing.path.isNotBlank() && newSong.path.isBlank()) return false
        // 2. Prefer item with valid albumArtUri or artwork
        if (existing.albumArtUri == null && newSong.albumArtUri != null) return true
        if (existing.albumArtUri != null && newSong.albumArtUri == null) return false
        // 3. Prefer lossless / higher bitrate / larger file size
        if (newSong.isLossless && !existing.isLossless) return true
        if (!newSong.isLossless && existing.isLossless) return false
        if (newSong.bitrate > existing.bitrate) return true
        if (newSong.fileSize > existing.fileSize) return true
        return false
    }

    private fun generateSongId(path: String, uri: String): Long {
        val key = path.ifBlank { uri }.trim().lowercase(Locale.ROOT).replace('\\', '/')
        val hash = kotlin.math.abs(key.hashCode().toLong())
        return if (hash == 0L) 1L else hash
    }

    // Physical custom folder scan
    private fun scanPhysicalCustomFolder(
        cf: CustomFolder,
        retriever: MediaMetadataRetriever,
        outMap: MutableMap<String, Song>,
        customFolders: List<CustomFolder>
    ) {
        val dir = File(cf.pathOrUri)
        if (dir.exists() && dir.isDirectory) {
            scanPhysicalDirectory(dir, cf.name, retriever, outMap, customFolders)
        }
        // Also query MediaStore for DATA starting with cf.pathOrUri
        scanMediaStoreForDirectoryPath(cf.pathOrUri, cf.name, outMap, customFolders)
    }

    private fun scanPhysicalDirectory(
        dir: File,
        folderName: String,
        retriever: MediaMetadataRetriever,
        outMap: MutableMap<String, Song>,
        customFolders: List<CustomFolder>
    ) {
        try {
            if (!dir.exists() || !dir.isDirectory || !dir.canRead()) return
            if (File(dir, ".nomedia").exists()) return

            val files = dir.listFiles() ?: return
            for (file in files) {
                if (file.isDirectory) {
                    if (!file.name.startsWith(".") && !isPathForbidden(file.absolutePath, customFolders)) {
                        scanPhysicalDirectory(file, folderName, retriever, outMap, customFolders)
                    }
                } else if (file.isFile && file.canRead() && file.length() > 0L) {
                    if (isAudioFile(file.name, "") && !isPathForbidden(file.absolutePath, customFolders)) {
                        val song = extractMetadataAndBuildSong(file, retriever, folderName)
                        if (song != null) {
                            addSongToMap(song, outMap)
                        }
                    }
                }
            }
        } catch (e: Exception) {
            Log.w("MusicScanner", "Error walking physical directory ${dir.absolutePath}: ${e.message}")
        }
    }

    // SAF custom folder scan
    private fun scanSafCustomFolder(
        cf: CustomFolder,
        retriever: MediaMetadataRetriever,
        outMap: MutableMap<String, Song>,
        customFolders: List<CustomFolder>
    ) {
        try {
            val treeUri = Uri.parse(cf.pathOrUri)

            // 1. SAF DocumentsContract Tree Query
            scanDocumentsContractTree(treeUri, cf.name, retriever, outMap, customFolders)

            // 2. DocumentFile Fallback
            val documentTree = try { DocumentFile.fromTreeUri(context, treeUri) } catch (e: Exception) { null }
            if (documentTree != null && documentTree.exists()) {
                traverseDocumentTree(documentTree, cf.name, retriever, outMap, customFolders)
            }

            // 3. Physical path resolution fallback (Key for Vivo/Funtouch OS)
            val physPath = resolvePhysicalPathFromTreeUri(treeUri)
            if (!physPath.isNullOrBlank()) {
                val physFile = File(physPath)
                if (physFile.exists() && physFile.isDirectory) {
                    scanPhysicalDirectory(physFile, cf.name, retriever, outMap, customFolders)
                }
                scanMediaStoreForDirectoryPath(physPath, cf.name, outMap, customFolders)
            }

            // 4. Relative path MediaStore query
            val relPath = extractRelativePathFromTreeUri(treeUri)
            if (!relPath.isNullOrBlank()) {
                scanMediaStoreForRelativePath(relPath, cf.name, outMap, customFolders)
            }
        } catch (e: Exception) {
            Log.e("MusicScanner", "Error scanning SAF folder '${cf.name}' (${cf.pathOrUri}): ${e.message}", e)
        }
    }

    private fun scanDefaultDirectories(
        retriever: MediaMetadataRetriever,
        outMap: MutableMap<String, Song>,
        customFolders: List<CustomFolder>
    ) {
        val storageRoot = File("/storage/emulated/0")
        val candidateDirs = listOf(
            File(storageRoot, "Music"),
            File(storageRoot, "Download/Music"),
            File(storageRoot, "Podcasts"),
            File("/sdcard/Music")
        )

        for (dir in candidateDirs) {
            if (dir.exists() && dir.isDirectory) {
                scanPhysicalDirectory(dir, dir.name, retriever, outMap, customFolders)
            }
        }
    }

    private fun scanMediaStoreGlobal(
        outMap: MutableMap<String, Song>,
        customFolders: List<CustomFolder>
    ) {
        queryMediaStoreWithSelection(null, null, outMap, customFolders)
    }

    private fun scanMediaStoreForDirectoryPath(
        dirPath: String,
        folderName: String,
        outMap: MutableMap<String, Song>,
        customFolders: List<CustomFolder>
    ) {
        val cleanPath = dirPath.trimEnd('/')
        val selection = "${MediaStore.Audio.Media.DATA} LIKE ?"
        val selectionArgs = arrayOf("$cleanPath/%")
        queryMediaStoreWithSelection(selection, selectionArgs, outMap, customFolders)
    }

    private fun scanMediaStoreForRelativePath(
        relPath: String,
        folderName: String,
        outMap: MutableMap<String, Song>,
        customFolders: List<CustomFolder>
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val cleanRel = relPath.trim('/')
            val selection = "${MediaStore.Audio.Media.RELATIVE_PATH} LIKE ?"
            val selectionArgs = arrayOf("%$cleanRel%")
            queryMediaStoreWithSelection(selection, selectionArgs, outMap, customFolders)
        } else {
            scanMediaStoreForDirectoryPath("/storage/emulated/0/$relPath", folderName, outMap, customFolders)
        }
    }

    private fun queryMediaStoreWithSelection(
        selection: String?,
        selectionArgs: Array<String>?,
        outMap: MutableMap<String, Song>,
        customFolders: List<CustomFolder>
    ) {
        val projection = mutableListOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.DATA,
            MediaStore.Audio.Media.MIME_TYPE,
            MediaStore.Audio.Media.ALBUM_ID,
            MediaStore.Audio.Media.SIZE,
            MediaStore.Audio.Media.DATE_ADDED
        ).apply {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                add(MediaStore.Audio.Media.RELATIVE_PATH)
            }
        }.toTypedArray()

        val baseSelection = "${MediaStore.Audio.Media.DURATION} >= 60000"
        val finalSelection = if (selection.isNullOrBlank()) baseSelection else "$baseSelection AND ($selection)"

        try {
            val cursor = context.contentResolver.query(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                projection,
                finalSelection,
                selectionArgs,
                "${MediaStore.Audio.Media.TITLE} ASC"
            )

            cursor?.use { c ->
                val idCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val titleCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                val artistCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
                val albumCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
                val durCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
                val dataCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DATA)
                val mimeCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.MIME_TYPE)
                val albumIdCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
                val sizeCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.SIZE)
                val dateCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_ADDED)

                while (c.moveToNext()) {
                    val path = c.getString(dataCol) ?: ""

                    // Ignore forbidden directories
                    if (isPathForbidden(path, customFolders)) continue

                    val size = c.getLong(sizeCol)
                    val duration = c.getLong(durCol)

                    // Skip 0-byte invalid files
                    if (size <= 0 && duration <= 0) continue

                    val mediaId = c.getLong(idCol)
                    val rawTitle = c.getString(titleCol)
                    val title = if (!rawTitle.isNullOrBlank()) rawTitle.trim() else path.substringAfterLast('/').substringBeforeLast('.')
                    val artist = c.getString(artistCol)?.trim()?.ifBlank { null } ?: "Artis Tidak Diketahui"
                    val album = c.getString(albumCol)?.trim()?.ifBlank { null } ?: "Album Tidak Diketahui"
                    val mime = c.getString(mimeCol) ?: ""
                    val albumId = c.getLong(albumIdCol)
                    val dateAdded = c.getLong(dateCol)

                    val contentUri = ContentUris.withAppendedId(
                        MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, mediaId
                    ).toString()

                    val format = determineFormat(path, mime)
                    val audioMeta = extractRealAudioMeta(context, path, contentUri, duration)
                    val isLossless = format in listOf("FLAC", "WAV", "ALAC", "AIFF", "DSD", "APE") || audioMeta.bitDepth > 16 || audioMeta.sampleRate > 44100
                    val albumArtUri = if (albumId > 0L) {
                        ContentUris.withAppendedId(Uri.parse("content://media/external/audio/albumart"), albumId).toString()
                    } else {
                        contentUri
                    }

                    val songId = generateSongId(path, contentUri)

                    val song = Song(
                        id = songId,
                        title = title,
                        artist = artist,
                        album = album,
                        duration = if (duration > 0) duration else audioMeta.durationMs,
                        uri = contentUri,
                        path = path,
                        format = format,
                        sampleRate = audioMeta.sampleRate,
                        bitrate = audioMeta.bitrate,
                        bitDepth = audioMeta.bitDepth,
                        fileSize = size,
                        dateAdded = if (dateAdded < 10000000000L) dateAdded * 1000 else dateAdded,
                        isLossless = isLossless,
                        albumArtUri = albumArtUri
                    )

                    addSongToMap(song, outMap)
                }
            }
        } catch (e: Exception) {
            Log.e("MusicScanner", "Error querying MediaStore with selection '$selection': ${e.message}", e)
        }
    }

    private fun extractMetadataAndBuildSong(
        file: File,
        retriever: MediaMetadataRetriever,
        folderName: String
    ): Song? {
        if (!file.exists() || !file.isFile || file.length() <= 0L) return null

        val filePath = file.absolutePath
        val fileName = file.name
        val defaultTitle = fileName.substringBeforeLast('.')

        var title = defaultTitle
        var artist = "Artis Tidak Diketahui"
        var album = if (folderName.isNotBlank()) folderName else "Album Tidak Diketahui"
        var duration = 0L
        var sampleRate = 44100
        var bitrate = 320
        var bitDepth = 16

        try {
            retriever.setDataSource(filePath)
            val metaTitle = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
            if (!metaTitle.isNullOrBlank()) title = metaTitle.trim()

            val metaArtist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
            if (!metaArtist.isNullOrBlank()) artist = metaArtist.trim()

            val metaAlbum = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)
            if (!metaAlbum.isNullOrBlank()) album = metaAlbum.trim()

            val durStr = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
            if (!durStr.isNullOrEmpty()) {
                durStr.toLongOrNull()?.let { if (it > 0) duration = it }
            }

            val srStr = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_SAMPLERATE)
            if (!srStr.isNullOrEmpty()) {
                srStr.toIntOrNull()?.let { if (it > 0) sampleRate = it }
            }

            val brStr = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)
            if (!brStr.isNullOrEmpty()) {
                brStr.toIntOrNull()?.let { if (it > 0) bitrate = (it / 1000).coerceAtLeast(64) }
            }
        } catch (e: Exception) {
            Log.w("MusicScanner", "Metadata extraction failed for $filePath: ${e.javaClass.simpleName} - ${e.message}")
        }

        val format = determineFormat(filePath, "")
        val audioMeta = extractRealAudioMeta(context, filePath, Uri.fromFile(file).toString(), duration, retriever)
        val isLossless = format in listOf("FLAC", "WAV", "ALAC", "AIFF", "DSD", "APE") || audioMeta.bitDepth > 16 || audioMeta.sampleRate > 44100
        val id = generateSongId(filePath, Uri.fromFile(file).toString())

        return Song(
            id = id,
            title = title,
            artist = artist,
            album = album,
            duration = if (duration > 0) duration else audioMeta.durationMs,
            uri = Uri.fromFile(file).toString(),
            path = filePath,
            format = format,
            sampleRate = audioMeta.sampleRate,
            bitrate = audioMeta.bitrate,
            bitDepth = audioMeta.bitDepth,
            fileSize = file.length(),
            dateAdded = file.lastModified(),
            isLossless = isLossless,
            albumArtUri = filePath.ifBlank { Uri.fromFile(file).toString() }
        )
    }

    // SAF DocumentsContract recursion
    private fun scanDocumentsContractTree(
        treeUri: Uri,
        folderName: String,
        retriever: MediaMetadataRetriever,
        outMap: MutableMap<String, Song>,
        customFolders: List<CustomFolder>
    ) {
        val rootDocId = try {
            if (DocumentsContract.isDocumentUri(context, treeUri)) {
                DocumentsContract.getDocumentId(treeUri)
            } else {
                DocumentsContract.getTreeDocumentId(treeUri)
            }
        } catch (e: Exception) {
            Log.w("MusicScanner", "Failed to resolve tree root document ID: ${e.message}")
            return
        }

        queryDocumentChildrenRecursive(treeUri, rootDocId, folderName, retriever, outMap, customFolders, depth = 0)
    }

    private fun queryDocumentChildrenRecursive(
        treeUri: Uri,
        parentDocId: String,
        folderName: String,
        retriever: MediaMetadataRetriever,
        outMap: MutableMap<String, Song>,
        customFolders: List<CustomFolder>,
        depth: Int
    ) {
        if (depth > 8) return

        val childrenUri = try {
            DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
        } catch (e: Exception) {
            return
        }

        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_SIZE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED
        )

        var cursor: Cursor? = null
        try {
            cursor = context.contentResolver.query(childrenUri, projection, null, null, null)
            if (cursor == null) return

            val docIdCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
            val nameCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            val mimeCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_MIME_TYPE)
            val sizeCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_SIZE)
            val dateCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)

            while (cursor.moveToNext()) {
                val docId = cursor.getString(docIdCol) ?: continue
                val displayName = cursor.getString(nameCol) ?: "Unknown"
                val mimeType = cursor.getString(mimeCol) ?: ""
                val size = cursor.getLong(sizeCol)
                val dateAdded = if (dateCol >= 0) cursor.getLong(dateCol) else System.currentTimeMillis()

                val singleDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)

                if (mimeType == DocumentsContract.Document.MIME_TYPE_DIR) {
                    if (!displayName.startsWith(".") && !isPathForbidden(displayName, customFolders)) {
                        queryDocumentChildrenRecursive(treeUri, docId, folderName, retriever, outMap, customFolders, depth + 1)
                    }
                } else if (isAudioFile(displayName, mimeType) && size > 0L) {
                    var title = displayName.substringBeforeLast('.')
                    var artist = "Artis Tidak Diketahui"
                    var album = if (folderName.isNotBlank()) folderName else "Album Tidak Diketahui"
                    var duration = 0L

                    try {
                        context.contentResolver.openFileDescriptor(singleDocUri, "r")?.use { pfd ->
                            retriever.setDataSource(pfd.fileDescriptor)
                            val t = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
                            if (!t.isNullOrBlank()) title = t.trim()

                            val a = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
                            if (!a.isNullOrBlank()) artist = a.trim()

                            val al = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)
                            if (!al.isNullOrBlank()) album = al.trim()

                            val d = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                            if (!d.isNullOrEmpty()) {
                                d.toLongOrNull()?.let { if (it > 0) duration = it }
                            }
                        }
                    } catch (e: Exception) {
                        Log.w("MusicScanner", "Error reading metadata for SAF docUri ($singleDocUri): ${e.message}")
                    }

                    val format = determineFormat(displayName, mimeType)
                    val physPath = resolvePhysicalPathFromTreeUri(singleDocUri) ?: ""
                    val audioMeta = extractRealAudioMeta(context, physPath, singleDocUri.toString(), duration, retriever)
                    val isLossless = format in listOf("FLAC", "WAV", "ALAC", "AIFF", "DSD", "APE") || audioMeta.bitDepth > 16 || audioMeta.sampleRate > 44100
                    val songId = generateSongId(physPath, singleDocUri.toString())

                    val song = Song(
                        id = songId,
                        title = title,
                        artist = artist,
                        album = album,
                        duration = if (duration > 0) duration else audioMeta.durationMs,
                        uri = singleDocUri.toString(),
                        path = physPath,
                        format = format,
                        sampleRate = audioMeta.sampleRate,
                        bitrate = audioMeta.bitrate,
                        bitDepth = audioMeta.bitDepth,
                        fileSize = size,
                        dateAdded = dateAdded,
                        isLossless = isLossless,
                        albumArtUri = null
                    )

                    addSongToMap(song, outMap)
                }
            }
        } catch (e: Exception) {
            Log.e("MusicScanner", "Error querying children documents for $parentDocId: ${e.message}", e)
        } finally {
            try { cursor?.close() } catch (e: Exception) {}
        }
    }

    private fun traverseDocumentTree(
        parent: DocumentFile,
        folderName: String,
        retriever: MediaMetadataRetriever,
        outMap: MutableMap<String, Song>,
        customFolders: List<CustomFolder>
    ) {
        try {
            val files = parent.listFiles()
            for (file in files) {
                if (file.isDirectory) {
                    val name = file.name ?: ""
                    if (!name.startsWith(".") && !isPathForbidden(name, customFolders)) {
                        traverseDocumentTree(file, folderName, retriever, outMap, customFolders)
                    }
                } else if (file.isFile && file.length() > 0L) {
                    val name = file.name ?: continue
                    val mime = file.type ?: ""
                    if (isAudioFile(name, mime)) {
                        val fileUri = file.uri
                        var title = name.substringBeforeLast('.')
                        var artist = "Artis Tidak Diketahui"
                        var album = folderName
                        var duration = 0L

                        try {
                            context.contentResolver.openFileDescriptor(fileUri, "r")?.use { pfd ->
                                retriever.setDataSource(pfd.fileDescriptor)
                                val t = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
                                if (!t.isNullOrBlank()) title = t.trim()

                                val a = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
                                if (!a.isNullOrBlank()) artist = a.trim()

                                val al = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)
                                if (!al.isNullOrBlank()) album = al.trim()

                                val d = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                                if (!d.isNullOrEmpty()) {
                                    d.toLongOrNull()?.let { if (it > 0) duration = it }
                                }
                            }
                        } catch (e: Exception) {
                            Log.w("MusicScanner", "Metadata reading failed for DocumentFile URI $fileUri: ${e.message}")
                        }

                        val format = determineFormat(name, mime)
                        val physPath = resolvePhysicalPathFromTreeUri(fileUri) ?: ""
                        val audioMeta = extractRealAudioMeta(context, physPath, fileUri.toString(), duration, retriever)
                        val isLossless = format in listOf("FLAC", "WAV", "ALAC", "AIFF", "DSD", "APE") || audioMeta.bitDepth > 16 || audioMeta.sampleRate > 44100
                        val songId = generateSongId(physPath, fileUri.toString())

                        val song = Song(
                            id = songId,
                            title = title,
                            artist = artist,
                            album = album,
                            duration = if (duration > 0) duration else audioMeta.durationMs,
                            uri = fileUri.toString(),
                            path = physPath,
                            format = format,
                            sampleRate = audioMeta.sampleRate,
                            bitrate = audioMeta.bitrate,
                            bitDepth = audioMeta.bitDepth,
                            fileSize = file.length(),
                            dateAdded = file.lastModified(),
                            isLossless = isLossless,
                            albumArtUri = null
                        )

                        addSongToMap(song, outMap)
                    }
                }
            }
        } catch (e: Exception) {
            Log.e("MusicScanner", "Error traversing DocumentFile tree '${parent.name}': ${e.message}", e)
        }
    }

    private fun resolvePhysicalPathFromTreeUri(treeUri: Uri): String? {
        val uriStr = Uri.decode(treeUri.toString())
        return try {
            when {
                uriStr.contains("primary:") -> {
                    val rel = uriStr.substringAfter("primary:")
                    "/storage/emulated/0/$rel"
                }
                uriStr.contains("primary%3A") -> {
                    val rel = uriStr.substringAfter("primary%3A")
                    "/storage/emulated/0/$rel"
                }
                uriStr.contains("/document/") -> {
                    val docPart = uriStr.substringAfter("/document/")
                    if (docPart.contains(":")) {
                        val volume = docPart.substringBefore(":")
                        val rel = docPart.substringAfter(":")
                        if (volume.equals("primary", ignoreCase = true)) {
                            "/storage/emulated/0/$rel"
                        } else {
                            "/storage/$volume/$rel"
                        }
                    } else null
                }
                else -> null
            }
        } catch (e: Exception) {
            null
        }
    }

    private fun extractRelativePathFromTreeUri(treeUri: Uri): String? {
        val decoded = Uri.decode(treeUri.toString())
        return try {
            if (decoded.contains(":")) {
                decoded.substringAfterLast(":")
            } else null
        } catch (e: Exception) {
            null
        }
    }

    private fun isAudioFile(fileName: String, mimeType: String): Boolean {
        val ext = fileName.substringAfterLast('.', "").lowercase(Locale.ROOT)
        if (supportedExtensions.contains(ext)) return true
        if (mimeType.isNotBlank()) {
            val lowerMime = mimeType.lowercase(Locale.ROOT)
            if (lowerMime.startsWith("audio/") || lowerMime.contains("audio") || lowerMime.contains("sound") || lowerMime.contains("flac") || lowerMime.contains("ogg")) {
                return true
            }
        }
        return false
    }

    private fun determineFormat(pathOrName: String, mimeType: String): String {
        val lower = pathOrName.lowercase(Locale.ROOT)
        val mime = mimeType.lowercase(Locale.ROOT)
        return when {
            lower.endsWith(".flac") || mime.contains("flac") -> "FLAC"
            lower.endsWith(".wav") || mime.contains("wav") || mime.contains("wave") -> "WAV"
            lower.endsWith(".alac") -> "ALAC"
            lower.endsWith(".aac") || mime.contains("aac") -> "AAC"
            lower.endsWith(".m4a") || mime.contains("m4a") || mime.contains("mp4a") -> "M4A"
            lower.endsWith(".ogg") || mime.contains("ogg") || lower.endsWith(".opus") || mime.contains("opus") -> "OGG"
            lower.endsWith(".wma") || mime.contains("wma") -> "WMA"
            lower.endsWith(".aiff") || mime.contains("aiff") -> "AIFF"
            lower.endsWith(".ape") -> "APE"
            lower.endsWith(".dsf") || lower.endsWith(".dff") -> "DSD"
            lower.endsWith(".mp3") || mime.contains("mp3") || mime.contains("mpeg") -> "MP3"
            else -> {
                val ext = pathOrName.substringAfterLast('.', "").uppercase(Locale.ROOT)
                if (ext.length in 2..5) ext else "MP3"
            }
        }
    }

    private data class HeaderAudioMeta(
        val sampleRate: Int = 0,
        val bitDepth: Int = 0,
        val channels: Int = 0
    )

    private data class AudioMeta(
        val sampleRate: Int = 44100,
        val bitDepth: Int = 16,
        val bitrate: Int = 320,
        val durationMs: Long = 0L,
        val channels: Int = 2
    )

    private fun extractRealAudioMeta(
        context: Context,
        filePath: String,
        uriString: String,
        existingDuration: Long = 0L,
        retriever: MediaMetadataRetriever? = null
    ): AudioMeta {
        var sampleRate = 0
        var bitDepth = 0
        var bitrate = 0
        var duration = existingDuration
        var channels = 2

        // 1. MediaMetadataRetriever
        try {
            val metaRetriever = retriever ?: MediaMetadataRetriever()
            var needsRelease = false
            if (retriever == null) {
                needsRelease = true
                if (filePath.isNotBlank() && File(filePath).exists()) {
                    metaRetriever.setDataSource(filePath)
                } else if (uriString.isNotBlank()) {
                    metaRetriever.setDataSource(context, Uri.parse(uriString))
                }
            }

            val srStr = metaRetriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_SAMPLERATE)
            if (!srStr.isNullOrEmpty()) {
                srStr.toIntOrNull()?.let { if (it > 0) sampleRate = it }
            }

            val brStr = metaRetriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)
            if (!brStr.isNullOrEmpty()) {
                brStr.toIntOrNull()?.let { if (it > 0) bitrate = (it / 1000).coerceAtLeast(32) }
            }

            val durStr = metaRetriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
            if (!durStr.isNullOrEmpty() && duration <= 0L) {
                durStr.toLongOrNull()?.let { if (it > 0) duration = it }
            }

            if (Build.VERSION.SDK_INT >= 31) {
                val bdStr = metaRetriever.extractMetadata(39) // METADATA_KEY_BITS_PER_SAMPLE
                if (!bdStr.isNullOrEmpty()) {
                    bdStr.toIntOrNull()?.let { if (it in 8..64) bitDepth = it }
                }
            }

            if (needsRelease) {
                try { metaRetriever.release() } catch (e: Exception) {}
            }
        } catch (e: Exception) {
            // Ignore
        }

        // 2. MediaExtractor
        try {
            val extractor = MediaExtractor()
            var extractorLoaded = false
            if (filePath.isNotBlank() && File(filePath).exists()) {
                extractor.setDataSource(filePath)
                extractorLoaded = true
            } else if (uriString.isNotBlank()) {
                context.contentResolver.openFileDescriptor(Uri.parse(uriString), "r")?.use { pfd ->
                    extractor.setDataSource(pfd.fileDescriptor)
                    extractorLoaded = true
                }
            }

            if (extractorLoaded) {
                for (i in 0 until extractor.trackCount) {
                    val format = extractor.getTrackFormat(i)
                    val mime = format.getString(MediaFormat.KEY_MIME) ?: ""
                    if (mime.startsWith("audio/")) {
                        if (sampleRate <= 0 && format.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                            sampleRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        }
                        if (format.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                            channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                        }
                        if (bitrate <= 0) {
                            if (format.containsKey(MediaFormat.KEY_BIT_RATE)) {
                                bitrate = (format.getInteger(MediaFormat.KEY_BIT_RATE) / 1000).coerceAtLeast(32)
                            } else if (format.containsKey("bitrate")) {
                                bitrate = (format.getInteger("bitrate") / 1000).coerceAtLeast(32)
                            }
                        }
                        if (bitDepth <= 0) {
                            if (format.containsKey("bits-per-sample")) {
                                bitDepth = format.getInteger("bits-per-sample")
                            } else if (format.containsKey("bit-width")) {
                                bitDepth = format.getInteger("bit-width")
                            } else if (format.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
                                val encoding = format.getInteger(MediaFormat.KEY_PCM_ENCODING)
                                bitDepth = when (encoding) {
                                    AudioFormat.ENCODING_PCM_8BIT -> 8
                                    AudioFormat.ENCODING_PCM_16BIT -> 16
                                    AudioFormat.ENCODING_PCM_24BIT_PACKED -> 24
                                    AudioFormat.ENCODING_PCM_32BIT -> 32
                                    AudioFormat.ENCODING_PCM_FLOAT -> 32
                                    else -> 16
                                }
                            }
                        }
                        break
                    }
                }
            }
            try { extractor.release() } catch (e: Exception) {}
        } catch (e: Exception) {
            // Ignore
        }

        // 3. Binary header inspection (FLAC & WAV)
        if (filePath.isNotBlank() && File(filePath).exists()) {
            try {
                val file = File(filePath)
                val lowerName = file.name.lowercase(Locale.ROOT)
                if (lowerName.endsWith(".flac")) {
                    val headerBytes = ByteArray(64)
                    file.inputStream().use { input -> input.read(headerBytes) }
                    val flacMeta = parseFlacHeaderFromBytes(headerBytes)
                    if (flacMeta != null) {
                        if (flacMeta.sampleRate > 0) sampleRate = flacMeta.sampleRate
                        if (flacMeta.bitDepth > 0) bitDepth = flacMeta.bitDepth
                        if (flacMeta.channels > 0) channels = flacMeta.channels
                    }
                } else if (lowerName.endsWith(".wav")) {
                    val headerBytes = ByteArray(128)
                    file.inputStream().use { input -> input.read(headerBytes) }
                    val wavMeta = parseWavHeaderFromBytes(headerBytes)
                    if (wavMeta != null) {
                        if (wavMeta.sampleRate > 0) sampleRate = wavMeta.sampleRate
                        if (wavMeta.bitDepth > 0) bitDepth = wavMeta.bitDepth
                        if (wavMeta.channels > 0) channels = wavMeta.channels
                    }
                }
            } catch (e: Exception) {
                // Ignore
            }
        } else if (uriString.isNotBlank()) {
            val lowerUri = uriString.lowercase(Locale.ROOT)
            if (lowerUri.contains("flac") || lowerUri.contains("wav")) {
                try {
                    context.contentResolver.openInputStream(Uri.parse(uriString))?.use { input ->
                        val headerBytes = ByteArray(128)
                        val readBytes = input.read(headerBytes)
                        if (readBytes >= 24) {
                            val flacMeta = parseFlacHeaderFromBytes(headerBytes)
                            if (flacMeta != null) {
                                if (flacMeta.sampleRate > 0) sampleRate = flacMeta.sampleRate
                                if (flacMeta.bitDepth > 0) bitDepth = flacMeta.bitDepth
                                if (flacMeta.channels > 0) channels = flacMeta.channels
                            } else {
                                val wavMeta = parseWavHeaderFromBytes(headerBytes)
                                if (wavMeta != null) {
                                    if (wavMeta.sampleRate > 0) sampleRate = wavMeta.sampleRate
                                    if (wavMeta.bitDepth > 0) bitDepth = wavMeta.bitDepth
                                    if (wavMeta.channels > 0) channels = wavMeta.channels
                                }
                            }
                        }
                    }
                } catch (e: Exception) {
                    // Ignore
                }
            }
        }

        // 4. Default fallbacks
        if (sampleRate <= 0) sampleRate = 44100
        if (bitDepth <= 0) bitDepth = 16
        if (bitrate <= 0) bitrate = 320

        return AudioMeta(
            sampleRate = sampleRate,
            bitDepth = bitDepth,
            bitrate = bitrate,
            durationMs = duration,
            channels = channels
        )
    }

    private fun parseFlacHeaderFromBytes(bytes: ByteArray): HeaderAudioMeta? {
        try {
            if (bytes.size < 22) return null
            if (bytes[0] != 'f'.code.toByte() || bytes[1] != 'L'.code.toByte() ||
                bytes[2] != 'a'.code.toByte() || bytes[3] != 'C'.code.toByte()) {
                return null
            }
            val b18 = bytes[18].toInt() and 0xFF
            val b19 = bytes[19].toInt() and 0xFF
            val b20 = bytes[20].toInt() and 0xFF
            val b21 = bytes[21].toInt() and 0xFF

            val sampleRate = (b18 shl 12) or (b19 shl 4) or (b20 ushr 4)
            val channels = ((b20 and 0x0E) ushr 1) + 1
            val bitDepth = (((b20 and 0x01) shl 4) or (b21 ushr 4)) + 1

            if (sampleRate in 4000..384000 && bitDepth in 8..32 && channels in 1..8) {
                return HeaderAudioMeta(sampleRate, bitDepth, channels)
            }
        } catch (e: Exception) {
            // Ignore
        }
        return null
    }

    private fun parseWavHeaderFromBytes(bytes: ByteArray): HeaderAudioMeta? {
        try {
            if (bytes.size < 36) return null
            if (bytes[0] != 'R'.code.toByte() || bytes[1] != 'I'.code.toByte() ||
                bytes[2] != 'F'.code.toByte() || bytes[3] != 'F'.code.toByte()) {
                return null
            }
            if (bytes[8] != 'W'.code.toByte() || bytes[9] != 'A'.code.toByte() ||
                bytes[10] != 'V'.code.toByte() || bytes[11] != 'E'.code.toByte()) {
                return null
            }

            var offset = 12
            while (offset + 24 <= bytes.size) {
                if (bytes[offset] == 'f'.code.toByte() && bytes[offset + 1] == 'm'.code.toByte() &&
                    bytes[offset + 2] == 't'.code.toByte() && bytes[offset + 3] == ' '.code.toByte()) {
                    val channels = (bytes[offset + 10].toInt() and 0xFF) or ((bytes[offset + 11].toInt() and 0xFF) shl 8)
                    val sampleRate = (bytes[offset + 12].toInt() and 0xFF) or
                            ((bytes[offset + 13].toInt() and 0xFF) shl 8) or
                            ((bytes[offset + 14].toInt() and 0xFF) shl 16) or
                            ((bytes[offset + 15].toInt() and 0xFF) shl 24)
                    val bitDepth = (bytes[offset + 22].toInt() and 0xFF) or ((bytes[offset + 23].toInt() and 0xFF) shl 8)

                    if (sampleRate in 4000..384000 && bitDepth in 8..64 && channels in 1..8) {
                        return HeaderAudioMeta(sampleRate, bitDepth, channels)
                    }
                    break
                }
                val chunkSize = (bytes[offset + 4].toInt() and 0xFF) or
                        ((bytes[offset + 5].toInt() and 0xFF) shl 8) or
                        ((bytes[offset + 6].toInt() and 0xFF) shl 16) or
                        ((bytes[offset + 7].toInt() and 0xFF) shl 24)
                offset += 8 + chunkSize.coerceAtLeast(1)
            }
        } catch (e: Exception) {
            // Ignore
        }
        return null
    }
}
