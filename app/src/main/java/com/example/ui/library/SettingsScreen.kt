package com.example.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.domain.model.PenConfig
import com.example.domain.model.PenType
import com.example.domain.model.ReadingMode
import com.example.domain.model.ThemeMode
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(
    uiState: LibraryUiState,
    onSetThemeMode: (ThemeMode) -> Unit,
    onSetDefaultReadingMode: (ReadingMode) -> Unit,
    onSetStylusOnlyMode: (Boolean) -> Unit,
    onSetRestoreLastDocument: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val prefs = uiState.preferences

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Column {
                Text("Workspace Settings", style = MaterialTheme.typography.displaySmall)
                Text(
                    "Smart PDF — PDF workspace and reading tools",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        item {
            SettingsCard("Appearance") {
                Text("Theme Mode", style = MaterialTheme.typography.titleSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ThemeMode.entries.forEach { mode ->
                        FilterChip(
                            selected = prefs.themeMode == mode,
                            onClick = { onSetThemeMode(mode) },
                            label = { Text(mode.name.lowercase().replaceFirstChar { it.uppercase() }) }
                        )
                    }
                }
            }
        }

        item {
            SettingsCard("Reader & Stylus Behavior") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text("Stylus-Only Drawing (Palm Rejection)", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "Finger always scrolls & zooms; stylus writes cleanly",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = prefs.stylusOnlyMode,
                        onCheckedChange = onSetStylusOnlyMode
                    )
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text("Restore Last Opened Document", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "Automatically reopen your active study PDF on launch",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = prefs.restoreLastDocument,
                        onCheckedChange = onSetRestoreLastDocument
                    )
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                Text("Default Page Layout", style = MaterialTheme.typography.titleSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = prefs.defaultReadingMode == ReadingMode.CONTINUOUS,
                        onClick = { onSetDefaultReadingMode(ReadingMode.CONTINUOUS) },
                        label = { Text("Continuous Scroll") }
                    )
                    FilterChip(
                        selected = prefs.defaultReadingMode == ReadingMode.SINGLE_PAGE,
                        onClick = { onSetDefaultReadingMode(ReadingMode.SINGLE_PAGE) },
                        label = { Text("Single Page") }
                    )
                }
            }
        }

        item {
            SettingsCard("Saved Pen Profiles (Auto-Synced)") {
                Text(
                    "Each pen retains its own independent color, thickness, and opacity:",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                PenType.entries.forEach { penType ->
                    val cfg = prefs.penConfigs[penType] ?: PenConfig(penType)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(14.dp)
                                    .clip(CircleShape)
                                    .background(Color(cfg.colorArgb))
                                    .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(penType.displayName, style = MaterialTheme.typography.bodyMedium)
                        }
                        Text(
                            text = "${String.format("%.1f", cfg.strokeWidthPx)} px • ${(cfg.opacity * 100).roundToInt()}%",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        item {
            val totalMb = uiState.documents.sumOf { it.fileSizeBytes } / (1024f * 1024f)
            SettingsCard("Local Storage & Data Safety") {
                Text(
                    text = "${uiState.documents.size} PDFs stored locally (${String.format("%.2f", totalMb)} MB)",
                    style = MaterialTheme.typography.bodyMedium
                )
                Text(
                    text = "All annotations, bookmarks, study notes, and pen configurations are automatically saved to the local Room & DataStore database in real time.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun SettingsCard(title: String, content: @Composable () -> Unit) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            content()
        }
    }
}
