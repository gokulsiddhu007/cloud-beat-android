package com.cloudbeat.app

import com.cloudbeat.app.data.importing.PlaylistImporter
import com.cloudbeat.app.data.model.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaylistImporterTest {

    @Test
    fun parsesExportifyCsvWithQuotesBomAndMultiArtist() {
        val csv = """
            Track URI,Track Name,Artist Name(s),Album Name,Duration (ms)
            spotify:track:1,"Hello, World",Luna Vance;Kairo,After Hours,222000
            spotify:track:2,"Quote ""Song""",Tariq Noor,"Desert, Vol. 1",195000
        """.trimIndent()

        val results = PlaylistImporter.parseAuto("\uFEFF$csv", "road_trip.csv")
        assertEquals(1, results.size)
        val parsed = results.first()
        assertEquals("Exportify CSV", parsed.formatLabel)
        assertEquals("road trip", parsed.suggestedName)
        assertEquals(2, parsed.items.size)
        assertEquals("Hello, World", parsed.items[0].title)
        assertEquals("Luna Vance, Kairo", parsed.items[0].artist)
        assertEquals(222000L, parsed.items[0].durationMs)
        assertEquals("Quote \"Song\"", parsed.items[1].title)
    }

    @Test
    fun parsesSpotifyDataExportJsonWithMultiplePlaylists() {
        val json = """
            {
              "playlists": [
                {
                  "name": "Night Drive",
                  "items": [
                    { "track": { "trackName": "Midnight Drive", "artistName": "Luna Vance", "albumName": "After Hours" } }
                  ]
                },
                {
                  "name": "Gym Mix",
                  "items": [
                    { "track": { "trackName": "Pulse Runner", "artistName": "Kairo", "albumName": "Volt" } }
                  ]
                }
              ]
            }
        """.trimIndent()

        val results = PlaylistImporter.parseAuto(json, "Playlist1.json")
        assertEquals(2, results.size)
        assertEquals("Night Drive", results[0].suggestedName)
        assertEquals("Midnight Drive", results[0].items[0].title)
        assertEquals("Gym Mix", results[1].suggestedName)
    }

    @Test
    fun parsesPlainTextTracklistAndMatchesLocally() {
        val text = """
            1. Midnight Drive (feat. Kairo) - Luna Vance, Kairo
            2. Missing Song - Someone Else
        """.trimIndent()

        val parsed = PlaylistImporter.parseAuto(text, "my_list.txt").first()
        assertEquals(2, parsed.items.size)

        val localTracks = listOf(
            Track(
                id = "t1",
                title = "Midnight Drive",
                artist = "Luna Vance",
                album = "After Hours",
                genre = "Electronic",
                durationMs = 222000L,
                mimeType = "audio/mpeg",
                fileSizeBytes = 8_000_000L,
                streamUrl = "https://example.com/stream",
                coverUrl = null,
                lyrics = "",
                isLiked = false,
                playCount = 0,
                lastPlayedAt = null,
                createdAt = ""
            )
        )

        val preview = PlaylistImporter.matchItemsLocally(parsed.items, localTracks)
        assertEquals(1, preview.matchedTracks.size)
        assertEquals("t1", preview.matchedTracks.first().id)
        assertEquals(1, preview.missingItems.size)
        assertTrue(preview.missingItems.first().title == "Missing Song")
    }
}
