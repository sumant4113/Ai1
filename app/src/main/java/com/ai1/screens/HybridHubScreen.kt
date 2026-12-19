package com.ai1.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ai1.routing.CloudPolicy
import com.ai1.routing.Decision
import com.ai1.routing.Kind
import com.ai1.viewmodel.HybridUiState
import com.google.android.gms.common.util.CollectionUtils.listOf
import java.util.Locale

@Composable
fun HybridHubScreen(
    uiState: HybridUiState,
    onKindSelected: (Kind) -> Unit,
    onPromptChange: (String) -> Unit,
    onPrivateChange: (Boolean) -> Unit,
    onCloudPolicyChange: (CloudPolicy) -> Unit,
    onSendClick: () -> Unit,
    onGoToModelDownload: () -> Unit,
    modifier: Modifier = Modifier
) {
    var subTab by rememberSaveable { mutableIntStateOf(0) }
    val subTabs = listOf("Chat", "Route log (${uiState.decisions.size})", "Settings")

    Column(modifier = modifier.fillMaxSize()) {
        TabRow(selectedTabIndex = subTab) {
            subTabs.forEachIndexed { index, title ->
                Tab(
                    selected = subTab == index,
                    onClick = { subTab = index },
                    text = { Text(title, fontSize = 13.sp) }
                )
            }
        }

        when (subTab) {
            0 -> HybridChatScreen(
                uiState = uiState,
                onKindSelected = onKindSelected,
                onPromptChange = onPromptChange,
                onPrivateChange = onPrivateChange,
                onSendClick = onSendClick,
                onOpenSettings = { subTab = 2 },
                onGoToModelDownload = onGoToModelDownload
            )
            1 -> RouteLogScreen(decisions = uiState.decisions)
            else -> HybridSettingsScreen(
                selectedPolicy = uiState.cloudPolicy,
                onPolicySelected = onCloudPolicyChange
            )
        }
    }
}

@Composable
fun HybridChatScreen(
    uiState: HybridUiState,
    onKindSelected: (Kind) -> Unit,
    onPromptChange: (String) -> Unit,
    onPrivateChange: (Boolean) -> Unit,
    onSendClick: () -> Unit,
    onOpenSettings: () -> Unit,
    onGoToModelDownload: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp)
            .imePadding()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Task picker
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Kind.entries.forEach { kind ->
                FilterChip(
                    selected = uiState.selectedKind == kind,
                    onClick = { onKindSelected(kind) },
                    enabled = !uiState.isGenerating,
                    label = { Text(kind.label) }
                )
            }
        }

        OutlinedTextField(
            value = uiState.prompt,
            onValueChange = onPromptChange,
            label = { Text("Enter prompt") },
            enabled = !uiState.isGenerating,
            minLines = 3,
            maxLines = 6,
            modifier = Modifier.fillMaxWidth()
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Keep this private",
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium
            )
            Switch(
                checked = uiState.isPrivate,
                onCheckedChange = onPrivateChange,
                enabled = !uiState.isGenerating
            )
        }

        Button(
            onClick = onSendClick,
            enabled = uiState.prompt.isNotBlank() && !uiState.isGenerating,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(if (uiState.isGenerating) "Generating…" else "Send")
        }

        if (uiState.isPreparingDevice) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                Text(
                    text = "Preparing on-device model…",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Blocked card with action buttons
        uiState.blockedReason?.let { reason ->
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = reason,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = onOpenSettings) {
                            Text("Settings")
                        }
                        if (!uiState.isDeviceReady) {
                            Button(onClick = onGoToModelDownload) {
                                Text("Download model")
                            }
                        }
                    }
                }
            }
        }

        // Error card
        uiState.errorMessage?.let { error ->
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = error,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(14.dp)
                )
            }
        }

        // Answer card with Source chip
        if (uiState.sourceLabel != null || uiState.reply.isNotEmpty()) {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    uiState.sourceLabel?.let { label ->
                        SourceChip(label = label)
                    }

                    Text(
                        text = uiState.reply.ifEmpty { "Thinking…" },
                        style = MaterialTheme.typography.bodyLarge,
                        lineHeight = 22.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun SourceChip(label: String) {
    val isPhone = label.startsWith("On this phone", ignoreCase = true)
    val bg = if (isPhone) Color(0xFF157447) else Color(0xFF2747D4)

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(bg)
            .padding(horizontal = 10.dp, vertical = 5.dp)
    ) {
        if (isPhone) {
            Icon(
                imageVector = Icons.Default.Phone,
                contentDescription = "On this phone",
                tint = Color.White,
                modifier = Modifier.size(14.dp)
            )
        } else {
            CloudIcon(tint = Color.White, modifier = Modifier.size(14.dp))
        }
        Text(
            text = label,
            color = Color.White,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun CloudIcon(tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        drawRoundRect(
            color = tint,
            topLeft = Offset(w * 0.1f, h * 0.45f),
            size = Size(w * 0.8f, h * 0.42f),
            cornerRadius = CornerRadius(h * 0.21f, h * 0.21f)
        )
        drawCircle(color = tint, radius = w * 0.22f, center = Offset(w * 0.42f, h * 0.42f))
        drawCircle(color = tint, radius = w * 0.17f, center = Offset(w * 0.65f, h * 0.48f))
    }
}

@Composable
fun HybridSettingsScreen(
    selectedPolicy: CloudPolicy,
    onPolicySelected: (CloudPolicy) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "Use the cloud",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold
        )

        Card(
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(8.dp)) {
                CloudPolicy.entries.forEach { policy ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onPolicySelected(policy) }
                            .padding(horizontal = 8.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        RadioButton(
                            selected = selectedPolicy == policy,
                            onClick = { onPolicySelected(policy) }
                        )
                        Column {
                            Text(
                                text = policy.label,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium
                            )
                            val desc = when (policy) {
                                CloudPolicy.NEVER -> "Only run models stored on this phone"
                                CloudPolicy.WIFI_ONLY -> "Use cloud on unmetered Wi-Fi only"
                                CloudPolicy.ALLOWED -> "Use cloud on Wi-Fi and mobile data"
                            }
                            Text(
                                text = desc,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun RouteLogScreen(
    decisions: List<Decision>,
    modifier: Modifier = Modifier
) {
    if (decisions.isEmpty()) {
        Box(
            modifier = modifier.fillMaxSize().padding(16.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "No routing decisions logged yet.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        return
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        items(decisions) { d ->
            Card(
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp))
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "${d.kind.label} · ${d.route}",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = String.format(Locale.US, "%,d ms", d.totalMs),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Text(
                        text = "Reason: ${d.why}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "Fell back: ${if (d.fellBack) "Yes" else "No"}",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (d.fellBack) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}