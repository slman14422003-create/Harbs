package com.salman.herbalencyclopedia.data.model

/** Season tags stored in Herb.seasons, and the month -> season mapping used by the home shelf. */
object HerbSeasons {
    val ALL = listOf("winter", "spring", "summer", "autumn")

    /** Lower-cases, drops unknown tags and duplicates, and returns them in calendar order. */
    fun normalize(tags: Collection<String>): List<String> {
        val wanted = tags.map { it.trim().lowercase() }.toSet()
        return ALL.filter { it in wanted }
    }

    /**
     * Meteorological seasons of the northern hemisphere (the app's audience): Dec-Feb winter, Mar-May spring,
     * Jun-Aug summer, Sep-Nov autumn. [month0] is 0-based (java.util.Calendar.MONTH).
     */
    fun forMonth(month0: Int): String = when (((month0 % 12) + 12) % 12) {
        11, 0, 1 -> "winter"
        2, 3, 4 -> "spring"
        5, 6, 7 -> "summer"
        else -> "autumn"
    }
}
