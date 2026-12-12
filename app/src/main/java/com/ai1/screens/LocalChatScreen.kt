package com.ai1.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ai1.viewmodel.LocalChatMessage
import com.ai1.viewmodel.LocalChatUiState
import com.ai1.viewmodel.LocalModelStatus
import java.util.Locale

@Composable
fun LocalChatScreen(
    uiState: LocalChatUiState,
    onInputChange: (String) -> Unit,
    onLoadClick: () -> Unit,
    onSendClick: () -> Unit,
    onStopClick: () -> Unit,
    onNewChatClick: () -> Unit,
    onCheckFileClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val listState = rememberLazyListState()

    LaunchedEffect(uiState.messages.lastOrNull()?.text, uiState.messages.lastOrNull()?.stats) {
        if (uiState.messages.isNotEmpty()) {
            listState.animateScrollToItem(uiState.messages.lastIndex)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp)
            .imePadding(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Top model card
        ModelStatusCard(
            status = uiState.modelStatus,
            onLoadClick = onLoadClick,
            onNewChatClick = onNewChatClick,
            onCheckFileClick = onCheckFileClick
        )

        // Error message banner
        uiState.errorMessage?.let { error ->
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Error: $error",
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(12.dp)
                )
            }
        }

        // Messages list
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(uiState.messages, key = { it.id }) { message ->
                LocalChatMessageBubble(message = message)
            }
        }

        // Input bottom bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val isModelReady = uiState.modelStatus is LocalModelStatus.Loaded

            OutlinedTextField(
                value = uiState.inputText,
                onValueChange = onInputChange,
                placeholder = {
                    Text(if (isModelReady) "Ask Gemma on-device…" else "Load model above first")
                },
                enabled = isModelReady && !uiState.isStreaming,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.weight(1f),
                maxLines = 4
            )

            if (uiState.isStreaming) {
                OutlinedButton(onClick = onStopClick) {
                    Text("Stop")
                }
            } else {
                Button(
                    onClick = onSendClick,
                    enabled = isModelReady && uiState.inputText.isNotBlank()
                ) {
                    Text("Send")
                }
            }
        }
    }
}

@Composable
private fun ModelStatusCard(
    status: LocalModelStatus,
    onLoadClick: () -> Unit,
    onNewChatClick: () -> Unit,
    onCheckFileClick: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            when (status) {
                is LocalModelStatus.MissingFile -> {
                    Text(
                        text = "Model file not found (gemma.litertlm)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.error
                    )
                    Text(
                        text = "Connect phone and run from terminal:",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xFF1E1E1E))
                            .padding(10.dp)
                    ) {
                        Text(
                            text = status.adbCommand,
                            color = Color(0xFFA6E3A1),
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp
                        )
                    }
                    Button(
                        onClick = onCheckFileClick,
                        modifier = Modifier.align(Alignment.End)
                    ) {
                        Text("Check again")
                    }
                }
                is LocalModelStatus.NotLoaded -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "Model not loaded",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "gemma.litertlm found on device",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Button(onClick = onLoadClick) {
                            Text("Load")
                        }
                    }
                }
                is LocalModelStatus.Loading -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
                        Column {
                            Text(
                                text = "Loading…",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Initializing weights (can take ~10 seconds)",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                is LocalModelStatus.Loaded -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "Gemma · ${status.backend}",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = String.format(Locale.US, "Loaded in %,d ms", status.loadTimeMs),
                                fontSize = 12.sp,
                                color = Color(0xFF157447),
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        OutlinedButton(onClick = onNewChatClick) {
                            Text("New chat")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LocalChatMessageBubble(message: LocalChatMessage) {
    val isUser = message.isUser
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (isUser) Alignment.End else Alignment.Start
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(0.85f)
                .clip(RoundedCornerShape(14.dp))
                .background(
                    if (isUser) Color(0xFF157447) else MaterialTheme.colorScheme.surfaceVariant
                )
                .border(
                    width = if (isUser) 0.dp else 1.dp,
                    color = if (isUser) Color.Transparent else MaterialTheme.colorScheme.outlineVariant,
                    shape = RoundedCornerShape(14.dp)
                )
                .padding(12.dp)
        ) {
            Text(
                text = if (message.text.isEmpty() && !isUser) "…" else message.text,
                fontSize = 15.sp,
                color = if (isUser) Color.White else MaterialTheme.colorScheme.onSurface,
                lineHeight = 21.sp
            )
        }

        if (!isUser && message.stats != null) {
            Spacer(modifier = Modifier.height(4.dp))
            val speed = String.format(Locale.US, "%.1f", message.stats.tokensPerSecond)
            Text(
                text = "First token ${message.stats.firstTokenMs} ms · ≈ $speed tokens/s",
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 4.dp)
            )
        }
    }
}