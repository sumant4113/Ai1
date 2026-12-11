package com.ai1.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ai1.viewmodel.GeminiUiState

@Composable
fun GeminiScreen(
    uiState: GeminiUiState,
    onPromptChange: (String) -> Unit,
    onSendClick: () -> Unit,
    onCancelClick: () -> Unit,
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
            text = "Ask Gemini",
            style = MaterialTheme.typography.headlineSmall
        )

        OutlinedTextField(
            value = uiState.prompt,
            onValueChange = onPromptChange,
            label = { Text("Enter your prompt") },
            modifier = Modifier.fillMaxWidth(),
            enabled = !uiState.isLoading,
            minLines = 3
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (uiState.isLoading) {
                OutlinedButton(onClick = onCancelClick) {
                    Text("Cancel")
                }
            }

            Button(
                onClick = onSendClick,
                enabled = uiState.prompt.isNotBlank() && !uiState.isLoading,
                modifier = Modifier
            ) {
                Text("Send")
            }
        }

        if (uiState.isLoading) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                CircularProgressIndicator()
                Text(
                    text = if (uiState.reply == null) "Waiting for Gemini..." else "Streaming reply...",
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }

        uiState.errorMessage?.let { error ->
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.errorContainer
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = error,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = onSendClick,
                        enabled = !uiState.isLoading
                    ) {
                        Text("Retry")
                    }
                }
            }
        }

        if (uiState.reply != null || uiState.tokenCount != null) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Gemini Reply",
                            style = MaterialTheme.typography.titleMedium
                        )
                        uiState.tokenCount?.let { tokens ->
                            Text(
                                text = "Tokens: $tokens",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Text(
                        text = uiState.reply ?: "Generating reply...",
                        style = MaterialTheme.typography.bodyLarge
                    )

                    if (uiState.ttftMs != null || uiState.totalSeconds != null) {
                        Spacer(modifier = Modifier.height(20.dp))
                        val ttftText = uiState.ttftMs?.let { "$it ms" } ?: "..."
                        val totalText = uiState.totalSeconds?.let {
                            String.format(java.util.Locale.US, "%.2f s", it)
                        } ?: "..."

                        Text(
                            text = "TTFT: $ttftText * Total: $totalText",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}