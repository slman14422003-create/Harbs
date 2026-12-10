package com.salman.herbalencyclopedia

import com.salman.herbalencyclopedia.data.ai.AiConfig
import com.salman.herbalencyclopedia.data.ai.HerbAssistant
import com.salman.herbalencyclopedia.data.ai.SharedLearned
import com.salman.herbalencyclopedia.data.ai.TrainedExample
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class LearnedAnswerSafetyTest {

    private lateinit var savedAuto: List<TrainedExample>
    private var savedEnabled = true

    @Before
    fun save() {
        savedAuto = AiConfig.autoLearnedExamples
        savedEnabled = AiConfig.autoLearnEnabled
        AiConfig.autoLearnEnabled = true
    }

    @After
    fun restore() {
        AiConfig.autoLearnedExamples = savedAuto
        AiConfig.autoLearnEnabled = savedEnabled
    }

    private val benefits = TrainedExample("\u0641\u0648\u0627\u0626\u062f \u0627\u0644\u0628\u0627\u0628\u0648\u0646\u062c", "answer-a")
    private val mint = TrainedExample("\u0641\u0648\u0627\u0626\u062f \u0627\u0644\u0646\u0639\u0646\u0627\u0639", "answer-b")

    @Test
    fun learnedAnswerNeverServedForPregnancyChildOrMedicationQuestions() {
        val pregnancy = "\u0627\u0644\u0628\u0627\u0628\u0648\u0646\u062c \u0644\u0644\u062d\u0627\u0645\u0644"
        val child = "\u0627\u0644\u0646\u0639\u0646\u0627\u0639 \u0644\u0644\u0627\u0637\u0641\u0627\u0644"
        val medication = "\u0627\u0644\u0628\u0627\u0628\u0648\u0646\u062c \u0645\u0639 \u062f\u0648\u0627\u0621 \u0627\u0644\u0636\u063a\u0637"
        AiConfig.autoLearnedExamples = listOf(
            TrainedExample(pregnancy, "unsafe-1"), TrainedExample(child, "unsafe-2"), TrainedExample(medication, "unsafe-3")
        )
        assertFalse(HerbAssistant.hasTrainedMatch(pregnancy))
        assertFalse(HerbAssistant.hasTrainedMatch(child))
        assertFalse(HerbAssistant.hasTrainedMatch(medication))
    }

    @Test
    fun learnedAnswerStillServedForOrdinaryQuestions() {
        AiConfig.autoLearnedExamples = listOf(benefits)
        assertTrue(HerbAssistant.hasTrainedMatch("\u0641\u0648\u0627\u0626\u062f \u0627\u0644\u0628\u0627\u0628\u0648\u0646\u062c"))
    }

    @Test
    fun eligibilityGate() {
        assertFalse(HerbAssistant.isLearnedAnswerAllowed("\u0627\u0644\u0628\u0627\u0628\u0648\u0646\u062c \u0644\u0644\u062d\u0627\u0645\u0644"))
        assertFalse(HerbAssistant.isLearnedAnswerAllowed("\u0627\u0644\u0646\u0639\u0646\u0627\u0639 \u0644\u0644\u0627\u0637\u0641\u0627\u0644"))
        assertFalse(HerbAssistant.isLearnedAnswerAllowed(""))
        assertTrue(HerbAssistant.isLearnedAnswerAllowed("\u0641\u0648\u0627\u0626\u062f \u0627\u0644\u0628\u0627\u0628\u0648\u0646\u062c"))
    }

    @Test
    fun unavailableCloudKeepsLocalData() {
        val local = listOf(benefits)
        assertSame(local, HerbAssistant.mergeLearnedExamples(local, SharedLearned.Unavailable))
    }

    @Test
    fun emptyAvailableCloudRemovesLocalData() {
        val merged = HerbAssistant.mergeLearnedExamples(listOf(benefits), SharedLearned.Available(emptyList()))
        assertTrue(merged.isEmpty())
    }

    @Test
    fun availableCloudReplacesLocalAndDropsUnsafeEntries() {
        val unsafe = TrainedExample("\u0627\u0644\u0628\u0627\u0628\u0648\u0646\u062c \u0644\u0644\u062d\u0627\u0645\u0644", "x")
        val merged = HerbAssistant.mergeLearnedExamples(listOf(benefits), SharedLearned.Available(listOf(mint, unsafe)))
        assertEquals(listOf(mint), merged)
    }

    @Test
    fun legacyOverloadKeepsLocalOnEmptyList() {
        val local = listOf(benefits)
        assertSame(local, HerbAssistant.mergeLearnedExamples(local, emptyList<TrainedExample>()))
    }
}
