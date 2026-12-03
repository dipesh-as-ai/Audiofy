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
        DownloadJobEntity::class,
        ListenEventEntity::class
    ],
    version = 4,
    exportSchema = true
)
@TypeConverters(AudiofyTypeConverters::class)
abstract class AudiofyDatabase : RoomDatabase() {
    abstract fun trackDao(): TrackDao
    abstract fun playlistDao(): PlaylistDao
    abstract fun downloadDao(): DownloadDao
    abstract fun listenDao(): ListenDao

    companion object {
        const val MIGRATION_2_3_SQL = "ALTER TABLE tracks ADD COLUMN sourceUrl TEXT"

        /** v3 adds tracks.sourceUrl; existing rows keep everything and get NULL. */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(MIGRATION_2_3_SQL)
            }
        }

        val MIGRATION_3_4_SQL = listOf(
            "CREATE TABLE IF NOT EXISTS `listen_events` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`trackId` TEXT NOT NULL, `videoId` TEXT, `title` TEXT NOT NULL, `artist` TEXT NOT NULL, " +
                "`startedAt` INTEGER NOT NULL, `listenedMs` INTEGER NOT NULL, `durationMs` INTEGER NOT NULL, " +
                "`completed` INTEGER NOT NULL, `skipped` INTEGER NOT NULL, `wasPreview` INTEGER NOT NULL)",
            "CREATE INDEX IF NOT EXISTS `index_listen_events_startedAt` ON `listen_events` (`startedAt`)",
            "CREATE INDEX IF NOT EXISTS `index_listen_events_artist` ON `listen_events` (`artist`)"
        )

        /** v4 adds listen_events (listening history for recommendations); nothing else changes. */
        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                MIGRATION_3_4_SQL.forEach(db::execSQL)
            }
        }
    }
}
