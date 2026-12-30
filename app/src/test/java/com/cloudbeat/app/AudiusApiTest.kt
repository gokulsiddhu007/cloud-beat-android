package com.cloudbeat.app

import com.cloudbeat.app.data.catalog.PreloadedCatalog
import com.cloudbeat.app.data.remote.AudiusApi
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AudiusApiTest {

    @Test
    fun parsesOnlyStreamableNonGatedStandardLengthTracks() {
        val raw = """
            {
              "data": [
                {
                  "id": "abc123",
                  "title": "Golden Skin",
                  "genre": "Electronic",
                  "mood": "Energizing",
                  "duration": 199,
                  "play_count": 42,
                  "is_streamable": true,
                  "is_stream_gated": false,
                  "artwork": { "480x480": "https://cdn.example.com/art480.jpg" },
                  "user": { "name": "Alexander Gorbunoff" }
                },
                {
                  "id": "gated1",
                  "title": "Locked Song",
                  "duration": 200,
                  "is_streamable": true,
                  "is_stream_gated": true
                },
                {
                  "id": "mix1",
                  "title": "Long DJ Mix",
                  "duration": 3600,
                  "is_streamable": true,
                  "is_stream_gated": false
                },
                {
                  "id": "short1",
                  "title": "Tiny Clip",
                  "duration": 12,
                  "is_streamable": true,
                  "is_stream_gated": false
                }
              ]
            }
        """.trimIndent()

        val api = AudiusApi(OkHttpClient())
        val tracks = api.parseTrendingJson(raw)
        assertEquals(1, tracks.size)
        val first = tracks.first()
        assertEquals("audius_abc123", first.id)
        assertEquals("Golden Skin", first.title)
        assertEquals("Alexander Gorbunoff", first.artist)
        assertEquals(199_000L, first.durationMs)
        assertEquals("https://cdn.example.com/art480.jpg", first.coverUrl)
        assertEquals("https://api.audius.co/v1/tracks/abc123/stream?app_name=CloudBeat", first.streamUrl)
        assertTrue(PreloadedCatalog.isPreloadedTrack(first.id))
        assertTrue(PreloadedCatalog.isPreloadedTrack("starter_soundhelix_1"))
        assertFalse(PreloadedCatalog.isPreloadedTrack("550e8400-e29b-41d4-a716-446655440000"))
    }

    @Test
    fun starterCatalogHasSixTracksAndTwoPlaylists() {
        assertEquals(6, PreloadedCatalog.starterTracks.size)
        assertEquals(2, PreloadedCatalog.starterPlaylists.size)
        assertTrue(PreloadedCatalog.starterTracks.all { it.streamUrl.startsWith("https://") })
    }

    @Test
    fun filtersStrictlyToTamilTracks() {
        val raw = """
            {
              "data": [
                {
                  "id": "tam1",
                  "title": "Unakku Thaan - Tamil Lofi",
                  "genre": "Lo-Fi",
                  "duration": 253,
                  "is_streamable": true,
                  "is_stream_gated": false,
                  "user": { "name": "Niyas Kandengil" }
                },
                {
                  "id": "tam2",
                  "title": "ஒரு சொட்டு",
                  "description": "Independent தமிழ் song",
                  "genre": "Indie",
                  "duration": 88,
                  "is_streamable": true,
                  "is_stream_gated": false,
                  "user": { "name": "EZZYLAND" }
                },
                {
                  "id": "fp1",
                  "title": "Tami Aulia - Denting",
                  "genre": "Pop",
                  "duration": 243,
                  "is_streamable": true,
                  "is_stream_gated": false,
                  "user": { "name": "Indonesian Cover" }
                },
                {
                  "id": "fp2",
                  "title": "Fairy Tail Type Beat",
                  "genre": "Trap",
                  "duration": 222,
                  "is_streamable": true,
                  "is_stream_gated": false,
                  "user": { "name": "Anime Beats" }
                }
              ]
            }
        """.trimIndent()

        val api = AudiusApi(OkHttpClient())
        val tracks = api.parseTamilJson(raw)
        assertEquals(2, tracks.size)
        assertTrue(tracks.all { it.genre == "Tamil" })
        assertEquals("audius_tam1", tracks[0].id)
        assertEquals("audius_tam2", tracks[1].id)
    }
}
