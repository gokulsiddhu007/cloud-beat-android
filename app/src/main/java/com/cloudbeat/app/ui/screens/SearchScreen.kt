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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.cloudbeat.app.data.model.Playlist
import com.cloudbeat.app.data.model.Track
import com.cloudbeat.app.ui.components.TrackRow
import com.cloudbeat.app.ui.state.MainUiState
import com.cloudbeat.app.ui.theme.GenreColors

private val DefaultCategories = listOf(
    "Tamil", "Pop", "Hip-Hop", "Electronic",
    "Chill", "Workout", "Focus", "Acoustic"
)

private val QuickTamilQueries = listOf(
    "Tamil", "Tamil Lofi", "Tamil Rap", "Tamil Melody", "Kollywood", "AR Rahman", "Anirudh", "Yuvan"
)

@Composable
fun SearchScreen(
    uiState: MainUiState,
    onPlayTracks: (List<Track>, Int) -> Unit,
    onToggleLike: (Track) -> Unit,
    onToggleDownload: (Track) -> Unit,
    onAddToPlaylist: (Playlist, Track) -> Unit,
    onSearchOnline: (String) -> Unit,
    onClearOnlineSearch: () -> Unit,
    modifier: Modifier = Modifier
) {
    var query by remember { mutableStateOf("") }
    var selectedGenre by remember { mutableStateOf<String?>(null) }

    val availableCategories = remember(uiState.tracks) {
        val dynamic = uiState.tracks.map { it.genre }.filter { it.isNotBlank() }.distinct()
        (listOf("Tamil") + dynamic + DefaultCategories).distinct().take(10)
    }

    val filteredTracks = remember(uiState.tracks, query, selectedGenre) {
        val q = query.trim().lowercase()
        uiState.tracks.filter { track ->
            val genreMatch = selectedGenre == null || track.genre.equals(selectedGenre, ignoreCase = true)
            val queryMatch = q.isEmpty() ||
                track.title.lowercase().contains(q) ||
                track.artist.lowercase().contains(q) ||
                track.album.lowercase().contains(q) ||
                track.genre.lowercase().contains(q) ||
                track.lyrics.lowercase().contains(q)
            genreMatch && queryMatch
        }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(bottom = 28.dp)
    ) {
        item {
            Column(modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp)) {
                Text(
                    text = "Search",
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedTextField(
                    value = query,
                    onValueChange = {
                        query = it
                        if (it.isNotBlank()) selectedGenre = null
                    },
                    placeholder = {
                        Text(
                            "Artists, Songs, Tamil, Lyrics…",
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    },
                    leadingIcon = {
                        Icon(
                            Icons.Rounded.Search,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    },
                    trailingIcon = {
                        if (query.isNotEmpty() || selectedGenre != null) {
                            IconButton(onClick = {
                                query = ""
                                selectedGenre = null
                                onClearOnlineSearch()
                            }) {
                                Icon(
                                    Icons.Rounded.Close,
                                    contentDescription = "Clear",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surface,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                        focusedTextColor = MaterialTheme.colorScheme.onBackground,
                        unfocusedTextColor = MaterialTheme.colorScheme.onBackground,
                        cursorColor = MaterialTheme.colorScheme.primary,
                        focusedBorderColor = Color.Transparent,
                        unfocusedBorderColor = Color.Transparent
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(12.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(QuickTamilQueries.size) { i ->
                        val chip = QuickTamilQueries[i]
                        FilterChip(
                            selected = query.equals(chip, ignoreCase = true),
                            onClick = {
                                selectedGenre = null
                                query = chip
                                if (!uiState.settings.offlineOnly) {
                                    onSearchOnline(chip)
                                }
                            },
                            label = { Text(chip) },
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = MaterialTheme.colorScheme.surface,
                                labelColor = MaterialTheme.colorScheme.onBackground,
                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            border = null,
                            shape = RoundedCornerShape(50)
                        )
                    }
                }
            }
        }

        if (query.isBlank() && selectedGenre == null) {
            item {
                Text(
                    text = "Browse Categories",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 12.dp)
                )
                Column(
                    modifier = Modifier.padding(horizontal = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    availableCategories.chunked(2).forEachIndexed { rowIdx, pair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            pair.forEachIndexed { colIdx, genre ->
                                val base = GenreColors[(rowIdx * 2 + colIdx) % GenreColors.size]
                                val count = uiState.tracks.count { it.genre.equals(genre, ignoreCase = true) }
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(106.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(
                                            Brush.linearGradient(
                                                colors = listOf(base, base.copy(alpha = 0.68f))
                                            )
                                        )
                                        .clickable { selectedGenre = genre }
                                        .padding(14.dp)
                                ) {
                                    Column(modifier = Modifier.align(Alignment.BottomStart)) {
                                        Text(
                                            text = genre,
                                            style = MaterialTheme.typography.titleMedium.copy(
                                                fontWeight = FontWeight.Bold
                                            ),
                                            color = Color.White
                                        )
                                        if (count > 0) {
                                            Text(
                                                text = "$count songs",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = Color.White.copy(alpha = 0.85f)
                                            )
                                        }
                                    }
                                }
                            }
                            if (pair.size == 1) Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        } else {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (selectedGenre != null) {
                            "$selectedGenre (${filteredTracks.size})"
                        } else {
                            "Library (${filteredTracks.size})"
                        },
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    if (selectedGenre != null) {
                        Text(
                            text = "All Categories",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .clickable { selectedGenre = null }
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            if (filteredTracks.isEmpty()) {
                item {
                    Text(
                        text = "No matching tracks in your library.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp)
                    )
                }
            } else {
                itemsIndexed(filteredTracks, key = { _, t -> "search_${t.id}" }) { index, track ->
                    TrackRow(
                        track = track,
                        isCurrentTrack = uiState.currentTrack?.id == track.id,
                        downloadProgress = uiState.downloadProgress[track.id],
                        playlists = uiState.playlists,
                        onClick = { onPlayTracks(filteredTracks, index) },
                        onToggleLike = { onToggleLike(track) },
                        onToggleDownload = { onToggleDownload(track) },
                        onAddToPlaylist = { playlist -> onAddToPlaylist(playlist, track) }
                    )
                }
            }

            if (query.isNotBlank() && !uiState.settings.offlineOnly) {
                item {
                    Button(
                        onClick = { onSearchOnline(query) },
                        enabled = !uiState.isSearchingOnline,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 14.dp)
                            .height(48.dp)
                    ) {
                        if (uiState.isSearchingOnline) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                        } else {
                            Text("Search Free Catalog Online", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
                if (uiState.onlineSearchResults.isNotEmpty()) {
                    item {
                        Text(
                            text = "Online Results (${uiState.onlineSearchResults.size})",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
                        )
                    }
                    itemsIndexed(
                        uiState.onlineSearchResults,
                        key = { _, t -> "online_${t.id}" }
                    ) { index, track ->
                        TrackRow(
                            track = track,
                            isCurrentTrack = uiState.currentTrack?.id == track.id,
                            downloadProgress = uiState.downloadProgress[track.id],
                            playlists = uiState.playlists,
                            onClick = { onPlayTracks(uiState.onlineSearchResults, index) },
                            onToggleLike = { onToggleLike(track) },
                            onToggleDownload = { onToggleDownload(track) },
                            onAddToPlaylist = { playlist -> onAddToPlaylist(playlist, track) }
                        )
                    }
                }
            }
        }
    }
}
