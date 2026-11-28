package com.audiofy.app.data.importer

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.audiofy.app.data.local.DownloadDao
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject

@HiltWorker
class ImportDownloadWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted params: WorkerParameters,
    private val downloadDao: DownloadDao
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        // Delegate to dedicated foreground service so downloads survive app minimize
        val queued = downloadDao.getPendingQueuedJobs()
        if (queued.isNotEmpty()) {
            AudiofyDownloadService.start(applicationContext)
        }
        return Result.success()
    }

    companion object {
        const val KEY_BATCH_ID = "batch_id"
    }
}
