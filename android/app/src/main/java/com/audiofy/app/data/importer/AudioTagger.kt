package com.audiofy.app.data.importer

import okhttp3.OkHttpClient
import okhttp3.Request
import org.jaudiotagger.audio.AudioFileIO
import org.jaudiotagger.tag.FieldKey
import org.jaudiotagger.tag.images.StandardArtwork
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AudioTagger @Inject constructor(
    private val httpClient: OkHttpClient
) {
    fun downloadCoverImage(coverUrl: String, destFile: File): Boolean {
        if (coverUrl.isBlank()) return false
        return runCatching {
            val request = Request.Builder()
                .url(coverUrl)
                .header("User-Agent", SpotifyEmbedClient.DEFAULT_USER_AGENT)
                .build()
            httpClient.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) return@runCatching false
                val bytes = resp.body?.bytes() ?: return@runCatching false
                if (bytes.size < 256) return@runCatching false
                destFile.parentFile?.mkdirs()
                destFile.writeBytes(bytes)
                true
            }
        }.getOrDefault(false)
    }

    /**
     * Best-effort M4A/MP3 metadata & front cover embedding using jaudiotagger-android.
     * Uses raw byte arrays (never java.awt.image.BufferedImage) for Android compatibility.
     */
    fun embedMetadata(
        audioFile: File,
        title: String,
        artist: String,
        album: String,
        trackNumber: Int,
        coverFile: File?
    ): Boolean = runCatching {
        if (!audioFile.exists() || audioFile.length() < 1024L) return false

        val parsed = AudioFileIO.read(audioFile)
        val tag = parsed.tagOrCreateAndSetDefault

        tag.setField(FieldKey.TITLE, title)
        tag.setField(FieldKey.ARTIST, artist)
        tag.setField(FieldKey.ALBUM, album)
        tag.setField(FieldKey.ALBUM_ARTIST, artist)
        if (trackNumber > 0) {
            tag.setField(FieldKey.TRACK, trackNumber.toString())
        }

        if (coverFile != null && coverFile.exists() && coverFile.length() > 256L) {
            val imageBytes = coverFile.readBytes()
            val artwork = StandardArtwork().apply {
                binaryData = imageBytes
                mimeType = "image/jpeg"
                pictureType = 3 // Front cover
                description = "Cover"
            }
            tag.deleteArtworkField()
            tag.setField(artwork)
        }

        parsed.commit()
        true
    }.getOrDefault(false)
}
