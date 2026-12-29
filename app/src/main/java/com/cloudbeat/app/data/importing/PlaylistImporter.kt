package com.cloudbeat.app.data.importing

import com.cloudbeat.app.data.model.Track
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.text.Normalizer

@Serializable
data class ImportedTrackItem(
    val title: String,
    val artist: String = "Unknown Artist",
    val album: String = "",
    val durationMs: Long = 0L
)

data class ParsedPlaylistImport(
    val suggestedName: String,
    val items: List<ImportedTrackItem>,
    val formatLabel: String
)

data class MatchPreview(
    val matchedTracks: List<Track>,
    val missingItems: List<ImportedTrackItem>
)

object PlaylistImporter {
    private val json = Json { ignoreUnknownKeys = true }

    private val PAREN_TAGS = Regex(
        """\((?:feat\.?|ft\.?|remaster(?:ed)?|radio edit|explicit|clean|deluxe|official|live|audio|lyric(?:s)?|version)[^)]*\)""",
        RegexOption.IGNORE_CASE
    )
    private val BRACKET_TAGS = Regex("""\[[^\]]*]""")
    private val FEAT_SUFFIX = Regex("""\b(?:feat|ft)\.?\s+.+$""", RegexOption.IGNORE_CASE)
    private val DASH_SUFFIX = Regex(
        """\s*-\s*(?:remaster(?:ed)?|radio edit|single version|bonus track|live|mono|stereo).*$""",
        RegexOption.IGNORE_CASE
    )
    private val DIACRITICS = Regex("""\p{InCombiningDiacriticalMarks}+""")
    private val NON_ALNUM = Regex("""[^a-z0-9]+""")
    private val NUMBER_PREFIX = Regex("""^\d{1,4}\s*[.)]\s+""")

    /**
     * Automatically detects Exportify CSV, Spotify official data export JSON (Playlist1.json),
     * or plain-text tracklists ("Title - Artist"). May return multiple playlists for Spotify JSON.
     */
    fun parseAuto(rawText: String, fileName: String? = null): List<ParsedPlaylistImport> {
        val cleaned = rawText.removePrefix("\uFEFF").trim()
        if (cleaned.isEmpty()) return emptyList()

        val lowerName = fileName?.lowercase().orEmpty()
        val fallbackName = fileName
            ?.substringBeforeLast('.')
            ?.replace('_', ' ')
            ?.replace('-', ' ')
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: "Imported Spotify Playlist"

        if (cleaned.startsWith("{") || cleaned.startsWith("[") || lowerName.endsWith(".json")) {
            val jsonResults = runCatching { parseSpotifyJson(cleaned, fallbackName) }.getOrDefault(emptyList())
            if (jsonResults.isNotEmpty()) return jsonResults
        }

        if (lowerName.endsWith(".csv") || looksLikeCsv(cleaned)) {
            val csvResult = parseExportifyCsv(cleaned, fallbackName)
            if (csvResult.items.isNotEmpty()) return listOf(csvResult)
        }

        val textResult = parsePlainText(cleaned, fallbackName)
        return if (textResult.items.isNotEmpty()) listOf(textResult) else emptyList()
    }

    private fun looksLikeCsv(text: String): Boolean {
        val firstLine = text.lineSequence().firstOrNull()?.lowercase().orEmpty()
        return firstLine.contains("track name") ||
            firstLine.contains("artist name") ||
            (firstLine.contains(",") && (firstLine.contains("title") || firstLine.contains("song")))
    }

    fun parseSpotifyJson(text: String, fallbackName: String): List<ParsedPlaylistImport> {
        val root = json.parseToJsonElement(text)
        val results = mutableListOf<ParsedPlaylistImport>()

        when (root) {
            is JsonObject -> {
                val playlistsArr = root["playlists"] as? JsonArray
                if (playlistsArr != null) {
                    for (plElement in playlistsArr) {
                        val plObj = plElement as? JsonObject ?: continue
                        val name = plObj["name"]?.jsonPrimitive?.contentOrNull?.trim()
                            ?.takeIf { it.isNotEmpty() } ?: fallbackName
                        val itemsArr = plObj["items"] as? JsonArray ?: continue
                        val items = parseJsonItems(itemsArr)
                        if (items.isNotEmpty()) {
                            results.add(
                                ParsedPlaylistImport(
                                    suggestedName = name,
                                    items = items,
                                    formatLabel = "Spotify JSON Export"
                                )
                            )
                        }
                    }
                } else {
                    val itemsArr = root["items"] as? JsonArray ?: root["tracks"] as? JsonArray
                    if (itemsArr != null) {
                        val name = root["name"]?.jsonPrimitive?.contentOrNull?.trim()
                            ?.takeIf { it.isNotEmpty() } ?: fallbackName
                        val items = parseJsonItems(itemsArr)
                        if (items.isNotEmpty()) {
                            results.add(
                                ParsedPlaylistImport(
                                    suggestedName = name,
                                    items = items,
                                    formatLabel = "Spotify JSON"
                                )
                            )
                        }
                    }
                }
            }
            is JsonArray -> {
                val items = parseJsonItems(root)
                if (items.isNotEmpty()) {
                    results.add(
                        ParsedPlaylistImport(
                            suggestedName = fallbackName,
                            items = items,
                            formatLabel = "Spotify JSON"
                        )
                    )
                }
            }
            else -> Unit
        }

        return results
    }

    private fun parseJsonItems(arr: JsonArray): List<ImportedTrackItem> {
        val out = mutableListOf<ImportedTrackItem>()
        for (el in arr) {
            val obj = el as? JsonObject ?: continue
            val trackObj = (obj["track"] as? JsonObject) ?: obj
            val title = (
                trackObj["trackName"]
                    ?: trackObj["name"]
                    ?: trackObj["title"]
                )?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            if (title.isEmpty()) continue

            val artist = (
                trackObj["artistName"]
                    ?: trackObj["artist"]
                )?.jsonPrimitive?.contentOrNull?.trim()
                ?.takeIf { it.isNotEmpty() }
                ?: run {
                    val artistsArr = trackObj["artists"] as? JsonArray
                    artistsArr?.mapNotNull { a ->
                        (a as? JsonObject)?.get("name")?.jsonPrimitive?.contentOrNull?.trim()
                    }?.filter { it.isNotEmpty() }?.joinToString(", ")
                }
                ?.takeIf { it.isNotEmpty() }
                ?: "Unknown Artist"

            val album = (
                trackObj["albumName"]
                    ?: (trackObj["album"] as? JsonObject)?.get("name")
                    ?: trackObj["album"]
                )?.jsonPrimitive?.contentOrNull?.trim().orEmpty()

            val durationMs = (
                trackObj["duration_ms"]
                    ?: trackObj["durationMs"]
                    ?: obj["duration_ms"]
                )?.jsonPrimitive?.contentOrNull?.toLongOrNull() ?: 0L

            out.add(
                ImportedTrackItem(
                    title = title,
                    artist = artist,
                    album = album,
                    durationMs = durationMs.coerceAtLeast(0L)
                )
            )
        }
        return out
    }

    fun parseExportifyCsv(text: String, fallbackName: String): ParsedPlaylistImport {
        val rows = parseCsvRows(text)
        if (rows.isEmpty()) {
            return ParsedPlaylistImport(fallbackName, emptyList(), "CSV")
        }
        val header = rows.first().map { it.trim().lowercase() }

        val titleIdx = findColumn(header, listOf("track name", "title", "song", "name"))
        val artistIdx = findColumn(header, listOf("artist name(s)", "artist names", "artist name", "artist", "artists"))
        val albumIdx = findColumn(header, listOf("album name", "album"))
        val durationIdx = findColumn(header, listOf("duration (ms)", "track duration (ms)", "duration_ms", "duration"))

        if (titleIdx < 0) {
            return ParsedPlaylistImport(fallbackName, emptyList(), "CSV")
        }

        val items = mutableListOf<ImportedTrackItem>()
        for (row in rows.drop(1)) {
            val rawTitle = row.getOrNull(titleIdx)?.trim().orEmpty()
            if (rawTitle.isEmpty()) continue
            val rawArtist = row.getOrNull(artistIdx)?.trim().orEmpty()
                .replace(";", ", ")
                .ifBlank { "Unknown Artist" }
            val rawAlbum = row.getOrNull(albumIdx)?.trim().orEmpty()
            val rawDuration = row.getOrNull(durationIdx)?.trim()?.toLongOrNull() ?: 0L

            items.add(
                ImportedTrackItem(
                    title = rawTitle,
                    artist = rawArtist,
                    album = rawAlbum,
                    durationMs = rawDuration.coerceAtLeast(0L)
                )
            )
        }

        return ParsedPlaylistImport(
            suggestedName = fallbackName,
            items = items,
            formatLabel = "Exportify CSV"
        )
    }

    private fun findColumn(header: List<String>, candidates: List<String>): Int {
        for (candidate in candidates) {
            val exact = header.indexOfFirst { it == candidate }
            if (exact >= 0) return exact
        }
        for (candidate in candidates) {
            val partial = header.indexOfFirst { it.contains(candidate) }
            if (partial >= 0) return partial
        }
        return -1
    }

    private fun parseCsvRows(text: String): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        val currentRow = mutableListOf<String>()
        val field = StringBuilder()
        var inQuotes = false
        var i = 0

        while (i < text.length) {
            val ch = text[i]
            when {
                ch == '"' -> {
                    if (inQuotes && i + 1 < text.length && text[i + 1] == '"') {
                        field.append('"')
                        i++
                    } else {
                        inQuotes = !inQuotes
                    }
                }
                ch == ',' && !inQuotes -> {
                    currentRow.add(field.toString())
                    field.setLength(0)
                }
                (ch == '\n' || ch == '\r') && !inQuotes -> {
                    if (ch == '\r' && i + 1 < text.length && text[i + 1] == '\n') {
                        i++
                    }
                    currentRow.add(field.toString())
                    field.setLength(0)
                    if (currentRow.any { it.isNotBlank() }) {
                        rows.add(currentRow.toList())
                    }
                    currentRow.clear()
                }
                else -> field.append(ch)
            }
            i++
        }

        if (field.isNotEmpty() || currentRow.isNotEmpty()) {
            currentRow.add(field.toString())
            if (currentRow.any { it.isNotBlank() }) {
                rows.add(currentRow.toList())
            }
        }
        return rows
    }

    fun parsePlainText(text: String, fallbackName: String): ParsedPlaylistImport {
        val items = mutableListOf<ImportedTrackItem>()
        for (rawLine in text.lineSequence()) {
            val cleaned = rawLine.trim().replace(NUMBER_PREFIX, "").trim()
            if (cleaned.isEmpty() || cleaned.startsWith("#")) continue

            val separator = listOf(" — ", " – ", " - ", " | ").firstOrNull { cleaned.contains(it) }
            if (separator != null) {
                val parts = cleaned.split(separator, limit = 2)
                val title = parts[0].trim()
                val artist = parts.getOrNull(1)?.trim().orEmpty().ifBlank { "Unknown Artist" }
                if (title.isNotEmpty()) {
                    items.add(ImportedTrackItem(title = title, artist = artist))
                }
            } else {
                items.add(ImportedTrackItem(title = cleaned, artist = "Unknown Artist"))
            }
        }
        return ParsedPlaylistImport(
            suggestedName = fallbackName,
            items = items,
            formatLabel = "Tracklist Text"
        )
    }

    fun normalizeForMatch(value: String): String {
        val nfd = Normalizer.normalize(value, Normalizer.Form.NFD)
        return DIACRITICS.replace(nfd, "")
            .lowercase()
            .let { PAREN_TAGS.replace(it, " ") }
            .let { BRACKET_TAGS.replace(it, " ") }
            .let { FEAT_SUFFIX.replace(it, " ") }
            .let { DASH_SUFFIX.replace(it, " ") }
            .let { NON_ALNUM.replace(it, " ") }
            .trim()
    }

    private fun primaryArtist(artist: String): String {
        val first = artist.split(',', ';', '&', '/').firstOrNull() ?: artist
        return normalizeForMatch(first)
    }

    fun matchItemsLocally(items: List<ImportedTrackItem>, tracks: List<Track>): MatchPreview {
        val matched = mutableListOf<Track>()
        val matchedIds = mutableSetOf<String>()
        val missing = mutableListOf<ImportedTrackItem>()

        for (item in items) {
            val match = findMatch(item, tracks)
            if (match != null) {
                if (matchedIds.add(match.id)) matched.add(match)
            } else {
                missing.add(item)
            }
        }
        return MatchPreview(matchedTracks = matched, missingItems = missing)
    }

    private fun findMatch(item: ImportedTrackItem, tracks: List<Track>): Track? {
        val targetTitle = normalizeForMatch(item.title)
        if (targetTitle.isEmpty()) return null

        val targetArtist = normalizeForMatch(item.artist)
        val targetPrimary = primaryArtist(item.artist)

        if (targetArtist.isNotEmpty()) {
            tracks.firstOrNull {
                normalizeForMatch(it.title) == targetTitle &&
                    normalizeForMatch(it.artist) == targetArtist
            }?.let { return it }
        }

        if (targetPrimary.isNotEmpty() && targetPrimary != "unknown artist") {
            tracks.firstOrNull {
                if (normalizeForMatch(it.title) != targetTitle) return@firstOrNull false
                val trackArtist = normalizeForMatch(it.artist)
                trackArtist.contains(targetPrimary) || targetArtist.contains(trackArtist)
            }?.let { return it }
        }

        val titleMatches = tracks.filter { normalizeForMatch(it.title) == targetTitle }
        if (titleMatches.size == 1 && (targetArtist.isEmpty() || targetArtist == "unknown artist")) {
            return titleMatches.first()
        }
        return null
    }
}
