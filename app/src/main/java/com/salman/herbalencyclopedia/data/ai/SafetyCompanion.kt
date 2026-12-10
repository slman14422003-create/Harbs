package com.salman.herbalencyclopedia.data.ai

import com.salman.herbalencyclopedia.data.model.Herb

/**
 * Guarantees that relevance never overrides safety: when a question touches pregnancy, breastfeeding,
 * children, medication, a chronic condition, surgery or a stated age, the herb's own recorded
 * warnings/harms are surfaced next to whatever the ranking/intents picked (for example a "benefits"
 * answer to "does sage raise blood pressure?" must still show the recorded blood-pressure warning).
 *
 * Text is always taken verbatim from the encyclopedia fields; nothing is invented, and a missing
 * warning is reported as "not recorded", never as "safe".
 */
internal object SafetyCompanion {

    const val HEADER = "⚠️ تحذيرات مسجّلة في الموسوعة:"
    const val FIELD_WARNINGS = "التحذيرات"
    const val FIELD_HARMS = "الأضرار"

    class Caution(val field: String, val text: String)

    fun isSensitive(question: String): Boolean = HerbAssistant.requiresDoctorNotice(question)

    private val stopForOverlap: Set<String> by lazy { baseStopWordsNorm }

    private fun questionWords(qNorm: String): Set<String> {
        val out = HashSet<String>()
        for (t in tokensOf(qNorm)) {
            if (t.length < 3 || t in stopForOverlap) continue
            out += ArabicLexicon.stripAl(t)
            out.addAll(ArabicLexicon.formsOf(t))
        }
        return out
    }

    private fun contextTerms(qNorm: String): Set<String> {
        val forms = formsSetOf(qNorm)
        val out = HashSet<String>()
        if (pregnancyWordSet.any { it in forms }) out.addAll(pregnancyWordSet)
        if (childWordSet.any { it in forms }) out.addAll(childWordSet)
        if (medicationWordSet.any { it in forms }) out.addAll(medicationWordSet)
        if (chronicWordSet.any { it in forms }) {
            for (w in chronicWordSet) if (w in forms) out += w
        }
        if (surgeryWordSet.any { it in forms }) out.addAll(surgeryWordSet)
        return out
    }

    /** Recorded warnings/harms of [herb], most relevant to the question first (stable for ties). */
    fun relevantCautions(herb: Herb, question: String, max: Int): List<Caution> {
        val qNorm = normalize(ArabicLexicon.clampQuery(question))
        val all = ArrayList<Caution>()
        for (p in splitPoints(herb.warnings)) all += Caution(FIELD_WARNINGS, p)
        for (p in splitPoints(herb.harms)) all += Caution(FIELD_HARMS, p)
        if (all.isEmpty() || max <= 0) return emptyList()
        val qWords = questionWords(qNorm)
        val ctx = contextTerms(qNorm)
        val scored = all.mapIndexed { i, c ->
            val info = pointInfo(c.text)
            var score = 0
            for (w in ctx) if (containsWord(info.norm, w)) { score += 3; break }
            for (w in qWords) if (w in info.expanded) score++
            Triple(c, score, i)
        }
        return scored.sortedWith(compareByDescending<Triple<Caution, Int, Int>> { it.second }.thenBy { it.third })
            .take(max).map { it.first }
    }

    /** Appends the recorded cautions of every herb to [text] when the question is sensitive. Idempotent. */
    fun appendTo(text: String, herbs: List<Herb>, question: String, perHerb: Int = 2): String {
        if (herbs.isEmpty() || herbs.size > 3 || !isSensitive(question)) return text
        val normText = normalize(text)
        val lines = ArrayList<String>()
        for (herb in herbs) {
            val cautions = relevantCautions(herb, question, perHerb)
            if (cautions.isEmpty()) {
                lines += "🔸 ${herb.name}: لا توجد تحذيرات مسجّلة في الموسوعة، وهذا لا يعني أنها آمنة لحالتك."
                continue
            }
            val fresh = cautions.filter { normText.indexOf(normalize(it.text)) < 0 }
            if (fresh.isEmpty()) continue
            lines += "🔸 ${herb.name}:\n" + fresh.joinToString("\n") { "• ${it.text}" }
        }
        if (lines.isEmpty()) return text
        return text.trimEnd() + "\n\n" + HEADER + "\n" + lines.joinToString("\n")
    }
}
