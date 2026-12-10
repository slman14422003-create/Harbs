package com.salman.herbalencyclopedia.ui.screens.home

import com.salman.herbalencyclopedia.data.model.Herb

/** Pure, deterministic selection rules for the home shelves (no hashing, no randomness, no clock inside). */
object HomeSelection {
    private val order = compareBy<Herb>({ it.name }, { it.id })

    /** Herbs tagged with [season] in the catalog; empty (=> shelf hidden) when no herb carries season metadata. */
    fun seasonal(herbs: List<Herb>, season: String, limit: Int = 10): List<Herb> =
        herbs.filter { h -> h.seasons.any { it.trim().equals(season, ignoreCase = true) } }
            .sortedWith(order).take(limit)

    /**
     * Herbs ranked by real search-hit counts. Herbs without a positive count are never shown; ties are broken by
     * name then id so the order is stable. Empty (=> shelf hidden) when there is no analytics data.
     */
    fun mostSearched(herbs: List<Herb>, hits: Map<String, Long>, limit: Int = 10): List<Herb> =
        herbs.filter { (hits[it.id] ?: 0L) > 0L }
            .sortedWith(compareByDescending<Herb> { hits[it.id] ?: 0L }.then(order))
            .take(limit)

    /** Suggestions: unseen herbs from categories the user already likes first, then the rest, both in stable order. */
    fun picks(herbs: List<Herb>, favoriteIds: Set<String>, recentIds: List<String>, limit: Int = 10): List<Herb> {
        val byId = herbs.associateBy { it.id }
        val seen = favoriteIds + recentIds
        val liked = (favoriteIds.toList() + recentIds).mapNotNull { byId[it]?.categoryId }.filter { it.isNotBlank() }.toSet()
        val unseen = herbs.filter { it.id !in seen }.sortedWith(order)
        val related = unseen.filter { it.categoryId in liked }
        val rest = unseen.filter { it.categoryId !in liked }
        return (related + rest).take(limit)
    }
}
