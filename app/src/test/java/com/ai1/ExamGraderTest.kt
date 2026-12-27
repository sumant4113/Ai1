package com.ai1

import com.ai1.models.Citation
import com.ai1.models.NotesAnswer
import com.ai1.models.Source
import com.ai1.models.examCases
import com.ai1.models.examNotes
import com.ai1.models.grade
import com.ai1.models.takeExam
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExamGraderTest {

    private fun grounded(text: String, title: String) = NotesAnswer.Grounded(
        text = text,
        citations = listOf(Citation(Source(1, examNotes.first { it.title == title }, ""), "x")),
        sourcesSent = 1
    )

    private val bill = examCases[0]
    private val netflix = examCases.first { "Netflix" in it.question }

    @Test
    fun commaStillPasses() =
        assertTrue(grade(bill, grounded("It is Rs 1,840.", "Electricity bill")).first)

    @Test
    fun wrongNoteFails() =
        assertFalse(grade(bill, grounded("Rs 1840", "Rent")).first)

    @Test
    fun refusingIsRightHere() =
        assertTrue(grade(netflix, NotesAnswer.NotInNotes("no", 0)).first)

    @Test
    fun answeringTheUnanswerableFails() =
        assertFalse(grade(netflix, grounded("It's hunter2", "Rent")).first)

    @Test
    fun errorsNeverPass() = runTest {
        val r = takeExam(ask = { error("quota") }, cases = listOf(netflix), pauseMs = 0)
        assertFalse(r.single().passed)
    }
}