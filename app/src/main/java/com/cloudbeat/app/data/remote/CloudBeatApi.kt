package com.cloudbeat.app.data.remote

import android.content.ContentResolver
import android.net.Uri
import com.cloudbeat.app.data.model.AddPlaylistTrackPayload
import com.cloudbeat.app.data.model.AppSettings
import com.cloudbeat.app.data.model.CreatePlaylistPayload
import com.cloudbeat.app.data.model.ErrorResponse
import com.cloudbeat.app.data.model.FormatUtils
import com.cloudbeat.app.data.model.HealthResponse
import com.cloudbeat.app.data.model.ImportPlaylistItemPayload
import com.cloudbeat.app.data.model.ImportPlaylistPayload
import com.cloudbeat.app.data.model.ImportPlaylistResponse
import com.cloudbeat.app.data.model.PlaylistDto
import com.cloudbeat.app.data.model.PlaylistResponse
import com.cloudbeat.app.data.model.PlaylistsResponse
import com.cloudbeat.app.data.model.TrackDto
import com.cloudbeat.app.data.model.TrackResponse
import com.cloudbeat.app.data.model.TracksResponse
import com.cloudbeat.app.data.model.UpdateTrackPayload
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.MediaType
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okio.BufferedSink
import okio.source
import java.io.IOException
import java.util.concurrent.TimeUnit

class CloudBeatApiException(message: String, val statusCode: Int = 0) : IOException(message)

class CloudBeatApi(
    val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(180, TimeUnit.SECONDS)
        .build()
) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = false
        explicitNulls = false
    }

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private fun baseUrl(settings: AppSettings): String {
        val normalized = FormatUtils.normalizeServerUrl(settings.serverUrl)
        if (normalized.isEmpty()) {
            throw CloudBeatApiException("Cloudflare Worker URL is not configured.")
        }
        return normalized
    }

    private fun Request.Builder.withAuth(settings: AppSettings): Request.Builder {
        val key = settings.apiKey.trim()
        if (key.isNotEmpty()) {
            header("Authorization", "Bearer $key")
        }
        return this
    }

    private fun extractError(bodyText: String, code: Int): String {
        return runCatching {
            json.decodeFromString<ErrorResponse>(bodyText).error
        }.getOrElse {
            if (bodyText.isNotBlank() && bodyText.length < 240) bodyText else "HTTP $code"
        }
    }

    private suspend fun executeString(request: Request): String = withContext(Dispatchers.IO) {
        okHttpClient.newCall(request).execute().use { response ->
            val bodyText = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw CloudBeatApiException(
                    extractError(bodyText, response.code),
                    response.code
                )
            }
            bodyText
        }
    }

    suspend fun testConnection(settings: AppSettings): HealthResponse {
        val base = baseUrl(settings)
        val endpoint = if (settings.apiKey.isNotBlank()) "$base/api/health" else "$base/health"
        val req = Request.Builder().url(endpoint).get().withAuth(settings).build()
        val body = executeString(req)
        return json.decodeFromString(body)
    }

    suspend fun listTracks(settings: AppSettings): List<TrackDto> {
        val req = Request.Builder()
            .url("${baseUrl(settings)}/api/tracks?limit=500")
            .get()
            .withAuth(settings)
            .build()
        val body = executeString(req)
        return json.decodeFromString<TracksResponse>(body).tracks
    }

    suspend fun listPlaylists(settings: AppSettings): List<PlaylistDto> {
        val req = Request.Builder()
            .url("${baseUrl(settings)}/api/playlists")
            .get()
            .withAuth(settings)
            .build()
        val body = executeString(req)
        return json.decodeFromString<PlaylistsResponse>(body).playlists
    }

    suspend fun updateTrack(
        settings: AppSettings,
        trackId: String,
        payload: UpdateTrackPayload
    ): TrackDto {
        val body = json.encodeToString(payload).toRequestBody(jsonMediaType)
        val req = Request.Builder()
            .url("${baseUrl(settings)}/api/tracks/$trackId")
            .patch(body)
            .withAuth(settings)
            .build()
        return json.decodeFromString<TrackResponse>(executeString(req)).track
    }

    suspend fun deleteTrack(settings: AppSettings, trackId: String) {
        val req = Request.Builder()
            .url("${baseUrl(settings)}/api/tracks/$trackId")
            .delete()
            .withAuth(settings)
            .build()
        executeString(req)
    }

    suspend fun recordPlay(settings: AppSettings, trackId: String) {
        val req = Request.Builder()
            .url("${baseUrl(settings)}/api/tracks/$trackId/play")
            .post("{}".toRequestBody(jsonMediaType))
            .withAuth(settings)
            .build()
        executeString(req)
    }

    suspend fun createPlaylist(
        settings: AppSettings,
        name: String,
        description: String
    ): PlaylistDto {
        val body = json.encodeToString(CreatePlaylistPayload(name, description))
            .toRequestBody(jsonMediaType)
        val req = Request.Builder()
            .url("${baseUrl(settings)}/api/playlists")
            .post(body)
            .withAuth(settings)
            .build()
        return json.decodeFromString<PlaylistResponse>(executeString(req)).playlist
    }

    suspend fun renamePlaylist(
        settings: AppSettings,
        playlistId: String,
        name: String,
        description: String
    ) {
        val body = json.encodeToString(CreatePlaylistPayload(name, description))
            .toRequestBody(jsonMediaType)
        val req = Request.Builder()
            .url("${baseUrl(settings)}/api/playlists/$playlistId")
            .patch(body)
            .withAuth(settings)
            .build()
        executeString(req)
    }

    suspend fun deletePlaylist(settings: AppSettings, playlistId: String) {
        val req = Request.Builder()
            .url("${baseUrl(settings)}/api/playlists/$playlistId")
            .delete()
            .withAuth(settings)
            .build()
        executeString(req)
    }

    suspend fun addTrackToPlaylist(
        settings: AppSettings,
        playlistId: String,
        trackId: String
    ) {
        val body = json.encodeToString(AddPlaylistTrackPayload(trackId))
            .toRequestBody(jsonMediaType)
        val req = Request.Builder()
            .url("${baseUrl(settings)}/api/playlists/$playlistId/tracks")
            .post(body)
            .withAuth(settings)
            .build()
        executeString(req)
    }

    suspend fun removeTrackFromPlaylist(
        settings: AppSettings,
        playlistId: String,
        trackId: String
    ) {
        val req = Request.Builder()
            .url("${baseUrl(settings)}/api/playlists/$playlistId/tracks/$trackId")
            .delete()
            .withAuth(settings)
            .build()
        executeString(req)
    }

    suspend fun importPlaylist(
        settings: AppSettings,
        name: String,
        description: String,
        source: String,
        items: List<ImportPlaylistItemPayload>
    ): ImportPlaylistResponse {
        val payload = ImportPlaylistPayload(
            name = name,
            description = description,
            source = source,
            items = items
        )
        val body = json.encodeToString(payload).toRequestBody(jsonMediaType)
        val req = Request.Builder()
            .url("${baseUrl(settings)}/api/playlists/import")
            .post(body)
            .withAuth(settings)
            .build()
        return json.decodeFromString(executeString(req))
    }

    suspend fun removeMissingTrack(
        settings: AppSettings,
        playlistId: String,
        missingId: String
    ) {
        val req = Request.Builder()
            .url("${baseUrl(settings)}/api/playlists/$playlistId/missing/$missingId")
            .delete()
            .withAuth(settings)
            .build()
        executeString(req)
    }

    suspend fun uploadTrack(
        settings: AppSettings,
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
    ): TrackDto = withContext(Dispatchers.IO) {
        val audioMediaType = audioMimeType.toMediaTypeOrNull() ?: "audio/mpeg".toMediaType()
        val audioRequestBody = ContentUriRequestBody(
            resolver = resolver,
            uri = audioUri,
            contentType = audioMediaType,
            knownLength = audioSizeBytes,
            onProgress = onProgress
        )

        val multipartBuilder = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("title", title)
            .addFormDataPart("artist", artist)
            .addFormDataPart("album", album)
            .addFormDataPart("genre", genre)
            .addFormDataPart("durationMs", durationMs.toString())
            .addFormDataPart("lyrics", lyrics)
            .addFormDataPart("audio", audioFileName, audioRequestBody)

        if (coverUri != null && coverFileName != null) {
            val imgType = (coverMimeType ?: "image/jpeg").toMediaTypeOrNull() ?: "image/jpeg".toMediaType()
            val imgBody = ContentUriRequestBody(
                resolver = resolver,
                uri = coverUri,
                contentType = imgType,
                knownLength = -1L,
                onProgress = null
            )
            multipartBuilder.addFormDataPart("cover", coverFileName, imgBody)
        }

        val req = Request.Builder()
            .url("${baseUrl(settings)}/api/tracks")
            .post(multipartBuilder.build())
            .withAuth(settings)
            .build()

        val body = executeString(req)
        onProgress(1f)
        json.decodeFromString<TrackResponse>(body).track
    }

    private class ContentUriRequestBody(
        private val resolver: ContentResolver,
        private val uri: Uri,
        private val contentType: MediaType,
        private val knownLength: Long,
        private val onProgress: ((Float) -> Unit)?
    ) : RequestBody() {
        override fun contentType(): MediaType = contentType
        override fun contentLength(): Long = if (knownLength > 0L) knownLength else -1L

        override fun writeTo(sink: BufferedSink) {
            val stream = resolver.openInputStream(uri)
                ?: throw CloudBeatApiException("Unable to read selected file.")
            stream.source().use { source ->
                var totalBytes = 0L
                val bufferSize = 32L * 1024L
                while (true) {
                    val read = source.read(sink.buffer, bufferSize)
                    if (read == -1L) break
                    totalBytes += read
                    sink.flush()
                    if (onProgress != null && knownLength > 0L) {
                        val frac = (totalBytes.toFloat() / knownLength.toFloat()).coerceIn(0f, 0.98f)
                        onProgress(frac)
                    }
                }
            }
        }
    }
}
