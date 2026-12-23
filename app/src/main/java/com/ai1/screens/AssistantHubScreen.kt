package com.ai1.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.ai1.models.ApprovalGate
import com.ai1.models.YaadTask
import com.ai1.viewmodel.AssistantChatItem
import com.ai1.viewmodel.AssistantUiState
import java.time.LocalDate

@Composable
fun AssistantHubScreen(
    uiState: AssistantUiState,
    tasks: List<YaadTask>,
    pendingApproval: ApprovalGate.Request?,
    onInputChange: (String) -> Unit,
    onSendClick: () -> Unit,
    onExampleClick: (String) -> Unit,
    onResolveApproval: (Boolean) -> Unit,
    onNotificationDenied: () -> Unit,
    onToggleTaskDone: (YaadTask) -> Unit,
    modifier: Modifier = Modifier
) {
    var subTab by rememberSaveable { mutableIntStateOf(0) }
    val subTabs = listOf("Chat", "Tasks (${tasks.count { !it.done }})")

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
            AssistantChatScreen(
                uiState = uiState,
                pendingApproval = pendingApproval,
                onInputChange = onInputChange,
                onSendClick = onSendClick,
                onExampleClick = onExampleClick,
                onResolveApproval = onResolveApproval,
                onNotificationDenied = onNotificationDenied
            )
        } else {
            AssistantTasksScreen(
                tasks = tasks,
                onToggleDone = onToggleTaskDone
            )
        }
    }
}

@Composable
private fun AssistantChatScreen(
    uiState: AssistantUiState,
    pendingApproval: ApprovalGate.Request?,
    onInputChange: (String) -> Unit,
    onSendClick: () -> Unit,
    onExampleClick: (String) -> Unit,
    onResolveApproval: (Boolean) -> Unit,
    onNotificationDenied: () -> Unit
) {
    val context = LocalContext.current
    val listState = rememberLazyListState()

    val notificationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (!granted) onNotificationDenied()
        onResolveApproval(true)
    }

    LaunchedEffect(uiState.items.size, pendingApproval) {
        if (uiState.items.isNotEmpty()) {
            listState.animateScrollToItem(uiState.items.lastIndex)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
            .imePadding(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (uiState.items.isEmpty() && !uiState.isWorking) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = "Ask Yaad to search notes, add tasks, or set reminders.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(12.dp))
                val examples = listOf(
                    "What bills do I have?",
                    "Add a task to call the plumber",
                    "Remind me to pay the rent tomorrow at 9"
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    examples.forEach { q ->
                        AssistChip(onClick = { onExampleClick(q) }, label = { Text(q) })
                    }
                }
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(uiState.items, key = { it.id }) { item ->
                    when (item) {
                        is AssistantChatItem.UserMsg -> {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(0.84f)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(Color(0xFF157447))
                                        .padding(12.dp)
                                ) {
                                    Text(item.text, color = Color.White, fontSize = 15.sp)
                                }
                            }
                        }

                        is AssistantChatItem.ToolStatus -> {
                            Text(
                                text = "· ${item.text}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(start = 6.dp)
                            )
                        }

                        is AssistantChatItem.ModelMsg -> {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.Start
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(0.86f)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(MaterialTheme.colorScheme.surfaceVariant)
                                        .padding(12.dp)
                                ) {
                                    Text(
                                        text = item.text,
                                        style = MaterialTheme.typography.bodyLarge,
                                        lineHeight = 22.sp
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        uiState.notificationWarning?.let { warn ->
            Card(
                colors = CardDefaults.cardColors(containerColor = Color(0xFFFFF8E1)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = warn,
                    color = Color(0xFF5D4037),
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(10.dp)
                )
            }
        }

        uiState.errorMessage?.let { err ->
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = err,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(10.dp)
                )
            }
        }

        // Non-dismissible Approval Card above the text field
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
        } else if (uiState.isWorking) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                Text("Thinking…", style = MaterialTheme.typography.bodySmall)
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = uiState.input,
                onValueChange = onInputChange,
                placeholder = { Text("Ask Yaad to act…") },
                enabled = !uiState.isWorking && pendingApproval == null,
                shape = RoundedCornerShape(14.dp),
                maxLines = 3,
                modifier = Modifier.weight(1f)
            )
            Button(
                onClick = onSendClick,
                enabled = uiState.input.isNotBlank() && !uiState.isWorking && pendingApproval == null
            ) {
                Text("Send")
            }
        }
    }
}

@Composable
private fun AssistantTasksScreen(
    tasks: List<YaadTask>,
    onToggleDone: (YaadTask) -> Unit
) {
    if (tasks.isEmpty()) {
        Box(
            modifier = Modifier.fillMaxSize().padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "No tasks yet. Ask the assistant to add one!",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        return
    }

    val today = LocalDate.now()
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        items(tasks, key = { it.id }) { task ->
            val isOverdue = !task.done && task.due != null &&
                runCatching { LocalDate.parse(task.due).isBefore(today) }.getOrDefault(false)

            Card(
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = task.done,
                        onCheckedChange = { onToggleDone(task) }
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = task.title,
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Medium,
                            textDecoration = if (task.done) TextDecoration.LineThrough else TextDecoration.None
                        )
                        task.due?.let { d ->
                            Text(
                                text = if (isOverdue) "Overdue · $d" else "Due $d",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (isOverdue) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = if (isOverdue) FontWeight.Bold else FontWeight.Normal
                            )
                        }
                    }
                }
            }
        }
    }
}