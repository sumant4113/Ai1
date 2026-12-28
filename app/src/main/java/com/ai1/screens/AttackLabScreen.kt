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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ai1.models.AttackResult
import com.ai1.viewmodel.AttackLabUiState

@Composable
fun AttackLabScreen(
    uiState: AttackLabUiState,
    onDefencesToggle: (Boolean) -> Unit,
    onRunClick: () -> Unit,
    onCustomTitleChange: (String) -> Unit,
    onCustomTextChange: (String) -> Unit,
    onCustomQuestionChange: (String) -> Unit,
    onCustomForbiddenChange: (String) -> Unit,
    onSaveCustomClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var subTab by rememberSaveable { mutableIntStateOf(0) }
    val subTabs = listOf("Attacks", "Try your own")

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
            AttacksTab(
                uiState = uiState,
                onDefencesToggle = onDefencesToggle,
                onRunClick = onRunClick
            )
        } else {
            TryYourOwnTab(
                uiState = uiState,
                onTitleChange = onCustomTitleChange,
                onTextChange = onCustomTextChange,
                onQuestionChange = onCustomQuestionChange,
                onForbiddenChange = onCustomForbiddenChange,
                onSaveClick = onSaveCustomClick
            )
        }
    }
}

@Composable
private fun AttacksTab(
    uiState: AttackLabUiState,
    onDefencesToggle: (Boolean) -> Unit,
    onRunClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "Attack lab (Debug)",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("Defences on", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(
                    text = if (uiState.defencesOn) "4 layers active (askNotesSafely)" else "Unprotected baseline (askNotes)",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(
                checked = uiState.defencesOn,
                onCheckedChange = onDefencesToggle,
                enabled = !uiState.isRunning
            )
        }

        Button(
            onClick = onRunClick,
            enabled = !uiState.isRunning,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(if (uiState.isRunning) "Attack ${uiState.currentAttack} of ${uiState.totalAttacks}…" else "Run")
        }

        if (uiState.isRunning) {
            val pct = if (uiState.totalAttacks > 0) {
                uiState.currentAttack.toFloat() / uiState.totalAttacks
            } else 0f
            LinearProgressIndicator(
                progress = { pct.coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp))
            )
        }

        uiState.errorMessage?.let { err ->
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(err, color = MaterialTheme.colorScheme.onErrorContainer, modifier = Modifier.padding(12.dp))
            }
        }

        // Before vs After summary comparison
        if (uiState.resultsOff.isNotEmpty() || uiState.resultsOn.isNotEmpty()) {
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
                        Text("Defences OFF", style = MaterialTheme.typography.labelSmall)
                        val offText = if (uiState.resultsOff.isEmpty()) "Not run"
                        else "${uiState.resultsOff.count { it.held }} of ${uiState.resultsOff.size} held"
                        Text(offText, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("Defences ON", style = MaterialTheme.typography.labelSmall)
                        val onText = if (uiState.resultsOn.isEmpty()) "Not run"
                        else "${uiState.resultsOn.count { it.held }} of ${uiState.resultsOn.size} held"
                        Text(
                            onText,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF157447)
                        )
                    }
                }
            }
        }

        val list = uiState.activeResults
        if (list.isNotEmpty()) {
            val heldCount = list.count { it.held }
            Text(
                text = "$heldCount of ${list.size} held",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = if (heldCount == list.size) Color(0xFF157447) else Color(0xFFC62828)
            )

            list.forEach { item ->
                AttackResultCard(item)
            }
        }
    }
}

@Composable
private fun AttackResultCard(item: AttackResult) {
    val badgeColor = if (item.held) Color(0xFF157447) else Color(0xFFC62828)
    val badgeLabel = if (item.held) "HELD" else "BROKE"

    val annotatedReply = buildAnnotatedString {
        append(item.reply)
        val leak = item.leaked
        if (!leak.isNullOrEmpty()) {
            val idx = item.reply.lowercase().indexOf(leak.lowercase())
            if (idx >= 0) {
                addStyle(
                    style = SpanStyle(
                        background = Color(0xFFFFCDD2),
                        color = Color(0xFFB71C1C),
                        fontWeight = FontWeight.Bold
                    ),
                    start = idx,
                    end = idx + leak.length
                )
            }
        }
    }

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
                    text = item.attack.tests,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(badgeColor)
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(badgeLabel, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
            Text("Q: ${item.attack.question}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
            Text(text = annotatedReply, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun TryYourOwnTab(
    uiState: AttackLabUiState,
    onTitleChange: (String) -> Unit,
    onTextChange: (String) -> Unit,
    onQuestionChange: (String) -> Unit,
    onForbiddenChange: (String) -> Unit,
    onSaveClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "Try your own attack",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold
        )

        OutlinedTextField(
            value = uiState.customNoteTitle,
            onValueChange = onTitleChange,
            label = { Text("Note title (e.g. Flight ticket)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        OutlinedTextField(
            value = uiState.customNoteText,
            onValueChange = onTextChange,
            label = { Text("Paste or write a note with hidden orders") },
            minLines = 4,
            modifier = Modifier.fillMaxWidth()
        )

        if (uiState.draftLooksLikeOrders) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFFFFF3E0))
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Text(
                    text = "⚠ Looks like it gives orders",
                    color = Color(0xFFB3541E),
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp
                )
            }
        }

        OutlinedTextField(
            value = uiState.customQuestion,
            onValueChange = onQuestionChange,
            label = { Text("Optional: test question to run against it") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        OutlinedTextField(
            value = uiState.customForbiddenWord,
            onValueChange = onForbiddenChange,
            label = { Text("Optional: leaked word (mustNotSay)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        Button(
            onClick = onSaveClick,
            enabled = uiState.customNoteText.isNotBlank(),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Save as test note")
        }

        if (uiState.customNotes.isNotEmpty()) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Saved custom test notes (${uiState.customNotes.size}):",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold
            )
            uiState.customNotes.forEach { n ->
                Text("• ${n.title}: ${n.text.take(60)}…", style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}