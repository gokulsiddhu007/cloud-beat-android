package com.cloudbeat.app.ui.screens

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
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
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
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
import com.cloudbeat.app.ui.theme.BgElevated
import com.cloudbeat.app.ui.theme.TextPrimary
import com.cloudbeat.app.ui.theme.TextSecondary

/**
 * Iconic Apple Music–style full-screen Now Playing sheet with animated artwork scale,
 * negative remaining timestamp, clean glyph transport controls, and dreamy synced lyrics.
 */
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
    val elapsedMs = if (isDragging) (dragFraction * durationMs).toLong() else playerState.positionMs
    val remainingMs = (durationMs - elapsedMs).coerceAtLeast(0L)

    // Iconic Apple Music artwork breathing scale: slightly shrinks when paused
    val artScale by animateFloatAsState(
        targetValue = if (playerState.isPlaying) 1f else 0.86f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow),
        label = "artworkScale"
    )

    val queueTracks = remember(playerState.queueIds, allTracks) {
        val map = allTracks.associateBy { it.id }
        playerState.queueIds.mapNotNull { map[it] }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        accent.copy(alpha = 0.72f),
                        accent.copy(alpha = 0.36f),
                        Color(0xFF141016),
                        Color(0xFF0A0A0C)
                    )
                )
            )
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 28.dp)
    ) {
        // Apple Music centered top drag handle pill (tap to dismiss)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onCollapse() }
                .padding(top = 10.dp, bottom = 14.dp),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .width(40.dp)
                    .height(5.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Color.White.copy(alpha = 0.38f))
            )
        }

        // Center area: Animated Artwork OR Full-Bleed Lyrics
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.Center
        ) {
            if (showLyrics) {
                AppleLyricsPanel(
                    rawLyrics = track.lyrics,
                    positionMs = playerState.positionMs,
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
                        .aspectRatio(1f)
                        .graphicsLayer {
                            scaleX = artScale
                            scaleY = artScale
                        }
                        .shadow(24.dp, RoundedCornerShape(16.dp)),
                    cornerRadius = 16.dp,
                    iconSize = 96.dp
                )
            }
        }

        Spacer(modifier = Modifier.height(22.dp))

        // Title + Artist on left, translucent circular Favorite & Download on right
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                Text(
                    text = track.title,
                    style = MaterialTheme.typography.headlineMedium.copy(fontSize = 23.sp),
                    color = Color.White,
                    maxLines = 1,
                    modifier = Modifier.basicMarquee()
                )
                Text(
                    text = track.artist,
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 17.sp),
                    color = Color.White.copy(alpha = 0.72f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.16f))
                    .clickable { onToggleLike() },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (track.isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    contentDescription = if (track.isLiked) "Remove Favorite" else "Favorite",
                    tint = if (track.isLiked) MaterialTheme.colorScheme.primary else Color.White,
                    modifier = Modifier.size(19.dp)
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.16f))
                    .clickable { onToggleDownload() },
                contentAlignment = Alignment.Center
            ) {
                if (downloadProgress?.isActive == true) {
                    CircularProgressIndicator(
                        progress = { downloadProgress.fraction.coerceIn(0.05f, 1f) },
                        modifier = Modifier.size(18.dp),
                        color = Color.White,
                        strokeWidth = 2.dp
                    )
                } else {
                    Icon(
                        imageVector = if (track.isDownloaded) {
                            Icons.Rounded.DownloadDone
                        } else {
                            Icons.Rounded.DownloadForOffline
                        },
                        contentDescription = "Download",
                        tint = if (track.isDownloaded) MaterialTheme.colorScheme.primary else Color.White,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Seek bar with Apple Music elapsed + remaining (-X:XX) timestamps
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
                activeTrackColor = Color.White.copy(alpha = 0.92f),
                inactiveTrackColor = Color.White.copy(alpha = 0.25f)
            ),
            modifier = Modifier.fillMaxWidth()
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = FormatUtils.formatDuration(elapsedMs),
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.65f)
            )
            Text(
                text = "-${FormatUtils.formatDuration(remainingMs)}",
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.65f)
            )
        }

        Spacer(modifier = Modifier.height(18.dp))

        // Iconic Apple Music centered transport glyphs (no giant white circle)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            IconButton(onClick = onSkipPrevious, modifier = Modifier.size(56.dp)) {
                Icon(
                    imageVector = Icons.Rounded.FastRewind,
                    contentDescription = "Previous",
                    tint = Color.White,
                    modifier = Modifier.size(44.dp)
                )
            }
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clickable { onTogglePlayPause() },
                contentAlignment = Alignment.Center
            ) {
                if (playerState.isBuffering) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(34.dp),
                        color = Color.White,
                        strokeWidth = 3.dp
                    )
                } else {
                    Icon(
                        imageVector = if (playerState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (playerState.isPlaying) "Pause" else "Play",
                        tint = Color.White,
                        modifier = Modifier.size(58.dp)
                    )
                }
            }
            IconButton(onClick = onSkipNext, modifier = Modifier.size(56.dp)) {
                Icon(
                    imageVector = Icons.Rounded.FastForward,
                    contentDescription = "Next",
                    tint = Color.White,
                    modifier = Modifier.size(44.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(22.dp))

        // Apple Music bottom utility bar: Lyrics, Shuffle, Repeat, Sleep Timer, Queue
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            UtilityIconButton(
                active = showLyrics,
                onClick = { showLyrics = !showLyrics }
            ) {
                Icon(
                    imageVector = Icons.Rounded.Lyrics,
                    contentDescription = "Lyrics",
                    tint = if (showLyrics) Color.Black else Color.White.copy(alpha = 0.78f),
                    modifier = Modifier.size(20.dp)
                )
            }
            UtilityIconButton(
                active = playerState.shuffleEnabled,
                onClick = onToggleShuffle
            ) {
                Icon(
                    imageVector = Icons.Rounded.Shuffle,
                    contentDescription = "Shuffle",
                    tint = if (playerState.shuffleEnabled) Color.Black else Color.White.copy(alpha = 0.78f),
                    modifier = Modifier.size(20.dp)
                )
            }
            UtilityIconButton(
                active = playerState.repeatMode != RepeatModeOption.OFF,
                onClick = onCycleRepeat
            ) {
                Icon(
                    imageVector = if (playerState.repeatMode == RepeatModeOption.ONE) {
                        Icons.Rounded.RepeatOne
                    } else {
                        Icons.Rounded.Repeat
                    },
                    contentDescription = "Repeat",
                    tint = if (playerState.repeatMode != RepeatModeOption.OFF) Color.Black else Color.White.copy(alpha = 0.78f),
                    modifier = Modifier.size(20.dp)
                )
            }
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(
                        if (playerState.sleepTimerOption != SleepTimerOption.OFF) Color.White
                        else Color.Transparent
                    )
                    .clickable { showSleepSheet = true }
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                val activeSleep = playerState.sleepTimerOption != SleepTimerOption.OFF
                Icon(
                    imageVector = Icons.Rounded.Bedtime,
                    contentDescription = "Sleep timer",
                    tint = if (activeSleep) Color.Black else Color.White.copy(alpha = 0.78f),
                    modifier = Modifier.size(20.dp)
                )
                if (playerState.sleepTimerRemainingSec != null && playerState.sleepTimerRemainingSec > 0L) {
                    val m = playerState.sleepTimerRemainingSec / 60L
                    val s = playerState.sleepTimerRemainingSec % 60L
                    Text(
                        text = String.format("%d:%02d", m, s),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.Black
                    )
                }
            }
            UtilityIconButton(
                active = showQueueSheet,
                onClick = { showQueueSheet = true }
            ) {
                Icon(
                    imageVector = Icons.Rounded.QueueMusic,
                    contentDescription = "Playing Next",
                    tint = if (showQueueSheet) Color.Black else Color.White.copy(alpha = 0.78f),
                    modifier = Modifier.size(21.dp)
                )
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
                    text = "Playing Next (${queueTracks.size})",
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
                                modifier = Modifier.size(46.dp),
                                cornerRadius = 8.dp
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
private fun UtilityIconButton(
    active: Boolean,
    onClick: () -> Unit,
    content: @Composable () -> Unit
) {
    Box(
        modifier = Modifier
            .size(38.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (active) Color.White else Color.Transparent)
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        content()
    }
}

@Composable
private fun AppleLyricsPanel(
    rawLyrics: String,
    positionMs: Long,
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

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (parsed.isSynced) "Time-Synced Lyrics" else "Lyrics",
                style = MaterialTheme.typography.labelMedium,
                color = Color.White.copy(alpha = 0.72f)
            )
            IconButton(onClick = onEditClick) {
                Icon(
                    imageVector = Icons.Rounded.Edit,
                    contentDescription = "Edit lyrics",
                    tint = Color.White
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
                        text = "No Lyrics Yet",
                        style = MaterialTheme.typography.headlineMedium,
                        color = Color.White
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Tap the edit icon to add plain or .lrc synced lyrics.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.7f)
                    )
                }
            }
        } else {
            LazyColumn(
                state = listState,
                verticalArrangement = Arrangement.spacedBy(18.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                itemsIndexed(parsed.lines) { idx, line ->
                    val isActive = !parsed.isSynced || idx == activeIdx
                    Text(
                        text = line.text,
                        style = MaterialTheme.typography.headlineLarge.copy(
                            fontSize = if (isActive) 27.sp else 23.sp,
                            fontWeight = FontWeight.Bold,
                            lineHeight = if (isActive) 34.sp else 30.sp
                        ),
                        color = if (isActive) Color.White else Color.White.copy(alpha = 0.36f),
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
