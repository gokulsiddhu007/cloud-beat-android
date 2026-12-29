package com.cloudbeat.app.data.download

import android.content.Context
import com.cloudbeat.app.data.local.DownloadDao
import com.cloudbeat.app.data.local.DownloadEntity
import com.cloudbeat.app.data.model.AppSettings
import com.cloudbeat.app.data.model.DownloadProgress
import com.cloudbeat.app.data.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

class OfflineDownloadManager(
    context: Context,
    private val okHttpClient: OkHttpClient,
    private val downloadDao: DownloadDao
) {
    private val offlineDir = File(context.filesDir, "offline").apply { mkdirs() }
    private val coversDir = File(offlineDir, "covers").apply { mkdirs() }

    private val _progress = MutableStateFlow<Map<String, DownloadProgress>>(emptyMap())
    val progress: StateFlow<Map<String, DownloadProgress>> = _progress.asStateFlow()

    suspend fun downloadTrack(track: Track, settings: AppSettings): Result<DownloadEntity> =
        withContext(Dispatchers.IO) {
            if (_progress.value[track.id]?.isActive == true) {
                return@withContext Result.failure(IllegalStateException("Already downloading"))
            }

            _progress.update {
                it + (track.id to DownloadProgress(track.id, 0f, isActive = true))
            }

            val ext = extensionForMime(track.mimeType)
            val tempAudio = File(offlineDir, "${track.id}.$ext.part")
            val finalAudio = File(offlineDir, "${track.id}.$ext")
            var localCoverPath: String? = null

            try {
                val requestBuilder = Request.Builder().url(track.streamUrl).get()
                if (settings.apiKey.isNotBlank()) {
                    requestBuilder.header("Authorization", "Bearer ${settings.apiKey.trim()}")
                }

                okHttpClient.newCall(requestBuilder.build()).execute().use { response ->
                    if (!response.isSuccessful) {
                        throw IOException("Download failed with HTTP ${response.code}")
                    }
                    val body = response.body ?: throw IOException("Empty audio response")
                    val totalBytes = body.contentLength().takeIf { it > 0 } ?: track.fileSizeBytes
                    body.byteStream().use { input ->
                        FileOutputStream(tempAudio).use { output ->
                            val buffer = ByteArray(32 * 1024)
                            var copied = 0L
                            var lastReported = 0L
                            while (true) {
                                val read = input.read(buffer)
                                if (read == -1) break
                                output.write(buffer, 0, read)
                                copied += read
                                if (totalBytes > 0 && copied - lastReported >= 64 * 1024) {
                                    lastReported = copied
                                    val frac = (copied.toFloat() / totalBytes.toFloat()).coerceIn(0f, 0.96f)
                                    _progress.update {
                                        it + (track.id to DownloadProgress(track.id, frac, isActive = true))
                                    }
                                }
                            }
                        }
                    }
                }

                if (finalAudio.exists()) finalAudio.delete()
                if (!tempAudio.renameTo(finalAudio)) {
                    tempAudio.copyTo(finalAudio, overwrite = true)
                    tempAudio.delete()
                }

                // Best-effort offline artwork download
                if (!track.coverUrl.isNullOrBlank()) {
                    runCatching {
                        val coverReq = Request.Builder().url(track.coverUrl).get().apply {
                            if (settings.apiKey.isNotBlank()) {
                                header("Authorization", "Bearer ${settings.apiKey.trim()}")
                            }
                        }.build()
                        okHttpClient.newCall(coverReq).execute().use { resp ->
                            if (resp.isSuccessful) {
                                val coverFile = File(coversDir, "${track.id}.img")
                                resp.body?.byteStream()?.use { input ->
                                    FileOutputStream(coverFile).use { output -> input.copyTo(output) }
                                }
                                if (coverFile.length() > 0) {
                                    localCoverPath = coverFile.absolutePath
                                }
                            }
                        }
                    }
                }

                val entity = DownloadEntity(
                    trackId = track.id,
                    localAudioPath = finalAudio.absolutePath,
                    localCoverPath = localCoverPath,
                    sizeBytes = finalAudio.length(),
                    downloadedAt = System.currentTimeMillis()
                )
                downloadDao.upsert(entity)
                Result.success(entity)
            } catch (e: Exception) {
                tempAudio.delete()
                Result.failure(e)
            } finally {
                _progress.update { it - track.id }
            }
        }

    suspend fun removeDownload(trackId: String) = withContext(Dispatchers.IO) {
        val existing = downloadDao.getById(trackId)
        if (existing != null) {
            File(existing.localAudioPath).delete()
            existing.localCoverPath?.let { File(it).delete() }
            downloadDao.delete(trackId)
        }
    }

    suspend fun clearAllDownloads() = withContext(Dispatchers.IO) {
        offlineDir.listFiles()?.forEach { file ->
            if (file.isDirectory) file.deleteRecursively() else file.delete()
        }
        coversDir.mkdirs()
        downloadDao.clearAll()
    }

    fun totalOfflineBytes(): Long {
        if (!offlineDir.exists()) return 0L
        return offlineDir.walkTopDown()
            .filter { it.isFile }
            .sumOf { it.length() }
    }

    private fun extensionForMime(mimeType: String): String {
        return when (mimeType.lowercase().substringBefore(';')) {
            "audio/mp4", "audio/x-m4a", "audio/m4a" -> "m4a"
            "audio/flac", "audio/x-flac" -> "flac"
            "audio/ogg" -> "ogg"
            "audio/opus" -> "opus"
            "audio/wav", "audio/x-wav" -> "wav"
            "audio/aac" -> "aac"
            "audio/webm" -> "webm"
            else -> "mp3"
        }
    }
}
