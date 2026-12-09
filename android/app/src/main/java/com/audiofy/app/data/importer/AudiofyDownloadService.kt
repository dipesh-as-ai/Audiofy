package com.audiofy.app.data.importer

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import com.audiofy.app.AudiofyApp
import com.audiofy.app.MainActivity
import com.audiofy.app.R
import com.audiofy.app.data.local.AudiofyPreferences
import com.audiofy.app.data.local.DownloadDao
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject

@AndroidEntryPoint
class AudiofyDownloadService : Service() {

    @Inject lateinit var downloadDao: DownloadDao
    @Inject lateinit var downloadProcessor: DownloadProcessor
    @Inject lateinit var preferences: AudiofyPreferences

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var drainJob: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var wifiLock: WifiManager.WifiLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    @Volatile
    private var lastStartId = 0

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        lastStartId = startId
        promoteToForeground(buildNotification(0, 0, "Preparing download..."))
        acquireLocks()
        ensureQueueDrainRunning()
        return START_STICKY
    }

    private fun promoteToForeground(notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    @Synchronized
    private fun ensureQueueDrainRunning() {
        if (drainJob?.isActive == true) return
        drainJob = serviceScope.launch {
            run {
                // Recover any interrupted downloads if the process restarted
                downloadDao.resetInterruptedJobs()

                val completedCounter = AtomicInteger(0)
                val failedCounter = AtomicInteger(0)
                var totalBatchCount = 0

                while (true) {
                    val queued = downloadDao.getPendingQueuedJobs()
                    if (queued.isEmpty()) break

                    totalBatchCount += queued.size
                    val concurrency = preferences.settings.value.maxConcurrentDownloads.coerceIn(1, 5)
                    val semaphore = Semaphore(concurrency)

                    queued.map { job ->
                        async {
                            semaphore.withPermit {
                                // "Wi-Fi only": wait here (notification says so) until an unmetered network
                                while (preferences.settings.value.wifiOnlyDownloads && isMeteredNetwork()) {
                                    updateNotification(completedCounter.get(), totalBatchCount, "Waiting for Wi-Fi…")
                                    kotlinx.coroutines.delay(15_000)
                                }
                                // Cancelled while it waited in the queue
                                if (downloadDao.getJobById(job.jobId) == null) return@withPermit
                                updateNotification(
                                    completed = completedCounter.get(),
                                    total = totalBatchCount,
                                    currentTitle = "${job.artist} - ${job.title}"
                                )
                                downloadProcessor.processJob(job, serviceScope)
                                if (downloadDao.getJobById(job.jobId)?.status == com.audiofy.app.data.model.DownloadStatus.FAILED) {
                                    failedCounter.incrementAndGet()
                                }
                                val done = completedCounter.incrementAndGet()
                                updateNotification(
                                    completed = done,
                                    total = totalBatchCount,
                                    currentTitle = job.title
                                )
                            }
                        }
                    }.awaitAll()
                }
                // The progress notification goes away at the end: leave a short summary instead
                if (totalBatchCount > 0) postSummary(totalBatchCount - failedCounter.get(), failedCounter.get())
            }
        }.also { job ->
            job.invokeOnCompletion { cause ->
                if (cause is CancellationException) return@invokeOnCompletion
                // Only stop for the latest start request. If a new import arrived while the loop was
                // finishing, stopSelfResult() returns false and we drain again instead of leaving
                // queued jobs stranded behind a foreground notification.
                if (stopSelfResult(lastStartId)) {
                    releaseLocks()
                    stopForeground(STOP_FOREGROUND_REMOVE)
                } else {
                    ensureQueueDrainRunning()
                }
            }
        }
    }

    /** "12 songs downloaded · 2 failed": stays after the run, tapping opens the app (Downloads has Retry). */
    private fun postSummary(succeeded: Int, failed: Int) {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        val openIntent = Intent(this, MainActivity::class.java).apply { flags = Intent.FLAG_ACTIVITY_SINGLE_TOP }
        val pending = PendingIntent.getActivity(
            this, 1, openIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val title = when {
            failed == 0 -> "$succeeded song${if (succeeded == 1) "" else "s"} downloaded"
            succeeded == 0 -> "$failed download${if (failed == 1) "" else "s"} failed"
            else -> "$succeeded downloaded · $failed failed"
        }
        val text = if (failed > 0) "Open Downloads to retry the failed ones." else "They're in your library, ready offline."
        val notification = NotificationCompat.Builder(this, AudiofyApp.DOWNLOAD_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_audiofy)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(pending)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .build()
        runCatching { manager.notify(SUMMARY_NOTIFICATION_ID, notification) }
    }

    private fun isMeteredNetwork(): Boolean {
        val cm = getSystemService(android.net.ConnectivityManager::class.java) ?: return false
        return cm.isActiveNetworkMetered
    }

    private fun updateNotification(completed: Int, total: Int, currentTitle: String) {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        manager.notify(NOTIFICATION_ID, buildNotification(completed, total, currentTitle))
    }

    private fun buildNotification(completed: Int, total: Int, currentTitle: String): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            101,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val titleText = if (total > 0) {
            "Downloading music ($completed/$total)"
        } else {
            "Downloading music"
        }

        return NotificationCompat.Builder(this, AudiofyApp.DOWNLOAD_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_audiofy)
            .setContentTitle(titleText)
            .setContentText(currentTitle)
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setProgress(total.coerceAtLeast(1), completed.coerceAtLeast(0), total == 0)
            .build()
    }

    private fun acquireLocks() {
        runCatching {
            if (wakeLock == null) {
                val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
                wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Audiofy:DownloadWakeLock").apply {
                    setReferenceCounted(false)
                    acquire(60 * 60 * 1000L) // max 1h safety cap
                }
            }
            if (wifiLock == null) {
                val wm = applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
                @Suppress("DEPRECATION")
                val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    WifiManager.WIFI_MODE_FULL_LOW_LATENCY
                } else {
                    WifiManager.WIFI_MODE_FULL_HIGH_PERF
                }
                wifiLock = wm.createWifiLock(mode, "Audiofy:DownloadWifiLock").apply {
                    setReferenceCounted(false)
                    acquire()
                }
            }
        }
    }

    private fun releaseLocks() {
        runCatching {
            if (wakeLock?.isHeld == true) wakeLock?.release()
            wakeLock = null
        }
        runCatching {
            if (wifiLock?.isHeld == true) wifiLock?.release()
            wifiLock = null
        }
    }

    override fun onDestroy() {
        drainJob?.cancel()
        serviceScope.cancel()
        releaseLocks()
        super.onDestroy()
    }

    companion object {
        private const val NOTIFICATION_ID = 2001
        private const val SUMMARY_NOTIFICATION_ID = 2002

        fun start(context: Context) {
            val intent = Intent(context, AudiofyDownloadService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }
    }
}
