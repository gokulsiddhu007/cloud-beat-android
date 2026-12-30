package com.cloudbeat.app.ui.screens

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.LibraryAdd
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.cloudbeat.app.data.importing.ImportedTrackItem
import com.cloudbeat.app.data.importing.PlaylistImporter
import com.cloudbeat.app.ui.state.MainUiState

private const val MAX_IMPORT_BYTES = 5 * 1024 * 1024 // 5 MB text file limit

@Composable
fun ImportPlaylistScreen(
    uiState: MainUiState,
    onBack: () -> Unit,
    onImport: (
        name: String,
        description: String,
        items: List<ImportedTrackItem>,
        source: String,
        onCreated: (String) -> Unit
    ) -> Unit,
    onImportedNavigate: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var rawText by remember { mutableStateOf("") }
    var pickedFileName by remember { mutableStateOf<String?>(null) }
    var fileError by remember { mutableStateOf<String?>(null) }
    var selectedPlaylistIndex by remember { mutableIntStateOf(0) }
    var playlistName by remember { mutableStateOf("") }
    var playlistDesc by remember { mutableStateOf("Imported from Spotify playlist metadata") }

    val parsedPlaylists = remember(rawText, pickedFileName) {
        PlaylistImporter.parseAuto(rawText, pickedFileName)
    }

    val safeIndex = selectedPlaylistIndex.coerceIn(0, (parsedPlaylists.size - 1).coerceAtLeast(0))
    val activeParsed = parsedPlaylists.getOrNull(safeIndex)

    LaunchedEffect(activeParsed?.suggestedName, safeIndex) {
        if (activeParsed != null && (playlistName.isBlank() || parsedPlaylists.size > 1)) {
            playlistName = activeParsed.suggestedName
        }
    }

    val matchPreview = remember(activeParsed, uiState.tracks) {
        if (activeParsed == null) null
        else PlaylistImporter.matchItemsLocally(activeParsed.items, uiState.tracks)
    }

    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            readTextFile(context, uri)
                .onSuccess { (name, content) ->
                    fileError = null
                    pickedFileName = name
                    selectedPlaylistIndex = 0
                    playlistName = ""
                    rawText = content
                }
                .onFailure { err ->
                    fileError = err.message ?: "Could not read file."
                }
        }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back",
                        tint = MaterialTheme.colorScheme.onBackground
                    )
                }
                Text(
                    text = "Import Spotify Playlist",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }
        }

        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "Supported formats (metadata only)",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "• Exportify CSV (Track Name, Artist Name(s), Album Name)\n• Spotify Data Export JSON (Playlist1.json)\n• Plain text list (one \"Song - Artist\" per line)",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedButton(
                    onClick = { filePicker.launch(arrayOf("*/*")) },
                    shape = RoundedCornerShape(50),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.FileOpen, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = pickedFileName?.let { "Loaded: $it" } ?: "Pick CSV or JSON file",
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                fileError?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
            }
        }

        item {
            OutlinedTextField(
                value = rawText,
                onValueChange = {
                    rawText = it
                    if (it.isBlank()) pickedFileName = null
                },
                label = { Text("Or paste CSV, JSON, or tracklist here") },
                placeholder = { Text("Midnight Drive - Luna Vance\nDesert Echoes - Tariq Noor") },
                minLines = 4,
                maxLines = 8,
                modifier = Modifier.fillMaxWidth()
            )
        }

        if (parsedPlaylists.size > 1) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Detected ${parsedPlaylists.size} playlists — pick one to import",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        itemsIndexed(parsedPlaylists) { idx, pl ->
                            FilterChip(
                                selected = idx == safeIndex,
                                onClick = { selectedPlaylistIndex = idx },
                                label = { Text("${pl.suggestedName} (${pl.items.size})") },
                                colors = FilterChipDefaults.filterChipColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                    labelColor = MaterialTheme.colorScheme.onBackground,
                                    selectedContainerColor = MaterialTheme.colorScheme.primary,
                                    selectedLabelColor = Color.Black
                                ),
                                border = null,
                                shape = RoundedCornerShape(50)
                            )
                        }
                    }
                }
            }
        }

        if (activeParsed != null && matchPreview != null) {
            item {
                OutlinedTextField(
                    value = playlistName,
                    onValueChange = { playlistName = it },
                    label = { Text("Playlist name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            item {
                OutlinedTextField(
                    value = playlistDesc,
                    onValueChange = { playlistDesc = it },
                    label = { Text("Description") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surface)
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Preview • ${activeParsed.formatLabel}",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                            Text(
                                "${matchPreview.matchedTracks.size} matched",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            Icon(Icons.Rounded.CloudUpload, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
                            Text(
                                "${matchPreview.missingItems.size} missing to upload",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    activeParsed.items.take(6).forEach { item ->
                        val isMatched = matchPreview.matchedTracks.any {
                            PlaylistImporter.normalizeForMatch(it.title) == PlaylistImporter.normalizeForMatch(item.title)
                        }
                        Text(
                            text = "${if (isMatched) "✓" else "•"} ${item.title} — ${item.artist}",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (isMatched) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (activeParsed.items.size > 6) {
                        Text(
                            text = "...and ${activeParsed.items.size - 6} more tracks",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        uiState.importError?.let { err ->
            item {
                Text(err, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }
        }

        item {
            Spacer(modifier = Modifier.height(4.dp))
            Button(
                onClick = {
                    val target = activeParsed ?: return@Button
                    val source = when {
                        target.formatLabel.contains("CSV") -> "spotify-csv"
                        target.formatLabel.contains("JSON") -> "spotify-json"
                        else -> "spotify-text"
                    }
                    onImport(
                        playlistName.ifBlank { target.suggestedName },
                        playlistDesc,
                        target.items,
                        source,
                        onImportedNavigate
                    )
                },
                enabled = activeParsed != null && !uiState.isImporting,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
            ) {
                if (uiState.isImporting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                } else {
                    Icon(Icons.Rounded.LibraryAdd, contentDescription = null)
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text("Import Playlist", fontWeight = FontWeight.Bold)
            }
        }
    }
}

private fun readTextFile(context: Context, uri: Uri): Result<Pair<String, String>> = runCatching {
    var name = "playlist.txt"
    var size = -1L
    context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
        if (cursor.moveToFirst()) {
            val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
            if (nameIdx >= 0) name = cursor.getString(nameIdx) ?: name
            if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) size = cursor.getLong(sizeIdx)
        }
    }
    if (size > MAX_IMPORT_BYTES) {
        throw IllegalArgumentException("File exceeds 5 MB limit.")
    }
    val stream = context.contentResolver.openInputStream(uri)
        ?: throw IllegalArgumentException("Cannot open selected file.")
    val bytes = stream.use { input ->
        val out = ArrayList<Byte>()
        val buf = ByteArray(16 * 1024)
        var total = 0
        while (true) {
            val read = input.read(buf)
            if (read == -1) break
            total += read
            if (total > MAX_IMPORT_BYTES) {
                throw IllegalArgumentException("File exceeds 5 MB limit.")
            }
            for (i in 0 until read) out.add(buf[i])
        }
        out.toByteArray()
    }
    name to bytes.toString(Charsets.UTF_8)
}
