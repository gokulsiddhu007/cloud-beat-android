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

    suspend fun fetchTrending(limit: Int = 30): List<TrackEntity> = withContext(Dispatchers.IO) {
        val url = "$baseUrl/tracks/trending?app_name=$appName&limit=${limit.coerceIn(1, 50)}"
        val req = Request.Builder().url(url).get().build()
        okHttpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@withContext emptyList()
            val body = resp.body?.string().orEmpty()
            parseTrendingJson(body)
        }
    }

    suspend fun searchTracks(query: String, limit: Int = 25): List<Track> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return@withContext emptyList()
        val encoded = URLEncoder.encode(trimmed, StandardCharsets.UTF_8.toString())
        val url = "$baseUrl/tracks/search?query=$encoded&app_name=$appName&limit=${limit.coerceIn(1, 40)}"
        val req = Request.Builder().url(url).get().build()
        okHttpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@withContext emptyList()
            val body = resp.body?.string().orEmpty()
            parseTrendingJson(body).map { it.toDomain() }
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
            .map { item ->
                val artworkUrl = item.artwork?.medium
                    ?: item.artwork?.small
                    ?: item.artwork?.large
                TrackEntity(
                    id = "audius_${item.id}",
                    title = item.title.trim(),
                    artist = item.user?.name?.trim()?.takeIf { it.isNotEmpty() } ?: "Independent Artist",
                    album = item.mood?.trim()?.takeIf { it.isNotEmpty() } ?: "Free Trending",
                    genre = item.genre?.trim()?.takeIf { it.isNotEmpty() } ?: "Music",
                    durationMs = item.duration * 1000L,
                    mimeType = "audio/mpeg",
                    fileSizeBytes = 0L,
                    streamUrl = "$baseUrl/tracks/${item.id}/stream?app_name=$appName",
                    coverUrl = artworkUrl,
                    lyrics = "",
                    isLiked = false,
                    playCount = item.playCount,
                    lastPlayedAt = null,
                    createdAt = item.createdAt ?: "2026-01-01T00:00:00Z"
                )
            }
            .toList()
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
