package com.cloudbeat.app.ui.navigation

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.cloudbeat.app.ui.components.MiniPlayer
import com.cloudbeat.app.ui.screens.HomeScreen
import com.cloudbeat.app.ui.screens.ImportPlaylistScreen
import com.cloudbeat.app.ui.screens.LibraryScreen
import com.cloudbeat.app.ui.screens.NowPlayingScreen
import com.cloudbeat.app.ui.screens.PlaylistDetailScreen
import com.cloudbeat.app.ui.screens.SearchScreen
import com.cloudbeat.app.ui.screens.SettingsScreen
import com.cloudbeat.app.ui.screens.UploadScreen
import com.cloudbeat.app.ui.state.MainViewModel
import com.cloudbeat.app.ui.theme.LocalCloudBeatColors

private data class BottomTab(val route: String, val label: String, val icon: ImageVector)

private val TopTabs = listOf(
    BottomTab("home", "Home", Icons.Rounded.PlayCircle),
    BottomTab("search", "Search", Icons.Rounded.Search),
    BottomTab("library", "Library", Icons.Rounded.LibraryMusic),
    BottomTab("upload", "Upload", Icons.Rounded.CloudUpload)
)

@Composable
fun CloudBeatAppUI(viewModel: MainViewModel) {
    val uiState by viewModel.uiState.collectAsState()
    val navController = rememberNavController()
    val navBackStack by navController.currentBackStackEntryAsState()
    val currentDest = navBackStack?.destination
    val context = LocalContext.current

    val snackbarHostState = remember { SnackbarHostState() }
    var nowPlayingOpen by remember { mutableStateOf(false) }

    LaunchedEffect(uiState.snackbarMessage) {
        val message = uiState.snackbarMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message)
        viewModel.consumeSnackbar()
    }

    val navigateTab: (String) -> Unit = { route ->
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    val palette = LocalCloudBeatColors.current

    Box(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = {
                SnackbarHost(
                    hostState = snackbarHostState,
                    modifier = Modifier.padding(bottom = if (uiState.currentTrack != null) 72.dp else 0.dp)
                )
            },
            bottomBar = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(palette.bgChrome)
                        .navigationBarsPadding()
                ) {
                    val activeTrack = uiState.currentTrack
                    if (activeTrack != null) {
                        MiniPlayer(
                            track = activeTrack,
                            isPlaying = uiState.playerState.isPlaying,
                            positionMs = uiState.playerState.positionMs,
                            durationMs = uiState.playerState.durationMs.takeIf { it > 0L }
                                ?: activeTrack.durationMs,
                            onOpenNowPlaying = { nowPlayingOpen = true },
                            onSkipNext = viewModel::skipNext,
                            onTogglePlayPause = viewModel::togglePlayPause
                        )
                    }
                    androidx.compose.material3.HorizontalDivider(
                        thickness = 0.5.dp,
                        color = palette.divider
                    )

                    NavigationBar(containerColor = palette.bgChrome) {
                        TopTabs.forEach { tab ->
                            val selected = currentDest?.hierarchy?.any { it.route == tab.route } == true
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateTab(tab.route) },
                                icon = { Icon(tab.icon, contentDescription = tab.label) },
                                label = { Text(tab.label) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.primary,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    indicatorColor = Color.Transparent
                                )
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            NavHost(
                navController = navController,
                startDestination = "home",
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                composable("home") {
                    HomeScreen(
                        uiState = uiState,
                        onPlayTracks = viewModel::playTracks,
                        onToggleLike = viewModel::toggleLike,
                        onToggleDownload = viewModel::toggleDownload,
                        onAddToPlaylist = { pl, tr -> viewModel.addTrackToPlaylist(pl.id, tr, pl.name) },
                        onDeleteTrack = viewModel::deleteTrack,
                        onOpenPlaylist = { id -> navController.navigate("playlist/$id") },
                        onOpenSettings = { navController.navigate("settings") },
                        onOpenUpload = { navigateTab("upload") },
                        onSync = { viewModel.syncLibrary(silent = false) },
                        onDisableOfflineMode = {
                            viewModel.setOfflineOnly(false)
                            viewModel.refreshFreeCatalog(silent = false)
                        },
                        onLoadTamil = {
                            viewModel.refreshTamilCatalog(silent = false)
                        }
                    )
                }

                composable("search") {
                    SearchScreen(
                        uiState = uiState,
                        onPlayTracks = viewModel::playTracks,
                        onToggleLike = viewModel::toggleLike,
                        onToggleDownload = viewModel::toggleDownload,
                        onAddToPlaylist = { pl, tr -> viewModel.addTrackToPlaylist(pl.id, tr, pl.name) },
                        onSearchOnline = viewModel::searchOnline,
                        onClearOnlineSearch = viewModel::clearOnlineSearch
                    )
                }

                composable("library") {
                    LibraryScreen(
                        uiState = uiState,
                        onCreatePlaylist = viewModel::createPlaylist,
                        onOpenImport = { navController.navigate("import") },
                        onOpenPlaylist = { id -> navController.navigate("playlist/$id") },
                        onOpenSpecialCollection = { kind -> navController.navigate("collection/$kind") },
                        onPlayTracks = viewModel::playTracks,
                        onToggleLike = viewModel::toggleLike,
                        onToggleDownload = viewModel::toggleDownload,
                        onAddToPlaylist = { pl, tr -> viewModel.addTrackToPlaylist(pl.id, tr, pl.name) }
                    )
                }

                composable("import") {
                    ImportPlaylistScreen(
                        uiState = uiState,
                        onBack = { navController.popBackStack() },
                        onImport = viewModel::importPlaylist,
                        onImportedNavigate = { createdId ->
                            navController.popBackStack()
                            navController.navigate("playlist/$createdId")
                        }
                    )
                }

                composable("upload") {
                    UploadScreen(
                        uiState = uiState,
                        onUpload = { audioUri, name, mime, size, coverUri, coverName, coverMime, title, artist, album, genre, durationMs, lyrics ->
                            viewModel.uploadTrack(
                                resolver = context.contentResolver,
                                audioUri = audioUri,
                                audioFileName = name,
                                audioMimeType = mime,
                                audioSizeBytes = size,
                                coverUri = coverUri,
                                coverFileName = coverName,
                                coverMimeType = coverMime,
                                title = title,
                                artist = artist,
                                album = album,
                                genre = genre,
                                durationMs = durationMs,
                                lyrics = lyrics
                            )
                        },
                        onOpenSettings = { navController.navigate("settings") },
                        onClearMessages = viewModel::clearUploadMessages,
                        onConsumePrefill = viewModel::consumeUploadPrefill
                    )
                }

                composable("settings") {
                    SettingsScreen(
                        uiState = uiState,
                        onBack = { navController.popBackStack() },
                        onSaveAndTest = viewModel::saveServerAndTest,
                        onSetOfflineOnly = viewModel::setOfflineOnly,
                        onSetAutoCache = viewModel::setAutoCache,
                        onSetThemeMode = viewModel::setThemeMode,
                        onSetAccentPreset = viewModel::setAccentPreset,
                        onClearStreamCache = viewModel::clearStreamCache,
                        onClearOfflineDownloads = viewModel::clearOfflineDownloads,
                        onRefreshStorage = viewModel::refreshStorageStats
                    )
                }

                composable("playlist/{playlistId}") { entry ->
                    val playlistId = entry.arguments?.getString("playlistId").orEmpty()
                    val playlist = uiState.playlists.firstOrNull { it.id == playlistId }
                    val byId = uiState.tracks.associateBy { it.id }
                    val playlistTracks = playlist?.trackIds?.mapNotNull { byId[it] }.orEmpty()

                    PlaylistDetailScreen(
                        title = playlist?.name ?: "Playlist",
                        subtitle = playlist?.description.orEmpty(),
                        coverUrl = playlist?.coverUrl,
                        seed = playlistId,
                        tracks = playlistTracks,
                        uiState = uiState,
                        canDeletePlaylist = playlist != null,
                        missingTracks = playlist?.missingTracks.orEmpty(),
                        onBack = { navController.popBackStack() },
                        onPlayTracks = viewModel::playTracks,
                        onShufflePlay = { list ->
                            if (list.isNotEmpty()) {
                                viewModel.playTracks(list.shuffled(), 0)
                            }
                        },
                        onDownloadAll = viewModel::downloadPlaylist,
                        onDeletePlaylist = {
                            viewModel.deletePlaylist(playlistId)
                            navController.popBackStack()
                        },
                        onToggleLike = viewModel::toggleLike,
                        onToggleDownload = viewModel::toggleDownload,
                        onAddToPlaylist = { pl, tr -> viewModel.addTrackToPlaylist(pl.id, tr, pl.name) },
                        onRemoveFromPlaylist = { tr -> viewModel.removeTrackFromPlaylist(playlistId, tr.id) },
                        onUploadMissingTrack = { missing ->
                            viewModel.setUploadPrefill(missing.title, missing.artist, missing.album)
                            navigateTab("upload")
                        },
                        onDismissMissingTrack = { missing ->
                            viewModel.removeMissingTrack(playlistId, missing.id)
                        }
                    )
                }

                composable("collection/{kind}") { entry ->
                    val kind = entry.arguments?.getString("kind").orEmpty()
                    val isLiked = kind == "liked"
                    val collectionTracks = if (isLiked) uiState.likedTracks else uiState.downloadedTracks
                    PlaylistDetailScreen(
                        title = if (isLiked) "Liked Songs" else "Offline Downloads",
                        subtitle = if (isLiked) "Tracks you saved with a heart" else "Saved locally on this device",
                        coverUrl = collectionTracks.firstOrNull()?.effectiveArtwork,
                        seed = kind,
                        tracks = collectionTracks,
                        uiState = uiState,
                        canDeletePlaylist = false,
                        onBack = { navController.popBackStack() },
                        onPlayTracks = viewModel::playTracks,
                        onShufflePlay = { list ->
                            if (list.isNotEmpty()) {
                                viewModel.playTracks(list.shuffled(), 0)
                            }
                        },
                        onDownloadAll = viewModel::downloadPlaylist,
                        onDeletePlaylist = null,
                        onToggleLike = viewModel::toggleLike,
                        onToggleDownload = viewModel::toggleDownload,
                        onAddToPlaylist = { pl, tr -> viewModel.addTrackToPlaylist(pl.id, tr, pl.name) },
                        onRemoveFromPlaylist = null
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = nowPlayingOpen && uiState.currentTrack != null,
            enter = slideInVertically { it },
            exit = slideOutVertically { it },
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            uiState.currentTrack?.let { activeTrack ->
                NowPlayingScreen(
                    track = activeTrack,
                    playerState = uiState.playerState,
                    allTracks = uiState.tracks,
                    downloadProgress = uiState.downloadProgress[activeTrack.id],
                    onCollapse = { nowPlayingOpen = false },
                    onTogglePlayPause = viewModel::togglePlayPause,
                    onSeekTo = viewModel::seekTo,
                    onSkipNext = viewModel::skipNext,
                    onSkipPrevious = viewModel::skipPrevious,
                    onToggleShuffle = viewModel::toggleShuffle,
                    onCycleRepeat = viewModel::cycleRepeatMode,
                    onToggleLike = { viewModel.toggleLike(activeTrack) },
                    onToggleDownload = { viewModel.toggleDownload(activeTrack) },
                    onSelectSleepTimer = viewModel::setSleepTimer,
                    onSaveLyrics = { updated -> viewModel.updateLyrics(activeTrack.id, updated) },
                    onJumpToQueueIndex = viewModel::jumpToQueueIndex
                )
            }
        }
    }
}
