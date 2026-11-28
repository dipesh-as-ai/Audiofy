package com.audiofy.app

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class AudiofyApp : Application(), Configuration.Provider {

    @Inject
    lateinit var workerFactory: HiltWorkerFactory

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(workerFactory)
            .build()

    override fun onCreate() {
        super.onCreate()
        createNotificationChannels()
    }

    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java) ?: return

            val downloadChannel = NotificationChannel(
                DOWNLOAD_CHANNEL_ID,
                "Spotify Imports & Downloads",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Shows progress for songs and playlists imported from Spotify"
            }

            val playbackChannel = NotificationChannel(
                PLAYBACK_CHANNEL_ID,
                "Music Playback",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Background music playback controls"
            }

            manager.createNotificationChannel(downloadChannel)
            manager.createNotificationChannel(playbackChannel)
        }
    }

    companion object {
        const val DOWNLOAD_CHANNEL_ID = "audiofy_download_channel"
        const val PLAYBACK_CHANNEL_ID = "audiofy_playback_channel"
    }
}
