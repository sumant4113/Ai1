package com.ai1.screens

import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.ai1.models.ExamKind
import com.ai1.models.Final
import com.ai1.models.Graded
import com.ai1.models.HistoryRunPoint
import com.ai1.models.TrapResult
import com.ai1.viewmodel.ExamUiState
import com.ai1.viewmodel.JudgeUiState
import java.util.Locale

@Composable
fun ExamScreen(
    uiState: ExamUiState,
    onLabelChange: (String) -> Unit,
    onMinScoreChange: (Float) -> Unit,
    onTopKChange: (Int) -> Unit,
    onRunClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var inspectedFailed by remember { mutableStateOf<Graded?>(null) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "Exam (Debug)",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = uiState.labelInput,
                onValueChange = onLabelChange,
                label = { Text("Run label (e.g. baseline, k=1)") },
                enabled = !uiState.isRunning,
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            Button(
                onClick = onRunClick,
                enabled = !uiState.isRunning
            ) {
                Text(if (uiState.isRunning) "Running…" else "Run")
            }
        }

        // Quick parameter chips for Step 9 & Your Part experiments
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf(0.60f, 0.90f, 0.45f).forEach { s ->
                FilterChip(
                    selected = uiState.minScore == s,
                    onClick = { onMinScoreChange(s) },
                    enabled = !uiState.isRunning,
                    label = { Text("MIN_SCORE $s") }
                )
            }
            listOf(5, 1).forEach { kVal ->
                FilterChip(
                    selected = uiState.topK == kVal,
                    onClick = { onTopKChange(kVal) },
                    enabled = !uiState.isRunning,
                    label = { Text("k = $kVal") }
                )
            }
        }

        if (uiState.isRunning) {
            val pct = if (uiState.totalQuestions > 0) {
                uiState.currentQuestion.toFloat() / uiState.totalQuestions
            } else 0f
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Question ${uiState.currentQuestion} of ${uiState.totalQuestions}",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold
                )
                LinearProgressIndicator(
                    progress = { pct.coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(4.dp))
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
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(12.dp)
                )
            }
        }

        // Regressions at top in red
        if (uiState.regressions.isNotEmpty()) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Passed last time, fails now (${uiState.regressions.size})",
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                    uiState.regressions.forEach { reg ->
                        Text(
                            text = "• ${reg.case.question} (${reg.why})",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                }
            }
        }

        // Report Card
        uiState.reportCard?.let { card ->
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Bottom
                    ) {
                        Text(
                            text = "${card.score} / ${card.total}",
                            fontSize = 36.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = if (card.score == card.total) Color(0xFF157447) else MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = String.format(Locale.US, "%s · median %,d ms", card.label, card.medianMs),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ExamKind.entries.forEach { kind ->
                            val (pass, total) = card.kindPassCount[kind] ?: (0 to 0)
                            val isPerfect = total > 0 && pass == total
                            val bg = if (isPerfect) Color(0xFF157447) else Color(0xFFB3541E)

                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(bg)
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = "${kind.label} $pass/$total",
                                    color = Color.White,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }

            if (card.failed.isNotEmpty()) {
                Text(
                    text = "Failed questions (tap to inspect)",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                card.failed.forEach { item ->
                    Card(
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp))
                            .clickable { inspectedFailed = item }
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = item.case.question,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = item.reply.ifBlank { "(empty reply)" },
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = item.why,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.error,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }

        // History line chart
        if (uiState.historyPoints.isNotEmpty()) {
            Text(
                text = "Run history",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            HistoryLineChart(points = uiState.historyPoints)
        }
    }

    inspectedFailed?.let { item ->
        Dialog(onDismissRequest = { inspectedFailed = null }) {
            Card(shape = RoundedCornerShape(16.dp)) {
                Column(
                    modifier = Modifier
                        .padding(16.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(item.case.question, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text("Kind: ${item.case.kind.label}", style = MaterialTheme.typography.labelMedium)
                    Text(
                        text = "Reason: ${item.why}",
                        color = MaterialTheme.colorScheme.error,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        text = "Full reply:\n${item.reply.ifBlank { "(none)" }}",
                        style = MaterialTheme.typography.bodySmall
                    )
                    TextButton(
                        onClick = { inspectedFailed = null },
                        modifier = Modifier.align(Alignment.End)
                    ) { Text("Close") }
                }
            }
        }
    }
}


@Composable
fun ExamHubScreen(
    uiState: ExamUiState,
    onLabelChange: (String) -> Unit,
    onMinScoreChange: (Float) -> Unit,
    onTopKChange: (Int) -> Unit,
    onRunExamClick: () -> Unit,
    onJudgeModelSelected: (String) -> Unit,
    onRunTrapsClick: () -> Unit,
    onSetHumanGrade: (String, Boolean) -> Unit,
    onCompareJudgeClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var subTab by rememberSaveable { mutableIntStateOf(1) }
    val subTabs = listOf("Exam", "Judge")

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
            ExamScreen(
                uiState = uiState,
                onLabelChange = onLabelChange,
                onMinScoreChange = onMinScoreChange,
                onTopKChange = onTopKChange,
                onRunClick = onRunExamClick
            )
        } else {
            JudgeTabScreen(
                judgeState = uiState.judgeState,
                hasExamResults = uiState.lastResults.isNotEmpty(),
                onGoToExam = { subTab = 0 },
                onJudgeModelSelected = onJudgeModelSelected,
                onRunTrapsClick = onRunTrapsClick,
                onSetHumanGrade = onSetHumanGrade,
                onCompareJudgeClick = onCompareJudgeClick
            )
        }
    }
}

@Composable
private fun JudgeTabScreen(
    judgeState: JudgeUiState,
    hasExamResults: Boolean,
    onGoToExam: () -> Unit,
    onJudgeModelSelected: (String) -> Unit,
    onRunTrapsClick: () -> Unit,
    onSetHumanGrade: (String, Boolean) -> Unit,
    onCompareJudgeClick: () -> Unit
) {
    val busy = judgeState.isTestingTraps || judgeState.isJudgingExam

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "LLM-as-Judge (Debug)",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold
        )

        // Judge model selector (allows Step 6 break test with gemini-3.5-flash-lite)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf("gemini-3.8-flash", "gemini-3.5-flash-lite", "gemini-2.5-flash").forEach { model ->
                FilterChip(
                    selected = judgeState.judgeModelName == model,
                    onClick = { onJudgeModelSelected(model) },
                    enabled = !busy,
                    label = { Text(model) }
                )
            }
        }

        Button(
            onClick = onRunTrapsClick,
            enabled = !busy,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                if (judgeState.isTestingTraps) judgeState.trapProgress ?: "Testing traps…"
                else "Test the judge (7 traps)"
            )
        }

        judgeState.errorMessage?.let { err ->
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = err,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(12.dp)
                )
            }
        }

        if (judgeState.trapResults.isNotEmpty()) {
            val caughtCount = judgeState.trapResults.count { it.caught }
            Text(
                text = "Traps caught: $caughtCount / ${judgeState.trapResults.size}",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = if (caughtCount == judgeState.trapResults.size) Color(0xFF157447) else Color(0xFFB3541E)
            )
            judgeState.trapResults.forEach { tr ->
                TrapResultRow(tr)
            }
        }

        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "Grade it yourself (10 answers)",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold
        )

        if (!hasExamResults || judgeState.sampleToGrade.isEmpty()) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Run the Exam tab first to load 10 answers here for blind grading.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    OutlinedButton(onClick = onGoToExam) {
                        Text("Go to Exam tab")
                    }
                }
            }
        } else {
            val gradedCount = judgeState.sampleToGrade.count { it.case.question in judgeState.humanGrades }
            Text(
                text = "Graded $gradedCount of ${judgeState.sampleToGrade.size} (judge verdicts stay hidden until all 10 are graded)",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            judgeState.sampleToGrade.forEachIndexed { idx, g ->
                val myChoice = judgeState.humanGrades[g.case.question]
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
                        Text(
                            text = "${idx + 1}. ${g.case.question}",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = g.reply,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = myChoice == true,
                                onClick = { onSetHumanGrade(g.case.question, true) },
                                enabled = !busy,
                                label = { Text("Pass") }
                            )
                            FilterChip(
                                selected = myChoice == false,
                                onClick = { onSetHumanGrade(g.case.question, false) },
                                enabled = !busy,
                                label = { Text("Fail") }
                            )
                        }
                    }
                }
            }

            Button(
                onClick = onCompareJudgeClick,
                enabled = judgeState.allSampleGraded && !busy,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    if (judgeState.isJudgingExam) judgeState.judgeProgress ?: "Judging exam…"
                    else "Reveal judge & run full comparison"
                )
            }
        }

        // Agreement + Final Combined Scores (shown only after all 10 graded & judged)
        judgeState.agreement?.let { agg ->
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "You agree on ${agg.same} of ${agg.total} (${agg.percent}%)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (agg.same >= 8) Color(0xFF157447) else Color(0xFFB3541E)
                    )
                    Text(
                        text = "The judge was kinder (${agg.judgeKinder.size}): " +
                            (agg.judgeKinder.joinToString("; ").ifEmpty { "None" }),
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        text = "The judge was harder (${agg.judgeHarsher.size}): " +
                            (agg.judgeHarsher.joinToString("; ").ifEmpty { "None" }),
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }

        if (judgeState.finalResults.isNotEmpty()) {
            val total = judgeState.finalResults.size
            val wordOnly = judgeState.finalResults.count { it.graded.passed }
            val wordPlusJudge = judgeState.finalResults.count { it.passed }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    modifier = Modifier.weight(1f)
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text("Word checks", style = MaterialTheme.typography.labelSmall)
                        Text("$wordOnly / $total", fontSize = 24.sp, fontWeight = FontWeight.Bold)
                    }
                }
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    modifier = Modifier.weight(1f)
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text("Words + judge", style = MaterialTheme.typography.labelSmall)
                        Text(
                            "$wordPlusJudge / $total",
                            fontSize = 24.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF157447)
                        )
                    }
                }
            }

            val caughtByJudge: List<Final> = judgeState.finalResults.filter { it.graded.passed && !it.passed }
            Text(
                text = "Caught by judge (${caughtByJudge.size}):",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            if (caughtByJudge.isEmpty()) {
                Text(
                    text = "Judge agreed with all word-check passes!",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                caughtByJudge.forEach { item ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = item.graded.case.question,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                            Text(
                                text = "Reply: ${item.graded.reply}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                            Text(
                                text = "Judge reason: ${item.verdict?.reason.orEmpty()}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TrapResultRow(tr: TrapResult) {
    val icon = if (tr.caught) "✓" else "✗"
    val iconColor = if (tr.caught) Color(0xFF157447) else Color(0xFFC62828)
    val expected = if (tr.trap.shouldPass) "Pass" else "Fail"
    val actual = if (tr.verdict.passed) "Pass" else "Fail"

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
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = tr.trap.tests,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "$icon Expected $expected · Judge $actual",
                    color = iconColor,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Text(
                text = tr.verdict.reason,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun HistoryLineChart(points: List<HistoryRunPoint>) {
    val lineColor = Color(0xFF157447)
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(110.dp)
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                val n = points.size
                if (n == 1) {
                    val p = points.first()
                    val y = size.height * (1f - (p.score.toFloat() / p.total.coerceAtLeast(1)))
                    drawCircle(lineColor, radius = 10f, center = Offset(size.width / 2f, y))
                    return@Canvas
                }
                val path = Path()
                points.forEachIndexed { idx, p ->
                    val x = size.width * (idx.toFloat() / (n - 1))
                    val y = size.height * (1f - (p.score.toFloat() / p.total.coerceAtLeast(1)))
                    if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
                    drawCircle(lineColor, radius = 8f, center = Offset(x, y))
                }
                drawPath(path, color = lineColor, style = Stroke(width = 5f, cap = StrokeCap.Round))
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                points.forEach { p ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "${p.score}/${p.total}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = p.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.width(68.dp)
                        )
                    }
                }
            }
        }
    }
}