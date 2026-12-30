package com.cloudbeat.app.data.repository

import android.content.ContentResolver
import android.net.Uri
import com.cloudbeat.app.data.catalog.PreloadedCatalog
import com.cloudbeat.app.data.importing.ImportedTrackItem
import com.cloudbeat.app.data.importing.PlaylistImporter
import com.cloudbeat.app.data.local.DownloadDao
import com.cloudbeat.app.data.local.DownloadEntity
import com.cloudbeat.app.data.local.MissingTrackEntity
import com.cloudbeat.app.data.local.PlaylistDao
import com.cloudbeat.app.data.local.PlaylistEntity
import com.cloudbeat.app.data.local.PlaylistTrackEntity
import com.cloudbeat.app.data.local.RecentPlayDao
import com.cloudbeat.app.data.local.RecentPlayEntity
import com.cloudbeat.app.data.local.TrackDao
import com.cloudbeat.app.data.local.TrackEntity
import com.cloudbeat.app.data.model.AppSettings
import com.cloudbeat.app.data.model.HealthResponse
import com.cloudbeat.app.data.model.ImportPlaylistItemPayload
import com.cloudbeat.app.data.model.MissingTrack
import com.cloudbeat.app.data.model.MissingTrackDto
import com.cloudbeat.app.data.model.Playlist
import com.cloudbeat.app.data.model.PlaylistDto
import com.cloudbeat.app.data.model.Track
import com.cloudbeat.app.data.model.TrackDto
import com.cloudbeat.app.data.model.UpdateTrackPayload
import com.cloudbeat.app.data.preferences.SettingsStore
import com.cloudbeat.app.data.remote.AudiusApi
import com.cloudbeat.app.data.remote.CloudBeatApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import java.io.File
import java.time.Instant
import java.util.UUID

class MusicRepository(
    private val api: CloudBeatApi,
    private val audiusApi: AudiusApi,
    private val trackDao: TrackDao,
    private val playlistDao: PlaylistDao,
    private val downloadDao: DownloadDao,
    private val recentPlayDao: RecentPlayDao,
    private val settingsStore: SettingsStore
) {
    val tracks: Flow<List<Track>> = combine(
        trackDao.observeAll(),
        downloadDao.observeAll()
    ) { entities, downloads ->
        val downloadMap = downloads.associateBy { it.trackId }
        entities.map { entity ->
            val dl = downloadMap[entity.id]
            val validAudio = dl?.localAudioPath?.takeIf { File(it).exists() }
            val validCover = dl?.localCoverPath?.takeIf { File(it).exists() }
            entity.toDomain(validAudio, validCover)
        }
    }

    val playlists: Flow<List<Playlist>> = combine(
        playlistDao.observePlaylists(),
        playlistDao.observeAllPlaylistTracks(),
        playlistDao.observeAllMissingTracks()
    ) { playlistEntities, links, missingEntities ->
        val linksByPlaylist = links.groupBy { it.playlistId }
        val missingByPlaylist = missingEntities.groupBy { it.playlistId }
        playlistEntities.map { entity ->
            val trackIds = linksByPlaylist[entity.id]
                .orEmpty()
                .sortedBy { it.position }
                .map { it.trackId }
            val missing = missingByPlaylist[entity.id]
                .orEmpty()
                .map { it.toDomain() }
            Playlist(
                id = entity.id,
                name = entity.name,
                description = entity.description,
                trackIds = trackIds,
                missingTracks = missing,
                coverUrl = entity.coverUrl,
                createdAt = entity.createdAt,
                updatedAt = entity.updatedAt
            )
        }
    }

    val recentTrackIds: Flow<List<String>> = combine(
        recentPlayDao.observeRecent(),
        trackDao.observeAll()
    ) { recents, allTracks ->
        val trackSet = allTracks.mapTo(HashSet()) { it.id }
        recents.map { it.trackId }.filter { it in trackSet }
    }

    val downloads: Flow<List<DownloadEntity>> = downloadDao.observeAll()

    suspend fun seedPreloadedIfEmpty() {
        if (trackDao.count() == 0) {
            trackDao.insertIgnoreAll(PreloadedCatalog.starterTracks)
        }
        if (playlistDao.count() == 0) {
            playlistDao.insertIgnorePlaylists(PreloadedCatalog.starterPlaylists)
            playlistDao.upsertPlaylistTracks(PreloadedCatalog.starterPlaylistLinks)
        }
    }

    suspend fun refreshFreeCatalog(): Result<Int> = runCatching {
        val tamilCount = refreshTamilCatalog().getOrDefault(0)
        val trending = audiusApi.fetchTrending(limit = 20)
        if (trending.isNotEmpty()) {
            // IGNORE conflict preserves any local liked status/lyrics on already-seeded tracks
            trackDao.insertIgnoreAll(trending)
        }
        tamilCount + trending.size
    }

    suspend fun refreshTamilCatalog(): Result<Int> = runCatching {
        val tamilTracks = audiusApi.fetchTamilTracks(maxTotal = 120)
        if (tamilTracks.isNotEmpty()) {
            trackDao.insertIgnoreAll(tamilTracks)
            val now = Instant.now().toString()

            // Main Tamil Songs playlist (all fetched tracks)
            saveAutoPlaylist(
                id = "starter_pl_tamil",
                name = "Tamil Songs",
                description = "${tamilTracks.size} free streamable Tamil hits, indie, melody & more",
                tracks = tamilTracks,
                now = now
            )

            // Curated Tamil Lo-Fi & Chill playlist
            val chillKeywords = listOf("lofi", "lo-fi", "chill", "ambient", "melody", "acoustic", "piano", "soft", "love", "cover")
            val chillTracks = tamilTracks.filter { tr ->
                val blob = "${tr.title} ${tr.album} ${tr.artist}".lowercase()
                chillKeywords.any { blob.contains(it) }
            }
            if (chillTracks.size >= 3) {
                saveAutoPlaylist(
                    id = "starter_pl_tamil_chill",
                    name = "Tamil Lo-Fi & Chill",
                    description = "Relaxing Tamil lo-fi, acoustic covers & melodies",
                    tracks = chillTracks,
                    now = now
                )
            }

            // Curated Tamil Rap & Beats playlist
            val beatKeywords = listOf("rap", "hip-hop", "beat", "remix", "trap", "flip", "mix", "kuthu", "electronic", "dance")
            val beatTracks = tamilTracks.filter { tr ->
                val blob = "${tr.title} ${tr.album} ${tr.artist}".lowercase()
                beatKeywords.any { blob.contains(it) }
            }
            if (beatTracks.size >= 3) {
                saveAutoPlaylist(
                    id = "starter_pl_tamil_beats",
                    name = "Tamil Rap & Beats",
                    description = "High-energy Tamil rap, remixes & beats",
                    tracks = beatTracks,
                    now = now
                )
            }
        }
        tamilTracks.size
    }

    private suspend fun saveAutoPlaylist(
        id: String,
        name: String,
        description: String,
        tracks: List<TrackEntity>,
        now: String
    ) {
        playlistDao.upsertPlaylist(
            PlaylistEntity(
                id = id,
                name = name,
                description = description,
                coverUrl = tracks.firstOrNull { !it.coverUrl.isNullOrBlank() }?.coverUrl,
                createdAt = "2026-01-01T00:00:00Z",
                updatedAt = now
            )
        )
        playlistDao.clearTracksForPlaylist(id)
        playlistDao.upsertPlaylistTracks(
            tracks.mapIndexed { idx, track ->
                PlaylistTrackEntity(id, track.id, idx)
            }
        )
    }

    suspend fun searchOnlineFreeMusic(query: String): Result<List<Track>> =
        runCatching { audiusApi.searchTracks(query, limit = 25) }

    suspend fun persistTrack(track: Track) {
        trackDao.insertIgnoreAll(
            listOf(
                TrackEntity(
                    id = track.id,
                    title = track.title,
                    artist = track.artist,
                    album = track.album,
                    genre = track.genre,
                    durationMs = track.durationMs,
                    mimeType = track.mimeType,
                    fileSizeBytes = track.fileSizeBytes,
                    streamUrl = track.streamUrl,
                    coverUrl = track.coverUrl,
                    lyrics = track.lyrics,
                    isLiked = track.isLiked,
                    playCount = track.playCount,
                    lastPlayedAt = track.lastPlayedAt,
                    createdAt = track.createdAt
                )
            )
        )
    }

    suspend fun testConnection(settings: AppSettings): Result<HealthResponse> =
        runCatching { api.testConnection(settings) }

    suspend fun syncLibrary(): Result<Unit> = runCatching {
        val settings = settingsStore.current()
        if (!settings.isConfigured || settings.offlineOnly) {
            return@runCatching
        }
        val remoteTracks = api.listTracks(settings)
        val remotePlaylists = api.listPlaylists(settings)

        // Upsert remote Cloudflare tracks without wiping the user's preloaded catalog
        if (remoteTracks.isNotEmpty()) {
            trackDao.upsertAll(remoteTracks.map { it.toEntity() })
        }
        if (remotePlaylists.isNotEmpty()) {
            val playlistEntities = remotePlaylists.map { it.toEntity() }
            val linkEntities = remotePlaylists.flatMap { playlist ->
                playlist.trackIds.mapIndexed { index, trackId ->
                    PlaylistTrackEntity(
                        playlistId = playlist.id,
                        trackId = trackId,
                        position = index
                    )
                }
            }
            val missingEntities = remotePlaylists.flatMap { playlist ->
                playlist.missingTracks.map { it.toEntity() }
            }
            playlistDao.upsertPlaylists(playlistEntities)
            if (linkEntities.isNotEmpty()) playlistDao.upsertPlaylistTracks(linkEntities)
            if (missingEntities.isNotEmpty()) playlistDao.upsertMissingTracks(missingEntities)
        }
    }

    suspend fun toggleLike(track: Track): Result<Unit> = runCatching {
        persistTrack(track)
        val newLiked = !track.isLiked
        trackDao.setLiked(track.id, newLiked)
        val settings = settingsStore.current()
        val shouldSyncRemote = settings.isConfigured &&
            !settings.offlineOnly &&
            !PreloadedCatalog.isPreloadedTrack(track.id)
        if (shouldSyncRemote) {
            runCatching {
                api.updateTrack(settings, track.id, UpdateTrackPayload(isLiked = newLiked))
            }.onFailure {
                trackDao.setLiked(track.id, track.isLiked)
                throw it
            }
        }
    }

    suspend fun updateLyrics(trackId: String, lyrics: String): Result<Unit> = runCatching {
        trackDao.setLyrics(trackId, lyrics)
        val settings = settingsStore.current()
        if (settings.isConfigured && !settings.offlineOnly && !PreloadedCatalog.isPreloadedTrack(trackId)) {
            api.updateTrack(settings, trackId, UpdateTrackPayload(lyrics = lyrics))
        }
    }

    suspend fun deleteTrack(trackId: String): Result<Unit> = runCatching {
        val settings = settingsStore.current()
        if (settings.isConfigured && !settings.offlineOnly && !PreloadedCatalog.isPreloadedTrack(trackId)) {
            api.deleteTrack(settings, trackId)
        }
        trackDao.deleteById(trackId)
    }

    suspend fun createPlaylist(name: String, description: String): Result<Playlist> = runCatching {
        val trimmed = name.trim()
        require(trimmed.isNotEmpty()) { "Playlist name cannot be empty." }
        val settings = settingsStore.current()
        val now = Instant.now().toString()
        val entity = if (settings.isConfigured && !settings.offlineOnly) {
            api.createPlaylist(settings, trimmed, description.trim()).toEntity()
        } else {
            PlaylistEntity(
                id = UUID.randomUUID().toString(),
                name = trimmed,
                description = description.trim(),
                coverUrl = null,
                createdAt = now,
                updatedAt = now
            )
        }
        playlistDao.upsertPlaylist(entity)
        Playlist(
            id = entity.id,
            name = entity.name,
            description = entity.description,
            trackIds = emptyList(),
            coverUrl = entity.coverUrl,
            createdAt = entity.createdAt,
            updatedAt = entity.updatedAt
        )
    }

    suspend fun deletePlaylist(playlistId: String): Result<Unit> = runCatching {
        val settings = settingsStore.current()
        if (settings.isConfigured && !settings.offlineOnly && !playlistId.startsWith("starter_")) {
            api.deletePlaylist(settings, playlistId)
        }
        playlistDao.clearMissingForPlaylist(playlistId)
        playlistDao.clearTracksForPlaylist(playlistId)
        playlistDao.deletePlaylist(playlistId)
    }

    suspend fun importPlaylist(
        name: String,
        description: String,
        items: List<ImportedTrackItem>,
        source: String = "spotify-import"
    ): Result<Triple<Playlist, Int, Int>> = runCatching {
        val trimmedName = name.trim().ifBlank { "Imported Spotify Playlist" }
        require(items.isNotEmpty()) { "No tracks found to import." }

        val settings = settingsStore.current()
        if (settings.isConfigured && !settings.offlineOnly) {
            val response = api.importPlaylist(
                settings = settings,
                name = trimmedName,
                description = description.trim(),
                source = source,
                items = items.map {
                    ImportPlaylistItemPayload(
                        title = it.title,
                        artist = it.artist,
                        album = it.album,
                        durationMs = it.durationMs
                    )
                }
            )
            val dto = response.playlist
            playlistDao.upsertPlaylist(dto.toEntity())
            playlistDao.upsertPlaylistTracks(
                dto.trackIds.mapIndexed { idx, trackId ->
                    PlaylistTrackEntity(dto.id, trackId, idx)
                }
            )
            playlistDao.upsertMissingTracks(dto.missingTracks.map { it.toEntity() })
            val domain = Playlist(
                id = dto.id,
                name = dto.name,
                description = dto.description,
                trackIds = dto.trackIds,
                missingTracks = dto.missingTracks.map { it.toEntity().toDomain() },
                coverUrl = dto.coverUrl,
                createdAt = dto.createdAt,
                updatedAt = dto.updatedAt
            )
            Triple(domain, response.matchedCount, response.missingCount)
        } else {
            val localTracks = tracks.first()
            val preview = PlaylistImporter.matchItemsLocally(items, localTracks)
            val id = UUID.randomUUID().toString()
            val now = Instant.now().toString()
            playlistDao.upsertPlaylist(
                PlaylistEntity(
                    id = id,
                    name = trimmedName,
                    description = description.trim().ifBlank { "Imported from Spotify playlist metadata" },
                    coverUrl = preview.matchedTracks.firstOrNull()?.effectiveArtwork,
                    createdAt = now,
                    updatedAt = now
                )
            )
            playlistDao.upsertPlaylistTracks(
                preview.matchedTracks.mapIndexed { idx, tr ->
                    PlaylistTrackEntity(id, tr.id, idx)
                }
            )
            val missingEntities = preview.missingItems.map { item ->
                MissingTrackEntity(
                    id = UUID.randomUUID().toString(),
                    playlistId = id,
                    title = item.title,
                    artist = item.artist,
                    album = item.album,
                    durationMs = item.durationMs,
                    source = source,
                    addedAt = now
                )
            }
            playlistDao.upsertMissingTracks(missingEntities)
            val domain = Playlist(
                id = id,
                name = trimmedName,
                description = description.trim(),
                trackIds = preview.matchedTracks.map { it.id },
                missingTracks = missingEntities.map { it.toDomain() },
                coverUrl = preview.matchedTracks.firstOrNull()?.effectiveArtwork,
                createdAt = now,
                updatedAt = now
            )
            Triple(domain, preview.matchedTracks.size, missingEntities.size)
        }
    }

    suspend fun removeMissingTrack(playlistId: String, missingId: String): Result<Unit> =
        runCatching {
            val settings = settingsStore.current()
            if (settings.isConfigured && !settings.offlineOnly && !playlistId.startsWith("starter_")) {
                api.removeMissingTrack(settings, playlistId, missingId)
            }
            playlistDao.deleteMissingTrack(playlistId, missingId)
        }

    suspend fun addTrackToPlaylist(playlistId: String, track: Track): Result<Unit> =
        runCatching {
            persistTrack(track)
            val settings = settingsStore.current()
            val canSyncRemote = settings.isConfigured &&
                !settings.offlineOnly &&
                !playlistId.startsWith("starter_") &&
                !PreloadedCatalog.isPreloadedTrack(track.id)
            if (canSyncRemote) {
                api.addTrackToPlaylist(settings, playlistId, track.id)
            }
            val nextPos = playlistDao.maxPosition(playlistId) + 1
            playlistDao.upsertPlaylistTracks(
                listOf(PlaylistTrackEntity(playlistId, track.id, nextPos))
            )
        }

    suspend fun removeTrackFromPlaylist(playlistId: String, trackId: String): Result<Unit> =
        runCatching {
            val settings = settingsStore.current()
            val canSyncRemote = settings.isConfigured &&
                !settings.offlineOnly &&
                !playlistId.startsWith("starter_") &&
                !PreloadedCatalog.isPreloadedTrack(trackId)
            if (canSyncRemote) {
                api.removeTrackFromPlaylist(settings, playlistId, trackId)
            }
            playlistDao.removeTrack(playlistId, trackId)
        }

    suspend fun markPlayed(trackId: String) {
        recentPlayDao.upsert(RecentPlayEntity(trackId, System.currentTimeMillis()))
        val settings = settingsStore.current()
        if (settings.isConfigured && !settings.offlineOnly && !PreloadedCatalog.isPreloadedTrack(trackId)) {
            runCatching { api.recordPlay(settings, trackId) }
        }
    }

    suspend fun uploadTrack(
        resolver: ContentResolver,
        audioUri: Uri,
        audioFileName: String,
        audioMimeType: String,
        audioSizeBytes: Long,
        coverUri: Uri?,
        coverFileName: String?,
        coverMimeType: String?,
        title: String,
        artist: String,
        album: String,
        genre: String,
        durationMs: Long,
        lyrics: String,
        onProgress: (Float) -> Unit
    ): Result<Track> = runCatching {
        val settings = settingsStore.current()
        if (!settings.isConfigured) {
            throw IllegalStateException("Set your Cloudflare Worker URL in Settings before uploading.")
        }
        val dto = api.uploadTrack(
            settings = settings,
            resolver = resolver,
            audioUri = audioUri,
            audioFileName = audioFileName,
            audioMimeType = audioMimeType,
            audioSizeBytes = audioSizeBytes,
            coverUri = coverUri,
            coverFileName = coverFileName,
            coverMimeType = coverMimeType,
            title = title,
            artist = artist,
            album = album,
            genre = genre,
            durationMs = durationMs,
            lyrics = lyrics,
            onProgress = onProgress
        )
        val entity = dto.toEntity()
        trackDao.upsert(entity)
        runCatching { syncLibrary() }
        entity.toDomain(null, null)
    }

    private fun MissingTrackDto.toEntity() = MissingTrackEntity(
        id = id,
        playlistId = playlistId,
        title = title,
        artist = artist,
        album = album,
        durationMs = durationMs,
        source = source,
        addedAt = addedAt
    )

    private fun MissingTrackEntity.toDomain() = MissingTrack(
        id = id,
        playlistId = playlistId,
        title = title,
        artist = artist,
        album = album,
        durationMs = durationMs,
        source = source,
        addedAt = addedAt
    )

    private fun TrackDto.toEntity() = TrackEntity(
        id = id,
        title = title,
        artist = artist,
        album = album,
        genre = genre,
        durationMs = durationMs,
        mimeType = mimeType,
        fileSizeBytes = fileSizeBytes,
        streamUrl = streamUrl,
        coverUrl = coverUrl,
        lyrics = lyrics,
        isLiked = isLiked,
        playCount = playCount,
        lastPlayedAt = lastPlayedAt,
        createdAt = createdAt
    )

    private fun TrackEntity.toDomain(localAudio: String?, localCover: String?) = Track(
        id = id,
        title = title,
        artist = artist,
        album = album,
        genre = genre,
        durationMs = durationMs,
        mimeType = mimeType,
        fileSizeBytes = fileSizeBytes,
        streamUrl = streamUrl,
        coverUrl = coverUrl,
        lyrics = lyrics,
        isLiked = isLiked,
        playCount = playCount,
        lastPlayedAt = lastPlayedAt,
        createdAt = createdAt,
        localAudioPath = localAudio,
        localCoverPath = localCover
    )

    private fun PlaylistDto.toEntity() = PlaylistEntity(
        id = id,
        name = name,
        description = description,
        coverUrl = coverUrl,
        createdAt = createdAt,
        updatedAt = updatedAt
    )
}
