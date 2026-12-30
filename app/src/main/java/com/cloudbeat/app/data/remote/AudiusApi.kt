package com.cloudbeat.app.data.remote

import com.cloudbeat.app.data.local.TrackEntity
import com.cloudbeat.app.data.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

@Serializable
data class AudiusTracksResponse(
    val data: List<AudiusTrackItem> = emptyList()
)

@Serializable
data class AudiusTrackItem(
    val id: String = "",
    val title: String = "",
    val description: String? = null,
    val tags: String? = null,
    val genre: String? = null,
    val mood: String? = null,
    val duration: Long = 0L,
    @SerialName("play_count") val playCount: Int = 0,
    @SerialName("created_at") val createdAt: String? = null,
    @SerialName("is_streamable") val isStreamable: Boolean = true,
    @SerialName("is_stream_gated") val isStreamGated: Boolean = false,
    val artwork: AudiusArtwork? = null,
    val user: AudiusUser? = null
)

@Serializable
data class AudiusArtwork(
    @SerialName("150x150") val small: String? = null,
    @SerialName("480x480") val medium: String? = null,
    @SerialName("1000x1000") val large: String? = null
)

@Serializable
data class AudiusUser(
    val name: String = "Independent Artist"
)

class AudiusApi(private val okHttpClient: OkHttpClient) {
    private val baseUrl = "https://api.audius.co/v1"
    private val appName = "CloudBeat"
    private val json = Json { ignoreUnknownKeys = true }

    private val tamilQueries = listOf(
        "tamil",
        "tamil lofi",
        "tamil song",
        "tamil rap",
        "tamil melody",
        "kollywood"
    )

    suspend fun fetchTrending(limit: Int = 25): List<TrackEntity> = withContext(Dispatchers.IO) {
        val url = "$baseUrl/tracks/trending?app_name=$appName&limit=${limit.coerceIn(1, 50)}"
        val req = Request.Builder().url(url).get().build()
        okHttpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@withContext emptyList()
            parseTrendingJson(resp.body?.string().orEmpty())
        }
    }

    suspend fun fetchTamilTracks(maxTotal: Int = 35): List<TrackEntity> = withContext(Dispatchers.IO) {
        val collected = LinkedHashMap<String, TrackEntity>()
        for (query in tamilQueries) {
            if (collected.size >= maxTotal) break
            runCatching {
                val encoded = URLEncoder.encode(query, StandardCharsets.UTF_8.toString())
                val url = "$baseUrl/tracks/search?query=$encoded&app_name=$appName&limit=15"
                val req = Request.Builder().url(url).get().build()
                okHttpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use
                    val parsed = parseTamilJson(resp.body?.string().orEmpty())
                    for (track in parsed) {
                        if (collected.size >= maxTotal) break
                        collected.putIfAbsent(track.id, track)
                    }
                }
            }
        }
        collected.values.toList()
    }

    suspend fun searchTracks(query: String, limit: Int = 25): List<Track> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return@withContext emptyList()
        val encoded = URLEncoder.encode(trimmed, StandardCharsets.UTF_8.toString())
        val url = "$baseUrl/tracks/search?query=$encoded&app_name=$appName&limit=${limit.coerceIn(1, 40)}"
        val req = Request.Builder().url(url).get().build()
        okHttpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@withContext emptyList()
            parseTrendingJson(resp.body?.string().orEmpty()).map { it.toDomain() }
        }
    }

    fun parseTrendingJson(rawJson: String): List<TrackEntity> {
        val parsed = runCatching { json.decodeFromString<AudiusTracksResponse>(rawJson) }
            .getOrNull() ?: return emptyList()

        return parsed.data
            .asSequence()
            .filter { item ->
                item.id.isNotBlank() &&
                    item.title.isNotBlank() &&
                    item.isStreamable &&
                    !item.isStreamGated &&
                    item.duration in 30L..900L
            }
            .map { item -> item.toTrackEntity(forceGenre = null, defaultAlbum = "Free Trending") }
            .toList()
    }

    fun parseTamilJson(rawJson: String): List<TrackEntity> {
        val parsed = runCatching { json.decodeFromString<AudiusTracksResponse>(rawJson) }
            .getOrNull() ?: return emptyList()

        return parsed.data
            .asSequence()
            .filter { item ->
                item.id.isNotBlank() &&
                    item.title.isNotBlank() &&
                    item.isStreamable &&
                    !item.isStreamGated &&
                    item.duration in 40L..900L &&
                    isTamilRelevant(item)
            }
            .map { item ->
                val subAlbum = item.genre?.trim()?.takeIf { it.isNotEmpty() } ?: "Tamil Collection"
                item.toTrackEntity(forceGenre = "Tamil", defaultAlbum = subAlbum)
            }
            .toList()
    }

    private fun isTamilRelevant(item: AudiusTrackItem): Boolean {
        val blob = listOfNotNull(
            item.title,
            item.description,
            item.tags,
            item.user?.name
        ).joinToString(" ").lowercase()
        return blob.contains("tamil") ||
            blob.contains("kollywood") ||
            blob.contains("தமிழ்")
    }

    private fun AudiusTrackItem.toTrackEntity(forceGenre: String?, defaultAlbum: String): TrackEntity {
        val artworkUrl = artwork?.medium ?: artwork?.small ?: artwork?.large
        val resolvedGenre = forceGenre ?: genre?.trim()?.takeIf { it.isNotEmpty() } ?: "Music"
        val resolvedAlbum = if (forceGenre != null) {
            defaultAlbum
        } else {
            mood?.trim()?.takeIf { it.isNotEmpty() } ?: defaultAlbum
        }
        return TrackEntity(
            id = "audius_$id",
            title = title.trim(),
            artist = user?.name?.trim()?.takeIf { it.isNotEmpty() } ?: "Independent Artist",
            album = resolvedAlbum,
            genre = resolvedGenre,
            durationMs = duration * 1000L,
            mimeType = "audio/mpeg",
            fileSizeBytes = 0L,
            streamUrl = "$baseUrl/tracks/$id/stream?app_name=$appName",
            coverUrl = artworkUrl,
            lyrics = "",
            isLiked = false,
            playCount = playCount,
            lastPlayedAt = null,
            createdAt = createdAt ?: "2026-01-01T00:00:00Z"
        )
    }

    private fun TrackEntity.toDomain() = Track(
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
}
