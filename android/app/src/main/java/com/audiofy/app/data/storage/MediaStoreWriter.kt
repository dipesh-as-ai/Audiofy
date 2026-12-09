package com.audiofy.app.data.storage

import android.Manifest
import android.content.ContentValues
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

data class SavedMediaFile(
    val contentUri: String,
    val filePath: String,
    val folderPath: String,
    val folderName: String,
    val sizeBytes: Long
)

@Singleton
class MediaStoreWriter @Inject constructor(
    @ApplicationContext private val context: Context
) {
    suspend fun saveTrackToAudiofyLibrary(
        sourceTempFile: File,
        playlistFolderName: String,
        fileNameWithoutExt: String,
        extension: String,
        title: String,
        artist: String,
        album: String,
        durationMs: Long
    ): SavedMediaFile = withContext(Dispatchers.IO) {
        val cleanExt = extension.lowercase(Locale.US).trimStart('.').ifBlank { "m4a" }
        val cleanFolder = cleanFilename(playlistFolderName).ifBlank { "Downloads" }
        val cleanFile = "${cleanFilename(fileNameWithoutExt)}.$cleanExt"
        val isMp4VideoFallback = cleanExt == "mp4"

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = context.contentResolver
            val (collectionUri, relativePath, mimeType) = if (isMp4VideoFallback) {
                Triple(
                    MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                    "${Environment.DIRECTORY_DOWNLOADS}/Audiofy/$cleanFolder",
                    "video/mp4"
                )
            } else {
                val audioMime = when (cleanExt) {
                    "webm" -> "audio/webm"
                    "opus" -> "audio/opus"
                    else -> "audio/mp4"
                }
                Triple(
                    MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                    "${Environment.DIRECTORY_MUSIC}/Audiofy/$cleanFolder",
                    audioMime
                )
            }

            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, cleanFile)
                put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
                put(MediaStore.MediaColumns.RELATIVE_PATH, relativePath)
                put(MediaStore.MediaColumns.IS_PENDING, 1)
                if (!isMp4VideoFallback) {
                    put(MediaStore.Audio.Media.TITLE, title)
                    put(MediaStore.Audio.Media.ARTIST, artist)
                    put(MediaStore.Audio.Media.ALBUM, album)
                    put(MediaStore.Audio.Media.DURATION, durationMs)
                    put(MediaStore.Audio.Media.IS_MUSIC, 1)
                }
            }

            val uri: Uri = resolver.insert(collectionUri, values)
                ?: throw IllegalStateException("Failed to create MediaStore entry for $cleanFile")

            try {
                resolver.openOutputStream(uri)?.use { out ->
                    sourceTempFile.inputStream().use { input ->
                        input.copyTo(out)
                    }
                } ?: throw IllegalStateException("Failed to open output stream for $uri")

                values.clear()
                values.put(MediaStore.MediaColumns.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
            } catch (t: Throwable) {
                // Don't leave an orphaned IS_PENDING row / half-written file in the user's library
                runCatching { resolver.delete(uri, null, null) }
                throw t
            }

            var actualPath = uri.toString()
            resolver.query(
                uri,
                arrayOf(MediaStore.MediaColumns.DATA),
                null,
                null,
                null
            )?.use { c ->
                if (c.moveToFirst()) {
                    val idx = c.getColumnIndex(MediaStore.MediaColumns.DATA)
                    if (idx >= 0) {
                        val p = c.getString(idx)
                        if (!p.isNullOrBlank()) actualPath = p
                    }
                }
            }

            SavedMediaFile(
                contentUri = uri.toString(),
                filePath = actualPath,
                folderPath = if (actualPath.startsWith("/")) File(actualPath).parent.orEmpty() else relativePath,
                folderName = cleanFolder,
                sizeBytes = sourceTempFile.length()
            )
        } else {
            // Android 8–9 write with the File API: without storage access this fails with a bare EACCES
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
                throw IllegalStateException("Allow storage access for Audiofy (Settings → Apps → Audiofy → Permissions) to save downloads.")
            }
            @Suppress("DEPRECATION")
            val baseDir = Environment.getExternalStoragePublicDirectory(
                if (isMp4VideoFallback) Environment.DIRECTORY_DOWNLOADS else Environment.DIRECTORY_MUSIC
            )
            val targetDir = File(baseDir, "Audiofy/$cleanFolder").apply { mkdirs() }
            // Never overwrite a file that is already there (it may be someone else's song with the same name)
            var destFile = File(targetDir, cleanFile)
            var n = 2
            while (destFile.exists()) {
                destFile = File(targetDir, "${cleanFilename(fileNameWithoutExt)} ($n).$cleanExt")
                n++
            }
            sourceTempFile.copyTo(destFile, overwrite = false)

            val mime = when (cleanExt) {
                "mp4" -> "video/mp4"
                "webm" -> "audio/webm"
                else -> "audio/mp4"
            }
            MediaScannerConnection.scanFile(
                context,
                arrayOf(destFile.absolutePath),
                arrayOf(mime),
                null
            )

            SavedMediaFile(
                contentUri = Uri.fromFile(destFile).toString(),
                filePath = destFile.absolutePath,
                folderPath = targetDir.absolutePath,
                folderName = cleanFolder,
                sizeBytes = destFile.length()
            )
        }
    }

    fun getArtworkCacheFile(fileKey: String): File {
        val dir = File(context.filesDir, "artworks").apply { mkdirs() }
        return File(dir, "${cleanFilename(fileKey)}.jpg")
    }

    companion object {
        fun cleanFilename(text: String): String {
            if (text.isBlank()) return "untitled"
            return text
                .replace(Regex("""[\\/*?:"<>|]"""), "")
                .replace(Regex("""\s+"""), " ")
                .trim()
                .trimEnd('.', ' ')
                .take(150)
                .ifBlank { "untitled" }
        }
    }
}
