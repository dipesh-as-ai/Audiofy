package com.audiofy.app.data.storage

import android.app.RecoverableSecurityException
import android.content.Context
import android.content.IntentSender
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import com.audiofy.app.data.local.TrackEntity
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

data class MediaDeleteResult(
    val deletedTrackIds: List<String>,
    val pendingConfirmation: IntentSender? = null,
    val pendingTracks: List<TrackEntity> = emptyList()
)

@Singleton
class MediaDeleteHelper @Inject constructor(
    @ApplicationContext private val context: Context
) {
    suspend fun deleteTracksFromStorage(tracks: List<TrackEntity>): MediaDeleteResult = withContext(Dispatchers.IO) {
        if (tracks.isEmpty()) return@withContext MediaDeleteResult(emptyList())

        val resolver = context.contentResolver
        val deletedIds = mutableListOf<String>()
        val needsConsentTracks = mutableListOf<TrackEntity>()
        val needsConsentUris = mutableListOf<Uri>()
        var legacyIntentSender: IntentSender? = null

        for (track in tracks) {
            val contentUri = track.contentUri.takeIf { it.startsWith("content://") }?.let { runCatching { Uri.parse(it) }.getOrNull() }
            if (contentUri != null) {
                try {
                    val rows = resolver.delete(contentUri, null, null)
                    val fileDeleted = track.filePath.startsWith("/") && runCatching {
                        val f = File(track.filePath)
                        !f.exists() || f.delete()
                    }.getOrDefault(false)
                    if (rows > 0 || fileDeleted) {
                        deletedIds += track.trackId
                    } else {
                        // Content entry might already be gone; verify file doesn't exist
                        val stillExists = track.filePath.startsWith("/") && File(track.filePath).exists()
                        if (!stillExists) deletedIds += track.trackId
                        else {
                            needsConsentTracks += track
                            needsConsentUris += contentUri
                        }
                    }
                } catch (sec: SecurityException) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && sec is RecoverableSecurityException && legacyIntentSender == null) {
                        legacyIntentSender = sec.userAction.actionIntent.intentSender
                    }
                    needsConsentTracks += track
                    needsConsentUris += contentUri
                } catch (_: Throwable) {
                    if (track.filePath.startsWith("/")) {
                        val removed = runCatching {
                            val f = File(track.filePath)
                            !f.exists() || f.delete()
                        }.getOrDefault(false)
                        if (removed) deletedIds += track.trackId
                    }
                }
            } else {
                val removed = if (track.filePath.startsWith("/")) {
                    runCatching {
                        val f = File(track.filePath)
                        !f.exists() || f.delete()
                    }.getOrDefault(false)
                } else true
                if (removed) deletedIds += track.trackId
            }
        }

        if (needsConsentUris.isEmpty()) {
            return@withContext MediaDeleteResult(deletedTrackIds = deletedIds)
        }

        val sender = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching {
                MediaStore.createDeleteRequest(resolver, needsConsentUris).intentSender
            }.getOrNull() ?: legacyIntentSender
        } else {
            legacyIntentSender
        }

        MediaDeleteResult(
            deletedTrackIds = deletedIds,
            pendingConfirmation = sender,
            pendingTracks = needsConsentTracks
        )
    }
}
