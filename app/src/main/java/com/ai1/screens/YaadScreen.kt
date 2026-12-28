package com.ai1.screens

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import com.ai1.models.Note
import com.ai1.viewmodel.SimilarNotesUiState
import com.ai1.viewmodel.YaadUiState
import java.io.File
import java.time.Instant
import java.time.ZoneOffset

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun YaadScreen(
    uiState: YaadUiState,
    notes: List<Note>,
    onPhotoSelected: (Uri) -> Unit,
    onUpdateReview: (title: String?, date: String?, amount: String?, todos: String?, text: String?) -> Unit,
    onAddTypedNote: (kind: String, title: String, text: String, date: String?) -> Unit,
    onRunSizeComparison: () -> Unit,
    onSaveClick: () -> Unit,
    onDiscardClick: () -> Unit,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier,
    similarState: SimilarNotesUiState,
    onOpenNote: (Note) -> Unit,
    onCloseNote: () -> Unit
) {
    val context = LocalContext.current
    var showSnapSheet by remember { mutableStateOf(false) }
    var showTypedDialog by remember { mutableStateOf(false) }
    var pendingCameraUri by rememberSaveable { mutableStateOf<Uri?>(null) }

    val pickPhotoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) onPhotoSelected(uri)
    }

    val takePictureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val uri = pendingCameraUri
        if (success && uri != null) onPhotoSelected(uri)
    }

    fun launchCamera() {
        val uri = createTempPhotoUri(context)
        pendingCameraUri = uri
        takePictureLauncher.launch(uri)
    }

    fun launchGallery() {
        pickPhotoLauncher.launch(
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
        )
    }

    Box(modifier = modifier.fillMaxSize()) {
        when (uiState) {
            is YaadUiState.Idle -> {
                NotesListScreen(
                    notes = notes,
                    similarState = similarState,
                    onSnapClick = { showSnapSheet = true },
                    onOpenNote = onOpenNote,
                    onCloseNote = onCloseNote,
                )
            }
            is YaadUiState.Reading -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    CircularProgressIndicator()
                    Spacer(modifier = Modifier.height(14.dp))
                    Text("Reading photo…", style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Photos are sent to Gemini to be read.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            is YaadUiState.Review -> {
                ReviewNoteScreen(
                    review = uiState,
                    onUpdateReview = onUpdateReview,
                    onRunSizeComparison = onRunSizeComparison,
                    onSaveClick = onSaveClick,
                    onDiscardClick = onDiscardClick
                )
            }
            is YaadUiState.Unreadable -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "I can't read this photo. Try again with more light.",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        OutlinedButton(onClick = onBackClick) { Text("Back") }
                        Button(onClick = { showSnapSheet = true }) { Text("Retake") }
                    }
                }
            }
            is YaadUiState.Error -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
                    ) {
                        Text(
                            text = uiState.reason,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        OutlinedButton(onClick = onBackClick) { Text("Back") }
                        uiState.lastUri?.let { uri ->
                            Button(onClick = { onPhotoSelected(uri) }) { Text("Retry") }
                        }
                    }
                }
            }
        }
    }

    if (showSnapSheet) {
        ModalBottomSheet(onDismissRequest = { showSnapSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Snap a note",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Button(
                    onClick = {
                        showSnapSheet = false
                        launchCamera()
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Take a photo")
                }
                OutlinedButton(
                    onClick = {
                        showSnapSheet = false
                        launchGallery()
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Choose a photo")
                }
                OutlinedButton(
                    onClick = {
                        showSnapSheet = false
                        showTypedDialog = true
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Write a note")
                }
                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }

    if (showTypedDialog) {
        var tKind by remember { mutableStateOf("other") }
        var tTitle by remember { mutableStateOf("") }
        var tDate by remember { mutableStateOf("") }
        var tText by remember { mutableStateOf("") }
        Dialog(onDismissRequest = { showTypedDialog = false }) {
            Card(shape = RoundedCornerShape(16.dp)) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("New note", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    OutlinedTextField(value = tTitle, onValueChange = { tTitle = it }, label = { Text("Title") })
                    OutlinedTextField(value = tKind, onValueChange = { tKind = it }, label = { Text("Kind (bill, invite, other)") })
                    OutlinedTextField(value = tDate, onValueChange = { tDate = it }, label = { Text("Date (optional YYYY-MM-DD)") })
                    OutlinedTextField(value = tText, onValueChange = { tText = it }, label = { Text("Text") }, minLines = 3)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = { showTypedDialog = false }) { Text("Cancel") }
                        Button(
                            onClick = {
                                onAddTypedNote(tKind.ifBlank { "other" }, tTitle, tText, tDate)
                                showTypedDialog = false
                            },
                            enabled = tTitle.isNotBlank() && tText.isNotBlank()
                        ) { Text("Save") }
                    }
                }
            }
        }
    }

}

@Composable
private fun NotesListScreen(
    notes: List<Note>,
    similarState: SimilarNotesUiState,
    onSnapClick: () -> Unit,
    onOpenNote: (Note) -> Unit,
    onCloseNote: () -> Unit,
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
                text = "Yaad · Notes",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
            Button(onClick = onSnapClick) {
                Text("Snap")
            }
        }

        if (notes.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Snap a bill, an invite or a whiteboard.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(notes, key = { it.id }) { note ->
                    NoteRowCard(note = note, onClick = { onOpenNote(note) })
                }
            }
        }
    }

    similarState.selectedNote?.let { note ->
        Dialog(onDismissRequest = onCloseNote) {
            Card(
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .padding(16.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(note.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text("Kind: ${note.kind}", style = MaterialTheme.typography.labelMedium)
                    note.date?.let { Text("Date: $it", style = MaterialTheme.typography.bodyMedium) }
                    note.amount?.let { Text("Amount: $it", style = MaterialTheme.typography.bodyMedium) }
                    if (note.todos.isNotBlank()) {
                        Text("To-dos:\n${note.todos}", style = MaterialTheme.typography.bodyMedium)
                    }

                    val annotatedText = androidx.compose.ui.text.buildAnnotatedString {
                        val body = note.text
                        append(body)
                        val q = similarState.highlightQuote?.trim()
                        if (!q.isNullOrEmpty()) {
                            val idx = body.indexOf(q, ignoreCase = true)
                            if (idx >= 0) {
                                addStyle(
                                    style = androidx.compose.ui.text.SpanStyle(
                                        background = Color(0xFFFFF59D),
                                        color = Color.Black,
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    start = idx,
                                    end = idx + q.length
                                )
                            }
                        }
                    }
                    Text(text = "Text:", style = MaterialTheme.typography.labelMedium)
                    Text(text = annotatedText, style = MaterialTheme.typography.bodySmall)

                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Similar notes",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )

                    when {
                        similarState.isModelMissing -> {
                            MissingEmbeddingCard(adbCommand = similarState.adbCommand)
                        }
                        similarState.isLoading -> {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                Text("Loading embedding model…", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                        similarState.error != null -> {
                            Text(
                                text = similarState.error,
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        similarState.matches.isEmpty() -> {
                            Text(
                                text = "No notes above similarity limit.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        else -> {
                            similarState.matches.forEach { (match, score) ->
                                Card(
                                    shape = RoundedCornerShape(10.dp),
                                    colors = CardDefaults.cardColors(
                                        containerColor = MaterialTheme.colorScheme.surfaceVariant
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onOpenNote(match) }
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(10.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = match.title,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = String.format(java.util.Locale.US, "%.2f", score),
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFF157447)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    TextButton(
                        onClick = onCloseNote,
                        modifier = Modifier.align(Alignment.End)
                    ) {
                        Text("Close")
                    }
                }
            }
        }
    }
}

@Composable
private fun NoteRowCard(note: Note, onClick: () -> Unit) {
    val thumb = rememberBitmap(note.photoPath)

    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (thumb != null) {
                Image(
                    bitmap = thumb.asImageBitmap(),
                    contentDescription = note.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(56.dp)
                        .clip(RoundedCornerShape(10.dp))
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.outlineVariant)
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = note.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f))
                            .padding(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = note.kind,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    note.date?.let { d ->
                        Text(
                            text = d,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    note.amount?.let { a ->
                        Text(
                            text = "· $a",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
                if (com.ai1.models.looksLikeOrders("${note.title} ${note.text}")) {
                    Text(
                        text = "⚠ Looks like it gives orders",
                        fontSize = 11.sp,
                        color = Color(0xFFB3541E),
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReviewNoteScreen(
    review: YaadUiState.Review,
    onUpdateReview: (title: String?, date: String?, amount: String?, todos: String?, text: String?) -> Unit,
    onRunSizeComparison: () -> Unit,
    onSaveClick: () -> Unit,
    onDiscardClick: () -> Unit
) {
    val photoBitmap = rememberBitmap(review.photoPath)
    var showZoom by remember { mutableStateOf(false) }
    var showDatePicker by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "Review note (${review.kind})",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold
        )

        if (photoBitmap != null) {
            Image(
                bitmap = photoBitmap.asImageBitmap(),
                contentDescription = "Tap to zoom",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(180.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { showZoom = true }
            )
            Text(
                text = "Tap photo to zoom",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        if (review.unsure.isNotEmpty()) {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color(0xFFFFF8E1)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "Please check:",
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF795548)
                    )
                    Text(
                        text = review.unsure.joinToString(", "),
                        color = Color(0xFF5D4037),
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        }

        OutlinedTextField(
            value = review.title,
            onValueChange = { onUpdateReview(it, null, null, null, null) },
            label = { Text("Title") },
            modifier = Modifier.fillMaxWidth()
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = review.date,
                onValueChange = { onUpdateReview(null, it, null, null, null) },
                label = { Text("Date (YYYY-MM-DD)") },
                modifier = Modifier.weight(1f)
            )
            OutlinedButton(onClick = { showDatePicker = true }) {
                Text("Pick")
            }
        }

        OutlinedTextField(
            value = review.amount,
            onValueChange = { onUpdateReview(null, null, it, null, null) },
            label = { Text("Amount") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier.fillMaxWidth()
        )

        OutlinedTextField(
            value = review.todos,
            onValueChange = { onUpdateReview(null, null, null, it, null) },
            label = { Text("To-dos (one per line)") },
            minLines = 2,
            modifier = Modifier.fillMaxWidth()
        )

        OutlinedTextField(
            value = review.text,
            onValueChange = { onUpdateReview(null, null, null, null, it) },
            label = { Text("Extracted text") },
            minLines = 4,
            modifier = Modifier.fillMaxWidth()
        )

        // Optional Step 6 size benchmark
        if (review.sourceUri != null) {
            OutlinedButton(
                onClick = onRunSizeComparison,
                enabled = !review.isComparingSizes,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(if (review.isComparingSizes) "Comparing 384 / 1024 / 2048 px…" else "Compare photo sizes (384 / 1024 / 2048)")
            }

            if (review.sizeResults.isNotEmpty()) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text("Size comparison:", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge)
                        review.sizeResults.forEach { res ->
                            val preview = runCatching {
                                val obj = org.json.JSONObject(res.json)
                                "readable=${obj.optBoolean("readable")} · ${obj.optString("text").take(80)}"
                            }.getOrDefault(res.json.take(80))

                            Text(
                                text = "${res.maxSide}px · ${res.kb} KB · ${res.imageTokens ?: "?"} tokens · ${res.ms} ms\n  $preview",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            }
        }

        Text(
            text = "Photos are sent to Gemini to be read.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(
                onClick = onDiscardClick,
                modifier = Modifier.weight(1f)
            ) {
                Text("Discard")
            }
            Button(
                onClick = onSaveClick,
                modifier = Modifier.weight(1f)
            ) {
                Text("Save")
            }
        }
    }

    if (showZoom && photoBitmap != null) {
        Dialog(
            onDismissRequest = { showZoom = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black)
                    .clickable { showZoom = false },
                contentAlignment = Alignment.Center
            ) {
                Image(
                    bitmap = photoBitmap.asImageBitmap(),
                    contentDescription = "Zoomed photo",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }

    if (showDatePicker) {
        val pickerState = rememberDatePickerState()
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        pickerState.selectedDateMillis?.let { millis ->
                            val picked = Instant.ofEpochMilli(millis)
                                .atZone(ZoneOffset.UTC)
                                .toLocalDate()
                                .toString()
                            onUpdateReview(null, picked, null, null, null)
                        }
                        showDatePicker = false
                    }
                ) { Text("OK") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("Cancel") }
            }
        ) {
            DatePicker(state = pickerState)
        }
    }
}

@Composable
private fun rememberBitmap(path: String?): Bitmap? = remember(path) {
    if (path.isNullOrBlank()) null else runCatching { BitmapFactory.decodeFile(path) }.getOrNull()
}

private fun createTempPhotoUri(context: Context): Uri {
    val file = File(context.cacheDir, "yaad_cam_${System.currentTimeMillis()}.jpg")
    return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
}