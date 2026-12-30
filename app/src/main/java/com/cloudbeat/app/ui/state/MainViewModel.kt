package com.cloudbeat.app.ui.state

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.cloudbeat.app.AppContainer
import com.cloudbeat.app.data.importing.ImportedTrackItem
import com.cloudbeat.app.data.model.AppSettings
import com.cloudbeat.app.data.model.DownloadProgress
import com.cloudbeat.app.data.model.FormatUtils
import com.cloudbeat.app.data.model.Playlist
import com.cloudbeat.app.data.model.SleepTimerOption
import com.cloudbeat.app.data.model.Track
import com.cloudbeat.app.player.AudioCacheProvider
import com.cloudbeat.app.player.PlayerState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class StorageStats(
    val offlineBytes: Long = 0L,
    val cacheBytes: Long = 0L,
    val downloadedCount: Int = 0
)

data class UploadUiState(
    val isUploading: Boolean = false,
    val progress: Float = 0f,
    val error: String? = null,
    val successMessage: String? = null
)

data class UploadPrefill(
    val title: String,
    val artist: String,
    val album: String
)

data class MainUiState(
    val tracks: List<Track> = emptyList(),
    val playlists: List<Playlist> = emptyList(),
    val recentTracks: List<Track> = emptyList(),
    val likedTracks: List<Track> = emptyList(),
    val downloadedTracks: List<Track> = emptyList(),
    val settings: AppSettings = AppSettings(),
    val playerState: PlayerState = PlayerState(),
    val currentTrack: Track? = null,
    val downloadProgress: Map<String, DownloadProgress> = emptyMap(),
    val isSyncing: Boolean = false,
    val snackbarMessage: String? = null,
    val connectionStatus: String? = null,
    val isTestingConnection: Boolean = false,
    val storageStats: StorageStats = StorageStats(),
    val uploadState: UploadUiState = UploadUiState(),
    val isImporting: Boolean = false,
    val importError: String? = null,
    val uploadPrefill: UploadPrefill? = null,
    val onlineSearchResults: List<Track> = emptyList(),
    val isSearchingOnline: Boolean = false
)

class MainViewModel(
    private val appContext: Context,
    private val container: AppContainer
) : ViewModel() {

    private val isSyncing = MutableStateFlow(false)
    private val snackbarMessage = MutableStateFlow<String?>(null)
    private val connectionStatus = MutableStateFlow<String?>(null)
    private val isTestingConnection = MutableStateFlow(false)
    private val storageStats = MutableStateFlow(StorageStats())
    private val uploadState = MutableStateFlow(UploadUiState())
    private val importStatus = MutableStateFlow<Pair<Boolean, String?>>(false to null)
    private val uploadPrefill = MutableStateFlow<UploadPrefill?>(null)
    private val onlineSearch = MutableStateFlow<Pair<Boolean, List<Track>>>(false to emptyList())

    private val libraryFlow = combine(
        container.repository.tracks,
        container.repository.playlists,
        container.repository.recentTrackIds,
        container.settingsStore.settings,
        container.playerController.state
    ) { tracks, playlists, recentIds, settings, playerState ->
        val byId = tracks.associateBy { it.id }
        val recentTracks = recentIds.mapNotNull { byId[it] }
        val likedTracks = tracks.filter { it.isLiked }
        val downloadedTracks = tracks.filter { it.isDownloaded }
        val currentTrack = playerState.currentTrackId?.let { byId[it] }
        LibrarySnapshot(
            tracks = tracks,
            playlists = playlists,
            recentTracks = recentTracks,
            likedTracks = likedTracks,
            downloadedTracks = downloadedTracks,
            settings = settings,
            playerState = playerState,
            currentTrack = currentTrack
        )
    }

    private val metaFlow = combine(
        container.downloadManager.progress,
        isSyncing,
        snackbarMessage,
        connectionStatus,
        isTestingConnection
    ) { dlProgress, syncing, snack, connStatus, testingConn ->
        MetaSnapshot(dlProgress, syncing, snack, connStatus, testingConn)
    }

    private val extraFlow = combine(
        storageStats,
        uploadState,
        importStatus,
        uploadPrefill,
        onlineSearch
    ) { storage, upload, imp, prefill, online ->
        ExtraSnapshot(storage, upload, imp.first, imp.second, prefill, online.first, online.second)
    }

    val uiState: StateFlow<MainUiState> = combine(
        libraryFlow,
        metaFlow,
        extraFlow
    ) { lib, meta, extra ->
        MainUiState(
            tracks = lib.tracks,
            playlists = lib.playlists,
            recentTracks = lib.recentTracks,
            likedTracks = lib.likedTracks,
            downloadedTracks = lib.downloadedTracks,
            settings = lib.settings,
            playerState = lib.playerState,
            currentTrack = lib.currentTrack,
            downloadProgress = meta.dlProgress,
            isSyncing = meta.syncing,
            snackbarMessage = meta.snack ?: lib.playerState.errorMessage,
            connectionStatus = meta.connStatus,
            isTestingConnection = meta.testingConn,
            storageStats = extra.storage.copy(downloadedCount = lib.downloadedTracks.size),
            uploadState = extra.upload,
            isImporting = extra.isImporting,
            importError = extra.importError,
            uploadPrefill = extra.prefill,
            onlineSearchResults = extra.onlineResults,
            isSearchingOnline = extra.isSearchingOnline
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = MainUiState()
    )

    init {
        refreshStorageStats()
        viewModelScope.launch {
            // Always seed verified royalty-free starter songs so the app has music immediately
            container.repository.seedPreloadedIfEmpty()
            val currentSettings = container.settingsStore.current()
            if (!currentSettings.offlineOnly) {
                if (currentSettings.isConfigured) {
                    syncLibrary(silent = true)
                }
                // Fetch fresh free trending tracks from Audius in the background
                refreshFreeCatalog(silent = true)
            }
        }
    }

    fun refreshFreeCatalog(silent: Boolean = false) {
        viewModelScope.launch {
            val settings = container.settingsStore.current()
            if (settings.offlineOnly) {
                if (!silent) showMessage("Turn off Offline-only mode to load Tamil & trending songs.")
                return@launch
            }
            isSyncing.value = true
            container.repository.refreshFreeCatalog()
                .onSuccess { count ->
                    if (!silent) {
                        showMessage(
                            if (count > 0) "Loaded $count free songs (including Tamil Songs)."
                            else "Preloaded starter songs are ready."
                        )
                    }
                }
                .onFailure {
                    if (!silent) showMessage("Could not reach free catalog. Starter tracks are ready.")
                }
            isSyncing.value = false
        }
    }

    fun refreshTamilCatalog(silent: Boolean = false) {
        viewModelScope.launch {
            val settings = container.settingsStore.current()
            if (settings.offlineOnly) {
                if (!silent) showMessage("Turn off Offline-only mode to load Tamil songs.")
                return@launch
            }
            isSyncing.value = true
            container.repository.refreshTamilCatalog()
                .onSuccess { count ->
                    if (!silent) {
                        showMessage(
                            if (count > 0) "Loaded $count Tamil songs."
                            else "No additional Tamil songs found right now."
                        )
                    }
                }
                .onFailure {
                    if (!silent) showMessage("Could not load Tamil songs. Check your connection.")
                }
            isSyncing.value = false
        }
    }

    fun syncLibrary(silent: Boolean = false) {
        viewModelScope.launch {
            val settings = container.settingsStore.current()
            if (settings.offlineOnly) {
                if (!silent) showMessage("Offline-only mode is active.")
                return@launch
            }
            if (!settings.isConfigured) {
                refreshFreeCatalog(silent = silent)
                return@launch
            }
            isSyncing.value = true
            container.repository.syncLibrary()
                .onSuccess {
                    if (!silent) showMessage("Library synced from Cloudflare.")
                }
                .onFailure { err ->
                    showMessage("Sync failed: ${err.message ?: "Unknown error"}")
                }
            isSyncing.value = false
        }
    }

    fun searchOnline(query: String) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            onlineSearch.value = false to emptyList()
            return
        }
        viewModelScope.launch {
            onlineSearch.value = true to onlineSearch.value.second
            container.repository.searchOnlineFreeMusic(trimmed)
                .onSuccess { results ->
                    onlineSearch.value = false to results
                    if (results.isEmpty()) showMessage("No free online tracks found for \"$trimmed\".")
                }
                .onFailure { err ->
                    onlineSearch.value = false to emptyList()
                    showMessage("Online search failed: ${err.message ?: "Check connection"}")
                }
        }
    }

    fun clearOnlineSearch() {
        onlineSearch.value = false to emptyList()
    }

    fun playTracks(tracks: List<Track>, startIndex: Int) {
        val selected = tracks.getOrNull(startIndex)
        if (selected != null) {
            viewModelScope.launch {
                container.repository.persistTrack(selected)
            }
        }
        container.playerController.playQueue(
            tracks = tracks,
            startIndex = startIndex,
            offlineOnly = uiState.value.settings.offlineOnly
        )
    }

    fun togglePlayPause() = container.playerController.togglePlayPause()
    fun seekTo(ms: Long) = container.playerController.seekTo(ms)
    fun skipNext() = container.playerController.skipNext()
    fun skipPrevious() = container.playerController.skipPrevious()
    fun jumpToQueueIndex(index: Int) = container.playerController.jumpToQueueIndex(index)
    fun toggleShuffle() = container.playerController.toggleShuffle()
    fun cycleRepeatMode() = container.playerController.cycleRepeatMode()
    fun setSleepTimer(option: SleepTimerOption) {
        container.playerController.setSleepTimer(option)
        val msg = when (option) {
            SleepTimerOption.OFF -> "Sleep timer turned off."
            SleepTimerOption.END_OF_TRACK -> "Playback will stop after this track."
            else -> "Sleep timer set for ${option.label}."
        }
        showMessage(msg)
    }

    fun toggleLike(track: Track) {
        viewModelScope.launch {
            container.repository.toggleLike(track).onFailure { err ->
                showMessage("Could not update like: ${err.message}")
            }
        }
    }

    fun updateLyrics(trackId: String, lyrics: String) {
        viewModelScope.launch {
            container.repository.updateLyrics(trackId, lyrics)
                .onSuccess { showMessage("Lyrics saved.") }
                .onFailure { err -> showMessage("Failed to save lyrics: ${err.message}") }
        }
    }

    fun deleteTrack(track: Track) {
        viewModelScope.launch {
            container.downloadManager.removeDownload(track.id)
            container.repository.deleteTrack(track.id)
                .onSuccess {
                    refreshStorageStats()
                    showMessage("Deleted \"${track.title}\".")
                }
                .onFailure { err -> showMessage("Delete failed: ${err.message}") }
        }
    }

    fun toggleDownload(track: Track) {
        viewModelScope.launch {
            if (track.isDownloaded) {
                container.downloadManager.removeDownload(track.id)
                refreshStorageStats()
                showMessage("Removed offline copy of \"${track.title}\".")
            } else {
                val settings = container.settingsStore.current()
                container.downloadManager.downloadTrack(track, settings)
                    .onSuccess {
                        refreshStorageStats()
                        showMessage("Downloaded \"${track.title}\" for offline playback.")
                    }
                    .onFailure { err ->
                        showMessage("Download failed: ${err.message}")
                    }
            }
        }
    }

    fun downloadPlaylist(playlistTracks: List<Track>) {
        viewModelScope.launch {
            val missing = playlistTracks.filter { !it.isDownloaded }
            if (missing.isEmpty()) {
                showMessage("All tracks in this playlist are already downloaded.")
                return@launch
            }
            val settings = container.settingsStore.current()
            var succeeded = 0
            for (track in missing) {
                if (container.downloadManager.downloadTrack(track, settings).isSuccess) {
                    succeeded++
                }
            }
            refreshStorageStats()
            showMessage("Downloaded $succeeded of ${missing.size} tracks.")
        }
    }

    fun createPlaylist(name: String, description: String) {
        viewModelScope.launch {
            container.repository.createPlaylist(name, description)
                .onSuccess { showMessage("Created playlist \"${it.name}\".") }
                .onFailure { err -> showMessage(err.message ?: "Could not create playlist.") }
        }
    }

    fun deletePlaylist(playlistId: String) {
        viewModelScope.launch {
            container.repository.deletePlaylist(playlistId)
                .onSuccess { showMessage("Playlist deleted.") }
                .onFailure { err -> showMessage("Delete failed: ${err.message}") }
        }
    }

    fun addTrackToPlaylist(playlistId: String, track: Track, playlistName: String) {
        viewModelScope.launch {
            container.repository.addTrackToPlaylist(playlistId, track)
                .onSuccess { showMessage("Added \"${track.title}\" to $playlistName.") }
                .onFailure { err -> showMessage("Failed to add track: ${err.message}") }
        }
    }

    fun removeTrackFromPlaylist(playlistId: String, trackId: String) {
        viewModelScope.launch {
            container.repository.removeTrackFromPlaylist(playlistId, trackId)
                .onSuccess { showMessage("Removed track from playlist.") }
                .onFailure { err -> showMessage("Failed to remove track: ${err.message}") }
        }
    }

    fun importPlaylist(
        name: String,
        description: String,
        items: List<ImportedTrackItem>,
        source: String,
        onCreated: (String) -> Unit
    ) {
        viewModelScope.launch {
            importStatus.value = true to null
            container.repository.importPlaylist(name, description, items, source)
                .onSuccess { (playlist, matched, missing) ->
                    importStatus.value = false to null
                    showMessage("Imported \"${playlist.name}\": $matched matched, $missing to upload.")
                    onCreated(playlist.id)
                }
                .onFailure { err ->
                    importStatus.value = false to (err.message ?: "Import failed.")
                }
        }
    }

    fun removeMissingTrack(playlistId: String, missingId: String) {
        viewModelScope.launch {
            container.repository.removeMissingTrack(playlistId, missingId)
                .onFailure { err -> showMessage("Could not remove item: ${err.message}") }
        }
    }

    fun setUploadPrefill(title: String, artist: String, album: String) {
        uploadPrefill.value = UploadPrefill(title = title, artist = artist, album = album)
    }

    fun consumeUploadPrefill() {
        uploadPrefill.value = null
    }

    fun uploadTrack(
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
        lyrics: String
    ) {
        viewModelScope.launch {
            uploadState.value = UploadUiState(isUploading = true, progress = 0f)
            container.repository.uploadTrack(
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
                onProgress = { frac ->
                    uploadState.update { it.copy(progress = frac) }
                }
            ).onSuccess { track ->
                uploadState.value = UploadUiState(
                    isUploading = false,
                    progress = 1f,
                    successMessage = "Uploaded \"${track.title}\" to Cloudflare!"
                )
                showMessage("Uploaded \"${track.title}\" to Cloudflare.")
            }.onFailure { err ->
                uploadState.value = UploadUiState(
                    isUploading = false,
                    progress = 0f,
                    error = err.message ?: "Upload failed."
                )
            }
        }
    }

    fun clearUploadMessages() {
        uploadState.update { it.copy(error = null, successMessage = null) }
    }

    fun saveServerAndTest(url: String, apiKey: String) {
        viewModelScope.launch {
            val normalized = FormatUtils.normalizeServerUrl(url)
            container.settingsStore.saveServer(normalized, apiKey)
            if (normalized.isEmpty()) {
                connectionStatus.value = "Server URL cleared."
                return@launch
            }
            isTestingConnection.value = true
            connectionStatus.value = null
            val testSettings = container.settingsStore.current()
            container.repository.testConnection(testSettings)
                .onSuccess { health ->
                    val countPart = health.trackCount?.let { " • $it tracks" }.orEmpty()
                    connectionStatus.value = "Connected (${health.service} v${health.version}$countPart)"
                    syncLibrary(silent = true)
                }
                .onFailure { err ->
                    connectionStatus.value = "Connection failed: ${err.message ?: "Check URL & API key"}"
                }
            isTestingConnection.value = false
        }
    }

    fun setOfflineOnly(enabled: Boolean) {
        viewModelScope.launch {
            container.settingsStore.setOfflineOnly(enabled)
        }
    }

    fun setAutoCache(enabled: Boolean) {
        viewModelScope.launch {
            container.settingsStore.setAutoCache(enabled)
        }
    }

    fun setThemeMode(mode: com.cloudbeat.app.data.model.AppThemeMode) {
        viewModelScope.launch {
            container.settingsStore.setThemeMode(mode)
        }
    }

    fun setAccentPreset(preset: com.cloudbeat.app.data.model.AccentPreset) {
        viewModelScope.launch {
            container.settingsStore.setAccentPreset(preset)
        }
    }

    fun clearStreamCache() {
        viewModelScope.launch(Dispatchers.IO) {
            AudioCacheProvider.clearCache(appContext)
            refreshStorageStats()
            showMessage("Streaming cache cleared.")
        }
    }

    fun clearOfflineDownloads() {
        viewModelScope.launch {
            container.downloadManager.clearAllDownloads()
            refreshStorageStats()
            showMessage("All offline downloads deleted.")
        }
    }

    fun refreshStorageStats() {
        viewModelScope.launch {
            val stats = withContext(Dispatchers.IO) {
                StorageStats(
                    offlineBytes = container.downloadManager.totalOfflineBytes(),
                    cacheBytes = AudioCacheProvider.cacheSizeBytes(appContext),
                    downloadedCount = uiState.value.downloadedTracks.size
                )
            }
            storageStats.value = stats
        }
    }

    fun consumeSnackbar() {
        snackbarMessage.value = null
        container.playerController.clearError()
    }

    private fun showMessage(msg: String) {
        snackbarMessage.value = msg
    }

    private data class LibrarySnapshot(
        val tracks: List<Track>,
        val playlists: List<Playlist>,
        val recentTracks: List<Track>,
        val likedTracks: List<Track>,
        val downloadedTracks: List<Track>,
        val settings: AppSettings,
        val playerState: PlayerState,
        val currentTrack: Track?
    )

    private data class MetaSnapshot(
        val dlProgress: Map<String, DownloadProgress>,
        val syncing: Boolean,
        val snack: String?,
        val connStatus: String?,
        val testingConn: Boolean
    )

    private data class ExtraSnapshot(
        val storage: StorageStats,
        val upload: UploadUiState,
        val isImporting: Boolean,
        val importError: String?,
        val prefill: UploadPrefill?,
        val isSearchingOnline: Boolean,
        val onlineResults: List<Track>
    )

    class Factory(
        private val context: Context,
        private val container: AppContainer
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return MainViewModel(context.applicationContext, container) as T
        }
    }
}
