package com.ai1.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.ai1.models.Row as ReportRow
import com.ai1.viewmodel.HarnessUiState
import java.io.File
import java.util.Locale

@Composable
fun HarnessScreen(
    uiState: HarnessUiState,
    onToggleEngine: (String) -> Unit,
    onRefreshClick: () -> Unit,
    onDecrementRuns: () -> Unit,
    onIncrementRuns: () -> Unit,
    onRunClick: () -> Unit,
    onStopClick: () -> Unit,
    onExportCsv: () -> String,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val view = LocalView.current

    // Keep screen awake while benchmark runs
    DisposableEffect(uiState.isRunning) {
        view.keepScreenOn = uiState.isRunning
        onDispose { view.keepScreenOn = false }
    }

    val checkedCount = uiState.engineOptions.count { it.isChecked }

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
                text = "Inference harness",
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

        // Engine checkboxes
        Card(
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(8.dp)) {
                uiState.engineOptions.forEach { option ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = !uiState.isRunning) {
                                onToggleEngine(option.id)
                            }
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = option.isChecked,
                            onCheckedChange = { onToggleEngine(option.id) },
                            enabled = !uiState.isRunning
                        )
                        Text(
                            text = option.label,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        }

        // Runs per task stepper (3 to 10)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Runs per task",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onDecrementRuns,
                    enabled = !uiState.isRunning && uiState.runsPerTask > 3
                ) {
                    Text("-")
                }
                Text(
                    text = "${uiState.runsPerTask}",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                OutlinedButton(
                    onClick = onIncrementRuns,
                    enabled = !uiState.isRunning && uiState.runsPerTask < 10
                ) {
                    Text("+")
                }
            }
        }

        // Run / Stop buttons
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Button(
                onClick = onRunClick,
                enabled = checkedCount > 0 && !uiState.isRunning,
                modifier = Modifier.weight(1f)
            ) {
                Text(if (uiState.isRunning) "Running…" else "Run harness")
            }

            if (uiState.isRunning) {
                OutlinedButton(onClick = onStopClick) {
                    Text("Stop")
                }
            }
        }

        if (uiState.isRunning && uiState.progressText != null) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                Text(
                    text = uiState.progressText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }

        uiState.errorMessage?.let { error ->
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Error: $error",
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(12.dp)
                )
            }
        }

        // Cold starts above table
        if (uiState.reports.isNotEmpty()) {
            Card(
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "Cold start (prepare time)",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                    uiState.reports.forEach { report ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = report.engine,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = String.format(Locale.US, "%,d ms", report.prepareMs),
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }

            // Tables grouped by task
            uiState.groupedRows.forEach { (taskName, taskRows) ->
                TaskResultCard(taskName = taskName, rows = taskRows)
            }

            // Copy & Share CSV
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        val csv = onExportCsv()
                        if (csv.isNotEmpty()) {
                            clipboard.setText(AnnotatedString(csv))
                            Toast.makeText(context, "CSV copied", Toast.LENGTH_SHORT).show()
                        }
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Copy CSV")
                }

                Button(
                    onClick = {
                        val csv = onExportCsv()
                        if (csv.isNotEmpty()) {
                            val uri = saveCsvToCache(context, csv)
                            val intent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/csv"
                                putExtra(Intent.EXTRA_STREAM, uri)
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            context.startActivity(Intent.createChooser(intent, "Share Harness CSV"))
                        }
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Share CSV")
                }
            }
        }
    }
}

@Composable
private fun TaskResultCard(
    taskName: String,
    rows: List<ReportRow>
) {
    val highlight = rows.size >= 2
    val bestTtft = rows.mapNotNull { it.ttftMedian }.minOrNull()
    val bestSpeed = rows.mapNotNull { it.tpsMedian }.maxOrNull()
    val bestTotal = rows.mapNotNull { it.totalMedian }.minOrNull()
    val bestErrors = rows.minOfOrNull { it.errors }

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
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "Task: ${taskName.replaceFirstChar { it.uppercase() }}",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                // Header
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    HeaderCell("Engine", 140)
                    HeaderCell("First token (med/p90)", 130)
                    HeaderCell("Speed", 84)
                    HeaderCell("Total (med)", 90)
                    HeaderCell("Errors", 64)
                }
                HorizontalDivider()

                rows.forEach { row ->
                    val ttftText = if (row.ttftMedian != null) {
                        "${row.ttftMedian} / ${row.ttftP90 ?: row.ttftMedian} ms"
                    } else "-"
                    val speedText = row.tpsMedian?.let { String.format(Locale.US, "%.1f tok/s", it) } ?: "-"
                    val totalText = row.totalMedian?.let { String.format(Locale.US, "%,d ms", it) } ?: "-"
                    val errText = "${row.errors}/${row.runs}"

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        DataCell(row.engine, 140, isBest = false, isError = false)
                        DataCell(
                            ttftText, 130,
                            isBest = highlight && row.ttftMedian != null && row.ttftMedian == bestTtft,
                            isError = false
                        )
                        DataCell(
                            speedText, 84,
                            isBest = highlight && row.tpsMedian != null && row.tpsMedian == bestSpeed,
                            isError = false
                        )
                        DataCell(
                            totalText, 90,
                            isBest = highlight && row.totalMedian != null && row.totalMedian == bestTotal,
                            isError = false
                        )
                        DataCell(
                            errText, 64,
                            isBest = highlight && row.errors == bestErrors && rows.any { it.errors != bestErrors },
                            isError = row.errors > 0
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HeaderCell(text: String, widthDp: Int) {
    Text(
        text = text,
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.width(widthDp.dp)
    )
}

@Composable
private fun DataCell(
    text: String,
    widthDp: Int,
    isBest: Boolean,
    isError: Boolean
) {
    val bg = when {
        isError -> MaterialTheme.colorScheme.errorContainer
        isBest -> Color(0xFF157447).copy(alpha = 0.14f)
        else -> Color.Transparent
    }
    val fg = when {
        isError -> MaterialTheme.colorScheme.onErrorContainer
        isBest -> Color(0xFF157447)
        else -> MaterialTheme.colorScheme.onSurface
    }
    Box(
        modifier = Modifier
            .width(widthDp.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(bg)
            .padding(horizontal = 6.dp, vertical = 4.dp)
    ) {
        Text(
            text = text,
            fontSize = 12.sp,
            color = fg,
            fontWeight = if (isBest || isError) FontWeight.Bold else FontWeight.Normal,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

private fun saveCsvToCache(context: Context, csv: String): Uri {
    val file = File(context.cacheDir, "harness_results.csv")
    file.writeText(csv)
    return FileProvider.getUriForFile(
        context,
        "${context.packageName}.fileprovider",
        file
    )
}