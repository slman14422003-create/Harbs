package com.salman.herbalencyclopedia

import com.salman.herbalencyclopedia.data.model.Herb
import com.salman.herbalencyclopedia.data.model.HerbSeasons
import com.salman.herbalencyclopedia.ui.screens.home.HomeSelection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeSelectionTest {
    private fun h(id: String, name: String = id, cat: String? = null, seasons: List<String> = emptyList()) =
        Herb(id = id, name = name, categoryId = cat, seasons = seasons)

    @Test fun seasonal_usesRealMetadataOnly_andHidesWhenMissing() {
        val herbs = listOf(h("a"), h("b"), h("c"))
        assertTrue(HomeSelection.seasonal(herbs, "winter").isEmpty())
        val tagged = listOf(h("a", seasons = listOf("winter")), h("b", seasons = listOf("Summer", "winter")), h("c", seasons = listOf("summer")))
        assertEquals(listOf("a", "b"), HomeSelection.seasonal(tagged, "winter").map { it.id })
        assertEquals(listOf("b", "c"), HomeSelection.seasonal(tagged, "SUMMER").map { it.id })
    }

    @Test fun seasonal_isDeterministic_nameThenId_andLimited() {
        val herbs = (1..15).map { h("id$it", name = "n${it % 3}", seasons = listOf("spring")) }
        val a = HomeSelection.seasonal(herbs, "spring"); val b = HomeSelection.seasonal(herbs.reversed(), "spring")
        assertEquals(a.map { it.id }, b.map { it.id })
        assertEquals(10, a.size)
        assertEquals(a.map { it.name to it.id }, a.sortedWith(compareBy({ it.name }, { it.id })).map { it.name to it.id })
    }

    @Test fun mostSearched_ranksByRealHits_ties_byName_thenId() {
        val herbs = listOf(h("a", "Z"), h("b", "A"), h("c", "A"), h("d", "M"))
        val hits = mapOf("a" to 5L, "b" to 9L, "c" to 9L, "d" to 0L, "ghost" to 100L)
        assertEquals(listOf("b", "c", "a"), HomeSelection.mostSearched(herbs, hits).map { it.id })
    }

    @Test fun mostSearched_emptyWithoutData_soSectionIsHidden() {
        val herbs = listOf(h("a"), h("b"))
        assertTrue(HomeSelection.mostSearched(herbs, emptyMap()).isEmpty())
        assertTrue(HomeSelection.mostSearched(herbs, mapOf("a" to 0L)).isEmpty())
        assertTrue(HomeSelection.mostSearched(emptyList(), mapOf("a" to 3L)).isEmpty())
    }

    @Test fun mostSearched_doesNotDependOnTextLength() {
        val long = Herb(id = "long", name = "x", benefits = "b".repeat(5000), usage = "u".repeat(5000))
        val short = h("short", "y")
        assertEquals(listOf("short"), HomeSelection.mostSearched(listOf(long, short), mapOf("short" to 1L)).map { it.id })
    }

    @Test fun picks_prefersLikedCategories_isStable_andExcludesSeen() {
        val herbs = listOf(h("1", "a", "c1"), h("2", "b", "c2"), h("3", "c", "c1"), h("4", "d", "c2"), h("5", "e", "c1"))
        val p = HomeSelection.picks(herbs, favoriteIds = setOf("1"), recentIds = emptyList())
        assertEquals(listOf("3", "5", "2", "4"), p.map { it.id })
        assertEquals(p.map { it.id }, HomeSelection.picks(herbs.reversed(), setOf("1"), emptyList()).map { it.id })
    }

    @Test fun seasonMapping_coversAllMonths() {
        val expected = listOf("winter", "winter", "spring", "spring", "spring", "summer", "summer", "summer", "autumn", "autumn", "autumn", "winter")
        assertEquals(expected, (0..11).map { HerbSeasons.forMonth(it) })
        assertEquals("winter", HerbSeasons.forMonth(12)); assertEquals("winter", HerbSeasons.forMonth(-1))
    }

    @Test fun normalize_dropsUnknownDuplicates_andOrders() {
        assertEquals(listOf("spring", "autumn"), HerbSeasons.normalize(listOf("Autumn", "spring", "spring", "monsoon", " ")))
    }
}
