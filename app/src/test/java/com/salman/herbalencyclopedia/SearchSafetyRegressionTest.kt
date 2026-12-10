package com.salman.herbalencyclopedia

import com.salman.herbalencyclopedia.data.ai.HerbAssistant
import com.salman.herbalencyclopedia.data.ai.SemanticIndex
import com.salman.herbalencyclopedia.data.model.Herb
import com.salman.herbalencyclopedia.data.search.HybridSearch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchSafetyRegressionTest {

    @Test
    fun medicalQuestionsRequireDoctorNotice() {
        assertTrue(HerbAssistant.requiresDoctorNotice("\u0627\u0644\u0628\u0627\u0628\u0648\u0646\u062c \u0644\u0644\u062d\u0627\u0645\u0644"))
        assertTrue(HerbAssistant.requiresDoctorNotice("\u0627\u0644\u0646\u0639\u0646\u0627\u0639 \u0644\u0644\u0627\u0637\u0641\u0627\u0644"))
        assertFalse(HerbAssistant.requiresDoctorNotice("\u0641\u0648\u0627\u0626\u062f \u0627\u0644\u0628\u0627\u0628\u0648\u0646\u062c"))
    }

    @Test
    fun emptyAndHugeQueriesDoNotCrash() {
        val herbs = SemoTestData.herbs
        assertTrue(runBlocking { HybridSearch.rank("", herbs) }.isEmpty)
        assertTrue(runBlocking { HybridSearch.rank("   ", herbs) }.isEmpty)
        runBlocking { HybridSearch.rank("\u0641\u0648\u0627\u0626\u062f \u0627\u0644\u0628\u0627\u0628\u0648\u0646\u062c".repeat(400), herbs) }
    }

    @Test
    fun semanticIndexSeesSameLengthEditsToWarnings() {
        fun herb(warning: String) = Herb(
            id = "h1", name = "\u0627\u0644\u0628\u0627\u0628\u0648\u0646\u062c", benefits = "\u064a\u0645\u0646\u062d \u0627\u0644\u0631\u0627\u062d\u0629 \u0648\u0627\u0644\u0647\u062f\u0648\u0627\u0621",
            warnings = warning, usage = "\u064a\u0648\u0636\u0639 \u0641\u064a \u0627\u0644\u0645\u0627\u0621 \u0627\u0644\u0635\u0627\u062e\u0646"
        )
        val before = listOf(herb("\u062a\u0633\u0628\u0628 \u0627\u0644\u062f\u0648\u0627\u0631 \u0639\u0646\u062f \u0627\u0644\u0627\u0641\u0631\u0627\u0637"))
        val after = listOf(herb("\u062a\u0633\u0628\u0628 \u0627\u0644\u0635\u062f\u0627\u0639 \u0639\u0646\u062f \u0627\u0644\u0627\u0641\u0631\u0627\u0637"))
        SemanticIndex.rank("\u0627\u0644\u0635\u062f\u0627\u0639", before)
        val hits = SemanticIndex.rank("\u0627\u0644\u0635\u062f\u0627\u0639", after)
        assertTrue(hits.any { it.text.contains("\u0627\u0644\u0635\u062f\u0627\u0639") })
    }
}
