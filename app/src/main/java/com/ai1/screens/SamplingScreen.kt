package com.ai1.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ai1.viewmodel.SamplingUiState
import com.ai1.viewmodel.WordBarItem
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun SamplingScreen(
    uiState: SamplingUiState,
    onTemperatureChange: (Float) -> Unit,
    onTopKChange: (Int) -> Unit,
    onTopPChange: (Float) -> Unit,
    onPickTwentyClick: () -> Unit,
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
            text = "Sampling playground",
            style = MaterialTheme.typography.headlineSmall
        )

        Card(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = "The best thing about Android is that it's ___",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(16.dp)
            )
        }

        // Temperature slider (0.1 to 2.0)
        Column {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Temperature", style = MaterialTheme.typography.labelLarge)
                Text(
                    text = String.format(Locale.US, "%.2f", uiState.temperature),
                    style = MaterialTheme.typography.labelLarge
                )
            }
            Slider(
                value = uiState.temperature,
                onValueChange = onTemperatureChange,
                valueRange = 0.1f..2.0f
            )
        }

        // Top-K slider (1 to 6, whole numbers)
        Column {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Top-K", style = MaterialTheme.typography.labelLarge)
                Text(
                    text = "${uiState.topK}",
                    style = MaterialTheme.typography.labelLarge
                )
            }
            Slider(
                value = uiState.topK.toFloat(),
                onValueChange = { onTopKChange(it.roundToInt()) },
                valueRange = 1f..6f,
                steps = 4
            )
        }

        // Top-P slider (0.1 to 1.0)
        Column {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Top-P", style = MaterialTheme.typography.labelLarge)
                Text(
                    text = String.format(Locale.US, "%.2f", uiState.topP),
                    style = MaterialTheme.typography.labelLarge
                )
            }
            Slider(
                value = uiState.topP,
                onValueChange = onTopPChange,
                valueRange = 0.1f..1.0f
            )
        }

        // Probability bars
        Text(
            text = "Next-word probabilities",
            style = MaterialTheme.typography.titleSmall
        )

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            uiState.bars.forEach { item ->
                ProbabilityBarRow(item = item)
            }
        }

        Spacer(modifier = Modifier.height(4.dp))

        Button(
            onClick = onPickTwentyClick,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Pick 20 words")
        }

        if (uiState.pickCounts.isNotEmpty()) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "Picked 20 times:",
                        style = MaterialTheme.typography.titleSmall
                    )
                    uiState.pickCounts.forEach { (word, count) ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(text = word, style = MaterialTheme.typography.bodyMedium)
                            Text(
                                text = "$count",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ProbabilityBarRow(item: WordBarItem) {
    val barColor = if (item.isIncluded) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.outlineVariant
    }
    val textColor = if (item.isIncluded) {
        MaterialTheme.colorScheme.onSurface
    } else {
        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = item.word,
            color = textColor,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.width(88.dp)
        )

        Box(
            modifier = Modifier
                .weight(1f)
                .height(20.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(item.probability.toFloat().coerceIn(0f, 1f))
                    .clip(RoundedCornerShape(6.dp))
                    .background(barColor)
            )
        }

        Spacer(modifier = Modifier.width(8.dp))

        Text(
            text = String.format(Locale.US, "%.1f%%", item.probability * 100.0),
            color = textColor,
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.width(52.dp)
        )
    }
}