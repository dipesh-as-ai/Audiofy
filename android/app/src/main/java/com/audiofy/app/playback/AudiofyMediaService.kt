package com.audiofy.app.playback

import android.app.Notification
import android.app.PendingIntent
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.annotation.OptIn
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaSession
import com.audiofy.app.AudiofyApp
import com.audiofy.app.MainActivity
import com.audiofy.app.R
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/**
 * Root node handed to every MediaBrowser that connects (lock screen, Bluetooth, Android Auto,
 * OEM media controls). Media3 requires the root's metadata to declare isBrowsable/isPlayable;
 * a bare MediaItem throws "mediaMetadata must specify isBrowsable" inside onGetRoot and
 * crashes the whole app process, even while it's in the background.
 */
internal fun buildLibraryRootItem(): MediaItem =
    MediaItem.Builder()
        .setMediaId(AudiofyMediaService.LIBRARY_ROOT_ID)
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle("Audiofy")
                .setIsBrowsable(true)
                .setIsPlayable(false)
                .setMediaType(MediaMetadata.MEDIA_TYPE_FOLDER_MIXED)
                .build()
        )
        .build()

@AndroidEntryPoint
class AudiofyMediaService : MediaLibraryService() {

    @Inject
    lateinit var equalizerManager: EqualizerManager

    @Inject
    lateinit var playbackController: PlaybackController

    @Inject
    lateinit var streamResolver: StreamResolver

    @Inject
    lateinit var radioQueue: RadioQueue

    @Inject
    lateinit var streamCache: StreamCache

    private var player: ExoPlayer? = null
    private var mediaLibrarySession: MediaLibrarySession? = null

    @OptIn(UnstableApi::class)
    override fun onCreate() {
        super.onCreate()

        val notificationProvider = DefaultMediaNotificationProvider.Builder(this)
            .setNotificationId(PLAYBACK_NOTIFICATION_ID)
            .setChannelId(AudiofyApp.PLAYBACK_CHANNEL_ID)
            .build()
            .apply {
                setSmallIcon(R.drawable.ic_stat_audiofy)
            }
        setMediaNotificationProvider(notificationProvider)

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        // Streamed songs carry an audiofy-stream:// link, resolved when the player opens it; their audio
        // is kept in a disk cache so replays and seeks don't download again
        val dataSourceFactory = streamCache.dataSourceFactory()
        val exoPlayer = ExoPlayer.Builder(this)
            .setMediaSourceFactory(DefaultMediaSourceFactory(this).setDataSourceFactory(dataSourceFactory))
            .setAudioAttributes(audioAttributes, true)
            .setHandleAudioBecomingNoisy(true)
            // Keeps Wi-Fi awake too while streaming with the screen off
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()

        exoPlayer.addListener(object : Player.Listener {
            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                equalizerManager.attachToSession(audioSessionId)
            }
        })
        equalizerManager.attachToSession(exoPlayer.audioSessionId)
        player = exoPlayer
        radioQueue.start()

        val launchIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        mediaLibrarySession = MediaLibrarySession.Builder(
            this,
            exoPlayer,
            object : MediaLibrarySession.Callback {
                override fun onGetLibraryRoot(
                    session: MediaLibrarySession,
                    browser: MediaSession.ControllerInfo,
                    params: LibraryParams?
                ): ListenableFuture<LibraryResult<MediaItem>> =
                    Futures.immediateFuture(LibraryResult.ofItem(buildLibraryRootItem(), params))
            }
        )
            .setSessionActivity(pendingIntent)
            .build()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_START_FOREGROUND) {
            val notif = buildInitialNotification()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    PLAYBACK_NOTIFICATION_ID,
                    notif,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
                )
            } else {
                startForeground(PLAYBACK_NOTIFICATION_ID, notif)
            }
        }
        super.onStartCommand(intent, flags, startId)
        return START_NOT_STICKY
    }

    private fun buildInitialNotification(): Notification {
        val currentMeta = player?.currentMediaItem?.mediaMetadata
        val title = currentMeta?.title?.toString()?.takeIf { it.isNotBlank() } ?: "Audiofy"
        val artist = currentMeta?.artist?.toString()?.takeIf { it.isNotBlank() } ?: "Playing music in background"
        return NotificationCompat.Builder(this, AudiofyApp.PLAYBACK_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_audiofy)
            .setContentTitle(title)
            .setContentText(artist)
            .setOngoing(true)
            .setSilent(true)
            .build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession? =
        mediaLibrarySession

    override fun onTaskRemoved(rootIntent: Intent?) {
        val currentPlayer = player
        val savedPos = currentPlayer?.currentPosition?.coerceAtLeast(0L)
        playbackController.persistPlaybackSnapshot(
            overridePositionMs = savedPos,
            syncCommit = true
        )
        playbackController.onTaskRemovedStopPlayback()
        currentPlayer?.playWhenReady = false
        currentPlayer?.pause()
        currentPlayer?.stop()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        equalizerManager.release()
        mediaLibrarySession?.run {
            player.release()
            release()
            mediaLibrarySession = null
        }
        player = null
        super.onDestroy()
    }

    companion object {
        const val LIBRARY_ROOT_ID = "audiofy_root"
        const val PLAYBACK_NOTIFICATION_ID = 1001
        const val ACTION_START_FOREGROUND = "com.audiofy.app.ACTION_START_FOREGROUND"
    }
}
