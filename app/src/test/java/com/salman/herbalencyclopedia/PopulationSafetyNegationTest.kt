package com.salman.herbalencyclopedia

import com.salman.herbalencyclopedia.data.ai.PopulationSafety
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class PopulationSafetyNegationTest {

    private fun level(text: String) = PopulationSafety.levelOf(text)

    @Test
    fun negatedSuitabilityIsAWarningNotARecommendation() {
        assertEquals("AVOID", level("\u0644\u064a\u0633 \u0645\u0646\u0627\u0633\u0627\u064b \u0644\u0644\u062d\u0627\u0645\u0644"))
        assertEquals("AVOID", level("\u063a\u064a\u0631 \u0645\u0646\u0627\u0633\u0628 \u0644\u0644\u0631\u0636\u0639"))
        assertEquals("AVOID", level("\u0644\u064a\u0633 \u0622\u0645\u0646\u0627\u064b \u0644\u0644\u062d\u0627\u0645\u0644"))
        assertEquals("AVOID", level("\u0644\u064a\u0633\u062a \u0645\u0646\u0627\u0633\u0629 \u0644\u0644\u062d\u0627\u0645\u0644"))
    }

    @Test
    fun adviceAgainstUseIsAWarning() {
        assertEquals("AVOID", level("\u0644\u0627 \u064a\u064f\u0646\u0635\u064e\u062d \u0628\u0647 \u0644\u0644\u0645\u0631\u0636\u0639"))
        assertEquals("AVOID", level("\u0639\u062f\u0645 \u0627\u0644\u0627\u0633\u062a\u062e\u062f\u0627\u0645 \u0623\u062b\u0646\u0627\u0621 \u0627\u0644\u062d\u0645\u0644"))
        assertEquals("AVOID", level("\u0644\u0627 \u064a\u0648\u0635\u0649 \u0628\u0647 \u0644\u0644\u062d\u0627\u0645\u0644"))
    }

    @Test
    fun missingEvidenceIsNeverSafe() {
        assertEquals("CAUTION", level("\u0644\u0645 \u064a\u062b\u0628\u062a \u0623\u0646\u0647 \u0622\u0645\u0646 \u0644\u0644\u0627\u0637\u0641\u0627\u0644"))
        assertEquals("CAUTION", level("\u0644\u0627 \u064a\u0648\u062c\u062f \u062f\u0644\u064a\u0644 \u0639\u0644\u0649 \u0623\u0645\u0627\u0646\u0647 \u0644\u0644\u062d\u0627\u0645\u0644"))
        assertEquals("CAUTION", level("\u063a\u064a\u0631 \u0645\u062b\u0628\u062a \u0623\u0645\u0627\u0646\u0647 \u0644\u0644\u0627\u0637\u0641\u0627\u0644"))
    }

    @Test
    fun plainPositiveStatementsAreSafe() {
        assertEquals("SAFE", level("\u0622\u0645\u0646 \u0644\u0644\u062d\u0627\u0645\u0644"))
        assertEquals("SAFE", level("\u0645\u0646\u0627\u0633\u0628 \u0644\u0644\u0627\u0637\u0641\u0627\u0644"))
    }

    @Test
    fun negationWithinWindowBlocksSafe() {
        assertNotEquals("SAFE", level("\u0647\u0630\u0647 \u0627\u0644\u0639\u0646\u0634\u0628\u0629 \u0644\u064a\u0633\u062a \u0628\u0627\u0644\u0636\u0631\u0648\u0631\u0629 \u0645\u0646\u0627\u0633\u0628\u0629 \u0644\u0644\u062d\u0627\u0645\u0644"))
    }

    @Test
    fun contradictoryStatementsPreferTheWarning() {
        assertEquals("AVOID", level("\u0622\u0645\u0646 \u0644\u0644\u062d\u0627\u0645\u0644 \u0644\u0643\u0646 \u062a\u062c\u0646\u0628 \u0627\u0644\u062c\u0631\u0639\u0627\u062a \u0627\u0644\u0639\u0627\u0644\u064a\u0629"))
    }

    @Test
    fun ambiguousStatementsAreNotSafe() {
        assertNotEquals("SAFE", level("\u0642\u062f \u064a\u0646\u0627\u0633\u0628 \u0627\u0644\u062d\u0627\u0645\u0644"))
    }

    @Test
    fun negatedSuitabilityToleratesSpellingAndInflection() {
        assertEquals("AVOID", level("\u0644\u064a\u0633 \u0645\u0646\u0627\u0633\u0628\u0627\u064b \u0644\u0644\u062d\u0627\u0645\u0644"))
        assertEquals("AVOID", level("\u0644\u064a\u0633\u062a \u0645\u0646\u0627\u0633\u0628\u0629 \u0644\u0644\u062d\u0627\u0645\u0644"))
        assertEquals("AVOID", level("\u0644\u0627 \u064a\u0646\u0628\u063a\u064a \u0627\u0633\u062a\u062e\u062f\u0627\u0645\u0647 \u0644\u0644\u062d\u0627\u0645\u0644"))
        assertEquals("AVOID", level("\u0644\u0627 \u062a\u0635\u0644\u062d \u0644\u0644\u0631\u0636\u0639"))
        assertEquals("SAFE", level("\u0645\u0646\u0627\u0633\u0628 \u0644\u0644\u062d\u0627\u0645\u0644"))
    }
}
