package com.cloudbeat.app.data.catalog

import com.cloudbeat.app.data.local.PlaylistEntity
import com.cloudbeat.app.data.local.PlaylistTrackEntity
import com.cloudbeat.app.data.local.TrackEntity

object PreloadedCatalog {
    private const val CREATED_AT = "2026-01-01T00:00:00Z"

    val starterTracks: List<TrackEntity> = listOf(
        TrackEntity(
            id = "starter_soundhelix_1",
            title = "SoundHelix Song 1",
            artist = "SoundHelix (Royalty-Free)",
            album = "Preloaded Starter Pack",
            genre = "Electronic",
            durationMs = 372_000L,
            mimeType = "audio/mpeg",
            fileSizeBytes = 8_945_229L,
            streamUrl = "https://www.soundhelix.com/examples/mp3/SoundHelix-Song-1.mp3",
            coverUrl = null,
            lyrics = "",
            isLiked = false,
            playCount = 0,
            lastPlayedAt = null,
            createdAt = CREATED_AT
        ),
        TrackEntity(
            id = "starter_soundhelix_2",
            title = "SoundHelix Song 2",
            artist = "SoundHelix (Royalty-Free)",
            album = "Preloaded Starter Pack",
            genre = "Chill",
            durationMs = 425_000L,
            mimeType = "audio/mpeg",
            fileSizeBytes = 10_211_745L,
            streamUrl = "https://www.soundhelix.com/examples/mp3/SoundHelix-Song-2.mp3",
            coverUrl = null,
            lyrics = "",
            isLiked = false,
            playCount = 0,
            lastPlayedAt = null,
            createdAt = CREATED_AT
        ),
        TrackEntity(
            id = "starter_soundhelix_3",
            title = "SoundHelix Song 3",
            artist = "SoundHelix (Royalty-Free)",
            album = "Preloaded Starter Pack",
            genre = "Focus",
            durationMs = 344_000L,
            mimeType = "audio/mpeg",
            fileSizeBytes = 8_258_119L,
            streamUrl = "https://www.soundhelix.com/examples/mp3/SoundHelix-Song-3.mp3",
            coverUrl = null,
            lyrics = "",
            isLiked = false,
            playCount = 0,
            lastPlayedAt = null,
            createdAt = CREATED_AT
        ),
        TrackEntity(
            id = "starter_soundhelix_4",
            title = "SoundHelix Song 4",
            artist = "SoundHelix (Royalty-Free)",
            album = "Preloaded Starter Pack",
            genre = "Workout",
            durationMs = 302_000L,
            mimeType = "audio/mpeg",
            fileSizeBytes = 7_256_428L,
            streamUrl = "https://www.soundhelix.com/examples/mp3/SoundHelix-Song-4.mp3",
            coverUrl = null,
            lyrics = "",
            isLiked = false,
            playCount = 0,
            lastPlayedAt = null,
            createdAt = CREATED_AT
        ),
        TrackEntity(
            id = "starter_soundhelix_5",
            title = "SoundHelix Song 5",
            artist = "SoundHelix (Royalty-Free)",
            album = "Preloaded Starter Pack",
            genre = "Electronic",
            durationMs = 353_000L,
            mimeType = "audio/mpeg",
            fileSizeBytes = 8_489_921L,
            streamUrl = "https://www.soundhelix.com/examples/mp3/SoundHelix-Song-5.mp3",
            coverUrl = null,
            lyrics = "",
            isLiked = false,
            playCount = 0,
            lastPlayedAt = null,
            createdAt = CREATED_AT
        ),
        TrackEntity(
            id = "starter_soundhelix_6",
            title = "SoundHelix Song 6",
            artist = "SoundHelix (Royalty-Free)",
            album = "Preloaded Starter Pack",
            genre = "Chill",
            durationMs = 279_000L,
            mimeType = "audio/mpeg",
            fileSizeBytes = 6_708_022L,
            streamUrl = "https://www.soundhelix.com/examples/mp3/SoundHelix-Song-6.mp3",
            coverUrl = null,
            lyrics = "",
            isLiked = false,
            playCount = 0,
            lastPlayedAt = null,
            createdAt = CREATED_AT
        )
    )

    val starterPlaylists: List<PlaylistEntity> = listOf(
        PlaylistEntity(
            id = "starter_pl_mix",
            name = "Starter Mix",
            description = "Preloaded royalty-free instrumental tracks ready to stream",
            coverUrl = null,
            createdAt = CREATED_AT,
            updatedAt = CREATED_AT
        ),
        PlaylistEntity(
            id = "starter_pl_focus",
            name = "Focus & Chill",
            description = "Relaxed background instrumentals for work or study",
            coverUrl = null,
            createdAt = CREATED_AT,
            updatedAt = CREATED_AT
        )
    )

    val starterPlaylistLinks: List<PlaylistTrackEntity> = listOf(
        PlaylistTrackEntity("starter_pl_mix", "starter_soundhelix_1", 0),
        PlaylistTrackEntity("starter_pl_mix", "starter_soundhelix_2", 1),
        PlaylistTrackEntity("starter_pl_mix", "starter_soundhelix_4", 2),
        PlaylistTrackEntity("starter_pl_mix", "starter_soundhelix_5", 3),
        PlaylistTrackEntity("starter_pl_focus", "starter_soundhelix_2", 0),
        PlaylistTrackEntity("starter_pl_focus", "starter_soundhelix_3", 1),
        PlaylistTrackEntity("starter_pl_focus", "starter_soundhelix_6", 2)
    )

    fun isPreloadedTrack(trackId: String): Boolean =
        trackId.startsWith("starter_") || trackId.startsWith("audius_")
}
