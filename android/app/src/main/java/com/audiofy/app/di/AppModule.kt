package com.audiofy.app.di

import android.content.Context
import androidx.room.Room
import androidx.work.WorkManager
import com.audiofy.app.data.local.AudiofyDatabase
import com.audiofy.app.data.local.DownloadDao
import com.audiofy.app.data.local.PlaylistDao
import com.audiofy.app.data.local.TrackDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.serialization.json.Json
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
        ).fallbackToDestructiveMigration().build()

    @Provides
    fun provideTrackDao(db: AudiofyDatabase): TrackDao = db.trackDao()

    @Provides
    fun providePlaylistDao(db: AudiofyDatabase): PlaylistDao = db.playlistDao()

    @Provides
    fun provideDownloadDao(db: AudiofyDatabase): DownloadDao = db.downloadDao()

    @Provides
    @Singleton
    fun provideOkHttpClient(): OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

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
