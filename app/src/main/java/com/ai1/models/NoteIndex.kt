package com.ai1.models

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.ai1.models.Yaad.getOrCreateEmbedder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

// ---------------- Step 1: Chunking ----------------

fun chunkText(text: String, maxChars: Int = 600, overlap: Int = 100): List<String> {
    val clean = text.trim()
    if (clean.isEmpty()) return emptyList()
    val chunks = mutableListOf<String>()
    var start = 0
    while (start < clean.length) {
        var end = minOf(start + maxChars, clean.length)
        if (end < clean.length) {
            val window = clean.substring(start, end)
            val cut = listOf("\n\n", "\n", ". ", " ")
                .map { window.lastIndexOf(it) }
                .firstOrNull { it > maxChars / 2 }
            if (cut != null) end = start + cut + 1
        }
        chunks += clean.substring(start, end).trim()
        if (end == clean.length) break
        val back = clean.indexOf(' ', (end - overlap).coerceAtLeast(start))
        val nextStart = if (back in (start + 1) until (end - 1)) back + 1 else end
        start = nextStart.coerceAtLeast(start + 1)
    }
    return chunks.filter { it.isNotEmpty() }
}

// ---------------- Step 2: Separate Vector Index DB ----------------

@Entity(tableName = "chunks", indices = [Index("noteId")])
class Chunk(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val noteId: Long,
    val text: String,
    val vector: ByteArray,
    val modelId: String,
)

@Dao
interface ChunkDao {
    @Insert
    suspend fun insert(chunks: List<Chunk>)

    @Query("DELETE FROM chunks WHERE noteId = :noteId")
    suspend fun deleteNote(noteId: Long)

    @Query("DELETE FROM chunks WHERE modelId != :modelId")
    suspend fun deleteOtherModels(modelId: String)

    @Query("DELETE FROM chunks")
    suspend fun clearAll()

    @Query("SELECT DISTINCT noteId FROM chunks")
    suspend fun indexedNotes(): List<Long>

    @Query("SELECT * FROM chunks")
    suspend fun all(): List<Chunk>

    @Transaction
    suspend fun replace(noteId: Long, chunks: List<Chunk>) {
        deleteNote(noteId)
        insert(chunks)
    }
}

@Database(entities = [Chunk::class], version = 1, exportSchema = false)
abstract class IndexDb : RoomDatabase() {
    abstract fun chunks(): ChunkDao
}

fun FloatArray.toBytes(): ByteArray =
    ByteBuffer.allocate(size * 4).order(ByteOrder.LITTLE_ENDIAN)
        .also { it.asFloatBuffer().put(this) }.array()

fun ByteArray.toFloats(): FloatArray =
    FloatArray(size / 4).also {
        ByteBuffer.wrap(this).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer().get(it)
    }

// ---------------- Steps 3, 4 & 5: Indexing + Hybrid Search ----------------

private val smallWords = (
    "the and for are was what when where which who how does did can you your " +
        "have has this that with from about there"
    ).split(" ").toSet()

class NoteIndex(
    private val notes: NoteDao,
    private val chunks: ChunkDao,
    private val embedderProvider: () -> Embedder?
) {
    data class Hit(
        val noteId: Long,
        val text: String,
        val cosine: Float,
        val words: Int
    )

    suspend fun add(note: Note, maxChars: Int = 600) {
        val embedder = embedderProvider() ?: return
        val fullText = listOfNotNull(
            note.title,
            note.date?.let { "Date: $it" },
            note.amount?.let { "Amount: $it" },
            note.text,
            note.todos.takeIf { it.isNotBlank() }
        ).joinToString("\n")

        val rows = chunkText(fullText, maxChars = maxChars).map { piece ->
            Chunk(
                noteId = note.id,
                text = piece,
                vector = embedder.forDocument(note.title, piece).toBytes(),
                modelId = embedder.modelId,
            )
        }
        chunks.replace(note.id, rows)
    }

    suspend fun catchUp(maxChars: Int = 600, forceRebuild: Boolean = false) {
        val embedder = embedderProvider() ?: return
        if (forceRebuild) {
            chunks.clearAll()
        } else {
            chunks.deleteOtherModels(embedder.modelId)
        }
        val done = chunks.indexedNotes().toSet()
        notes.list().filter { it.id !in done }.forEach { add(it, maxChars) }
    }

    private suspend fun score(query: String): List<Hit> = withContext(Dispatchers.Default) {
        val embedder = embedderProvider() ?: return@withContext emptyList()
        val q = embedder.forQuery(query)
        val words = query.lowercase()
            .split(Regex("[^\\p{L}\\p{M}\\p{N}]+"))
            .filter { it.length > 2 && it !in smallWords }
            .toSet()

        chunks.all().map { c ->
            val text = c.text.lowercase()
            Hit(
                noteId = c.noteId,
                text = c.text,
                cosine = dot(q, c.vector.toFloats()),
                words = words.count { it in text }
            )
        }
    }

    suspend fun byMeaning(query: String, k: Int = 20): List<Hit> =
        score(query).sortedByDescending { it.cosine }.take(k)

    suspend fun byWords(query: String, k: Int = 20): List<Hit> =
        score(query).filter { it.words > 0 }.sortedByDescending { it.words }.take(k)

    suspend fun search(query: String, k: Int = 20): List<Hit> {
        val hits = score(query)
        val meaning = hits.sortedByDescending { it.cosine }.take(20)
        val words = hits.filter { it.words > 0 }.sortedByDescending { it.words }.take(20)

        val points = HashMap<Hit, Double>()
        for (list in listOf(meaning, words)) {
            list.forEachIndexed { place, hit ->
                points.merge(hit, 1.0 / (60 + place + 1), Double::plus)
            }
        }
        return points.entries
            .sortedByDescending { it.value }
            .take(k)
            .map { it.key }
    }
}

// ---------------- Step 6: App-wide Yaad Singleton & Worker ----------------

object Yaad {
    private lateinit var app: Context
    private var sharedEmbedder: Embedder? = null

    fun init(context: Context) {
        app = context.applicationContext
    }

    val notes: NoteDao by lazy { openNotesDb(app).notes() }

    val indexDb: IndexDb by lazy {
        Room.databaseBuilder(app, IndexDb::class.java, "index.db").build()
    }

    fun getOrCreateEmbedder(): Embedder? {
        sharedEmbedder?.let { return it }
        val file = findEmbeddingModelFile(app) ?: return null
        val cache = File(app.cacheDir, "embedder_cache").apply { mkdirs() }
        return Embedder(file, cache).also { sharedEmbedder = it }
    }

    val index: NoteIndex by lazy {
        NoteIndex(notes, indexDb.chunks()) { getOrCreateEmbedder() }
    }

    val costMeter: CostMeter by lazy { CostMeter() }

    val answerCache: AnswerCache by lazy {
        AnswerCache(
            embed = { q ->
                getOrCreateEmbedder()?.forSimilarity(q) ?: FloatArray(0)
            }
        )
    }
}

const val INDEX_WORK = "index"

class IndexWorker(context: Context, params: WorkerParameters) :
    CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        Yaad.init(applicationContext)
        val maxChars = inputData.getInt("maxChars", 600)
        val forceRebuild = inputData.getBoolean("forceRebuild", false)
        return try {
            Yaad.index.catchUp(maxChars = maxChars, forceRebuild = forceRebuild)
            Result.success()
        } catch (_: Throwable) {
            Result.failure()
        }
    }
}

fun indexSoon(context: Context, maxChars: Int = 600, forceRebuild: Boolean = false) {
    val request = OneTimeWorkRequestBuilder<IndexWorker>()
        .setInputData(
            androidx.work.workDataOf(
                "maxChars" to maxChars,
                "forceRebuild" to forceRebuild
            )
        )
        .build()
    WorkManager.getInstance(context).enqueueUniqueWork(
        INDEX_WORK,
        if (forceRebuild) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.APPEND_OR_REPLACE,
        request
    )
}

fun isIndexingFlow(context: Context): Flow<Boolean> =
    WorkManager.getInstance(context).getWorkInfosForUniqueWorkFlow(INDEX_WORK).map { infos ->
        infos.any { it.state == WorkInfo.State.ENQUEUED || it.state == WorkInfo.State.RUNNING }
    }

// ---------------- Step 7: Recall@5 Evaluation ----------------

data class SearchProbe(val question: String, val noteId: Long)

suspend fun recallAt5(
    probes: List<SearchProbe>,
    search: suspend (String) -> List<NoteIndex.Hit>
): Float {
    if (probes.isEmpty()) return 0f
    val found = probes.count { p ->
        search(p.question)
            .distinctBy { it.noteId }
            .take(5)
            .any { it.noteId == p.noteId }
    }
    return found.toFloat() / probes.size
}