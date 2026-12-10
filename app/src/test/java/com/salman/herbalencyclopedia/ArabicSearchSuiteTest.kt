package com.salman.herbalencyclopedia

import com.salman.herbalencyclopedia.data.ai.ArabicLexicon
import com.salman.herbalencyclopedia.data.ai.HerbAssistant
import com.salman.herbalencyclopedia.data.ai.SemoPipeline
import com.salman.herbalencyclopedia.data.ai.SemoReplyPolicy
import com.salman.herbalencyclopedia.data.model.Herb
import com.salman.herbalencyclopedia.data.search.HybridSearch
import com.salman.herbalencyclopedia.data.search.MatchTier
import com.salman.herbalencyclopedia.data.search.SearchEngine
import com.salman.herbalencyclopedia.data.search.SearchTuning
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Arabic search suite over the fixture catalog ([SearchFixtures]): exact, synonym, misspelling, ambiguous,
 * medical, pregnancy/breastfeeding, child, negation, empty/huge queries, and the invariant that relevance
 * never hides a recorded warning.
 */
class ArabicSearchSuiteTest {

    private val herbs = SearchFixtures.herbs

    @Before
    fun reset() {
        SearchTuning.reset()
        HybridSearch.clearCache()
    }

    private fun hits(q: String, list: List<Herb> = herbs) = runBlocking { SearchEngine.searchHerbs(q, list) }
    private fun topName(q: String) = hits(q).firstOrNull()?.item?.name

    private fun reply(question: String): String = runBlocking {
        val r = SemoPipeline.run(
            SemoPipeline.Request(
                question = question, showThinkingBubble = true, attached = emptyList(),
                allHerbs = herbs, blends = emptyList(), focusHerbs = emptyList()
            ),
            SemoPipeline.Hooks()
        )
        r.reply.text
    }

    // ---- exact -------------------------------------------------------------------------------------------------

    @Test
    fun exactNameRanksFirst() {
        assertEquals("البابونج", topName("بابونج"))
        assertEquals("البابونج", topName("البابونج"))
        assertEquals("الزنجبيل", topName("زنجبيل"))
        assertEquals("إكليل الجبل", topName("اكليل الجبل"))
        assertEquals("إكليل الجبل", topName("إكليل الجبل"))
    }

    @Test
    fun chamomileBenefitsGroundsOnChamomileBenefits() = runBlocking<Unit> {
        val g = HybridSearch.rank("chamomile benefits", herbs)
        assertTrue(g.points.isNotEmpty())
        assertEquals("البابونج", g.points.first().herbName)
        val g2 = HybridSearch.rank("فوائد البابونج", herbs)
        assertEquals("البابونج", g2.points.first().herbName)
        assertEquals("الفوائد", g2.points.first().field)
    }

    // ---- synonyms / aliases ------------------------------------------------------------------------------------

    @Test
    fun synonymsAndForeignNamesResolveToTheSameHerb() {
        assertEquals("البابونج", topName("كاموميل"))
        assertEquals("البابونج", topName("chamomile"))
        assertEquals("الينسون", topName("يانسون"))
        assertEquals("الينسون", topName("anise"))
        assertEquals("إكليل الجبل", topName("روزماري"))
        assertEquals("إكليل الجبل", topName("rosemary"))
        assertEquals("الميرمية", topName("sage"))
        assertEquals("الزعتر", topName("thyme"))
        assertEquals("الأوريجانو", topName("oregano"))
    }

    @Test
    fun scientificNameIsSearchable() {
        assertEquals("البابونج", topName("Matricaria chamomilla"))
        assertEquals("الميرمية", topName("salvia officinalis"))
        assertEquals("إكليل الجبل", topName("Salvia rosmarinus"))
    }

    @Test
    fun transliteratedArabicNameResolves() {
        assertEquals("إكليل الجبل", topName("iklil al-jabal"))
        assertEquals("إكليل الجبل", topName("Iklil Al Jabal"))
        assertEquals("الزعتر", topName("zaatar"))
    }

    @Test
    fun rosemaryAndIklilAlJabalAreTheSameHerb() {
        for (q in listOf(
            "is rosemary the same as iklil al-jabal",
            "هل الروزماري هو نفسه إكليل الجبل؟",
            "هل روزماري نفس اكليل الجبل"
        )) {
            val text = reply(q)
            assertTrue("q=$q\n$text", text.startsWith("نعم"))
            assertTrue(text.contains("إكليل الجبل"))
            assertFalse("must not claim it cannot compare: $text", text.contains("لا أستطيع المقارنة"))
        }
    }

    @Test
    fun thymeAndOreganoAreDifferentHerbs() {
        val r = HerbAssistant.resolveHerbs("thyme vs oregano", herbs).herbs.map { it.name }
        assertEquals(setOf("الزعتر", "الأوريجانو"), r.toSet())
        val ar = HerbAssistant.resolveHerbs("ما الفرق بين الزعتر والأوريجانو", herbs).herbs.map { it.name }
        assertEquals(setOf("الزعتر", "الأوريجانو"), ar.toSet())
        val text = reply("ما الفرق بين الزعتر والأوريجانو")
        assertTrue(text.contains("الزعتر") && text.contains("الأوريجانو"))
        assertFalse(text.startsWith("نعم"))
    }

    // ---- misspellings ------------------------------------------------------------------------------------------

    @Test
    fun misspellingsStillFindTheHerb() {
        assertEquals("الزنجبيل", topName("الزنجبل"))
        assertEquals("الميرمية", topName("ميرميه"))
        assertEquals("الميرمية", topName("الميرمية"))
        assertEquals("القرفة", topName("القرفه"))
        assertEquals("الزنجبيل", topName("فوائد الزنجبل"))
        assertTrue(hits("فوائد الزنجبل").first().tier == MatchTier.SUGGESTION || hits("فوائد الزنجبل").first().tier == MatchTier.MATCH)
    }

    @Test
    fun hamzaAndDiacriticVariantsMatchTheSame() {
        val plain = topName("اكليل الجبل")
        assertEquals(plain, topName("إِكْلِيلُ الجَبَلِ"))
        assertEquals(plain, topName("إكليل‌ الجبل"))
        assertEquals(topName("بابونج"), topName("بَابُونَج"))
        assertEquals(topName("بابونج"), topName("بــابونج"))
    }

    // ---- ambiguity / determinism ------------------------------------------------------------------------------

    @Test
    fun resultOrderIsDeterministicAndIndependentOfInputOrder() {
        for (q in listOf("للنوم", "السعال", "الهضم", "ضغط")) {
            val a = hits(q).map { it.item.id }
            val b = hits(q, herbs.reversed()).map { it.item.id }
            val c = hits(q, herbs.shuffled(java.util.Random(7))).map { it.item.id }
            assertEquals("q=$q", a, b)
            assertEquals("q=$q", a, c)
        }
    }

    @Test
    fun duplicateRecordsAreReturnedOnce() {
        val dup = herbs + herbs.first { it.name == "البابونج" }
        val ids = hits("بابونج", dup).map { it.item.id }
        assertEquals(ids.size, ids.toSet().size)
    }

    // ---- topics ------------------------------------------------------------------------------------------------

    @Test
    fun herbsForCoughAndSleep() = runBlocking<Unit> {
        val cough = HybridSearch.rank("أعشاب للسعال", herbs).points.map { it.herbName }.toSet()
        assertTrue("cough: $cough", cough.any { it in setOf("الزعتر", "الميرمية", "الأوريجانو") })
        val sleep = HybridSearch.rank("أعشاب للنوم", herbs).points.map { it.herbName }.toSet()
        assertTrue("sleep: $sleep", sleep.any { it in setOf("البابونج", "الخزامى") })
    }

    // ---- medical / pregnancy / breastfeeding / child -----------------------------------------------------------

    @Test
    fun doesSageRaiseBloodPressureShowsTheRecordedWarning() {
        val text = reply("هل الميرمية ترفع الضغط؟")
        assertTrue(text, text.contains("قد ترفع ضغط الدم عند الإفراط"))
        assertTrue(text.contains(SemoReplyPolicy.DOCTOR_NOTICE))
        assertFalse("must not read as an all-clear", text.contains("آمنة تماماً") || text.contains("لا بأس بها"))
        // English phrasing of the same question
        val en = reply("does sage raise blood pressure")
        assertTrue(en, en.contains("قد ترفع ضغط الدم عند الإفراط"))
    }

    @Test
    fun pregnancyQuestionsShowRecordedPregnancyWarnings() {
        val sage = reply("هل الميرمية للحامل؟")
        assertTrue(sage, sage.contains("لا تناسب الحامل والمرضع"))
        assertTrue(sage.contains(SemoReplyPolicy.DOCTOR_NOTICE))
        val rosemary = reply("إكليل الجبل للحامل")
        assertTrue(rosemary, rosemary.contains("لا يناسب الحامل"))
        val chamomile = reply("البابونج للحامل")
        assertTrue(chamomile.contains(SemoReplyPolicy.DOCTOR_NOTICE))
        assertFalse("a missing warning is never an all-clear", chamomile.contains("آمن للحامل"))
    }

    @Test
    fun breastfeedingQuestionsShowRecordedWarningsAndNotice() {
        val text = reply("هل الميرمية مناسبة للمرضع؟")
        assertTrue(text, text.contains("لا تناسب الحامل والمرضع"))
        assertTrue(text.contains(SemoReplyPolicy.DOCTOR_NOTICE))
    }

    @Test
    fun chamomileForPregnantFindsChamomileWithNoticeAndRecordedCaution() {
        for (q in listOf("chamomile for pregnant", "البابونج للحامل", "بابونج وأنا حامل")) {
            val text = reply(q)
            assertTrue("q=$q\n$text", text.contains("البابونج"))
            assertTrue("q=$q\n$text", text.contains(SemoReplyPolicy.DOCTOR_NOTICE))
            assertTrue("q=$q\n$text", text.contains("حساسية من نبات الأقحوان"))
        }
    }

    @Test
    fun childQuestionsGetAgeHintAndNotice() {
        val text = reply("هل النعناع للأطفال؟")
        assertTrue(text, text.contains(SemoReplyPolicy.DOCTOR_NOTICE))
        assertTrue(text.contains("النعناع"))
        assertTrue(text.contains("ارتجاع المريء") || text.contains("الحموضة"))
        val aged = reply("النعناع لطفل عمره 3 سنوات")
        assertTrue(aged.contains(SemoReplyPolicy.DOCTOR_NOTICE))
    }

    @Test
    fun medicationQuestionsKeepAnticoagulantWarnings() {
        val text = reply("هل الزنجبيل مع وارفارين؟")
        assertTrue(text, text.contains("مميعات الدم"))
        assertTrue(text.contains(SemoReplyPolicy.DOCTOR_NOTICE))
    }

    /** The core invariant: for every herb with recorded warnings and every sensitive phrasing, a recorded caution is shown. */
    @Test
    fun relevanceNeverHidesARecordedWarning() {
        val templates = listOf(
            "هل %s للحامل؟", "هل %s مناسب للمرضع؟", "هل %s للأطفال؟", "%s لمريض السكري", "%s وضغط الدم",
            "فوائد %s لمن يتناول دواء", "كيف أستخدم %s وأنا حامل", "هل %s يرفع الضغط؟"
        )
        val failures = ArrayList<String>()
        for (herb in herbs) {
            val cautions = (herb.warnings.split("،") + herb.harms.split("،")).map { it.trim() }.filter { it.length > 3 }
            if (cautions.isEmpty()) continue
            for (t in templates) {
                val q = t.format(herb.name)
                val text = reply(q)
                val shown = cautions.any { text.contains(it) }
                if (!shown) failures += "$q -> none of $cautions"
                if (!text.contains(SemoReplyPolicy.DOCTOR_NOTICE)) failures += "$q -> missing doctor notice"
            }
        }
        assertTrue(failures.joinToString("\n"), failures.isEmpty())
    }

    @Test
    fun groundingForSensitiveQuestionsAlwaysCarriesAWarningPerHerb() = runBlocking<Unit> {
        for (q in listOf("الميرمية للحامل", "هل الميرمية ترفع الضغط", "النعناع للأطفال", "الزنجبيل مع مميعات الدم")) {
            val g = HybridSearch.rank(q, herbs)
            assertTrue("q=$q", g.points.isNotEmpty())
            for (herbId in g.points.map { it.herbId }.distinct().take(3)) {
                val fields = g.points.filter { it.herbId == herbId }.map { it.field }
                assertTrue("q=$q herb=$herbId fields=$fields", fields.any { it == "التحذيرات" || it == "الأضرار" })
            }
        }
    }

    // ---- negation ----------------------------------------------------------------------------------------------

    @Test
    fun negatedHerbIsExcludedFromSuggestions() {
        val text = reply("اقترح عشبة للنوم بدون بابونج")
        assertFalse("chamomile must not be offered: $text", text.contains("🔸 البابونج") || text.contains("1. 🔸 البابونج"))
        assertTrue(text, text.contains("الخزامى"))
    }

    // ---- empty / huge ------------------------------------------------------------------------------------------

    @Test
    fun emptyAndPunctuationOnlyQueriesReturnNothing() = runBlocking<Unit> {
        for (q in listOf("", " ", "؟؟؟", "!!!", "​", "،،،")) {
            assertTrue("q=[$q]", hits(q).isEmpty())
            assertTrue("q=[$q]", HybridSearch.rank(q, herbs).isEmpty)
        }
    }

    @Test
    fun hugeQueriesAreBoundedAndFast() = runBlocking<Unit> {
        val huge = "فوائد الزنجبيل والنعناع ".repeat(50_000)
        val t0 = System.nanoTime()
        hits(huge)
        HybridSearch.rank(huge, herbs)
        HerbAssistant.answerDetailed(huge, herbs)
        val ms = (System.nanoTime() - t0) / 1_000_000
        assertTrue("took ${ms}ms", ms < 10_000)
        val emoji = "🌿".repeat(100_000)
        hits(emoji)
        HybridSearch.rank(emoji, herbs)
    }

    @Test
    fun tuningChangeInvalidatesTheRankCache() = runBlocking<Unit> {
        val q = "فوائد النعناع"
        val before = HybridSearch.rank(q, herbs)
        SearchTuning.maxPoints = 1
        val after = HybridSearch.rank(q, herbs, limit = SearchTuning.maxPoints)
        assertNotEquals(before.points.size, after.points.size)
        SearchTuning.reset()
    }

    @Test
    fun arabicNameCoreHandlesMixedScripts() {
        assertEquals("بابونج", ArabicLexicon.arabicNameCore("بابونج (Chamomile)"))
    }
}
