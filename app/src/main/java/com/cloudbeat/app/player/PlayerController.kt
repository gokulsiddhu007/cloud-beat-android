package com.cloudbeat.app.player

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import android.os.Bundle
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.cloudbeat.app.data.model.RepeatModeOption
import com.cloudbeat.app.data.model.SleepTimerOption
import com.cloudbeat.app.data.model.Track
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

data class PlayerState(
    val currentTrackId: String? = null,
    val queueIds: List<String> = emptyList(),
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val shuffleEnabled: Boolean = false,
    val repeatMode: RepeatModeOption = RepeatModeOption.OFF,
    val sleepTimerOption: SleepTimerOption = SleepTimerOption.OFF,
    val sleepTimerRemainingSec: Long? = null,
    val errorMessage: String? = null
)

class PlayerController(
    context: Context,
    private val onTrackStarted: (String) -> Unit
) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var controller: MediaController? = null
    private var tickerJob: Job? = null
    private var sleepJob: Job? = null
    private var lastReportedTrackId: String? = null
    private var stopAfterCurrentTrack = false

    private val _state = MutableStateFlow(PlayerState())
    val state: StateFlow<PlayerState> = _state.asStateFlow()

    init {
        connectController()
    }

    private fun connectController() {
        val token = SessionToken(appContext, ComponentName(appContext, PlaybackService::class.java))
        val future = MediaController.Builder(appContext, token).buildAsync()
        future.addListener({
            runCatching {
                val mc = future.get()
                controller = mc
                mc.addListener(playerListener)
                syncFromPlayer(mc)
                startTicker()
            }.onFailure { err ->
                _state.update { it.copy(errorMessage = err.message ?: "Failed to connect player") }
            }
        }, ContextCompat.getMainExecutor(appContext))
    }

    private val playerListener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            syncFromPlayer(player)
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            if (stopAfterCurrentTrack && reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO) {
                stopAfterCurrentTrack = false
                controller?.pause()
                _state.update {
                    it.copy(
                        sleepTimerOption = SleepTimerOption.OFF,
                        sleepTimerRemainingSec = null
                    )
                }
            }
            val trackId = mediaItem?.mediaId
            if (!trackId.isNullOrBlank() && trackId != lastReportedTrackId) {
                lastReportedTrackId = trackId
                onTrackStarted(trackId)
            }
            controller?.let { syncFromPlayer(it) }
        }

        override fun onPlayerError(error: PlaybackException) {
            _state.update {
                it.copy(
                    isPlaying = false,
                    isBuffering = false,
                    errorMessage = error.localizedMessage ?: "Playback failed"
                )
            }
        }
    }

    private fun syncFromPlayer(player: Player) {
        val queue = buildList {
            for (i in 0 until player.mediaItemCount) {
                val id = player.getMediaItemAt(i).mediaId
                if (id.isNotBlank()) add(id)
            }
        }
        val duration = player.duration.takeIf { it > 0L } ?: 0L
        val repeat = when (player.repeatMode) {
            Player.REPEAT_MODE_ALL -> RepeatModeOption.ALL
            Player.REPEAT_MODE_ONE -> RepeatModeOption.ONE
            else -> RepeatModeOption.OFF
        }
        _state.update {
            it.copy(
                currentTrackId = player.currentMediaItem?.mediaId?.takeIf { id -> id.isNotBlank() },
                queueIds = queue,
                isPlaying = player.isPlaying,
                isBuffering = player.playbackState == Player.STATE_BUFFERING,
                positionMs = player.currentPosition.coerceAtLeast(0L),
                durationMs = duration,
                shuffleEnabled = player.shuffleModeEnabled,
                repeatMode = repeat
            )
        }
    }

    private fun startTicker() {
        tickerJob?.cancel()
        tickerJob = scope.launch {
            while (true) {
                val mc = controller
                if (mc != null && (mc.isPlaying || mc.playbackState == Player.STATE_BUFFERING)) {
                    _state.update {
                        it.copy(
                            positionMs = mc.currentPosition.coerceAtLeast(0L),
                            durationMs = mc.duration.takeIf { d -> d > 0L } ?: it.durationMs,
                            isPlaying = mc.isPlaying
                        )
                    }
                }
                delay(400L)
            }
        }
    }

    fun playQueue(tracks: List<Track>, startIndex: Int, offlineOnly: Boolean) {
        if (tracks.isEmpty()) return
        val playable = if (offlineOnly) {
            tracks.filter { it.isDownloaded }
        } else {
            tracks
        }
        if (playable.isEmpty()) {
            _state.update {
                it.copy(errorMessage = "Offline mode is enabled. Download this track first.")
            }
            return
        }

        val targetTrack = tracks.getOrNull(startIndex)
        val adjustedIndex = if (targetTrack != null) {
            playable.indexOfFirst { it.id == targetTrack.id }.coerceAtLeast(0)
        } else {
            startIndex.coerceIn(0, playable.lastIndex)
        }

        val mc = controller
        if (mc == null) {
            connectController()
            _state.update { it.copy(errorMessage = "Player starting, tap play again.") }
            return
        }

        val items = playable.map { it.toMediaItem() }
        lastReportedTrackId = null
        mc.setMediaItems(items, adjustedIndex, 0L)
        mc.prepare()
        mc.play()
        val activeId = playable[adjustedIndex].id
        lastReportedTrackId = activeId
        onTrackStarted(activeId)
        _state.update { it.copy(errorMessage = null) }
    }

    fun togglePlayPause() {
        val mc = controller ?: return
        if (mc.isPlaying) {
            mc.pause()
        } else {
            if (mc.playbackState == Player.STATE_ENDED) {
                mc.seekTo(0L)
            }
            mc.play()
        }
    }

    fun seekTo(positionMs: Long) {
        val mc = controller ?: return
        val target = positionMs.coerceAtLeast(0L)
        mc.seekTo(target)
        _state.update { it.copy(positionMs = target) }
    }

    fun skipNext() {
        val mc = controller ?: return
        if (mc.hasNextMediaItem()) {
            mc.seekToNextMediaItem()
        } else if (mc.mediaItemCount > 0) {
            mc.seekTo(0, 0L)
        }
    }

    fun skipPrevious() {
        val mc = controller ?: return
        if (mc.currentPosition > 3_500L) {
            mc.seekTo(0L)
        } else if (mc.hasPreviousMediaItem()) {
            mc.seekToPreviousMediaItem()
        } else {
            mc.seekTo(0L)
        }
    }

    fun jumpToQueueIndex(index: Int) {
        val mc = controller ?: return
        if (index in 0 until mc.mediaItemCount) {
            mc.seekTo(index, 0L)
            mc.play()
        }
    }

    fun toggleShuffle() {
        val mc = controller ?: return
        mc.shuffleModeEnabled = !mc.shuffleModeEnabled
        _state.update { it.copy(shuffleEnabled = mc.shuffleModeEnabled) }
    }

    fun cycleRepeatMode() {
        val mc = controller ?: return
        val next = when (mc.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
        mc.repeatMode = next
        syncFromPlayer(mc)
    }

    fun setSleepTimer(option: SleepTimerOption) {
        sleepJob?.cancel()
        sleepJob = null
        stopAfterCurrentTrack = false

        when (option) {
            SleepTimerOption.OFF -> {
                _state.update {
                    it.copy(sleepTimerOption = SleepTimerOption.OFF, sleepTimerRemainingSec = null)
                }
            }
            SleepTimerOption.END_OF_TRACK -> {
                stopAfterCurrentTrack = true
                _state.update {
                    it.copy(
                        sleepTimerOption = SleepTimerOption.END_OF_TRACK,
                        sleepTimerRemainingSec = null
                    )
                }
            }
            else -> {
                val totalSeconds = (option.minutes ?: 0) * 60L
                _state.update {
                    it.copy(sleepTimerOption = option, sleepTimerRemainingSec = totalSeconds)
                }
                sleepJob = scope.launch {
                    var remaining = totalSeconds
                    while (remaining > 0L) {
                        delay(1_000L)
                        remaining -= 1L
                        _state.update { it.copy(sleepTimerRemainingSec = remaining) }
                    }
                    controller?.pause()
                    _state.update {
                        it.copy(
                            sleepTimerOption = SleepTimerOption.OFF,
                            sleepTimerRemainingSec = null
                        )
                    }
                }
            }
        }
    }

    fun clearError() {
        _state.update { it.copy(errorMessage = null) }
    }

    private fun Track.toMediaItem(): MediaItem {
        val uri = if (!localAudioPath.isNullOrBlank() && File(localAudioPath).exists()) {
            Uri.fromFile(File(localAudioPath))
        } else {
            Uri.parse(streamUrl)
        }
        val artworkUri = when {
            !localCoverPath.isNullOrBlank() && File(localCoverPath).exists() ->
                Uri.fromFile(File(localCoverPath))
            !coverUrl.isNullOrBlank() -> Uri.parse(coverUrl)
            else -> null
        }

        val metadata = MediaMetadata.Builder()
            .setTitle(title)
            .setArtist(artist)
            .setAlbumTitle(album)
            .setArtworkUri(artworkUri)
            .setExtras(Bundle().apply { putString("trackId", id) })
            .build()

        return MediaItem.Builder()
            .setMediaId(id)
            .setUri(uri)
            .setMediaMetadata(metadata)
            .build()
    }
}
