package com.ai1.screens

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.InfiniteTransition
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.ai1.models.FakeInterview
import com.ai1.viewmodel.InterviewMessage
import com.ai1.viewmodel.InterviewScreenState
import com.ai1.viewmodel.InterviewUiState
import com.ai1.viewmodel.MessageSender
import com.ai1.viewmodel.ScorecardResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.Locale

// Notebook palette
object NotebookTheme {
    val LightBg = Color(0xFFFBF7EE)
    val LightText = Color(0xFF073042)
    val LightCard = Color(0xFFFFFFFF)
    val LightBorder = Color(0xFFE2DCCF)

    val DarkBg = Color(0xFF131716)
    val DarkText = Color(0xFFE3E8EA)
    val DarkCard = Color(0xFF1B211F)
    val DarkBorder = Color(0xFF2A3430)

    val Primary = Color(0xFF157447)
    val Accent = Color(0xFF2747D4)
    val Warning = Color(0xFFB3541E)

    @Composable
    fun backgroundColor() = if (isSystemInDarkTheme()) DarkBg else LightBg

    @Composable
    fun textColor() = if (isSystemInDarkTheme()) DarkText else LightText

    @Composable
    fun cardColor() = if (isSystemInDarkTheme()) DarkCard else LightCard

    @Composable
    fun borderColor() = if (isSystemInDarkTheme()) DarkBorder else LightBorder
}

@Composable
fun MockInterviewRoot(
    uiState: InterviewUiState,
    onTopicSelected: (String) -> Unit,
    onLevelSelected: (String) -> Unit,
    onStartClick: () -> Unit,
    onAnswerChange: (String) -> Unit,
    onSubmitAnswer: () -> Unit,
    onRetryClick: () -> Unit,
    onNewInterviewClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxSize(),
        color = NotebookTheme.backgroundColor()
    ) {
        when (uiState.currentScreen) {
            InterviewScreenState.Setup -> {
                SetupScreen(
                    uiState = uiState,
                    onTopicSelected = onTopicSelected,
                    onLevelSelected = onLevelSelected,
                    onStartClick = onStartClick
                )
            }
            InterviewScreenState.InProgress -> {
                InterviewChatScreen(
                    uiState = uiState,
                    onAnswerChange = onAnswerChange,
                    onSubmitAnswer = onSubmitAnswer,
                    onRetryClick = onRetryClick
                )
            }
            InterviewScreenState.Scorecard -> {
                ScorecardScreen(
                    uiState = uiState,
                    onNewInterviewClick = onNewInterviewClick
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SetupScreen(
    uiState: InterviewUiState,
    onTopicSelected: (String) -> Unit,
    onLevelSelected: (String) -> Unit,
    onStartClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val topics = listOf("Compose", "Coroutines", "Architecture", "Performance", "Testing")
    val levels = listOf("Junior", "Mid", "Senior")

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = "Ready for your\ninterview?",
                fontSize = 32.sp,
                fontWeight = FontWeight.Bold,
                color = NotebookTheme.textColor(),
                lineHeight = 38.sp
            )
            Text(
                text = "5 questions. About 10 minutes.",
                fontSize = 17.sp,
                color = NotebookTheme.textColor().copy(alpha = 0.75f)
            )

            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = "Topic",
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
                color = NotebookTheme.textColor()
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                topics.forEach { topic ->
                    val selected = uiState.selectedTopic == topic
                    FilterChip(
                        selected = selected,
                        onClick = { onTopicSelected(topic) },
                        label = { Text(topic, fontSize = 16.sp, modifier = Modifier.padding(vertical = 4.dp)) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = NotebookTheme.Primary,
                            selectedLabelColor = Color.White
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = selected,
                            borderColor = NotebookTheme.borderColor(),
                            selectedBorderColor = NotebookTheme.Primary
                        ),
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Level",
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
                color = NotebookTheme.textColor()
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                levels.forEach { level ->
                    val selected = uiState.selectedLevel == level
                    FilterChip(
                        selected = selected,
                        onClick = { onLevelSelected(level) },
                        label = { Text(level, fontSize = 16.sp, modifier = Modifier.padding(vertical = 4.dp)) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = NotebookTheme.Primary,
                            selectedLabelColor = Color.White
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = selected,
                            borderColor = NotebookTheme.borderColor(),
                            selectedBorderColor = NotebookTheme.Primary
                        ),
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                }
            }
        }

        Button(
            onClick = onStartClick,
            enabled = !uiState.isLoading,
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(containerColor = NotebookTheme.Primary),
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
        ) {
            Text(
                text = if (uiState.isLoading) "Preparing..." else "Start interview",
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
fun InterviewChatScreen(
    uiState: InterviewUiState,
    onAnswerChange: (String) -> Unit,
    onSubmitAnswer: () -> Unit,
    onRetryClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val listState = rememberLazyListState()

    LaunchedEffect(uiState.messages.size, uiState.isLoading) {
        if (uiState.messages.isNotEmpty()) {
            listState.animateScrollToItem(uiState.messages.size)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
            .imePadding(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Spacer(modifier = Modifier.height(4.dp))

        // Progress row
        Text(
            text = "Question ${uiState.currentQuestionIndex} of 5",
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            color = NotebookTheme.textColor()
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            for (step in 1..5) {
                LinearProgressIndicator(
                    progress = { if (step <= uiState.currentQuestionIndex) 1f else 0f },
                    color = NotebookTheme.Primary,
                    trackColor = NotebookTheme.borderColor(),
                    modifier = Modifier
                        .weight(1f)
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp))
                )
            }
        }

        // Token meter
        TokenMeterBar(
            totalTokens = uiState.totalTokens,
            costUsd = uiState.totalCostUsd,
            requestTokens = uiState.requestTokenHistory
        )

        // Chat list
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(uiState.messages) { message ->
                ChatMessageItem(message = message)
            }

            if (uiState.isLoading) {
                item {
                    ThreeAnimatedDots()
                }
            }

            if (uiState.errorMessage != null) {
                item {
                    ErrorRetryCard(
                        error = uiState.errorMessage,
                        onRetryClick = onRetryClick
                    )
                }
            }
        }

        // Input bottom bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = uiState.typedAnswer,
                onValueChange = onAnswerChange,
                placeholder = { Text("Type your answer...", fontSize = 16.sp) },
                enabled = !uiState.isLoading,
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = NotebookTheme.Primary,
                    unfocusedBorderColor = NotebookTheme.borderColor(),
                    focusedContainerColor = NotebookTheme.cardColor(),
                    unfocusedContainerColor = NotebookTheme.cardColor()
                ),
                minLines = 2,
                maxLines = 4,
                modifier = Modifier.weight(1f)
            )

            IconButton(
                onClick = onSubmitAnswer,
                enabled = uiState.typedAnswer.isNotBlank() && !uiState.isLoading,
                colors = IconButtonDefaults.iconButtonColors(
                    containerColor = NotebookTheme.Primary,
                    contentColor = Color.White,
                    disabledContainerColor = NotebookTheme.borderColor()
                ),
                modifier = Modifier
                    .size(52.dp)
                    .clip(CircleShape)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = "Send"
                )
            }
        }
    }
}

@Composable
private fun TokenMeterBar(
    totalTokens: Int,
    costUsd: Double,
    requestTokens: List<Int>
) {
    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = NotebookTheme.cardColor()),
        border = CardDefaults.outlinedCardBorder().copy(brush = SolidColor(NotebookTheme.borderColor())),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = String.format(Locale.US, "%,d tokens · $%.4f", totalTokens, costUsd),
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                color = NotebookTheme.textColor().copy(alpha = 0.85f)
            )

            // Bars growing from left to right
            Row(
                horizontalArrangement = Arrangement.spacedBy(3.dp),
                verticalAlignment = Alignment.Bottom,
                modifier = Modifier.height(16.dp)
            ) {
                val maxToken = (requestTokens.maxOrNull() ?: 1).coerceAtLeast(1)
                requestTokens.takeLast(6).forEach { tokens ->
                    val fraction = (tokens.toFloat() / maxToken).coerceIn(0.25f, 1f)
                    Box(
                        modifier = Modifier
                            .width(5.dp)
                            .fillMaxHeight(fraction)
                            .clip(RoundedCornerShape(2.dp))
                            .background(NotebookTheme.Accent)
                    )
                }
            }
        }
    }
}

@Composable
private fun ChatMessageItem(message: InterviewMessage) {
    val isUser = message.sender == MessageSender.USER
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(0.85f)
                .clip(RoundedCornerShape(16.dp))
                .background(
                    if (isUser) NotebookTheme.Primary else NotebookTheme.cardColor()
                )
                .border(
                    width = if (isUser) 0.dp else 1.dp,
                    color = if (isUser) Color.Transparent else NotebookTheme.borderColor(),
                    shape = RoundedCornerShape(16.dp)
                )
                .padding(14.dp)
        ) {
            Text(
                text = message.text,
                fontSize = 16.sp,
                color = if (isUser) Color.White else NotebookTheme.textColor(),
                lineHeight = 22.sp
            )
        }
    }
}

@Composable
private fun ThreeAnimatedDots() {
    val transition = rememberInfiniteTransition(label = "dots")
    val dot1 by transition.animateDot(delay = 0)
    val dot2 by transition.animateDot(delay = 200)
    val dot3 by transition.animateDot(delay = 400)

    Row(
        modifier = Modifier.padding(start = 8.dp, top = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        listOf(dot1, dot2, dot3).forEach { alpha ->
            Box(
                modifier = Modifier
                    .size(9.dp)
                    .clip(CircleShape)
                    .background(NotebookTheme.textColor().copy(alpha = alpha))
            )
        }
    }
}

@Composable
private fun InfiniteTransition.animateDot(delay: Int) =
    animateFloat(
        initialValue = 0.2f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = keyframes {
                durationMillis = 1000
                0.2f at delay using FastOutSlowInEasing
                1f at delay + 300 using FastOutSlowInEasing
                0.2f at delay + 600 using FastOutSlowInEasing
            },
            repeatMode = RepeatMode.Restart
        ),
        label = "dot_alpha"
    )

@Composable
private fun ErrorRetryCard(error: String, onRetryClick: () -> Unit) {
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = error,
                fontSize = 14.sp,
                color = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.weight(1f)
            )
            Button(
                onClick = onRetryClick,
                colors = ButtonDefaults.buttonColors(containerColor = NotebookTheme.Primary)
            ) {
                Text("Retry")
            }
        }
    }
}

@Composable
fun ScorecardScreen(
    uiState: InterviewUiState,
    onNewInterviewClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val graphicsLayer = rememberGraphicsLayer()
    var shareError by remember { mutableStateOf<String?>(null) }

    val full = uiState.fullScorecard
    val short = uiState.shortScorecard
    val finalScore = full?.score ?: 7

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Shareable Card Section captured by graphicsLayer
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .drawWithContent {
                    graphicsLayer.record {
                        this@drawWithContent.drawContent()
                    }
                    drawLayer(graphicsLayer)
                }
        ) {
            ShareableScorecardCard(
                topic = uiState.selectedTopic,
                level = uiState.selectedLevel,
                finalScore = finalScore,
                fullScorecard = full,
                shortScorecard = short
            )
        }

        shareError?.let {
            Text(text = "Error sharing: $it", color = MaterialTheme.colorScheme.error, fontSize = 14.sp)
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Button(
                onClick = {
                    shareError = null
                    coroutineScope.launch {
                        try {
                            val bitmap = graphicsLayer.toImageBitmap().asAndroidBitmap()
                            val uri = withContext(Dispatchers.IO) {
                                saveScorecardBitmap(context, bitmap)
                            }
                            val intent = Intent(Intent.ACTION_SEND).apply {
                                type = "image/png"
                                putExtra(Intent.EXTRA_STREAM, uri)
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            context.startActivity(Intent.createChooser(intent, "Share Scorecard"))
                        } catch (e: Exception) {
                            shareError = e.localizedMessage ?: "Failed to share"
                        }
                    }
                },
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = NotebookTheme.Primary),
                modifier = Modifier
                    .weight(1f)
                    .height(50.dp)
            ) {
                Text("Share", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            }

            OutlinedButton(
                onClick = onNewInterviewClick,
                shape = RoundedCornerShape(16.dp),
                border = ButtonDefaults.outlinedButtonBorder.copy(
                    brush = SolidColor(NotebookTheme.Primary)
                ),
                modifier = Modifier
                    .weight(1f)
                    .height(50.dp)
            ) {
                Text(
                    "New interview",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = NotebookTheme.Primary
                )
            }
        }
    }
}

@Composable
private fun ShareableScorecardCard(
    topic: String,
    level: String,
    finalScore: Int,
    fullScorecard: ScorecardResult?,
    shortScorecard: ScorecardResult?
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = NotebookTheme.cardColor()),
        border = CardDefaults.outlinedCardBorder().copy(brush = SolidColor(NotebookTheme.borderColor())),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = "$topic · $level",
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                color = NotebookTheme.textColor().copy(alpha = 0.7f)
            )

            // Animated Score Counter
            AnimatedBigScore(targetScore = finalScore)

            // Feedback Cards
            FeedbackInsightCard(
                accentColor = NotebookTheme.Primary,
                label = "Strongest answer",
                text = fullScorecard?.strongest ?: "Answer 1: clear on state"
            )

            FeedbackInsightCard(
                accentColor = NotebookTheme.Warning,
                label = "Weakest answer",
                text = fullScorecard?.weakest ?: "Answer 4: vague on keys"
            )

            FeedbackInsightCard(
                accentColor = NotebookTheme.Accent,
                label = "Study next",
                text = fullScorecard?.studyNext ?: "Side effects in Compose"
            )

            // Dual Memory Comparison
            Text(
                text = "Same interview, two memories",
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                color = NotebookTheme.textColor()
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                MemoryScoreBox(
                    title = "Full memory",
                    score = fullScorecard?.score ?: finalScore,
                    tokens = fullScorecard?.inputTokens ?: 1200,
                    borderColor = NotebookTheme.Primary,
                    modifier = Modifier.weight(1f)
                )
                MemoryScoreBox(
                    title = "Last 3 turns",
                    score = shortScorecard?.score ?: (finalScore - 1).coerceAtLeast(1),
                    tokens = shortScorecard?.inputTokens ?: 800,
                    borderColor = NotebookTheme.Accent,
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = "Interviewed by my own AI app · #31DaysOfAndroidAI",
                fontSize = 12.sp,
                color = NotebookTheme.textColor().copy(alpha = 0.55f),
                modifier = Modifier.align(Alignment.CenterHorizontally)
            )
        }
    }
}

@Composable
private fun AnimatedBigScore(targetScore: Int) {
    val animatedScore = remember { Animatable(0f) }

    LaunchedEffect(targetScore) {
        animatedScore.snapTo(0f)
        animatedScore.animateTo(
            targetValue = targetScore.toFloat(),
            animationSpec = tween(durationMillis = 900)
        )
    }

    Row(verticalAlignment = Alignment.Bottom) {
        Text(
            text = "${animatedScore.value.toInt()}",
            fontSize = 58.sp,
            fontWeight = FontWeight.ExtraBold,
            color = NotebookTheme.Primary,
            lineHeight = 58.sp
        )
        Text(
            text = " / 10",
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold,
            color = NotebookTheme.textColor().copy(alpha = 0.6f),
            modifier = Modifier.padding(bottom = 6.dp)
        )
    }
}

@Composable
private fun FeedbackInsightCard(accentColor: Color, label: String, text: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .border(1.dp, NotebookTheme.borderColor(), RoundedCornerShape(12.dp))
            .background(NotebookTheme.cardColor())
            .padding(14.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .width(4.dp)
                .height(38.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(accentColor)
        )
        Column {
            Text(
                text = label,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = accentColor
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = text,
                fontSize = 15.sp,
                color = NotebookTheme.textColor()
            )
        }
    }
}

@Composable
private fun MemoryScoreBox(
    title: String,
    score: Int,
    tokens: Int,
    borderColor: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .border(1.5.dp, borderColor, RoundedCornerShape(12.dp))
            .background(NotebookTheme.cardColor())
            .padding(12.dp)
    ) {
        Text(
            text = title,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = NotebookTheme.textColor()
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "$score/10",
            fontSize = 26.sp,
            fontWeight = FontWeight.Bold,
            color = NotebookTheme.textColor()
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = String.format(Locale.US, "%,d tokens", tokens),
            fontSize = 12.sp,
            color = NotebookTheme.textColor().copy(alpha = 0.65f)
        )
    }
}

private fun saveScorecardBitmap(context: Context, bitmap: Bitmap): Uri {
    val dir = File(context.cacheDir, "shared_roasts").apply { mkdirs() }
    val file = File(dir, "scorecard_${System.currentTimeMillis()}.png")
    FileOutputStream(file).use { out ->
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
    }
    return FileProvider.getUriForFile(
        context,
        "${context.packageName}.fileprovider",
        file
    )
}

// =================== PREVIEWS (Light & Dark) ===================

@Preview(name = "Setup - Light", showBackground = true)
@Composable
fun PreviewSetupLight() {
    MockInterviewRoot(
        uiState = InterviewUiState(),
        onTopicSelected = {},
        onLevelSelected = {},
        onStartClick = {},
        onAnswerChange = {},
        onSubmitAnswer = {},
        onRetryClick = {},
        onNewInterviewClick = {}
    )
}

@Preview(name = "Setup - Dark", showBackground = true)
@Composable
fun PreviewSetupDark() {
    MaterialTheme(colorScheme = darkColorScheme()) {
        MockInterviewRoot(
            uiState = InterviewUiState(),
            onTopicSelected = {},
            onLevelSelected = {},
            onStartClick = {},
            onAnswerChange = {},
            onSubmitAnswer = {},
            onRetryClick = {},
            onNewInterviewClick = {}
        )
    }
}

@Preview(name = "Interview - Light", showBackground = true)
@Composable
fun PreviewInterviewLight() {
    MockInterviewRoot(
        uiState = FakeInterview.sampleState,
        onTopicSelected = {},
        onLevelSelected = {},
        onStartClick = {},
        onAnswerChange = {},
        onSubmitAnswer = {},
        onRetryClick = {},
        onNewInterviewClick = {}
    )
}

@Preview(name = "Interview - Dark", showBackground = true)
@Composable
fun PreviewInterviewDark() {
    MaterialTheme(colorScheme = darkColorScheme()) {
        MockInterviewRoot(
            uiState = FakeInterview.sampleState,
            onTopicSelected = {},
            onLevelSelected = {},
            onStartClick = {},
            onAnswerChange = {},
            onSubmitAnswer = {},
            onRetryClick = {},
            onNewInterviewClick = {}
        )
    }
}

@Preview(name = "Scorecard - Light", showBackground = true)
@Composable
fun PreviewScorecardLight() {
    MockInterviewRoot(
        uiState = FakeInterview.sampleScorecardState,
        onTopicSelected = {},
        onLevelSelected = {},
        onStartClick = {},
        onAnswerChange = {},
        onSubmitAnswer = {},
        onRetryClick = {},
        onNewInterviewClick = {}
    )
}

@Preview(name = "Scorecard - Dark", showBackground = true)
@Composable
fun PreviewScorecardDark() {
    MaterialTheme(colorScheme = darkColorScheme()) {
        MockInterviewRoot(
            uiState = FakeInterview.sampleScorecardState,
            onTopicSelected = {},
            onLevelSelected = {},
            onStartClick = {},
            onAnswerChange = {},
            onSubmitAnswer = {},
            onRetryClick = {},
            onNewInterviewClick = {}
        )
    }
}