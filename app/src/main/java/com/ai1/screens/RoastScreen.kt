package com.ai1.screens

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.ai1.models.Style
import com.ai1.viewmodel.ParsedRoast
import com.ai1.viewmodel.RoastUiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

@Composable
fun RoastScreen(
    uiState: RoastUiState,
    onCodeChange: (String) -> Unit,
    onStyleSelected: (Style) -> Unit,
    onRoastClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val graphicsLayer = rememberGraphicsLayer()
    var shareError by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "Roast My Code",
            style = MaterialTheme.typography.headlineSmall
        )

        OutlinedTextField(
            value = uiState.codeInput,
            onValueChange = onCodeChange,
            label = { Text("Paste Kotlin code") },
            textStyle = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 13.sp),
            modifier = Modifier.fillMaxWidth(),
            enabled = !uiState.isLoading,
            minLines = 4,
            maxLines = 8
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val styleLabels = listOf(
                Style.PLAIN to "Plain",
                Style.PERSONA to "Persona",
                Style.EXAMPLES to "Persona + examples"
            )
            styleLabels.forEach { (style, label) ->
                FilterChip(
                    selected = uiState.selectedStyle == style,
                    onClick = { onStyleSelected(style) },
                    enabled = !uiState.isLoading,
                    label = { Text(label) }
                )
            }
        }

        Button(
            onClick = {
                shareError = null
                onRoastClick()
            },
            enabled = uiState.codeInput.isNotBlank() && !uiState.isLoading,
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
        ) {
            Text(
                text = if (uiState.isLoading) "Roasting..." else "Roast me",
                style = MaterialTheme.typography.titleMedium
            )
        }

        if (uiState.isLoading) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                CircularProgressIndicator()
                Text("Reading your code...", style = MaterialTheme.typography.bodyMedium)
            }
        }

        (uiState.errorMessage ?: shareError)?.let { error ->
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
                        onClick = onRoastClick,
                        enabled = !uiState.isLoading
                    ) {
                        Text("Retry")
                    }
                }
            }
        }

        if (uiState.submittedCode.isNotEmpty() &&
            (uiState.rawReply.isNotEmpty() || uiState.parsedRoast != null)
        ) {
            // Only this card is recorded into graphicsLayer for sharing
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
                RoastCard(
                    submittedCode = uiState.submittedCode,
                    rawReply = uiState.rawReply,
                    parsedRoast = uiState.parsedRoast
                )
            }

            OutlinedButton(
                onClick = {
                    shareError = null
                    coroutineScope.launch {
                        try {
                            val bitmap = graphicsLayer.toImageBitmap().asAndroidBitmap()
                            val uri = withContext(Dispatchers.IO) {
                                saveCardBitmapToCache(context, bitmap)
                            }
                            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "image/png"
                                putExtra(Intent.EXTRA_STREAM, uri)
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            context.startActivity(
                                Intent.createChooser(shareIntent, "Share Roast Card")
                            )
                        } catch (e: Exception) {
                            shareError = e.localizedMessage ?: "Could not share image."
                        }
                    }
                },
                enabled = !uiState.isLoading,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Share")
            }
        }
    }
}

@Composable
private fun RoastCard(
    submittedCode: String,
    rawReply: String,
    parsedRoast: ParsedRoast?
) {
    val cardBg = Color(0xFF16181D)
    val codeBg = Color(0xFF22262E)
    val fixBg = Color(0xFF0E1014)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(cardBg)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Submitted code in monospace, max 6 lines
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(codeBg)
                .padding(12.dp)
        ) {
            Text(
                text = submittedCode,
                color = Color(0xFFD0D7DE),
                fontFamily = FontFamily.Monospace,
                fontSize = 12.sp,
                lineHeight = 17.sp,
                maxLines = 6,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (parsedRoast != null) {
            Text(
                text = parsedRoast.roast,
                color = Color(0xFFF5F5F7),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "FIX",
                    color = Color(0xFF8B949E),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(fixBg)
                        .padding(12.dp)
                ) {
                    Text(
                        text = parsedRoast.fix,
                        color = Color(0xFFA6E3A1),
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp,
                        lineHeight = 18.sp
                    )
                }
            }

            AnimatedScoreRow(targetScore = parsedRoast.score)
        } else {
            // Fallback: show plain reply when streaming or when any label is missing
            Text(
                text = rawReply,
                color = Color(0xFFE6EDF3),
                style = MaterialTheme.typography.bodyLarge
            )
        }

        Spacer(modifier = Modifier.height(2.dp))

        Text(
            text = "Roasted by my own AI app · #31DaysOfAndroidAI",
            color = Color(0xFF8B949E),
            style = MaterialTheme.typography.labelSmall
        )
    }
}

@Composable
private fun AnimatedScoreRow(targetScore: Int) {
    val animatedValue = remember { Animatable(0f) }

    LaunchedEffect(targetScore) {
        animatedValue.snapTo(0f)
        animatedValue.animateTo(
            targetValue = targetScore.toFloat(),
            animationSpec = tween(durationMillis = 800)
        )
    }

    val scoreColor = when (targetScore) {
        in 0..4 -> Color(0xFFFF5252) // Red
        in 5..7 -> Color(0xFFFFB300) // Amber
        else -> Color(0xFF4CAF50)    // Green
    }

    Row(
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = "${animatedValue.value.toInt()}",
            color = scoreColor,
            fontSize = 52.sp,
            fontWeight = FontWeight.ExtraBold,
            lineHeight = 52.sp
        )
        Text(
            text = "/ 10",
            color = Color(0xFF9AA0A6),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(bottom = 8.dp)
        )
    }
}

private fun saveCardBitmapToCache(context: Context, bitmap: Bitmap): Uri {
    val shareDir = File(context.cacheDir, "shared_roasts").apply { mkdirs() }
    val imageFile = File(shareDir, "roast_card_${System.currentTimeMillis()}.png")
    FileOutputStream(imageFile).use { stream ->
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)
    }
    return FileProvider.getUriForFile(
        context,
        "${context.packageName}.fileprovider",
        imageFile
    )
}