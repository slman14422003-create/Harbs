package com.salman.herbalencyclopedia

import com.salman.herbalencyclopedia.data.model.Blend
import com.salman.herbalencyclopedia.data.model.Category
import com.salman.herbalencyclopedia.data.model.Herb
import com.salman.herbalencyclopedia.data.repository.CatalogCacheCodec
import com.salman.herbalencyclopedia.data.repository.CatalogCacheRead
import com.salman.herbalencyclopedia.data.repository.CatalogSnapshot
import com.salman.herbalencyclopedia.data.repository.HerbPageScan
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File

class CatalogCacheCodecTest {
    private lateinit var dir: File
    private lateinit var file: File

    @Before fun setUp() {
        dir = File.createTempFile("catalog", "dir").also { it.delete(); it.mkdirs() }
        file = File(dir, "catalog_cache.json")
    }

    @After fun tearDown() { dir.deleteRecursively() }

    private fun herb(i: Int, image: String? = null) = Herb(
        id = "h$i", name = "عشبة $i", categoryId = if (i % 2 == 0) "c1" else null,
        benefits = "فوائد \"$i\"\n سطر", warnings = "تحذير $i", harms = "", usage = "u$i", notes = "n",
        imageUrl = image, scientificName = "Herba $i"
    )

    private fun snapshot(n: Int) = CatalogSnapshot(
        herbs = (1..n).map { herb(it) },
        categories = listOf(Category("c1", "أعشاب", "🌿"), Category("c2", "بدون أيقونة", null)),
        blends = listOf(Blend("b1", "خلطة", listOf("h1", "h2"), "b", "u", "w", "n", "http://x/y.webp")),
        lastSyncAt = 1234L,
        maxHerbUpdatedAt = 99L
    )

    private fun ok(r: CatalogCacheRead) = (r as CatalogCacheRead.Ok).snapshot

    @Test fun roundTripPreservesEverything() {
        val s = snapshot(5)
        CatalogCacheCodec.write(file, s)
        assertEquals(s, ok(CatalogCacheCodec.read(file)))
        assertFalse(File(dir, "catalog_cache.json.tmp").exists())
    }

    @Test fun missingFile() {
        assertTrue(CatalogCacheCodec.read(file) is CatalogCacheRead.Missing)
    }

    @Test fun emptyFileIsCorrupt() {
        file.writeText("")
        assertTrue(CatalogCacheCodec.read(file) is CatalogCacheRead.Corrupt)
    }

    @Test fun truncatedFileIsCorrupt() {
        CatalogCacheCodec.write(file, snapshot(20))
        val bytes = file.readBytes()
        file.writeBytes(bytes.copyOf(bytes.size / 2))
        assertTrue(CatalogCacheCodec.read(file) is CatalogCacheRead.Corrupt)
    }

    @Test fun garbageIsCorrupt() {
        file.writeText("not json at all {{{")
        assertTrue(CatalogCacheCodec.read(file) is CatalogCacheRead.Corrupt)
    }

    @Test fun trailingDataIsCorrupt() {
        CatalogCacheCodec.write(file, snapshot(2))
        file.appendText("{}")
        assertTrue(CatalogCacheCodec.read(file) is CatalogCacheRead.Corrupt)
    }

    @Test fun declaredCountMismatchIsCorrupt() {
        CatalogCacheCodec.write(file, snapshot(3))
        file.writeText(file.readText().replace("\"herb_count\":3", "\"herb_count\":4"))
        assertTrue(CatalogCacheCodec.read(file) is CatalogCacheRead.Corrupt)
    }

    @Test fun missingSectionIsCorrupt() {
        file.writeText("""{"herbs":[],"categories":[]}""")
        assertTrue(CatalogCacheCodec.read(file) is CatalogCacheRead.Corrupt)
    }

    @Test fun nestedObjectInStringFieldIsCorrupt() {
        file.writeText("""{"herbs":[{"id":"a","name":{"x":1}}],"categories":[],"blends":[]}""")
        assertTrue(CatalogCacheCodec.read(file) is CatalogCacheRead.Corrupt)
    }

    @Test fun oversizedStringIsCorrupt() {
        val big = "x".repeat(CatalogCacheCodec.MAX_STRING_CHARS + 1)
        file.writeText("""{"herbs":[{"id":"a","name":"$big"}],"categories":[],"blends":[]}""")
        assertTrue(CatalogCacheCodec.read(file) is CatalogCacheRead.Corrupt)
    }

    @Test fun newerFormatIsRejectedNotMisread() {
        file.writeText("""{"format":99,"herbs":[],"categories":[],"blends":[]}""")
        assertTrue(CatalogCacheCodec.read(file) is CatalogCacheRead.Corrupt)
    }

    @Test fun legacyFormatWithoutNewKeysStillReads() {
        file.writeText(
            """{"herbs":[{"id":"h1","name":"نعناع","category_id":"","benefits":"b","warnings":"w","harms":"h","usage":"u","notes":"n","image_url":"","scientific_name":"Mentha"}],""" +
                """"categories":[{"id":"c1","name":"أ","icon":""}],"blends":[{"id":"b1","name":"خ","herb_ids":["h1"],"benefits":"","usage":"","warnings":"","notes":"","image_url":"u"}],"last_sync_at":777}"""
        )
        val s = ok(CatalogCacheCodec.read(file))
        assertEquals(777L, s.lastSyncAt)
        assertEquals(0L, s.maxHerbUpdatedAt)
        assertNull(s.herbs[0].categoryId)
        assertNull(s.herbs[0].imageUrl)
        assertNull(s.categories[0].icon)
        assertEquals(listOf("h1"), s.blends[0].herbIds)
        assertEquals("u", s.blends[0].imageUrl)
    }

    @Test fun unknownKeysAreIgnored() {
        file.writeText("""{"future":{"a":[1,2,{"b":null}]},"herbs":[{"id":"h","name":"n","extra":[1]}],"categories":[],"blends":[]}""")
        assertEquals("h", ok(CatalogCacheCodec.read(file)).herbs[0].id)
    }

    @Test fun pagesAreBoundedAndComplete() {
        CatalogCacheCodec.write(file, snapshot(25))
        val sizes = ArrayList<Int>()
        val ids = ArrayList<String>()
        val r = CatalogCacheCodec.forEachHerbPage(file, 10) { sizes.add(it.size); ids.addAll(it.map { h -> h.id }) }
        assertEquals(HerbPageScan.Done(25), r)
        assertEquals(listOf(10, 10, 5), sizes)
        assertEquals((1..25).map { "h$it" }, ids)
    }

    @Test fun pagingReportsCorruptFile() {
        file.writeText("""{"herbs":[{"id":"a"}""")
        assertTrue(CatalogCacheCodec.forEachHerbPage(file, 10) { } is HerbPageScan.Corrupt)
    }

    @Test fun largeCatalogRoundTrips() {
        val s = snapshot(6000)
        CatalogCacheCodec.write(file, s)
        assertEquals(6000, ok(CatalogCacheCodec.read(file)).herbs.size)
    }

    @Test fun failedWriteThrowsAndKeepsPreviousFile() {
        CatalogCacheCodec.write(file, snapshot(2))
        val before = file.readText()
        val impossible = File(file, "nested.json")
        var thrown = false
        try { CatalogCacheCodec.write(impossible, snapshot(3)) } catch (e: java.io.IOException) { thrown = true }
        assertTrue(thrown)
        assertEquals(before, file.readText())
        assertEquals(listOf("catalog_cache.json"), dir.list()!!.toList())
    }

    @Test fun overwriteIsAtomicReplace() {
        CatalogCacheCodec.write(file, snapshot(2))
        CatalogCacheCodec.write(file, snapshot(7))
        assertEquals(7, ok(CatalogCacheCodec.read(file)).herbs.size)
    }
}
