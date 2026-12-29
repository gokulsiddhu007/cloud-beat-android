package com.cloudbeat.app.data.local

import androidx.room.Database
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.RoomDatabase

@Entity(tableName = "tracks")
data class TrackEntity(
    @PrimaryKey val id: String,
    val title: String,
    val artist: String,
    val album: String,
    val genre: String,
    val durationMs: Long,
    val mimeType: String,
    val fileSizeBytes: Long,
    val streamUrl: String,
    val coverUrl: String?,
    val lyrics: String,
    val isLiked: Boolean,
    val playCount: Int,
    val lastPlayedAt: String?,
    val createdAt: String
)

@Entity(tableName = "playlists")
data class PlaylistEntity(
    @PrimaryKey val id: String,
    val name: String,
    val description: String,
    val coverUrl: String?,
    val createdAt: String,
    val updatedAt: String
)

@Entity(tableName = "playlist_tracks", primaryKeys = ["playlistId", "trackId"])
data class PlaylistTrackEntity(
    val playlistId: String,
    val trackId: String,
    val position: Int
)

@Entity(tableName = "downloads")
data class DownloadEntity(
    @PrimaryKey val trackId: String,
    val localAudioPath: String,
    val localCoverPath: String?,
    val sizeBytes: Long,
    val downloadedAt: Long
)

@Entity(tableName = "recent_plays")
data class RecentPlayEntity(
    @PrimaryKey val trackId: String,
    val playedAtMs: Long
)

@Entity(tableName = "playlist_missing_tracks")
data class MissingTrackEntity(
    @PrimaryKey val id: String,
    val playlistId: String,
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    val source: String,
    val addedAt: String
)

@Database(
    entities = [
        TrackEntity::class,
        PlaylistEntity::class,
        PlaylistTrackEntity::class,
        DownloadEntity::class,
        RecentPlayEntity::class,
        MissingTrackEntity::class
    ],
    version = 2,
    exportSchema = false
)
abstract class CloudBeatDatabase : RoomDatabase() {
    abstract fun trackDao(): TrackDao
    abstract fun playlistDao(): PlaylistDao
    abstract fun downloadDao(): DownloadDao
    abstract fun recentPlayDao(): RecentPlayDao
}
