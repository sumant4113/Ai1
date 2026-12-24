package com.ai1.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.ai1.models.ApprovalGate
import com.ai1.viewmodel.GoalsUiState
import java.util.Locale

@Composable
fun GoalsHubScreen(
    uiState: GoalsUiState,
    pendingApproval: ApprovalGate.Request?,
    onGoalChange: (String) -> Unit,
    onMaxStepsChange: (Int) -> Unit,
    onStartClick: () -> Unit,
    onExampleClick: (String) -> Unit,
    onStopClick: () -> Unit,
    onResolveApproval: (Boolean) -> Unit,
    onNotificationDenied: () -> Unit,
    onForgetFact: (String) -> Unit,
    onForgetAllFacts: () -> Unit,
    modifier: Modifier = Modifier
) {
    var subTab by rememberSaveable { mutableIntStateOf(0) }
    val subTabs = listOf("Goals", "Memory (${uiState.memoryFacts.size})")

    Column(modifier = modifier.fillMaxSize()) {
        TabRow(selectedTabIndex = subTab) {
            subTabs.forEachIndexed { index, title ->
                Tab(
                    selected = subTab == index,
                    onClick = { subTab = index },
                    text = { Text(title) }
                )
            }
        }

        if (subTab == 0) {
            GoalsMainScreen(
                uiState = uiState,
                pendingApproval = pendingApproval,
                onGoalChange = onGoalChange,
                onMaxStepsChange = onMaxStepsChange,
                onStartClick = onStartClick,
                onExampleClick = onExampleClick,
                onStopClick = onStopClick,
                onResolveApproval = onResolveApproval,
                onNotificationDenied = onNotificationDenied
            )
        } else {
            AgentMemoryScreen(
                facts = uiState.memoryFacts,
                onForgetFact = onForgetFact,
                onForgetAll = onForgetAllFacts
            )
        }
    }
}

@Composable
private fun GoalsMainScreen(
    uiState: GoalsUiState,
    pendingApproval: ApprovalGate.Request?,
    onGoalChange: (String) -> Unit,
    onMaxStepsChange: (Int) -> Unit,
    onStartClick: () -> Unit,
    onExampleClick: (String) -> Unit,
    onStopClick: () -> Unit,
    onResolveApproval: (Boolean) -> Unit,
    onNotificationDenied: () -> Unit
) {
    val context = LocalContext.current
    val notificationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (!granted) onNotificationDenied()
        onResolveApproval(true)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
            .imePadding(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        OutlinedTextField(
            value = uiState.goalInput,
            onValueChange = onGoalChange,
            label = { Text("What do you want done?") },
            enabled = !uiState.isRunning,
            minLines = 2,
            maxLines = 4,
            modifier = Modifier.fillMaxWidth()
        )

        // Example chips
        val examples = listOf(
            "Plan my week from my notes",
            "Make sure I don't miss any bill this month"
        )
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            examples.forEach { ex ->
                AssistChip(
                    onClick = { onExampleClick(ex) },
                    enabled = !uiState.isRunning,
                    label = { Text(ex) }
                )
            }
        }

        // Max steps selector (8 default, or 2 for brake test) + Start / Always-visible Stop
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = uiState.maxSteps == 8,
                onClick = { onMaxStepsChange(8) },
                enabled = !uiState.isRunning,
                label = { Text("8 steps") }
            )
            FilterChip(
                selected = uiState.maxSteps == 2,
                onClick = { onMaxStepsChange(2) },
                enabled = !uiState.isRunning,
                label = { Text("2 steps") }
            )

            Spacer(modifier = Modifier.weight(1f))

            Button(
                onClick = onStartClick,
                enabled = uiState.goalInput.isNotBlank() && !uiState.isRunning
            ) {
                Text(if (uiState.isRunning) "Running…" else "Start")
            }

            OutlinedButton(
                onClick = onStopClick,
                enabled = uiState.isRunning,
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = MaterialTheme.colorScheme.error
                )
            ) {
                Text("Stop")
            }
        }

        uiState.notificationWarning?.let { warn ->
            Text(text = warn, color = Color(0xFFB3541E), style = MaterialTheme.typography.bodySmall)
        }

        // Live scroll body: Plan + Timeline + Results
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (uiState.plan.isNotEmpty()) {
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "Plan",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                        uiState.plan.forEachIndexed { idx, stepText ->
                            Text(
                                text = "${idx + 1}. $stepText",
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                }
            }

            if (uiState.timeline.isNotEmpty()) {
                Text(
                    text = "Timeline",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold
                )
                uiState.timeline.forEach { entry ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(start = 4.dp)
                    ) {
                        Text(
                            text = if (entry.isWarning) "⚠" else "•",
                            color = if (entry.isWarning) Color(0xFFB3541E) else MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = entry.text,
                            color = if (entry.isWarning) Color(0xFFB3541E) else MaterialTheme.colorScheme.onSurface,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }

            if (uiState.isRunning && pendingApproval == null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    Text("Agent is thinking…", style = MaterialTheme.typography.bodySmall)
                }
            }

            // Stopped / Error banner (never hidden)
            uiState.stoppedReason?.let { reason ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color(0xFFFFF3E0)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Stopped: $reason",
                        color = Color(0xFFB3541E),
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            // Summary Card
            uiState.summary?.let { summaryText ->
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "Summary",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = summaryText,
                            style = MaterialTheme.typography.bodyLarge,
                            lineHeight = 22.sp
                        )
                    }
                }
            }

            // What really changed Card
            uiState.realChanges?.let { changes ->
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp))
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "What really changed",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        if (changes.isEmpty()) {
                            Text(
                                text = "Nothing was changed",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            changes.forEach { ch ->
                                Text(
                                    text = "+ $ch",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = Color(0xFF157447),
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }
                }
            }

            if (uiState.totalSteps != null && uiState.totalTokens != null) {
                Text(
                    text = String.format(Locale.US, "%d steps · %,d tokens", uiState.totalSteps, uiState.totalTokens),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Approval card at bottom when gate.pending is not null
        if (pendingApproval != null) {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(2.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(16.dp))
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Approve action?",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = pendingApproval.text,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = { onResolveApproval(false) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Don't allow")
                        }
                        Button(
                            onClick = {
                                if (pendingApproval.isReminder &&
                                    Build.VERSION.SDK_INT >= 33 &&
                                    ContextCompat.checkSelfPermission(
                                        context,
                                        Manifest.permission.POST_NOTIFICATIONS
                                    ) != PackageManager.PERMISSION_GRANTED
                                ) {
                                    notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                } else {
                                    onResolveApproval(true)
                                }
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Allow")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AgentMemoryScreen(
    facts: List<String>,
    onForgetFact: (String) -> Unit,
    onForgetAll: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Saved memories",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            if (facts.isNotEmpty()) {
                TextButton(onClick = onForgetAll) {
                    Text("Forget everything", color = MaterialTheme.colorScheme.error)
                }
            }
        }

        if (facts.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "No saved facts yet.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(facts) { fact ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = fact,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = { onForgetFact(fact) }) {
                                Text("Delete")
                            }
                        }
                    }
                }
            }
        }
    }
}