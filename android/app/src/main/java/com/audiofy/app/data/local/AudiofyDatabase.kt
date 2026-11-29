package com.audiofy.app.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        TrackEntity::class,
        PlaylistEntity::class,
        PlaylistTrackCrossRef::class,
        DownloadJobEntity::class
    ],
    version = 3,
    exportSchema = true
)
@TypeConverters(AudiofyTypeConverters::class)
abstract class AudiofyDatabase : RoomDatabase() {
    abstract fun trackDao(): TrackDao
    abstract fun playlistDao(): PlaylistDao
    abstract fun downloadDao(): DownloadDao

    companion object {
        const val MIGRATION_2_3_SQL = "ALTER TABLE tracks ADD COLUMN sourceUrl TEXT"

        /** v3 adds tracks.sourceUrl; existing rows keep everything and get NULL. */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(MIGRATION_2_3_SQL)
            }
        }
    }
}
