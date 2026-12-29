package com.cloudbeat.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DownloadForOffline
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.cloudbeat.app.data.model.MissingTrack
import com.cloudbeat.app.data.model.Playlist
import com.cloudbeat.app.data.model.Track
import com.cloudbeat.app.ui.components.TrackArtwork
import com.cloudbeat.app.ui.components.TrackRow
import com.cloudbeat.app.ui.components.artworkAccentColor
import com.cloudbeat.app.ui.state.MainUiState

@Composable
fun PlaylistDetailScreen(
    title: String,
    subtitle: String,
    coverUrl: String?,
    seed: String,
    tracks: List<Track>,
    uiState: MainUiState,
    canDeletePlaylist: Boolean,
    missingTracks: List<MissingTrack> = emptyList(),
    onBack: () -> Unit,
    onPlayTracks: (List<Track>, Int) -> Unit,
    onShufflePlay: (List<Track>) -> Unit,
    onDownloadAll: (List<Track>) -> Unit,
    onDeletePlaylist: (() -> Unit)?,
    onToggleLike: (Track) -> Unit,
    onToggleDownload: (Track) -> Unit,
    onAddToPlaylist: (Playlist, Track) -> Unit,
    onRemoveFromPlaylist: ((Track) -> Unit)?,
    onUploadMissingTrack: ((MissingTrack) -> Unit)? = null,
    onDismissMissingTrack: ((MissingTrack) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val accent = artworkAccentColor(seed)

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(bottom = 148.dp)
    ) {
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(accent.copy(alpha = 0.55f), MaterialTheme.colorScheme.background)
                        )
                    )
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back",
                        tint = MaterialTheme.colorScheme.onBackground
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                BoxCenterArtwork(coverUrl = coverUrl, seed = seed, title = title)
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
                if (subtitle.isNotBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
                Text(
                    text = buildString {
                        append("${tracks.size} songs")
                        if (missingTracks.isNotEmpty()) {
                            append(" • ${missingTracks.size} missing on Cloudflare")
                        }
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp)
                )

                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { onDownloadAll(tracks) }) {
                            Icon(
                                imageVector = Icons.Rounded.DownloadForOffline,
                                contentDescription = "Download all for offline",
                                tint = MaterialTheme.colorScheme.onBackground,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                        if (canDeletePlaylist && onDeletePlaylist != null) {
                            IconButton(onClick = onDeletePlaylist) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = "Delete playlist",
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { onShufflePlay(tracks) }) {
                            Icon(
                                imageVector = Icons.Rounded.Shuffle,
                                contentDescription = "Shuffle play",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        FloatingActionButton(
                            onClick = { if (tracks.isNotEmpty()) onPlayTracks(tracks, 0) },
                            shape = CircleShape,
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = Color.Black,
                            modifier = Modifier.size(54.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = "Play all",
                                modifier = Modifier.size(32.dp)
                            )
                        }
                    }
                }
            }
        }

        if (tracks.isEmpty() && missingTracks.isEmpty()) {
            item {
                Text(
                    text = "No songs here yet. Tap the menu on any song to add it.",
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Normal),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 28.dp)
                )
            }
        } else {
            itemsIndexed(tracks, key = { _, t -> "detail_${seed}_${t.id}" }) { index, track ->
                TrackRow(
                    track = track,
                    isCurrentTrack = uiState.currentTrack?.id == track.id,
                    downloadProgress = uiState.downloadProgress[track.id],
                    playlists = uiState.playlists,
                    onClick = { onPlayTracks(tracks, index) },
                    onToggleLike = { onToggleLike(track) },
                    onToggleDownload = { onToggleDownload(track) },
                    onAddToPlaylist = { playlist -> onAddToPlaylist(playlist, track) },
                    onRemoveFromPlaylist = onRemoveFromPlaylist?.let { fn -> { fn(track) } }
                )
            }
        }

        if (missingTracks.isNotEmpty()) {
            item {
                Column(modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 22.dp, bottom = 8.dp)) {
                    Text(
                        text = "Missing from Cloudflare (${missingTracks.size})",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Upload these audio files and CloudBeat will add them here automatically.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                }
            }
            itemsIndexed(missingTracks, key = { _, m -> "missing_${m.id}" }) { _, missing ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = missing.title,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = buildString {
                                append(missing.artist)
                                if (missing.album.isNotBlank()) {
                                    append(" • ")
                                    append(missing.album)
                                }
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (onUploadMissingTrack != null) {
                        IconButton(onClick = { onUploadMissingTrack(missing) }) {
                            Icon(
                                imageVector = Icons.Rounded.CloudUpload,
                                contentDescription = "Upload matching audio",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    if (onDismissMissingTrack != null) {
                        IconButton(onClick = { onDismissMissingTrack(missing) }) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Dismiss",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BoxCenterArtwork(coverUrl: String?, seed: String, title: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Center
    ) {
        TrackArtwork(
            imageUrl = coverUrl,
            seed = seed,
            contentDescription = title,
            modifier = Modifier.size(200.dp),
            cornerRadius = 10.dp,
            iconSize = 64.dp
        )
    }
}
