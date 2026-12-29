package com.cloudbeat.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.DownloadForOffline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cloudbeat.app.data.model.DownloadProgress
import com.cloudbeat.app.data.model.FormatUtils
import com.cloudbeat.app.data.model.LrcParser
import com.cloudbeat.app.data.model.RepeatModeOption
import com.cloudbeat.app.data.model.SleepTimerOption
import com.cloudbeat.app.data.model.Track
import com.cloudbeat.app.player.PlayerState
import com.cloudbeat.app.ui.components.SleepTimerSheet
import com.cloudbeat.app.ui.components.TrackArtwork
import com.cloudbeat.app.ui.components.artworkAccentColor
import com.cloudbeat.app.ui.theme.BgBase
import com.cloudbeat.app.ui.theme.BgCard
import com.cloudbeat.app.ui.theme.BgElevated
import com.cloudbeat.app.ui.theme.TextPrimary
import com.cloudbeat.app.ui.theme.TextSecondary

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NowPlayingScreen(
    track: Track,
    playerState: PlayerState,
    allTracks: List<Track>,
    downloadProgress: DownloadProgress?,
    onCollapse: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onSkipNext: () -> Unit,
    onSkipPrevious: () -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onToggleLike: () -> Unit,
    onToggleDownload: () -> Unit,
    onSelectSleepTimer: (SleepTimerOption) -> Unit,
    onSaveLyrics: (String) -> Unit,
    onJumpToQueueIndex: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = remember(track.id) { artworkAccentColor(track.id) }
    var showLyrics by remember { mutableStateOf(false) }
    var showEditLyrics by remember { mutableStateOf(false) }
    var showSleepSheet by remember { mutableStateOf(false) }
    var showQueueSheet by remember { mutableStateOf(false) }

    val durationMs = (playerState.durationMs.takeIf { it > 0L } ?: track.durationMs).coerceAtLeast(1L)
    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }
    val sliderFraction = if (isDragging) {
        dragFraction
    } else {
        (playerState.positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    }

    val queueTracks = remember(playerState.queueIds, allTracks) {
        val map = allTracks.associateBy { it.id }
        playerState.queueIds.mapNotNull { map[it] }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(accent.copy(alpha = 0.65f), BgBase, Color(0xFF0A0A0A))
                )
            )
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp)
    ) {
        // Top header bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            IconButton(onClick = onCollapse) {
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowDown,
                    contentDescription = "Collapse player",
                    tint = TextPrimary,
                    modifier = Modifier.size(32.dp)
                )
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = if (track.isDownloaded) "PLAYING OFFLINE" else "PLAYING FROM CLOUDFLARE",
                    style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.sp),
                    color = if (track.isDownloaded) MaterialTheme.colorScheme.primary else TextSecondary
                )
                Text(
                    text = track.album,
                    style = MaterialTheme.typography.labelMedium,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(onClick = { showQueueSheet = true }) {
                Icon(
                    imageVector = Icons.Rounded.QueueMusic,
                    contentDescription = "Queue",
                    tint = TextPrimary
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Main center area: Album art OR Lyrics card
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.Center
        ) {
            if (showLyrics) {
                LyricsPanel(
                    rawLyrics = track.lyrics,
                    positionMs = playerState.positionMs,
                    accent = accent,
                    onSeekTo = onSeekTo,
                    onEditClick = { showEditLyrics = true }
                )
            } else {
                TrackArtwork(
                    imageUrl = track.effectiveArtwork,
                    seed = track.id,
                    contentDescription = track.title,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f),
                    cornerRadius = 14.dp,
                    iconSize = 96.dp
                )
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        // Title, Artist & Like button
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = track.title,
                    style = MaterialTheme.typography.headlineMedium,
                    color = TextPrimary,
                    maxLines = 1,
                    modifier = Modifier.basicMarquee()
                )
                Text(
                    text = track.artist,
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(onClick = onToggleLike) {
                Icon(
                    imageVector = if (track.isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    contentDescription = if (track.isLiked) "Unlike" else "Like",
                    tint = if (track.isLiked) MaterialTheme.colorScheme.primary else TextPrimary,
                    modifier = Modifier.size(28.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Seek slider
        Slider(
            value = sliderFraction,
            onValueChange = {
                isDragging = true
                dragFraction = it
            },
            onValueChangeFinished = {
                val targetMs = (dragFraction * durationMs).toLong()
                isDragging = false
                onSeekTo(targetMs)
            },
            colors = SliderDefaults.colors(
                thumbColor = Color.White,
                activeTrackColor = Color.White,
                inactiveTrackColor = Color.White.copy(alpha = 0.25f)
            ),
            modifier = Modifier.fillMaxWidth()
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = FormatUtils.formatDuration(
                    if (isDragging) (dragFraction * durationMs).toLong() else playerState.positionMs
                ),
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )
            Text(
                text = FormatUtils.formatDuration(durationMs),
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Transport controls
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            IconButton(onClick = onToggleShuffle) {
                Icon(
                    imageVector = Icons.Rounded.Shuffle,
                    contentDescription = "Shuffle",
                    tint = if (playerState.shuffleEnabled) MaterialTheme.colorScheme.primary else TextSecondary,
                    modifier = Modifier.size(26.dp)
                )
            }
            IconButton(onClick = onSkipPrevious, modifier = Modifier.size(52.dp)) {
                Icon(
                    imageVector = Icons.Rounded.SkipPrevious,
                    contentDescription = "Previous",
                    tint = TextPrimary,
                    modifier = Modifier.size(40.dp)
                )
            }
            Box(
                modifier = Modifier
                    .size(68.dp)
                    .clip(CircleShape)
                    .background(Color.White)
                    .clickable { onTogglePlayPause() },
                contentAlignment = Alignment.Center
            ) {
                if (playerState.isBuffering) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(28.dp),
                        color = Color.Black,
                        strokeWidth = 3.dp
                    )
                } else {
                    Icon(
                        imageVector = if (playerState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (playerState.isPlaying) "Pause" else "Play",
                        tint = Color.Black,
                        modifier = Modifier.size(38.dp)
                    )
                }
            }
            IconButton(onClick = onSkipNext, modifier = Modifier.size(52.dp)) {
                Icon(
                    imageVector = Icons.Rounded.SkipNext,
                    contentDescription = "Next",
                    tint = TextPrimary,
                    modifier = Modifier.size(40.dp)
                )
            }
            IconButton(onClick = onCycleRepeat) {
                Icon(
                    imageVector = if (playerState.repeatMode == RepeatModeOption.ONE) {
                        Icons.Rounded.RepeatOne
                    } else {
                        Icons.Rounded.Repeat
                    },
                    contentDescription = "Repeat",
                    tint = if (playerState.repeatMode != RepeatModeOption.OFF) MaterialTheme.colorScheme.primary else TextSecondary,
                    modifier = Modifier.size(26.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Bottom utility row: Download, Lyrics, Sleep timer
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            IconButton(onClick = onToggleDownload) {
                if (downloadProgress?.isActive == true) {
                    CircularProgressIndicator(
                        progress = { downloadProgress.fraction.coerceIn(0.05f, 1f) },
                        modifier = Modifier.size(22.dp),
                        color = MaterialTheme.colorScheme.primary,
                        strokeWidth = 2.dp
                    )
                } else {
                    Icon(
                        imageVector = if (track.isDownloaded) {
                            Icons.Rounded.DownloadDone
                        } else {
                            Icons.Rounded.DownloadForOffline
                        },
                        contentDescription = "Offline download",
                        tint = if (track.isDownloaded) MaterialTheme.colorScheme.primary else TextSecondary
                    )
                }
            }

            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(if (showLyrics) MaterialTheme.colorScheme.primary else BgCard)
                    .clickable { showLyrics = !showLyrics }
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Lyrics,
                    contentDescription = null,
                    tint = if (showLyrics) Color.Black else TextPrimary,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = "Lyrics",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (showLyrics) Color.Black else TextPrimary
                )
            }

            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .clickable { showSleepSheet = true }
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                val activeSleep = playerState.sleepTimerOption != SleepTimerOption.OFF
                Icon(
                    imageVector = Icons.Rounded.Bedtime,
                    contentDescription = "Sleep timer",
                    tint = if (activeSleep) MaterialTheme.colorScheme.primary else TextSecondary,
                    modifier = Modifier.size(22.dp)
                )
                if (playerState.sleepTimerRemainingSec != null && playerState.sleepTimerRemainingSec > 0L) {
                    val m = playerState.sleepTimerRemainingSec / 60L
                    val s = playerState.sleepTimerRemainingSec % 60L
                    Text(
                        text = String.format("%d:%02d", m, s),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                } else if (playerState.sleepTimerOption == SleepTimerOption.END_OF_TRACK) {
                    Text(
                        text = "End",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }

    if (showSleepSheet) {
        SleepTimerSheet(
            activeOption = playerState.sleepTimerOption,
            remainingSec = playerState.sleepTimerRemainingSec,
            onSelect = onSelectSleepTimer,
            onDismiss = { showSleepSheet = false }
        )
    }

    if (showEditLyrics) {
        EditLyricsDialog(
            initialLyrics = track.lyrics,
            onDismiss = { showEditLyrics = false },
            onSave = { updated ->
                onSaveLyrics(updated)
                showEditLyrics = false
            }
        )
    }

    if (showQueueSheet) {
        ModalBottomSheet(
            onDismissRequest = { showQueueSheet = false },
            containerColor = BgElevated
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 24.dp)
            ) {
                Text(
                    text = "Up Next (${queueTracks.size})",
                    style = MaterialTheme.typography.titleLarge,
                    color = TextPrimary,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp)
                )
                LazyColumn(modifier = Modifier.height(340.dp)) {
                    itemsIndexed(queueTracks) { idx, qTrack ->
                        val isCurrent = qTrack.id == track.id
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onJumpToQueueIndex(idx)
                                    showQueueSheet = false
                                }
                                .padding(horizontal = 20.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TrackArtwork(
                                imageUrl = qTrack.effectiveArtwork,
                                seed = qTrack.id,
                                contentDescription = qTrack.title,
                                modifier = Modifier.size(44.dp),
                                cornerRadius = 6.dp
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = qTrack.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = if (isCurrent) MaterialTheme.colorScheme.primary else TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = qTrack.artist,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LyricsPanel(
    rawLyrics: String,
    positionMs: Long,
    accent: Color,
    onSeekTo: (Long) -> Unit,
    onEditClick: () -> Unit
) {
    val parsed = remember(rawLyrics) { LrcParser.parse(rawLyrics) }
    val activeIdx = if (parsed.isSynced) {
        LrcParser.activeLineIndex(parsed.lines, positionMs)
    } else {
        -1
    }
    val listState = rememberLazyListState()

    LaunchedEffect(activeIdx) {
        if (parsed.isSynced && activeIdx >= 0) {
            listState.animateScrollToItem((activeIdx - 2).coerceAtLeast(0))
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(16.dp))
            .background(accent.copy(alpha = 0.28f))
            .padding(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (parsed.isSynced) "Synced Lyrics" else "Lyrics",
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary
            )
            IconButton(onClick = onEditClick) {
                Icon(
                    imageVector = Icons.Rounded.Edit,
                    contentDescription = "Edit lyrics",
                    tint = TextPrimary
                )
            }
        }

        if (parsed.lines.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "No lyrics added yet",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Tap the edit icon to paste plain text or .lrc timestamps.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            }
        } else {
            LazyColumn(
                state = listState,
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                itemsIndexed(parsed.lines) { idx, line ->
                    val isActive = !parsed.isSynced || idx == activeIdx
                    Text(
                        text = line.text,
                        style = MaterialTheme.typography.headlineMedium.copy(
                            fontSize = if (isActive) 22.sp else 19.sp,
                            fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                            lineHeight = 30.sp
                        ),
                        color = if (isActive) Color.White else Color.White.copy(alpha = 0.45f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = line.timestampMs != null) {
                                line.timestampMs?.let(onSeekTo)
                            }
                    )
                }
            }
        }
    }
}

@Composable
private fun EditLyricsDialog(
    initialLyrics: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit
) {
    var text by remember(initialLyrics) { mutableStateOf(initialLyrics) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = BgElevated,
        title = { Text("Edit Lyrics", color = TextPrimary) },
        text = {
            Column {
                Text(
                    text = "Supports plain lyrics or synced LRC timestamps like [00:15.20] Line text.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    placeholder = { Text("[00:12.00] First lyric line...") },
                    minLines = 6,
                    maxLines = 12,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(text) }) {
                Text("Save", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = TextSecondary)
            }
        }
    )
}
