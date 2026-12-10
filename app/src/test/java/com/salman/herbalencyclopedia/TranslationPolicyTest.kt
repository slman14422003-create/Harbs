package com.salman.herbalencyclopedia

import com.salman.herbalencyclopedia.data.model.TranslationInfo
import com.salman.herbalencyclopedia.data.translate.ChunkedMachineTranslator
import com.salman.herbalencyclopedia.data.translate.MachineTranslator
import com.salman.herbalencyclopedia.data.translate.NoticeLevel
import com.salman.herbalencyclopedia.data.translate.Provenance
import com.salman.herbalencyclopedia.data.translate.ReviewedTranslationSource
import com.salman.herbalencyclopedia.data.translate.StoredTranslation
import com.salman.herbalencyclopedia.data.translate.TextKind
import com.salman.herbalencyclopedia.data.translate.TranslationKeys
import com.salman.herbalencyclopedia.data.translate.TranslationLabels
import com.salman.herbalencyclopedia.data.translate.TranslationResolver
import com.salman.herbalencyclopedia.data.translate.TranslationStore
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.ConcurrentHashMap

private class MemStore : TranslationStore {
    val rows = ConcurrentHashMap<String, StoredTranslation>()
    override suspend fun get(key: String) = rows[key]
    override suspend fun put(key: String, sourceLang: String, targetLang: String, text: String, engine: String) {
        rows[key] = StoredTranslation(text, engine)
    }
}

private class Reviewed(val map: Map<String, String>) : ReviewedTranslationSource {
    override suspend fun find(original: String, sourceLang: String, targetLang: String) = map[original.trim()]
}

private class Machine(var output: String? = "machine text", var throwIt: Boolean = false) : MachineTranslator {
    var calls = 0
    override suspend fun translate(text: String, sourceLang: String, targetLang: String): String? {
        calls++
        if (throwIt) throw IllegalStateException("model missing")
        return output
    }
}

class TranslationPolicyTest {
    private val ar = "تحذير: لا يستخدم للحامل"

    @Test fun reviewedWinsOverMachine_andMachineIsNotCalled() = runBlocking {
        val m = Machine(); val store = MemStore()
        val r = TranslationResolver(Reviewed(mapOf(ar to "Warning: not for pregnant women")), m, store).resolve(ar)
        assertEquals(Provenance.REVIEWED, r.provenance)
        assertTrue(r.isVerified); assertFalse(r.isMachine)
        assertEquals(0, m.calls); assertTrue(store.rows.isEmpty())
        assertEquals(ar, r.original)
    }

    @Test fun machineFallback_isLabelledMachine_neverVerified_andCached() = runBlocking {
        val m = Machine(); val store = MemStore()
        val resolver = TranslationResolver(Reviewed(emptyMap()), m, store)
        val r = resolver.resolve(ar)
        assertEquals(Provenance.MACHINE, r.provenance); assertFalse(r.isVerified)
        assertEquals(ar, r.original)
        assertEquals(1, store.rows.size)
        val again = resolver.resolve(ar)
        assertEquals(Provenance.MACHINE, again.provenance)
        assertEquals("second call served from the store", 1, m.calls)
    }

    @Test fun cachedMachineText_neverUpgradesToReviewed() = runBlocking {
        val store = MemStore()
        store.put(TranslationKeys.cacheKey(ar, "ar", "en"), "ar", "en", "cached", "x")
        val r = TranslationResolver(Reviewed(emptyMap()), Machine(), store).resolve(ar)
        assertEquals(Provenance.MACHINE, r.provenance)
    }

    @Test fun reviewedAddedLater_takesPrecedenceOverCachedMachine() = runBlocking {
        val store = MemStore()
        store.put(TranslationKeys.cacheKey(ar, "ar", "en"), "ar", "en", "cached", "x")
        val r = TranslationResolver(Reviewed(mapOf(ar to "Reviewed")), Machine(), store).resolve(ar)
        assertEquals("Reviewed", r.text); assertEquals(Provenance.REVIEWED, r.provenance)
    }

    @Test fun engineUnavailable_returnsOriginal_notAFakeTranslation() = runBlocking {
        for (m in listOf(Machine(output = null), Machine(throwIt = true), Machine(output = "  "), Machine(output = ar))) {
            val store = MemStore()
            val r = TranslationResolver(Reviewed(emptyMap()), m, store).resolve(ar)
            assertEquals(Provenance.ORIGINAL, r.provenance); assertEquals(ar, r.text)
            assertTrue("failures are not cached", store.rows.isEmpty())
        }
    }

    @Test fun nonArabicBlankAndSameLanguage_areLeftAlone() = runBlocking {
        val m = Machine(); val resolver = TranslationResolver(Reviewed(emptyMap()), m, MemStore())
        assertEquals(Provenance.ORIGINAL, resolver.resolve("Mint").provenance)
        assertEquals(Provenance.ORIGINAL, resolver.resolve("  ").provenance)
        assertEquals(Provenance.ORIGINAL, resolver.resolve(ar, "ar", "ar").provenance)
        assertEquals(0, m.calls)
    }

    @Test fun noticePolicy_machineMedicalWarningIsStrongest() {
        assertEquals(NoticeLevel.NONE, TranslationLabels.noticeFor(Provenance.REVIEWED, TextKind.MEDICAL_WARNING))
        assertEquals(NoticeLevel.NONE, TranslationLabels.noticeFor(Provenance.ORIGINAL, TextKind.MEDICAL_WARNING))
        assertEquals(NoticeLevel.MACHINE_MEDICAL_WARNING, TranslationLabels.noticeFor(Provenance.MACHINE, TextKind.MEDICAL_WARNING))
        assertEquals(NoticeLevel.MACHINE, TranslationLabels.noticeFor(Provenance.MACHINE, TextKind.MEDICAL_BODY))
        assertEquals(NoticeLevel.MACHINE, TranslationLabels.noticeFor(Provenance.MACHINE, TextKind.NAME))
        assertEquals(NoticeLevel.NONE, TranslationLabels.noticeFor(Provenance.MACHINE, TextKind.UI_LABEL))
    }

    @Test fun translationInfo_flagsSafetyFields() {
        val a = TranslationInfo(setOf("benefits"), mapOf("benefits" to "x"))
        val b = TranslationInfo(setOf("warnings"), mapOf("warnings" to "x"))
        assertTrue(a.hasMachineText); assertFalse(a.hasMachineSafetyText)
        assertTrue(b.hasMachineSafetyText)
        assertFalse(TranslationInfo(emptySet(), mapOf("name" to "x")).hasMachineText)
    }

    @Test fun cacheKey_isStablePerTextAndDirection() {
        assertEquals(TranslationKeys.cacheKey("a", "ar", "en"), TranslationKeys.cacheKey("a", "ar", "en"))
        assertNotEquals(TranslationKeys.cacheKey("a", "ar", "en"), TranslationKeys.cacheKey("b", "ar", "en"))
        assertNotEquals(TranslationKeys.cacheKey("a", "ar", "en"), TranslationKeys.cacheKey("a", "en", "ar"))
    }

    @Test fun concurrentResolves_sameTextAllSucceedAndStoreStaysConsistent() = runBlocking {
        val store = MemStore(); val resolver = TranslationResolver(Reviewed(emptyMap()), Machine(), store)
        val all = (1..50).map { async(kotlinx.coroutines.Dispatchers.Default) { resolver.resolve(ar) } }.awaitAll()
        assertTrue(all.all { it.provenance == Provenance.MACHINE && it.text == "machine text" })
        assertEquals(1, store.rows.size)
    }

    @Test fun chunking_splitsLongTextAtSentenceEnds_andKeepsWhitespace() = runBlocking {
        val seen = ArrayList<String>()
        val upper = object : MachineTranslator {
            override suspend fun translate(text: String, sourceLang: String, targetLang: String): String? { seen += text; return "T(" + text.length + ")" }
        }
        val sentence = "جملة قصيرة هنا. "
        val text = "  " + sentence.repeat(10) + "  "
        val out = ChunkedMachineTranslator(upper, maxChunk = 40).translate(text, "ar", "en")!!
        assertTrue(seen.size > 1); assertTrue(seen.all { it.length <= 40 })
        assertTrue(out.startsWith("  ")); assertTrue(out.endsWith("  "))
    }

    @Test fun chunking_anyFailedChunkFailsTheWhole() = runBlocking {
        var n = 0
        val flaky = object : MachineTranslator {
            override suspend fun translate(text: String, sourceLang: String, targetLang: String) = if (++n == 2) null else "ok"
        }
        assertNull(ChunkedMachineTranslator(flaky, 10).translate("aaaaaaaaaa. bbbbbbbbbb. cccccccccc.", "ar", "en"))
    }

    @Test fun split_hardSplitsOverlongPiece() {
        val parts = ChunkedMachineTranslator.split("x".repeat(25), 10)
        assertEquals(listOf(10, 10, 5), parts.map { it.length })
    }
}
