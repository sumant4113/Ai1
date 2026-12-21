package com.ai1.screens

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ai1.models.Note
import com.ai1.viewmodel.SearchMode
import com.ai1.viewmodel.SearchResultItem
import com.ai1.viewmodel.SearchUiState
import java.util.Locale

@Composable
fun YaadSearchScreen(
    uiState: SearchUiState,
    allNotes: List<Note>,
    onQueryChange: (String) -> Unit,
    onModeSelected: (SearchMode) -> Unit,
    onCheckModelClick: () -> Unit,
    onOpenNote: (Note) -> Unit,
    onToggleTestScreen: (Boolean) -> Unit,
    onNewProbeQuestionChange: (String) -> Unit,
    onNewProbeNoteSelected: (Long) -> Unit,
    onAddProbeClick: () -> Unit,
    onDeleteProbe: (Int) -> Unit,
    onRebuildChunkSize: (Int) -> Unit,
    onRunBenchmarkClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (uiState.showTestScreen) {
        TestSearchScreen(
            uiState = uiState,
            allNotes = allNotes,
            onBackClick = { onToggleTestScreen(false) },
            onQuestionChange = onNewProbeQuestionChange,
            onNoteSelected = onNewProbeNoteSelected,
            onAddProbeClick = onAddProbeClick,
            onDeleteProbe = onDeleteProbe,
            onRebuildChunkSize = onRebuildChunkSize,
            onRunClick = onRunBenchmarkClick,
            modifier = modifier
        )
        return
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Search notes",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
            TextButton(onClick = { onToggleTestScreen(true) }) {
                Text("Test my search")
            }
        }

        if (uiState.isModelMissing) {
            MissingEmbeddingCard(
                adbCommand = uiState.adbCommand,
                onCheckAgainClick = onCheckModelClick
            )
        }

        OutlinedTextField(
            value = uiState.query,
            onValueChange = onQueryChange,
            placeholder = { Text("Search by meaning or exact words…") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SearchMode.entries.forEach { mode ->
                FilterChip(
                    selected = uiState.mode == mode,
                    onClick = { onModeSelected(mode) },
                    label = { Text(mode.label) }
                )
            }
        }

        if (uiState.isIndexing) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                Text(
                    text = "Indexing your notes…",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }

        uiState.errorMessage?.let { err ->
            Text(text = err, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }

        if (uiState.isSearching) {
            Box(modifier = Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        } else if (uiState.query.isNotBlank() && uiState.results.isEmpty()) {
            Box(modifier = Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                Text(
                    text = "Nothing close to that. Try other words.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(uiState.results, key = { it.note.id }) { item ->
                    SearchHitCard(item = item, onClick = { onOpenNote(item.note) })
                }
            }
        }
    }
}

@Composable
private fun SearchHitCard(item: SearchResultItem, onClick: () -> Unit) {
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = item.note.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                item.note.date?.let { d ->
                    Text(
                        text = d,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Text(
                text = item.snippet,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )

            Text(
                text = String.format(Locale.US, "meaning %.2f · %d words", item.cosine, item.words),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
private fun TestSearchScreen(
    uiState: SearchUiState,
    allNotes: List<Note>,
    onBackClick: () -> Unit,
    onQuestionChange: (String) -> Unit,
    onNoteSelected: (Long) -> Unit,
    onAddProbeClick: () -> Unit,
    onDeleteProbe: (Int) -> Unit,
    onRebuildChunkSize: (Int) -> Unit,
    onRunClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var noteMenuExpanded by remember { mutableStateOf(false) }
    val selectedNoteTitle = allNotes.firstOrNull { it.id == uiState.newProbeNoteId }?.title ?: "Pick expected note"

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
                text = "Test my search",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
            TextButton(onClick = onBackClick) {
                Text("Back")
            }
        }

        // Chunk size switcher (200 / 600 / 1500)
        Text("Chunk size (rebuild index):", style = MaterialTheme.typography.labelLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(200, 600, 1500).forEach { size ->
                FilterChip(
                    selected = uiState.chunkMaxChars == size,
                    onClick = { onRebuildChunkSize(size) },
                    enabled = !uiState.isIndexing && !uiState.isRunningBench,
                    label = { Text("$size chars") }
                )
            }
        }
        if (uiState.isIndexing) {
            Text("Rebuilding index…", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
        }

        // Add probe form
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = uiState.newProbeQuestion,
                    onValueChange = onQuestionChange,
                    label = { Text("Test question") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Box {
                    OutlinedButton(
                        onClick = { noteMenuExpanded = true },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(selectedNoteTitle, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    DropdownMenu(
                        expanded = noteMenuExpanded,
                        onDismissRequest = { noteMenuExpanded = false }
                    ) {
                        allNotes.forEach { n ->
                            DropdownMenuItem(
                                text = { Text(n.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                onClick = {
                                    onNoteSelected(n.id)
                                    noteMenuExpanded = false
                                }
                            )
                        }
                    }
                }

                Button(
                    onClick = onAddProbeClick,
                    enabled = uiState.newProbeQuestion.isNotBlank() && uiState.newProbeNoteId != null,
                    modifier = Modifier.align(Alignment.End)
                ) {
                    Text("Add question")
                }
            }
        }

        // List of saved test questions
        val notesMap = allNotes.associateBy { it.id }
        Text("Test questions (${uiState.probes.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        uiState.probes.forEachIndexed { idx, p ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("${idx + 1}. ${p.question}", style = MaterialTheme.typography.bodyMedium)
                    Text(
                        text = "Expected: ${notesMap[p.noteId]?.title ?: "Note #${p.noteId}"}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                TextButton(onClick = { onDeleteProbe(idx) }) { Text("Remove") }
            }
        }

        Button(
            onClick = onRunClick,
            enabled = uiState.probes.isNotEmpty() && !uiState.isRunningBench && !uiState.isIndexing,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(if (uiState.isRunningBench) "Running Recall@5…" else "Run")
        }

        // Results table
        if (uiState.benchmarkRows.isNotEmpty()) {
            Card(
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp))
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Mode", fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        Text("Recall@5", fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        Text("Speed", fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    }
                    HorizontalDivider()
                    uiState.benchmarkRows.forEach { row ->
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(row.mode.label, modifier = Modifier.weight(1f))
                            Text(
                                text = String.format(Locale.US, "%.2f", row.recallAt5),
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF157447),
                                modifier = Modifier.weight(1f)
                            )
                            Text("${row.msPerSearch} ms", modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }

        // Failed questions
        if (uiState.failedProbes.isNotEmpty()) {
            Text("Missed in top 5 (Hybrid):", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            uiState.failedProbes.forEach { f ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text(f.question, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onErrorContainer)
                        Text("Expected: ${f.expectedTitle}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onErrorContainer)
                        Text(
                            text = "Top 5 returned: ${f.gotTitles.joinToString(", ").ifEmpty { "nothing" }}",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                }
            }
        }
    }
}