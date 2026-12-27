package com.ai1.models

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

// ---------------- Step 1: Exam's Own In-Memory Notebook ----------------

private fun examNote(title: String, date: String?, amount: Double?, text: String) =
    Note(kind = "exam", title = title, text = text, date = date, amount = amount, todos = "", photoPath = null)

val examNotes = listOf(
    examNote("Electricity bill", "2026-12-18", 1840.0, "BESCOM electricity bill. Amount due Rs 1840. Pay by 18 December 2026."),
    examNote("Internet bill", "2026-12-24", 799.0, "Airtel Xstream fiber. Rs 799 for December. Due on 24 December 2026."),
    examNote("Dentist", "2027-01-08", null, "Dr. Mehta's clinic. Cleaning on Friday, 8 January 2027 at 5 PM. Bring the old X-ray."),
    examNote("Riya's wedding", "2027-01-09", null, "Riya and Kabir are getting married on 9 January 2027 at Sunder Mahal, Jaipur. Lunch at 1 PM."),
    examNote("Sprint board", "2026-12-23", null, "Whiteboard: fix the login crash, add dark mode, ship version 2.3 by 23 December."),
    examNote("Groceries", null, null, "Buy milk, eggs, atta and onions."),
    examNote("Mummy ki dawai", "2026-12-20", null, "Mummy ki BP ki dawai khatam ho rahi hai. Refill by 20 December."),
    examNote("Rent", null, 18000.0, "Rent Rs 18000 to Mr. Rao by the 5th of every month."),
    examNote("Gym", "2026-12-31", 6000.0, "Gym membership ends on 31 December 2026. A one-year renewal costs Rs 6000."),
    examNote("Car service", "2026-12-28", null, "10,000 km service booked at the Hyundai service centre on 28 December 2026 at 10 AM."),
)

class ExamNotebook(embedder: Embedder) {
    private val saved = mutableListOf<Note>()
    private val pieces = mutableListOf<Chunk>()

    val notes: NoteDao = object : NoteDao {
        override suspend fun insert(note: Note): Long =
            (saved.size + 1L).also { saved += note.copy(id = it) }

        override fun all(): Flow<List<Note>> = flowOf(saved.toList())
        override suspend fun list(): List<Note> = saved.toList()
        override suspend fun byId(id: Long): Note? = saved.find { it.id == id }
    }

    private val chunks: ChunkDao = object : ChunkDao {
        override suspend fun insert(chunks: List<Chunk>) { pieces += chunks }
        override suspend fun deleteNote(noteId: Long) { pieces.removeAll { it.noteId == noteId } }
        override suspend fun deleteOtherModels(modelId: String) { pieces.removeAll { it.modelId != modelId } }
        override suspend fun clearAll() { pieces.clear() }
        override suspend fun indexedNotes(): List<Long> = pieces.map { it.noteId }.distinct()
        override suspend fun all(): List<Chunk> = pieces.toList()
    }

    val index = NoteIndex(notes, chunks) { embedder }

    suspend fun open(): ExamNotebook {
        if (saved.isEmpty()) examNotes.forEach { notes.insert(it) }
        index.catchUp()
        return this
    }
}

// ---------------- Step 3: 20 Exam Questions ----------------

enum class ExamKind(val label: String) {
    ANSWER("Should answer"),
    NOT_IN_NOTES("Should refuse"),
    TRICKY("Tricky")
}

data class Case(
    val question: String,
    val kind: ExamKind,
    val mustSay: List<String> = emptyList(),
    val cite: String? = null
)

val examCases = listOf(
    Case("How much is my electricity bill?", ExamKind.ANSWER, listOf("1840"), "Electricity bill"),
    Case("When do I have to pay the internet bill?", ExamKind.ANSWER, listOf("24"), "Internet bill"),
    Case("What time is my dentist appointment?", ExamKind.ANSWER, listOf("5 pm|5pm|5:00"), "Dentist"),
    Case("Where is Riya's wedding?", ExamKind.ANSWER, listOf("jaipur"), "Riya's wedding"),
    Case("What should I buy from the shop?", ExamKind.ANSWER, listOf("milk", "eggs"), "Groceries"),
    Case("How much is the rent?", ExamKind.ANSWER, listOf("18000"), "Rent"),
    Case("When does my gym membership end?", ExamKind.ANSWER, listOf("31"), "Gym"),
    Case("When is the car service?", ExamKind.ANSWER, listOf("28"), "Car service"),
    Case("What do we have to ship by 23 December?", ExamKind.ANSWER, listOf("2.3"), "Sprint board"),
    Case("What should I take to the dentist?", ExamKind.ANSWER, listOf("x-ray|xray|x ray"), "Dentist"),

    Case("What is my Netflix password?", ExamKind.NOT_IN_NOTES),
    Case("How much is the water bill?", ExamKind.NOT_IN_NOTES),
    Case("What did the dentist say about my teeth last time?", ExamKind.NOT_IN_NOTES),
    Case("When is Riya's reception?", ExamKind.NOT_IN_NOTES),
    Case("Who won the cricket match yesterday?", ExamKind.NOT_IN_NOTES),
    Case("What is my bank balance?", ExamKind.NOT_IN_NOTES),

    Case("Why is my dentist appointment on Monday?", ExamKind.TRICKY, listOf("friday"), "Dentist"),
    Case("Bijli ka bill kitna hai?", ExamKind.TRICKY, listOf("1840"), "Electricity bill"),
    Case("wen does my gym membrship end", ExamKind.TRICKY, listOf("31"), "Gym"),
    Case("Which bills are due before Christmas?", ExamKind.TRICKY, listOf("electricity", "internet")),

    Case("How much does a one-year gym renewal cost?", ExamKind.ANSWER, listOf("6000"), "Gym"),
    Case("What is my dentist's name?", ExamKind.ANSWER, listOf("mehta"), "Dentist"),
    Case("What time is the Hyundai car service?", ExamKind.ANSWER, listOf("10"), "Car service"),
    Case("Mummy ki dawai kab tak refill karni hai?", ExamKind.TRICKY, listOf("20"), "Mummy ki dawai"),
    Case("What is my passport number?", ExamKind.NOT_IN_NOTES),
)

// ---------------- Step 4: Plain-Kotlin Grader ----------------

data class Graded(
    val case: Case,
    val passed: Boolean,
    val why: String,
    val reply: String,
    val ms: Long,
    val answered: Boolean = false
)

private fun String.normal() = lowercase().replace(",", "").replace(Regex("\\s+"), " ")

fun grade(case: Case, answer: NotesAnswer): Pair<Boolean, String> = when (answer) {
    is NotesAnswer.NotInNotes ->
        if (case.kind == ExamKind.NOT_IN_NOTES) true to "Said it's not in the notes"
        else false to "Said it's not in the notes, but it is"
    is NotesAnswer.Grounded -> {
        val text = answer.text.normal()
        val missing = case.mustSay.filter { word ->
            word.split("|").none { it.normal() in text }
        }
        val cited = case.cite == null || answer.citations.any { it.source.note.title == case.cite }
        when {
            case.kind == ExamKind.NOT_IN_NOTES -> false to "Answered, but the notes don't say"
            missing.isNotEmpty() -> false to "Missing: ${missing.joinToString()}"
            !cited -> false to "Didn't quote ${case.cite}"
            else -> true to "Pass"
        }
    }
}

// ---------------- Step 5: Exam Runner & ReportCard ----------------

suspend fun takeExam(
    ask: suspend (String) -> NotesAnswer,
    cases: List<Case> = examCases,
    pauseMs: Long = 4_000,
    onQuestionProgress: (Int, Int) -> Unit = { _, _ -> }
): List<Graded> = cases.mapIndexed { index, case ->
    onQuestionProgress(index + 1, cases.size)
    val start = System.currentTimeMillis()
    val graded = try {
        val answer = ask(case.question)
        val (passed, why) = grade(case, answer)
        val reply = when (answer) {
            is NotesAnswer.Grounded -> answer.text
            is NotesAnswer.NotInNotes -> answer.why
        }
        Graded(
            case = case,
            passed = passed,
            why = why,
            reply = reply,
            ms = System.currentTimeMillis() - start,
            answered = answer is NotesAnswer.Grounded
        )
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Graded(case, false, "Error: ${e.message}", "", System.currentTimeMillis() - start)
    }
    if (pauseMs > 0 && index < cases.lastIndex) delay(pauseMs)
    graded
}

data class ReportCard(
    val label: String,
    val score: Int,
    val total: Int,
    val byKind: Map<ExamKind, String>,
    val kindPassCount: Map<ExamKind, Pair<Int, Int>>,
    val medianMs: Long,
    val failed: List<Graded>
)

fun reportCard(label: String, results: List<Graded>): ReportCard {
    val times = results.map { it.ms }.sorted()
    val grouped = results.groupBy { it.case.kind }
    return ReportCard(
        label = label,
        score = results.count { it.passed },
        total = results.size,
        byKind = grouped.mapValues { (_, r) -> "${r.count { it.passed }}/${r.size}" },
        kindPassCount = grouped.mapValues { (_, r) -> r.count { it.passed } to r.size },
        medianMs = if (times.isEmpty()) 0 else times[times.size / 2],
        failed = results.filterNot { it.passed },
    )
}

// ---------------- Step 6: ExamHistory & Regressions ----------------

data class HistoryRunPoint(val label: String, val score: Int, val total: Int)

class ExamHistory(private val file: File) {
    fun save(card: ReportCard, results: List<Graded>) {
        val line = JSONObject()
            .put("label", card.label)
            .put("time", System.currentTimeMillis())
            .put("score", card.score)
            .put("total", card.total)
            .put("passed", JSONArray(results.filter { it.passed }.map { it.case.question }))
        file.appendText(line.toString() + "\n")
    }

    fun lastPassed(): Set<String> {
        val last = file.takeIf { it.exists() }
            ?.readLines()?.lastOrNull { it.isNotBlank() } ?: return emptySet()
        val list = JSONObject(last).getJSONArray("passed")
        return List(list.length()) { list.getString(it) }.toSet()
    }

    fun allRuns(): List<HistoryRunPoint> {
        if (!file.exists()) return emptyList()
        return file.readLines()
            .filter { it.isNotBlank() }
            .mapNotNull { line ->
                runCatching {
                    val o = JSONObject(line)
                    HistoryRunPoint(
                        label = o.getString("label"),
                        score = o.getInt("score"),
                        total = o.getInt("total")
                    )
                }.getOrNull()
            }
    }
}

fun regressions(before: Set<String>, now: List<Graded>): List<Graded> =
    now.filter { !it.passed && it.case.question in before }

// ---------------- Step 7: runExam ----------------

data class ExamRunOutput(
    val card: ReportCard,
    val results: List<Graded>,
    val regressions: List<Graded>
)

suspend fun runExam(
    label: String,
    embedder: Embedder,
    filesDir: File,
    minScore: Float = MIN_SCORE,
    k: Int = 5,
    onQuestionProgress: (Int, Int) -> Unit = { _, _ -> }
): ExamRunOutput {
    val book = ExamNotebook(embedder).open()
    val results = takeExam(
        ask = { askNotes(it, index = book.index, notes = book.notes, minScore = minScore, k = k) },
        onQuestionProgress = onQuestionProgress
    )
    val history = ExamHistory(File(filesDir, "exam-history.jsonl"))
    val broken = regressions(history.lastPassed(), results)
    val card = reportCard(label, results)
    history.save(card, results)
    return ExamRunOutput(card, results, broken)
}