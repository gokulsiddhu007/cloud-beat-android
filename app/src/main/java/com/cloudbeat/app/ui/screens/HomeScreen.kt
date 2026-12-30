package com.cloudbeat.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cloudbeat.app.data.model.Playlist
import com.cloudbeat.app.data.model.Track
import com.cloudbeat.app.ui.components.TrackArtwork
import com.cloudbeat.app.ui.components.TrackRow
import com.cloudbeat.app.ui.state.MainUiState

private data class EditorialHero(
    val kicker: String,
    val title: String,
    val subtitle: String,
    val gradient: List<Color>,
    val playlistId: String?,
    val coverUrl: String?,
    val tracks: List<Track>
)

@Composable
fun HomeScreen(
    uiState: MainUiState,
    onPlayTracks: (List<Track>, Int) -> Unit,
    onToggleLike: (Track) -> Unit,
    onToggleDownload: (Track) -> Unit,
    onAddToPlaylist: (Playlist, Track) -> Unit,
    onDeleteTrack: (Track) -> Unit,
    onOpenPlaylist: (String) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenUpload: () -> Unit,
    onSync: () -> Unit,
    onDisableOfflineMode: () -> Unit,
    onLoadTamil: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tamilTracks = remember(uiState.tracks) {
        uiState.tracks.filter { it.genre.equals("Tamil", ignoreCase = true) }
    }
    val tamilChillPlaylist = remember(uiState.playlists) {
        uiState.playlists.firstOrNull { it.id == "starter_pl_tamil_chill" }
    }
    val tamilBeatsPlaylist = remember(uiState.playlists) {
        uiState.playlists.firstOrNull { it.id == "starter_pl_tamil_beats" }
    }
    val byId = remember(uiState.tracks) { uiState.tracks.associateBy { it.id } }

    val heroCards = remember(tamilTracks, tamilChillPlaylist, tamilBeatsPlaylist, uiState.likedTracks, uiState.tracks, byId) {
        buildList {
            add(
                EditorialHero(
                    kicker = "FEATURED MIX",
                    title = "Tamil Songs",
                    subtitle = if (tamilTracks.isNotEmpty()) "${tamilTracks.size} Free Tracks • Updated Live" else "Tap to load Tamil music",
                    gradient = listOf(Color(0xFFFA2D48), Color(0xFF7D1128)),
                    playlistId = "starter_pl_tamil".takeIf { tamilTracks.isNotEmpty() },
                    coverUrl = tamilTracks.firstOrNull { !it.effectiveArtwork.isNullOrBlank() }?.effectiveArtwork,
                    tracks = tamilTracks
                )
            )
            if (tamilChillPlaylist != null) {
                val list = tamilChillPlaylist.trackIds.mapNotNull { byId[it] }
                add(
                    EditorialHero(
                        kicker = "CURATED FOR YOU",
                        title = "Tamil Lo-Fi & Chill",
                        subtitle = "${list.size} acoustic & ambient picks",
                        gradient = listOf(Color(0xFF5E5CE6), Color(0xFF1F1D5B)),
                        playlistId = tamilChillPlaylist.id,
                        coverUrl = tamilChillPlaylist.coverUrl,
                        tracks = list
                    )
                )
            }
            if (tamilBeatsPlaylist != null) {
                val list = tamilBeatsPlaylist.trackIds.mapNotNull { byId[it] }
                add(
                    EditorialHero(
                        kicker = "HIGH ENERGY",
                        title = "Tamil Rap & Beats",
                        subtitle = "${list.size} rap, flip & remix tracks",
                        gradient = listOf(Color(0xFFFF6B35), Color(0xFF7C1C00)),
                        playlistId = tamilBeatsPlaylist.id,
                        coverUrl = tamilBeatsPlaylist.coverUrl,
                        tracks = list
                    )
                )
            }
            if (uiState.tracks.isNotEmpty()) {
                add(
                    EditorialHero(
                        kicker = "MADE FOR YOU",
                        title = "Essential Picks",
                        subtitle = "Fresh trending & starter songs",
                        gradient = listOf(Color(0xFF0A84FF), Color(0xFF003266)),
                        playlistId = null,
                        coverUrl = uiState.tracks.firstOrNull { !it.effectiveArtwork.isNullOrBlank() }?.effectiveArtwork,
                        tracks = uiState.tracks.take(20)
                    )
                )
            }
        }
    }

    val orderedSongs = remember(tamilTracks, uiState.tracks) {
        (tamilTracks + uiState.tracks).distinctBy { it.id }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(bottom = 28.dp)
    ) {
        // Apple Music large title header
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 12.dp, top = 16.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Home",
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = when {
                            uiState.settings.offlineOnly -> "Offline mode"
                            uiState.settings.isConfigured -> "Cloudflare R2 + Free Catalog"
                            else -> "Apple-style player • ${uiState.tracks.size} tracks ready"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (uiState.isSyncing) {
                    CircularProgressIndicator(
                        modifier = Modifier
                            .padding(horizontal = 10.dp)
                            .size(20.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.primary
                    )
                } else {
                    IconButton(onClick = onSync) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Refresh music",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surface)
                        .clickable { onOpenSettings() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Settings,
                        contentDescription = "Settings",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
            HorizontalDivider(
                modifier = Modifier.padding(horizontal = 20.dp),
                thickness = 0.5.dp,
                color = MaterialTheme.colorScheme.outline
            )
        }

        if (uiState.settings.offlineOnly && uiState.downloadedTracks.isEmpty()) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 12.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surface)
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(
                            text = "Offline Mode is On",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "Turn it off to stream ${if (tamilTracks.isEmpty()) "Tamil & free" else "more"} songs.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Button(
                        onClick = onDisableOfflineMode,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        shape = RoundedCornerShape(50),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                    ) {
                        Text("Turn Off", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }

        // Top Picks editorial carousel
        item {
            SectionHeader("Top Picks for You")
            LazyRow(
                contentPadding = PaddingValues(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                items(heroCards) { card ->
                    EditorialHeroCard(
                        card = card,
                        onOpen = {
                            if (card.playlistId != null) {
                                onOpenPlaylist(card.playlistId)
                            } else if (card.tracks.isNotEmpty()) {
                                onPlayTracks(card.tracks, 0)
                            } else {
                                onLoadTamil()
                            }
                        },
                        onPlay = {
                            if (card.tracks.isNotEmpty()) {
                                onPlayTracks(card.tracks, 0)
                            } else {
                                onLoadTamil()
                            }
                        }
                    )
                }
            }
        }

        if (uiState.recentTracks.isNotEmpty()) {
            item {
                SectionHeader("Recently Played")
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    itemsIndexed(uiState.recentTracks, key = { _, t -> "recent_${t.id}" }) { index, track ->
                        AppleSquareCard(
                            imageUrl = track.effectiveArtwork,
                            seed = track.id,
                            title = track.title,
                            subtitle = track.artist,
                            onClick = { onPlayTracks(uiState.recentTracks, index) }
                        )
                    }
                }
            }
        }

        if (uiState.playlists.isNotEmpty()) {
            item {
                SectionHeader("Made for You")
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    items(uiState.playlists, key = { "pl_${it.id}" }) { playlist ->
                        AppleSquareCard(
                            imageUrl = playlist.coverUrl,
                            seed = playlist.id,
                            title = playlist.name,
                            subtitle = "${playlist.trackCount} songs",
                            onClick = { onOpenPlaylist(playlist.id) }
                        )
                    }
                }
            }
        }

        if (orderedSongs.isNotEmpty()) {
            item {
                SectionHeader(
                    if (tamilTracks.isNotEmpty()) "Tamil & Trending Songs" else "All Songs"
                )
            }
            itemsIndexed(orderedSongs.take(40), key = { _, t -> "home_${t.id}" }) { index, track ->
                TrackRow(
                    track = track,
                    isCurrentTrack = uiState.currentTrack?.id == track.id,
                    downloadProgress = uiState.downloadProgress[track.id],
                    playlists = uiState.playlists,
                    onClick = { onPlayTracks(orderedSongs, index) },
                    onToggleLike = { onToggleLike(track) },
                    onToggleDownload = { onToggleDownload(track) },
                    onAddToPlaylist = { playlist -> onAddToPlaylist(playlist, track) },
                    onDeleteTrack = { onDeleteTrack(track) }
                )
            }
            if (orderedSongs.size > 40) {
                item {
                    Text(
                        text = "Open the Tamil Songs playlist in Library to browse all ${tamilTracks.size} Tamil tracks.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .clickable { onOpenPlaylist("starter_pl_tamil") }
                            .padding(horizontal = 20.dp, vertical = 14.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun SectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.headlineMedium,
        color = MaterialTheme.colorScheme.onBackground,
        modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 12.dp)
    )
}

@Composable
private fun EditorialHeroCard(
    card: EditorialHero,
    onOpen: () -> Unit,
    onPlay: () -> Unit
) {
    Column(
        modifier = Modifier
            .width(238.dp)
            .clickable { onOpen() }
    ) {
        Text(
            text = card.kicker,
            style = MaterialTheme.typography.labelSmall.copy(
                letterSpacing = 0.8.sp,
                fontWeight = FontWeight.Bold
            ),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
        Text(
            text = card.title,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(8.dp))
        Box(
            modifier = Modifier
                .width(238.dp)
                .height(238.dp)
                .shadow(10.dp, RoundedCornerShape(16.dp))
                .clip(RoundedCornerShape(16.dp))
                .background(Brush.verticalGradient(card.gradient))
        ) {
            if (!card.coverUrl.isNullOrBlank()) {
                TrackArtwork(
                    imageUrl = card.coverUrl,
                    seed = card.title,
                    contentDescription = card.title,
                    modifier = Modifier.fillMaxSize(),
                    cornerRadius = 16.dp,
                    iconSize = 56.dp
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.72f)),
                                startY = 260f
                            )
                        )
                )
            }
            Row(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = card.subtitle,
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                    color = Color.White,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(end = 8.dp)
                )
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.92f))
                        .clickable { onPlay() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = "Play ${card.title}",
                        tint = Color.Black,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun AppleSquareCard(
    imageUrl: String?,
    seed: String,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .width(156.dp)
            .clickable { onClick() }
    ) {
        TrackArtwork(
            imageUrl = imageUrl,
            seed = seed,
            contentDescription = title,
            modifier = Modifier
                .size(156.dp)
                .shadow(4.dp, RoundedCornerShape(12.dp)),
            cornerRadius = 12.dp,
            iconSize = 44.dp
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
