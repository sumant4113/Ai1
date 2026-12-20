package com.ai1.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ai1.viewmodel.ComparedPair
import com.ai1.viewmodel.MeaningLabUiState
import java.util.Locale

@Composable
fun MeaningLabScreen(
    uiState: MeaningLabUiState,
    onTextAChange: (String) -> Unit,
    onTextBChange: (String) -> Unit,
    onCompareClick: () -> Unit,
    onRunBuiltInClick: () -> Unit,
    onCheckModelClick: () -> Unit,
    onToggleSameMeaning: (Long, Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "Meaning lab",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold
        )

        if (uiState.isModelMissing) {
            MissingEmbeddingCard(
                adbCommand = uiState.adbCommand,
                onCheckAgainClick = onCheckModelClick
            )
        }

        OutlinedTextField(
            value = uiState.textA,
            onValueChange = onTextAChange,
            label = { Text("Sentence A") },
            enabled = !uiState.isLoading,
            modifier = Modifier.fillMaxWidth()
        )

        OutlinedTextField(
            value = uiState.textB,
            onValueChange = onTextBChange,
            label = { Text("Sentence B") },
            enabled = !uiState.isLoading,
            modifier = Modifier.fillMaxWidth()
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Button(
                onClick = onCompareClick,
                enabled = uiState.textA.isNotBlank() && uiState.textB.isNotBlank() && !uiState.isLoading,
                modifier = Modifier.weight(1f)
            ) {
                Text(if (uiState.isLoading) "Running…" else "Compare")
            }

            OutlinedButton(
                onClick = onRunBuiltInClick,
                enabled = !uiState.isLoading
            ) {
                Text("Run 8 pairs")
            }
        }

        if (uiState.isLoading) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                Text(
                    text = "Loading EmbeddingGemma & computing vectors…",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        uiState.errorMessage?.let { error ->
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = error,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.padding(12.dp)
                )
            }
        }

        uiState.latestScore?.let { score ->
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Similarity score", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = String.format(Locale.US, "%.2f", score),
                            fontSize = 26.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    LinearProgressIndicator(
                        progress = { score.coerceIn(0f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(10.dp)
                            .clip(RoundedCornerShape(5.dp))
                    )
                }
            }
        }

        if (uiState.history.isNotEmpty()) {
            // Lowest SAME & Highest diff summary at top/bottom
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text("Lowest SAME", style = MaterialTheme.typography.labelSmall)
                        Text(
                            text = uiState.lowestSame?.let { String.format(Locale.US, "%.2f", it) } ?: "—",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF157447)
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("Highest different", style = MaterialTheme.typography.labelSmall)
                        Text(
                            text = uiState.highestDifferent?.let { String.format(Locale.US, "%.2f", it) } ?: "—",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFFB3541E)
                        )
                    }
                }
            }

            Text(
                text = "Compared pairs (highest first)",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )

            uiState.history.forEach { pair ->
                PairHistoryRow(pair = pair, onToggle = onToggleSameMeaning)
            }
        }
    }
}

@Composable
private fun PairHistoryRow(
    pair: ComparedPair,
    onToggle: (Long, Boolean) -> Unit
) {
    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp))
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = String.format(Locale.US, "%.2f", pair.score),
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (pair.sameMeaning) Color(0xFF157447) else Color(0xFFB3541E)
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text("Same meaning", style = MaterialTheme.typography.labelMedium)
                    Switch(
                        checked = pair.sameMeaning,
                        onCheckedChange = { onToggle(pair.id, it) }
                    )
                }
            }
            Text(text = "A: ${pair.textA}", style = MaterialTheme.typography.bodySmall)
            Text(text = "B: ${pair.textB}", style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
fun MissingEmbeddingCard(
    adbCommand: String,
    onCheckAgainClick: (() -> Unit)? = null
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "Embedding model missing",
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onErrorContainer
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFF1E1E1E))
                    .padding(10.dp)
            ) {
                Text(
                    text = adbCommand,
                    color = Color(0xFFA6E3A1),
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp
                )
            }
            if (onCheckAgainClick != null) {
                OutlinedButton(onClick = onCheckAgainClick) {
                    Text("Check again")
                }
            }
        }
    }
}