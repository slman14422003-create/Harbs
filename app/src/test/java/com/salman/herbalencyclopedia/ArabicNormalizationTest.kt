package com.salman.herbalencyclopedia

import com.salman.herbalencyclopedia.data.ai.ArabicLexicon
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random

class ArabicNormalizationTest {

    private fun n(s: String) = ArabicLexicon.normalizeText(s)

    @Test
    fun alefVariantsCollapse() {
        assertEquals("اكليل الجبل", n("إكليل الجبل"))
        assertEquals("الاعشاب", n("الأعشاب"))
        assertEquals("الان", n("الآن"))
        assertEquals("اسم", n("ٱسم"))
    }

    @Test
    fun taMarbutaAndAlefMaqsura() {
        assertEquals("ميرميه", n("ميرمية"))
        assertEquals("موسي", n("موسى"))
        assertEquals(n("القرفة"), n("القرفه"))
    }

    @Test
    fun diacriticsTatweelAndQuranicMarksAreRemoved() {
        assertEquals("بابونج", n("بَابُونَج"))
        assertEquals("بابونج", n("بــابونج"))
        assertEquals("الله", n("ٱللَّهُ".replace("ٱ", "ا")))
        assertEquals("ملا", n("مَلَآ"))
        assertEquals("قران", n("قُرْآن".replace("آ", "ا")))
        assertEquals("كتاب", n("كِتَـٰب".replace("ٰ", "ا")))
    }

    @Test
    fun invisibleFormatCharactersDoNotSplitWords() {
        assertEquals("الزنجبيل", n("ال‌زنجبيل"))
        assertEquals("الزنجبيل", n("ال‍زنجبيل"))
        assertEquals("نعناع", n("‏نعناع‎"))
        assertEquals("نعناع", n("نع­ناع"))
    }

    @Test
    fun presentationFormsAreFolded() {
        assertEquals("لا", n("ﻻ"))
        assertEquals(n("بابونج"), n("ﺏﺎﺑﻭﻧﺞ"))
    }

    @Test
    fun punctuationBecomesSingleSpace() {
        assertEquals("نعناع زنجبيل شاي", n("نعناع،زنجبيل؛  شاي؟!"))
        assertEquals("اكليل الجبل", n("إكليل،  الجبل"))
        assertEquals("a b", n("a - b"))
    }

    @Test
    fun mixedArabicAndEnglish() {
        assertEquals("بابونج chamomile", n("بابونج (Chamomile)"))
        assertEquals("iklil al jabal", n("Iklil al-Jabal"))
        assertEquals("vitamin c 500", n("Vitamin-C ٥٠٠"))
    }

    @Test
    fun arabicIndicAndPersianDigits() {
        assertEquals("3 سنوات", n("٣ سنوات"))
        assertEquals("12", n("۱۲"))
    }

    @Test
    fun emptyAndBlank() {
        assertEquals("", n(""))
        assertEquals("", n("   "))
        assertEquals("", n("؟؟!!،،"))
        assertEquals("", n("​‌"))
    }

    @Test
    fun hamzaCarrierFoldingIsMatchingOnlyAndSymmetric() {
        // normalizeText must keep ئ/ؤ (learning keys depend on it) ...
        assertTrue(n("فائدة").contains('ئ'))
        // ... but the forms used for matching make the spellings equivalent.
        assertTrue(ArabicLexicon.formsOf(n("فائده")).intersect(ArabicLexicon.formsOf(n("فايده"))).isNotEmpty())
        assertTrue(ArabicLexicon.formsOf(n("مؤلم")).intersect(ArabicLexicon.formsOf(n("مولم"))).isNotEmpty())
        assertEquals("دوا", ArabicLexicon.foldHamzaCarriers("دواء"))
    }

    @Test
    fun clampQueryBoundsLengthWithoutSplittingSurrogates() {
        val long = "نعناع ".repeat(10_000)
        val clamped = ArabicLexicon.clampQuery(long)
        assertTrue(clamped.length <= ArabicLexicon.MAX_QUERY_CHARS)
        assertFalse(clamped.endsWith(" "))
        val emoji = "🌿".repeat(1000)
        val c2 = ArabicLexicon.clampQuery(emoji, 5)
        assertFalse(Character.isHighSurrogate(c2.last()))
        assertEquals("نعناع", ArabicLexicon.clampQuery("نعناع", 600))
    }

    @Test
    fun hugeInputNormalizesQuickly() {
        val huge = "إكليل الجبل، ".repeat(200_000)
        val t0 = System.nanoTime()
        n(huge)
        assertTrue("normalizeText took too long", (System.nanoTime() - t0) / 1_000_000 < 5_000)
    }

    /** The pre-change implementation, kept verbatim to prove ordinary text yields identical output (stable Firestore learning keys). */
    private fun legacy(text: String): String {
        if (text.isEmpty()) return text
        val noMarks = Regex("[\\u064B-\\u0652\\u0640]").replace(text, "")
        val sb = StringBuilder(noMarks.length)
        for (ch in noMarks) {
            sb.append(
                when (ch) {
                    'أ', 'إ', 'آ' -> 'ا'
                    'ى', 'ی' -> 'ي'
                    'ة' -> 'ه'
                    'ک' -> 'ك'
                    in '٠'..'٩' -> '0' + (ch - '٠')
                    in '۰'..'۹' -> '0' + (ch - '۰')
                    else -> ch
                }
            )
        }
        return Regex("[^\\p{L}\\p{N}\\s]").replace(sb.toString(), " ").trim().lowercase()
    }

    @Test
    fun ordinaryTextIsBackwardCompatibleForLearningKeys() {
        val alphabet = "ابتثجحخدذرزسشصضطظعغفقكلمنهويىأإآةءئؤ ،؟.-abcXYZ٠١٢3 "
        val rnd = Random(42)
        repeat(3000) {
            val len = 1 + rnd.nextInt(40)
            val s = buildString { repeat(len) { append(alphabet[rnd.nextInt(alphabet.length)]) } }
            // Only whitespace runs may differ (legacy kept double spaces; tokens, hence keys, are identical).
            val a = legacy(s).split(Regex("\\s+")).filter { it.isNotEmpty() }
            val b = n(s).split(" ").filter { it.isNotEmpty() }
            assertEquals("input=$s", a, b)
        }
    }
}
