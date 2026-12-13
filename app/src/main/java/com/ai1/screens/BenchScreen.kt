package com.ai1.screens

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ai1.viewmodel.BenchColumnResult
import com.ai1.viewmodel.BenchUiState
import java.util.Locale

@Composable
fun BenchScreen(
    uiState: BenchUiState,
    onToggleFile: (String) -> Unit,
    onRefreshClick: () -> Unit,
    onRunBenchClick: () -> Unit,
    onFormatCopyText: () -> String,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val checkedCount = uiState.modelFiles.count { it.isChecked }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Model bench",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
            TextButton(
                onClick = onRefreshClick,
                enabled = !uiState.isRunning
            ) {
                Text("Refresh")
            }
        }

        // Model files list
        if (uiState.modelFiles.isEmpty()) {
            Text(
                text = "No .litertlm files found in app files folder.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(8.dp)) {
                    uiState.modelFiles.forEach { item ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(enabled = !uiState.isRunning) {
                                    onToggleFile(item.file.path)
                                }
                                .padding(horizontal = 4.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Checkbox(
                                    checked = item.isChecked,
                                    onCheckedChange = { onToggleFile(item.file.path) },
                                    enabled = !uiState.isRunning
                                )
                                Text(
                                    text = item.name,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                text = "${item.sizeMb} MB",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(end = 8.dp)
                            )
                        }
                    }
                }
            }
        }

        // Show adb push hint if fewer than 2 files
        if (uiState.modelFiles.size < 2) {
            Card(
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Push at least 2 .litertlm models to compare:",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xFF1E1E1E))
                            .padding(10.dp)
                    ) {
                        Text(
                            text = uiState.adbCommand,
                            color = Color(0xFFA6E3A1),
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp
                        )
                    }
                }
            }
        }

        // Run button
        Button(
            onClick = onRunBenchClick,
            enabled = checkedCount > 0 && !uiState.isRunning,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(if (uiState.isRunning) "Benchmark running…" else "Run bench")
        }

        // Progress indicator
        if (uiState.isRunning && uiState.progressText != null) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(vertical = 4.dp)
            ) {
                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                Text(
                    text = uiState.progressText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Medium
                )
            }
        }

        // Results Table
        if (uiState.results.isNotEmpty()) {
            BenchResultsTable(results = uiState.results)

            uiState.results.forEach { col ->
                val failures = col.bench?.failures.orEmpty()
                if (failures.isNotEmpty()) {
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "Failed probes for ${col.name}:",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold
                            )
                            failures.forEach { failText ->
                                Text(
                                    text = failText,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            uiState.comparisonSummary?.let { summary ->
                Text(
                    text = summary,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFF157447)
                )
            }

            OutlinedButton(
                onClick = {
                    val text = onFormatCopyText()
                    if (text.isNotEmpty()) {
                        clipboard.setText(AnnotatedString(text))
                        Toast.makeText(context, "Results copied to clipboard", Toast.LENGTH_SHORT).show()
                    }
                },
                enabled = !uiState.isRunning,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Copy results")
            }
        }
    }
}

@Composable
private fun BenchResultsTable(results: List<BenchColumnResult>) {
    val validBenches = results.mapNotNull { it.bench }
    val showHighlights = validBenches.size >= 2

    val minFileMb = validBenches.minOfOrNull { it.fileMb }
    val minLoadMs = validBenches.minOfOrNull { it.loadMs }
    val minRamMb = validBenches.minOfOrNull { it.ramMb }
    val maxPassed = validBenches.maxOfOrNull { it.passed }
    val maxSpeed = validBenches.maxOfOrNull { it.tokensPerSecond }

    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // File row
            BenchTableRow(
                label = "File",
                cells = results.map { col ->
                    val isBest = showHighlights && col.bench != null && col.bench.fileMb == minFileMb
                    CellData("${col.name}\n(${col.fileMb} MB)", isBest, isError = false)
                }
            )
            HorizontalDivider()

            // Backend row
            BenchTableRow(
                label = "Backend",
                cells = results.map { col ->
                    val text = col.bench?.backend ?: (col.error ?: "Error")
                    CellData(text, isBest = false, isError = col.bench == null)
                }
            )
            HorizontalDivider()

            // Load time row
            BenchTableRow(
                label = "Load time",
                cells = results.map { col ->
                    val b = col.bench
                    val isBest = showHighlights && b != null && b.loadMs == minLoadMs
                    val text = b?.let { String.format(Locale.US, "%,d ms", it.loadMs) } ?: "-"
                    CellData(text, isBest, isError = false)
                }
            )
            HorizontalDivider()

            // Memory row
            BenchTableRow(
                label = "Memory",
                cells = results.map { col ->
                    val b = col.bench
                    val isBest = showHighlights && b != null && b.ramMb == minRamMb
                    val text = b?.let { "+${it.ramMb} MB" } ?: "-"
                    CellData(text, isBest, isError = false)
                }
            )
            HorizontalDivider()

            // Probes passed row
            BenchTableRow(
                label = "Probes",
                cells = results.map { col ->
                    val b = col.bench
                    val isBest = showHighlights && b != null && b.passed == maxPassed
                    val text = b?.let { "${it.passed}/${it.total}" } ?: "-"
                    CellData(text, isBest, isError = false)
                }
            )
            HorizontalDivider()

            // Speed row
            BenchTableRow(
                label = "Speed",
                cells = results.map { col ->
                    val b = col.bench
                    val isBest = showHighlights && b != null && b.tokensPerSecond == maxSpeed
                    val text = b?.let { String.format(Locale.US, "%.1f tok/s", it.tokensPerSecond) } ?: "-"
                    CellData(text, isBest, isError = false)
                }
            )
        }
    }
}

private data class CellData(val text: String, val isBest: Boolean, val isError: Boolean)

@Composable
private fun BenchTableRow(
    label: String,
    cells: List<CellData>
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(84.dp)
        )

        cells.forEach { cell ->
            val bg = when {
                cell.isError -> MaterialTheme.colorScheme.errorContainer
                cell.isBest -> Color(0xFF157447).copy(alpha = 0.14f)
                else -> Color.Transparent
            }
            val textColor = when {
                cell.isError -> MaterialTheme.colorScheme.onErrorContainer
                cell.isBest -> Color(0xFF157447)
                else -> MaterialTheme.colorScheme.onSurface
            }

            Box(
                modifier = Modifier
                    .width(126.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(bg)
                    .padding(horizontal = 8.dp, vertical = 6.dp)
            ) {
                Text(
                    text = cell.text,
                    color = textColor,
                    fontSize = 13.sp,
                    fontWeight = if (cell.isBest || cell.isError) FontWeight.Bold else FontWeight.Normal,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}