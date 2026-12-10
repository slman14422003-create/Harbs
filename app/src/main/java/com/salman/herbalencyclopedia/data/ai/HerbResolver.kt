package com.salman.herbalencyclopedia.data.ai

import com.salman.herbalencyclopedia.data.model.Herb

internal fun containsSequence(seq: List<String>, qSets: List<Set<String>>): Boolean {
    if (seq.isEmpty() || seq.size > qSets.size) return false
    for (start in 0..(qSets.size - seq.size)) {
        var ok = true
        for (j in seq.indices) {
            if (seq[j] !in qSets[start + j]) { ok = false; break }
        }
        if (ok) return true
    }
    return false
}

internal val NAME_ALT_SPLIT = Regex("\\s*[/،,|]\\s*|\\s+(?:أو|او)\\s+")

internal fun nameAlternatives(herb: Herb): List<List<String>> {
    val parts = herb.name.split(NAME_ALT_SPLIT)
    val out = ArrayList<List<String>>(parts.size)
    for (part in parts) {
        val toks = tokensOf(normalize(ArabicLexicon.arabicNameCore(part)))
            .map { ArabicLexicon.stripAl(it) }
            .filter { it.length >= 2 }
        if (toks.isNotEmpty()) out.add(toks)
    }
    return out
}

internal fun memberTokens(member: String): List<String> =
    tokensOf(normalize(member)).map { ArabicLexicon.stripAl(it) }.filter { it.isNotBlank() }

internal fun aliasMemberInQuestion(member: String, qSets: List<Set<String>>, qFlat: Set<String>): Boolean {
    val toks = memberTokens(member)
    if (toks.isEmpty()) return false
    return if (toks.size == 1) toks[0] in qFlat else containsSequence(toks, qSets)
}

internal fun herbNameHasAlias(herb: Herb, group: List<String>): Boolean {
    val nameLoose = tokensOf(normalize(herb.name)).joinToString(" ") { ArabicLexicon.stripAl(it) }
    if (nameLoose.isBlank()) return false
    val nameTokens = tokensOf(nameLoose).toSet()
    val padded = " $nameLoose "
    return group.any { member ->
        val m = memberTokens(member).joinToString(" ")
        when {
            m.isBlank() -> false
            m.contains(' ') -> padded.contains(" $m ")
            else -> m in nameTokens
        }
    }
}

internal val queryFillerWords: Set<String> by lazy {
    normSet(
        "ممكن", "بدي", "عندي", "اريد", "ابغى", "ابي", "اعطني", "اعطيني", "قولي", "خبرني", "ساعدني",
        "سمحت", "رجاء", "فضلك", "الله", "يعطيك", "العافية", "هاي", "هذه", "هذا", "هيك", "اللي", "الي",
        "انا", "انت", "لو", "يعني", "طيب", "بس", "كمان", "شوي", "كتير", "ضروري", "اعرف", "معلومات"
    )
}

internal val nonHerbWords: Set<String> by lazy {
    val all = ArrayList<String>()
    all.addAll(combineIntentWords); all.addAll(planIntentWords); all.addAll(safetyIntentWords)
    all.addAll(usageIntentWords); all.addAll(compareIntentWords); all.addAll(benefitsIntentWords)
    all.addAll(HealthTopicSynonyms.allWords)
    all.addAll(suggestionFillerWords)
    val s = HashSet<String>()
    for (w in all) {
        for (p in tokensOf(normalize(w))) {
            s.add(p)
            s.add(ArabicLexicon.stripAl(p))
        }
    }
    s.addAll(baseStopWordsNorm)
    s.addAll(queryFillerWords)
    s
}

internal fun fuzzyTokenMatch(qt: String, nt: String): Boolean {
    if (nt.length < 4 || qt.length < 4 || qt[0] != nt[0]) return false
    val limit = if (maxOf(qt.length, nt.length) >= 7) 2 else 1
    return ArabicLexicon.editDistanceAtMost(qt, nt, limit) <= limit
}

internal fun tokenVariants(t: String): Set<String> {
    val s = LinkedHashSet<String>()
    s.add(t)
    s.add(ArabicLexicon.stripAl(t))
    for (f in ArabicLexicon.formsOf(t)) {
        s.add(f)
        s.add(ArabicLexicon.stripAl(f))
    }
    return s
}


private val sameWords: Set<String> by lazy { normSet("نفس", "نفسه", "نفسها", "ذات", "ذاته", "ذاتها", "مرادف", "same", "identical") }

/**
 * "هل الروزماري هو نفسه إكليل الجبل؟": two names from the same curated alias group in one question mean
 * one herb, so a "can't compare, only one herb found" reply would be wrong. Returns null unless the question
 * has a same-ness cue, mentions >= 2 distinct names of one group, and that herb exists in [herbs].
 */
internal fun aliasEquivalenceAnswer(question: String, herbs: List<Herb>): String? {
    val qNorm = normalize(ArabicLexicon.clampQuery(question))
    if (qNorm.isBlank() || herbs.isEmpty()) return null
    if (tokensOf(qNorm).none { t -> t in sameWords || ArabicLexicon.stripAl(t) in sameWords }) return null
    val qSets = tokensOf(qNorm).map { tokenVariants(it) }
    val qFlat = HashSet<String>()
    for (s in qSets) qFlat.addAll(s)
    for (group in ArabicLexicon.herbAliasGroups) {
        val mentioned = LinkedHashMap<String, String>()
        for (member in group) {
            if (aliasMemberInQuestion(member, qSets, qFlat)) {
                mentioned.putIfAbsent(memberTokens(member).joinToString(" "), member)
            }
        }
        if (mentioned.size < 2) continue
        val herb = herbs.firstOrNull { herbNameHasAlias(it, group) } ?: continue
        val names = mentioned.values.take(2).joinToString(" و") { "«$it»" }
        return "نعم، $names اسمان متداولان لنفس العشبة، وهي في الموسوعة باسم «${ArabicLexicon.arabicNameCore(herb.name)}». " +
            "اسألني عن فوائدها أو تحذيراتها أو طريقة استخدامها."
    }
    return null
}
