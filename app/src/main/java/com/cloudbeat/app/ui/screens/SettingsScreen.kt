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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.cloudbeat.app.data.model.FormatUtils
import com.cloudbeat.app.ui.state.MainUiState
import com.cloudbeat.app.ui.theme.BgBase
import com.cloudbeat.app.ui.theme.BgElevated
import com.cloudbeat.app.ui.theme.BrandGreen
import com.cloudbeat.app.ui.theme.DangerRed
import com.cloudbeat.app.ui.theme.DividerSubtle
import com.cloudbeat.app.ui.theme.TextPrimary
import com.cloudbeat.app.ui.theme.TextSecondary

@Composable
fun SettingsScreen(
    uiState: MainUiState,
    onBack: () -> Unit,
    onSaveAndTest: (String, String) -> Unit,
    onSetOfflineOnly: (Boolean) -> Unit,
    onSetAutoCache: (Boolean) -> Unit,
    onClearStreamCache: () -> Unit,
    onClearOfflineDownloads: () -> Unit,
    onRefreshStorage: () -> Unit,
    modifier: Modifier = Modifier
) {
    var serverUrl by remember(uiState.settings.serverUrl) { mutableStateOf(uiState.settings.serverUrl) }
    var apiKey by remember(uiState.settings.apiKey) { mutableStateOf(uiState.settings.apiKey) }
    var showKey by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) { onRefreshStorage() }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(BgBase),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 156.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back",
                        tint = TextPrimary
                    )
                }
                Text(
                    text = "Settings",
                    style = MaterialTheme.typography.headlineMedium,
                    color = TextPrimary
                )
            }
        }

        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(BgElevated)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Cloudflare Worker Server",
                    style = MaterialTheme.typography.titleLarge,
                    color = TextPrimary
                )
                Text(
                    text = "Enter your deployed Worker URL (e.g. https://cloud-beat-worker.your-name.workers.dev) and optional API key.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
                OutlinedTextField(
                    value = serverUrl,
                    onValueChange = { serverUrl = it },
                    label = { Text("Worker URL") },
                    placeholder = { Text("https://cloud-beat-worker.workers.dev") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = apiKey,
                    onValueChange = { apiKey = it },
                    label = { Text("API Key (Bearer token)") },
                    singleLine = true,
                    visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showKey = !showKey }) {
                            Icon(
                                imageVector = if (showKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = if (showKey) "Hide key" else "Show key"
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = { onSaveAndTest(serverUrl, apiKey) },
                    enabled = !uiState.isTestingConnection,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = BrandGreen,
                        contentColor = Color.Black
                    ),
                    shape = RoundedCornerShape(50),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (uiState.isTestingConnection) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = Color.Black
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                    }
                    Text("Save & Test Connection", fontWeight = FontWeight.Bold)
                }
                uiState.connectionStatus?.let { status ->
                    val ok = status.startsWith("Connected")
                    Text(
                        text = status,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (ok) BrandGreen else DangerRed
                    )
                }
            }
        }

        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(BgElevated)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Playback & Caching",
                    style = MaterialTheme.typography.titleLarge,
                    color = TextPrimary
                )
                ToggleSettingRow(
                    title = "Offline-only mode",
                    subtitle = "Play only downloaded tracks without contacting Cloudflare.",
                    checked = uiState.settings.offlineOnly,
                    onCheckedChange = onSetOfflineOnly
                )
                HorizontalDivider(color = DividerSubtle)
                ToggleSettingRow(
                    title = "Auto-cache streamed audio",
                    subtitle = "Keep up to 500 MB of recently streamed songs cached locally.",
                    checked = uiState.settings.autoCache,
                    onCheckedChange = onSetAutoCache
                )
            }
        }

        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(BgElevated)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Local Storage",
                    style = MaterialTheme.typography.titleLarge,
                    color = TextPrimary
                )
                StorageStatRow(
                    label = "Streaming cache",
                    value = FormatUtils.formatBytes(uiState.storageStats.cacheBytes)
                )
                StorageStatRow(
                    label = "Offline downloads (${uiState.storageStats.downloadedCount} tracks)",
                    value = FormatUtils.formatBytes(uiState.storageStats.offlineBytes)
                )
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onClearStreamCache,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(50)
                    ) {
                        Text("Clear cache", color = TextPrimary)
                    }
                    OutlinedButton(
                        onClick = onClearOfflineDownloads,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(50)
                    ) {
                        Icon(
                            Icons.Rounded.DeleteSweep,
                            contentDescription = null,
                            tint = DangerRed,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Delete offline", color = DangerRed)
                    }
                }
            }
        }
    }
}

@Composable
private fun ToggleSettingRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.Black,
                checkedTrackColor = BrandGreen
            )
        )
    }
}

@Composable
private fun StorageStatRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
        Text(value, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
    }
}
