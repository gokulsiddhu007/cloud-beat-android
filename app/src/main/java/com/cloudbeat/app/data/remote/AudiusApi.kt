package com.cloudbeat.app.data.remote

import com.cloudbeat.app.data.local.TrackEntity
import com.cloudbeat.app.data.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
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
        "tamil love",
        "tamil remix",
        "tamil indie",
        "tamil cover",
        "tamil beat",
        "tamil chill",
        "tamil acoustic",
        "tamil bgm",
        "tamil hits",
        "kollywood",
        "ar rahman",
        "anirudh",
        "yuvan",
        "ilayaraja",
        "harris jayaraj",
        "gv prakash",
        "santhosh narayanan"
    )

    private val tamilKeywords = listOf(
        "tamil", "kollywood", "தமிழ்", "tamizh", "chennai", "madras", "kuthu",
        "rahman", "anirudh", "yuvan", "ilayaraja", "ilaiyaraaja",
        "harris jayaraj", "gv prakash", "santhosh narayanan", "imman", "vidyasagar",
        "unakk", "kaath", "mazha", "nenj", "kadhal", "enakk", "vaasal"
    )

    suspend fun fetchTrending(limit: Int = 25): List<TrackEntity> = withContext(Dispatchers.IO) {
        val url = "$baseUrl/tracks/trending?app_name=$appName&limit=${limit.coerceIn(1, 50)}"
        val req = Request.Builder().url(url).get().build()
        okHttpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@withContext emptyList()
            parseTrendingJson(resp.body?.string().orEmpty())
        }
    }

    suspend fun fetchTamilTracks(maxTotal: Int = 120): List<TrackEntity> = withContext(Dispatchers.IO) {
        val collected = LinkedHashMap<String, TrackEntity>()
        // Query in small parallel batches so 22 queries finish quickly without hammering Audius
        for (batch in tamilQueries.chunked(5)) {
            if (collected.size >= maxTotal) break
            val batchResults = coroutineScope {
                batch.map { query ->
                    async {
                        runCatching {
                            val encoded = URLEncoder.encode(query, StandardCharsets.UTF_8.toString())
                            val url = "$baseUrl/tracks/search?query=$encoded&app_name=$appName&limit=25"
                            val req = Request.Builder().url(url).get().build()
                            okHttpClient.newCall(req).execute().use { resp ->
                                if (!resp.isSuccessful) emptyList()
                                else parseTamilJson(resp.body?.string().orEmpty())
                            }
                        }.getOrDefault(emptyList())
                    }
                }.awaitAll()
            }
            for (list in batchResults) {
                for (track in list) {
                    if (collected.size >= maxTotal) break
                    collected.putIfAbsent(track.id, track)
                }
            }
        }
        collected.values.toList()
    }

    suspend fun searchTracks(query: String, limit: Int = 30): List<Track> = withContext(Dispatchers.IO) {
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
            .map { item -> item.toTrackEntity(forceGenre = null, defaultAlbum = "Listen Now") }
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
        return tamilKeywords.any { blob.contains(it) }
    }

    private fun AudiusTrackItem.toTrackEntity(forceGenre: String?, defaultAlbum: String): TrackEntity {
        val artworkUrl = artwork?.large ?: artwork?.medium ?: artwork?.small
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
