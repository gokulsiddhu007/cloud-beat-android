package com.cloudbeat.app.data.model

import kotlinx.serialization.Serializable

data class Track(
    val id: String,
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
    val createdAt: String,
    val localAudioPath: String? = null,
    val localCoverPath: String? = null
) {
    val isDownloaded: Boolean get() = !localAudioPath.isNullOrBlank()
    val effectiveArtwork: String? get() = localCoverPath?.let { "file://$it" } ?: coverUrl
}

data class MissingTrack(
    val id: String,
    val playlistId: String,
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    val source: String,
    val addedAt: String
)

data class Playlist(
    val id: String,
    val name: String,
    val description: String,
    val trackIds: List<String>,
    val missingTracks: List<MissingTrack> = emptyList(),
    val coverUrl: String?,
    val createdAt: String,
    val updatedAt: String
) {
    val trackCount: Int get() = trackIds.size
}

enum class AppThemeMode(val label: String) {
    DARK("Dark"),
    AMOLED("AMOLED"),
    LIGHT("Light")
}

enum class AccentPreset(val label: String, val colorHex: Long) {
    CRIMSON("Apple Red", 0xFFFA2D48L),
    OCEAN("Blue", 0xFF0A84FFL),
    VIOLET("Purple", 0xFFBF5AF2L),
    CORAL("Pink", 0xFFFF375FL),
    AMBER("Amber", 0xFFFF9F0AL),
    EMERALD("Green", 0xFF30D158L),
    TEAL("Teal", 0xFF20C997L)
}

data class AppSettings(
    val serverUrl: String = "",
    val apiKey: String = "",
    val offlineOnly: Boolean = false,
    val autoCache: Boolean = true,
    val themeMode: AppThemeMode = AppThemeMode.DARK,
    val accentPreset: AccentPreset = AccentPreset.CRIMSON
) {
    val isConfigured: Boolean get() = serverUrl.isNotBlank()
}

enum class RepeatModeOption {
    OFF, ALL, ONE
}

enum class SleepTimerOption(val label: String, val minutes: Int?) {
    OFF("Off", null),
    FIVE("5 min", 5),
    FIFTEEN("15 min", 15),
    THIRTY("30 min", 30),
    FORTY_FIVE("45 min", 45),
    SIXTY("60 min", 60),
    END_OF_TRACK("End of track", -1)
}

data class DownloadProgress(
    val trackId: String,
    val fraction: Float,
    val isActive: Boolean
)

data class LyricsLine(
    val timestampMs: Long?,
    val text: String
)

data class ParsedLyrics(
    val isSynced: Boolean,
    val lines: List<LyricsLine>
)

@Serializable
data class TrackDto(
    val id: String,
    val title: String,
    val artist: String = "Unknown Artist",
    val album: String = "Single",
    val genre: String = "Other",
    val durationMs: Long = 0L,
    val mimeType: String = "audio/mpeg",
    val fileSizeBytes: Long = 0L,
    val streamUrl: String,
    val coverUrl: String? = null,
    val lyrics: String = "",
    val isLiked: Boolean = false,
    val playCount: Int = 0,
    val lastPlayedAt: String? = null,
    val createdAt: String = ""
)

@Serializable
data class MissingTrackDto(
    val id: String,
    val playlistId: String,
    val title: String,
    val artist: String = "Unknown Artist",
    val album: String = "",
    val durationMs: Long = 0L,
    val source: String = "spotify-import",
    val addedAt: String = ""
)

@Serializable
data class PlaylistDto(
    val id: String,
    val name: String,
    val description: String = "",
    val trackIds: List<String> = emptyList(),
    val trackCount: Int = 0,
    val missingTracks: List<MissingTrackDto> = emptyList(),
    val coverUrl: String? = null,
    val createdAt: String = "",
    val updatedAt: String = ""
)

@Serializable
data class TracksResponse(val ok: Boolean = true, val tracks: List<TrackDto> = emptyList())

@Serializable
data class TrackResponse(val ok: Boolean = true, val track: TrackDto)

@Serializable
data class PlaylistsResponse(val ok: Boolean = true, val playlists: List<PlaylistDto> = emptyList())

@Serializable
data class PlaylistResponse(val ok: Boolean = true, val playlist: PlaylistDto)

@Serializable
data class ImportPlaylistItemPayload(
    val title: String,
    val artist: String = "Unknown Artist",
    val album: String = "",
    val durationMs: Long = 0L
)

@Serializable
data class ImportPlaylistPayload(
    val name: String,
    val description: String = "",
    val source: String = "spotify-import",
    val items: List<ImportPlaylistItemPayload>
)

@Serializable
data class ImportPlaylistResponse(
    val ok: Boolean = true,
    val playlist: PlaylistDto,
    val matchedCount: Int = 0,
    val missingCount: Int = 0
)

@Serializable
data class HealthResponse(
    val ok: Boolean = false,
    val service: String = "",
    val version: String = "",
    val trackCount: Int? = null,
    val playlistCount: Int? = null,
    val authRequired: Boolean? = null,
    val publicRead: Boolean? = null
)

@Serializable
data class ErrorResponse(val ok: Boolean = false, val error: String = "Request failed")

@Serializable
data class UpdateTrackPayload(
    val title: String? = null,
    val artist: String? = null,
    val album: String? = null,
    val genre: String? = null,
    val lyrics: String? = null,
    val isLiked: Boolean? = null
)

@Serializable
data class CreatePlaylistPayload(
    val name: String,
    val description: String = ""
)

@Serializable
data class AddPlaylistTrackPayload(val trackId: String)

object LrcParser {
    private val TIMESTAMP_REGEX = Regex("""\[(\d{1,2}):(\d{2})(?:[.:](\d{1,3}))?]""")

    fun parse(raw: String): ParsedLyrics {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) {
            return ParsedLyrics(isSynced = false, lines = emptyList())
        }

        val syncedLines = mutableListOf<LyricsLine>()
        var foundTimestamp = false

        for (line in trimmed.lineSequence()) {
            val matches = TIMESTAMP_REGEX.findAll(line).toList()
            if (matches.isEmpty()) continue
            foundTimestamp = true
            val text = line.replace(TIMESTAMP_REGEX, "").trim()
            if (text.isEmpty()) continue
            for (match in matches) {
                val minutes = match.groupValues[1].toLongOrNull() ?: 0L
                val seconds = match.groupValues[2].toLongOrNull() ?: 0L
                val fracRaw = match.groupValues[3]
                val millis = when (fracRaw.length) {
                    0 -> 0L
                    1 -> (fracRaw.toLongOrNull() ?: 0L) * 100L
                    2 -> (fracRaw.toLongOrNull() ?: 0L) * 10L
                    else -> fracRaw.take(3).toLongOrNull() ?: 0L
                }
                val totalMs = minutes * 60_000L + seconds * 1_000L + millis
                syncedLines.add(LyricsLine(timestampMs = totalMs, text = text))
            }
        }

        return if (foundTimestamp && syncedLines.isNotEmpty()) {
            ParsedLyrics(
                isSynced = true,
                lines = syncedLines.sortedBy { it.timestampMs ?: 0L }
            )
        } else {
            val plain = trimmed.lines()
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .map { LyricsLine(timestampMs = null, text = it) }
            ParsedLyrics(isSynced = false, lines = plain)
        }
    }

    fun activeLineIndex(lines: List<LyricsLine>, positionMs: Long): Int {
        var active = -1
        for (i in lines.indices) {
            val ts = lines[i].timestampMs ?: continue
            if (ts <= positionMs + 150L) {
                active = i
            } else {
                break
            }
        }
        return active
    }
}

object FormatUtils {
    fun formatDuration(durationMs: Long): String {
        val totalSeconds = (durationMs.coerceAtLeast(0L) / 1000L)
        val minutes = totalSeconds / 60L
        val seconds = totalSeconds % 60L
        return if (minutes >= 60L) {
            val hours = minutes / 60L
            val remMinutes = minutes % 60L
            String.format("%d:%02d:%02d", hours, remMinutes, seconds)
        } else {
            String.format("%d:%02d", minutes, seconds)
        }
    }

    fun formatBytes(bytes: Long): String {
        val safe = bytes.coerceAtLeast(0L)
        return when {
            safe < 1024L -> "$safe B"
            safe < 1024L * 1024L -> String.format("%.1f KB", safe / 1024.0)
            safe < 1024L * 1024L * 1024L -> String.format("%.1f MB", safe / (1024.0 * 1024.0))
            else -> String.format("%.2f GB", safe / (1024.0 * 1024.0 * 1024.0))
        }
    }

    fun normalizeServerUrl(raw: String): String {
        val trimmed = raw.trim().trimEnd('/')
        if (trimmed.isEmpty()) return ""
        val withScheme = if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
            trimmed
        } else {
            "https://$trimmed"
        }
        return withScheme.trimEnd('/')
    }
}
