package com.ai1

import com.ai1.models.pick
import com.ai1.models.probabilities
import com.ai1.models.scores
import com.ai1.models.shortlist
import org.junit.Assert.assertEquals
import org.junit.Test

class SamplerTest {

    @Test
    fun probabilitiesAddUpToOne() {
        val temperatures = listOf(0.1, 0.7, 1.0, 2.0)
        for (temp in temperatures) {
            val probs = probabilities(scores, temp)
            assertEquals(1.0, probs.sumOf { it.second }, 1e-6)
        }
    }

    @Test
    fun topKOneAlwaysPicksFlexible() {
        val probs = probabilities(scores, temperature = 1.0)
        val shortlisted = shortlist(probs, topK = 1, topP = 1.0)

        repeat(50) {
            assertEquals("flexible", pick(shortlisted))
        }
    }
}