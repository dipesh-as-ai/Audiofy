package com.audiofy.app.di

import android.content.Context
import androidx.room.Room
import androidx.work.WorkManager
import com.audiofy.app.data.local.AudiofyDatabase
import com.audiofy.app.data.local.DownloadDao
import com.audiofy.app.data.local.ListenDao
import com.audiofy.app.data.local.PlaylistDao
import com.audiofy.app.data.local.TrackDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.serialization.json.Json
import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): AudiofyDatabase =
        Room.databaseBuilder(
            context,
            AudiofyDatabase::class.java,
            "audiofy.db"
        )
            // Public builds must never silently wipe a user's playlists/library on upgrade.
            // v1 was a pre-release schema; every bump from v2 onward needs an explicit Migration
            // (schemas are exported to app/schemas for MigrationTestHelper).
            .addMigrations(AudiofyDatabase.MIGRATION_2_3, AudiofyDatabase.MIGRATION_3_4)
            .fallbackToDestructiveMigrationFrom(1)
            // No wipe on downgrade: installing an older APK over a newer one must never erase every
            // playlist and like. (Releases only move forward, so the schema never goes back.)
            .build()

    @Provides
    fun provideTrackDao(db: AudiofyDatabase): TrackDao = db.trackDao()

    @Provides
    fun providePlaylistDao(db: AudiofyDatabase): PlaylistDao = db.playlistDao()

    @Provides
    fun provideDownloadDao(db: AudiofyDatabase): DownloadDao = db.downloadDao()

    @Provides
    fun provideListenDao(db: AudiofyDatabase): ListenDao = db.listenDao()

    @Provides
    @Singleton
    fun provideOkHttpClient(): OkHttpClient {
        val dispatcher = Dispatcher().apply {
            maxRequests = 48
            maxRequestsPerHost = 12
        }
        return OkHttpClient.Builder()
            .dispatcher(dispatcher)
            .connectionPool(ConnectionPool(12, 5, TimeUnit.MINUTES))
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(35, TimeUnit.SECONDS)
            .writeTimeout(25, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    @Provides
    @Singleton
    fun provideJson(): Json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    @Provides
    @Singleton
    fun provideWorkManager(@ApplicationContext context: Context): WorkManager =
        WorkManager.getInstance(context)
}
