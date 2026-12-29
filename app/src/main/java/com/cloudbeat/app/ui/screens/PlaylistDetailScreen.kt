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
import androidx.compose.ui.unit.dp
import com.cloudbeat.app.data.model.Playlist
import com.cloudbeat.app.data.model.Track
import com.cloudbeat.app.ui.components.TrackArtwork
import com.cloudbeat.app.ui.components.TrackRow
import com.cloudbeat.app.ui.components.artworkAccentColor
import com.cloudbeat.app.ui.state.MainUiState
import com.cloudbeat.app.ui.theme.BgBase
import com.cloudbeat.app.ui.theme.BrandGreen
import com.cloudbeat.app.ui.theme.DangerRed
import com.cloudbeat.app.ui.theme.TextPrimary
import com.cloudbeat.app.ui.theme.TextSecondary

@Composable
fun PlaylistDetailScreen(
    title: String,
    subtitle: String,
    coverUrl: String?,
    seed: String,
    tracks: List<Track>,
    uiState: MainUiState,
    canDeletePlaylist: Boolean,
    onBack: () -> Unit,
    onPlayTracks: (List<Track>, Int) -> Unit,
    onShufflePlay: (List<Track>) -> Unit,
    onDownloadAll: (List<Track>) -> Unit,
    onDeletePlaylist: (() -> Unit)?,
    onToggleLike: (Track) -> Unit,
    onToggleDownload: (Track) -> Unit,
    onAddToPlaylist: (Playlist, Track) -> Unit,
    onRemoveFromPlaylist: ((Track) -> Unit)?,
    modifier: Modifier = Modifier
) {
    val accent = artworkAccentColor(seed)

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(BgBase),
        contentPadding = PaddingValues(bottom = 148.dp)
    ) {
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(accent.copy(alpha = 0.55f), BgBase)
                        )
                    )
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back",
                        tint = TextPrimary
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                BoxCenterArtwork(coverUrl = coverUrl, seed = seed, title = title)
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineLarge,
                    color = TextPrimary
                )
                if (subtitle.isNotBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
                Text(
                    text = "${tracks.size} songs",
                    style = MaterialTheme.typography.labelMedium,
                    color = TextSecondary,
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
                                tint = TextPrimary,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                        if (canDeletePlaylist && onDeletePlaylist != null) {
                            IconButton(onClick = onDeletePlaylist) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = "Delete playlist",
                                    tint = DangerRed
                                )
                            }
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { onShufflePlay(tracks) }) {
                            Icon(
                                imageVector = Icons.Rounded.Shuffle,
                                contentDescription = "Shuffle play",
                                tint = BrandGreen,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        FloatingActionButton(
                            onClick = { if (tracks.isNotEmpty()) onPlayTracks(tracks, 0) },
                            shape = CircleShape,
                            containerColor = BrandGreen,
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

        if (tracks.isEmpty()) {
            item {
                Text(
                    text = "No songs here yet. Tap the menu on any song to add it.",
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Normal),
                    color = TextSecondary,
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
