package com.salman.herbalencyclopedia.data.ai

import com.salman.herbalencyclopedia.data.model.Herb

/**
 * أسئلة القوائم عن فئة معيّنة بلا ذكر عشبة محدّدة:
 *   «ما هي الأعشاب الآمنة أثناء الحمل؟» / «أعشاب ممنوعة للأطفال» ...
 *
 * هذه ليست سؤالاً عن عشبة مفقودة؛ فلا يجوز إرسالها لويكيبيديا (كان يرجع مقال «إجهاض»).
 * الجواب يُبنى حصراً من حقول التحذيرات/الأضرار/الملاحظات في الموسوعة، في ثلاث فئات:
 * تحذير صريح، بحذر/بكمية محدودة، منصوص على أنها لا بأس بها.
 * وغياب التحذير لا يُعرض أبداً على أنه «أمان».
 */
internal object PopulationSafety {

    enum class Group(val title: String, val terms: List<String>) {
        PREGNANCY("الحمل والرضاعة", listOf("حامل", "حوامل", "حمل", "رضاعه", "مرضع", "مرضعه", "ارضاع")),
        CHILDREN("الأطفال", listOf("طفل", "اطفال", "رضيع", "رضع", "صغار"))
    }

    private val listIntentWords = listOf(
        "اعشاب", "عشبه", "عشب", "نباتات", "نبات", "وصفات", "مشروبات",
        "امنه", "امن", "امان", "مسموح", "مسموحه", "ممنوع", "ممنوعه", "خطره", "خطر", "تجنب", "مناسبه", "مناسب",
        "اي", "ايش", "شو", "وش", "اللي", "قائمه"
    )

    private val avoidMarkers = listOf(
        "تجنب", "يتجنب", "تتجنب", "ينبغي تجنب", "يمنع", "تمنع", "ممنوع", "لا يستخدم", "لا تستخدم",
        "لا ينصح", "لا تناسب", "لا يناسب", "لا يجوز", "غير امن", "غير آمن", "ليس امن", "خطر", "خطير",
        "اجهاض", "انقباض", "تنبيه", "يحذر", "تحذر", "يُحذر", "محذر", "لا يؤخذ", "لا تؤخذ", "لا يعطى",
        "عدم استخدام", "يفضل عدم", "سميه", "سام", "يضر", "تضر", "ضرر", "يسبب"
    ).plus(extraHardAvoid()).map { normalize(it) }.distinct()

    private fun extraHardAvoid(): List<String> = listOf(
        "\u0644\u064a\u0633 \u0645\u0646\u0627\u0633\u0628", "\u0644\u064a\u0633\u062a \u0645\u0646\u0627\u0633\u0628", "\u063a\u064a\u0631 \u0645\u0646\u0627\u0633\u0628", "\u063a\u064a\u0631 \u0645\u0648\u0635\u0649", "\u0644\u0627 \u064a\u0648\u0635\u0649", "\u063a\u064a\u0631 \u0645\u0644\u0627\u0626\u0645", "\u0639\u062f\u0645 \u0627\u0644\u0627\u0633\u062a\u062e\u062f\u0627\u0645", "\u0639\u062f\u0645 \u0627\u0644\u0627\u0633\u062a\u0639\u0645\u0627\u0644", "\u0639\u062f\u0645 \u062a\u0646\u0627\u0648\u0644", "\u0639\u062f\u0645 \u0634\u0631\u0628", "\u0644\u064a\u0633 \u0623\u0645\u0646"
    )

    private val hardAvoidMarkers: List<String> by lazy {
        (listOf("تجنب", "يمنع", "ممنوع", "لا تناسب", "لا يناسب", "لا يجوز", "اجهاض", "انقباض", "غير امن") + extraHardAvoid())
            .map { normalize(it) }
    }

    /** Statements that say the evidence is missing: never classified as safe. */
    private val unprovenMarkers: List<String> by lazy {
        listOf("\u0644\u0645 \u064a\u062b\u0628\u062a", "\u0644\u0645 \u062a\u062b\u0628\u062a", "\u063a\u064a\u0631 \u0645\u062b\u0628\u062a", "\u0644\u0627 \u064a\u0648\u062c\u062f \u062f\u0644\u064a\u0644", "\u0644\u0627 \u062a\u0648\u062c\u062f \u062f\u0631\u0627\u0633\u0627\u062a").map { normalize(it) }
    }

    private val negationWords: Set<String> by lazy {
        listOf("لا", "لم", "لن", "ليس", "ليست", "لست", "غير", "عدم", "بدون", "دون").map { normalize(it) }.toSet()
    }

    private fun isNegatedAt(tokens: List<String>, index: Int, window: Int = 3): Boolean {
        for (j in maxOf(0, index - window) until index) {
            val t = tokens[j]
            if (t in negationWords) return true
            if (t.length > 2 && (t[0] == 'و' || t[0] == 'ف') && t.substring(1) in negationWords) return true
        }
        return false
    }

    private fun hasUnnegatedSafeMarker(cleaned: String): Boolean {
        val tokens = tokensOf(cleaned)
        for (marker in safeMarkers) {
            val parts = tokensOf(marker)
            if (parts.isEmpty()) continue
            for (i in tokens.indices) {
                val matches = parts.indices.all { k -> i + k < tokens.size && containsWord(tokens[i + k], parts[k]) }
                if (matches && !isNegatedAt(tokens, i)) return true
            }
        }
        return false
    }

    private val cautionMarkers = listOf(
        "بحذر", "بكميات كبيره", "بكمية كبيره", "افراط", "الافراط", "بكميات محدوده", "باعتدال",
        "استشاره", "قد "
    ).map { normalize(it) }

    private val safeMarkers = listOf(
        "امن", "آمن", "امنه", "لا باس", "مسموح", "لا ضرر", "يجوز", "مناسب", "يمكن استخدام"
    ).map { normalize(it) }

    fun detect(question: String): Group? {
        val q = normalize(question)
        if (q.isBlank()) return null
        val group = Group.values().firstOrNull { g -> g.terms.any { containsWord(q, it) } } ?: return null
        val wantsList = listIntentWords.count { containsWord(q, it) } >= 2
        return if (wantsList) group else null
    }

    private enum class Level { AVOID, CAUTION, SAFE, MENTION }

    private class Finding(val herb: Herb, val level: Level, val point: String)

    /**
     * Negation + a suitability/advice stem, tolerant of spelling and inflection ("ليس مناسباً", "ليست مناسبة", a typo like
     * "مناساً", "لا ينبغي", "لا تصلح"): exact phrase lists miss these, and a missed negation would classify a
     * warning as a recommendation.
     */
    private val negatedSuitabilityRe = Regex(
        "(?:^|\\s)(?:ليس|ليست|غير|لا)\\s+(?:مناس|يناس|تناس|امن|ينصح|تنصح|يوصي|توصي|يوصى|يجوز|تجوز|ينبغي|تنبغي|يصلح|تصلح|مسموح)"
    )

    private fun classify(point: String): Level {
        val n = normalize(point)
        val negatedSuitability = negatedSuitabilityRe.containsMatchIn(n)
        val hasAvoid = negatedSuitability || avoidMarkers.any { n.contains(it) }
        if (hasAvoid) {
            val onlySoft = !negatedSuitability && cautionMarkers.any { n.contains(it) } &&
                !hardAvoidMarkers.any { n.contains(it) }
            return if (onlySoft) Level.CAUTION else Level.AVOID
        }
        if (unprovenMarkers.any { n.contains(it) }) return Level.CAUTION
        val cleaned = n.replace("لا باس", "").replace("لا ضرر", "")
        if (hasUnnegatedSafeMarker(cleaned)) return Level.SAFE
        return Level.MENTION
    }

    /** Classification of one sentence, exposed for unit tests: AVOID, CAUTION, SAFE or MENTION. */
    internal fun levelOf(point: String): String = classify(point).name

    private fun short(text: String, max: Int = 90): String {
        val t = text.trim().trimEnd('.', '،', ';', '؛')
        return if (t.length <= max) t else t.take(max).trimEnd() + "…"
    }

    private fun scan(group: Group, herbs: List<Herb>): List<Finding> {
        val out = ArrayList<Finding>()
        for (herb in herbs) {
            val points = splitPoints(herb.warnings) + splitPoints(herb.harms) + splitPoints(herb.notes)
            val relevant = points.filter { p -> containsAnyWord(normalize(p), group.terms) }
            if (relevant.isEmpty()) continue
            // الأسوأ يغلب: لو ورد تحذير وتطمين معاً نعرض التحذير.
            val levels = relevant.map { it to classify(it) }
            val worst = levels.minByOrNull { it.second.ordinal } ?: continue
            val level = if (worst.second == Level.MENTION) Level.CAUTION else worst.second
            out += Finding(herb, level, worst.first)
        }
        return out
    }

    private fun section(title: String, items: List<Finding>, max: Int): String {
        if (items.isEmpty()) return ""
        val shown = items.take(max).joinToString("\n") { "• ${it.herb.name}: ${short(it.point)}" }
        val more = if (items.size > max) "\n… و${items.size - max} أخرى" else ""
        return "$title\n$shown$more\n\n"
    }

    /** عدد الأعشاب التي تذكر الموسوعة شيئاً عن الفئة؛ أقل من [MIN_LOCAL_COVERAGE] = الجواب المحلي ناقص. */
    fun coverage(group: Group, herbs: List<Herb>): Int = scan(group, herbs).size

    const val MIN_LOCAL_COVERAGE = 4

    fun answer(group: Group, herbs: List<Herb>): String {
        val found = scan(group, herbs)
        val avoid = found.filter { it.level == Level.AVOID }
        val caution = found.filter { it.level == Level.CAUTION }
        val safe = found.filter { it.level == Level.SAFE }
        val who = group.title

        if (found.isEmpty()) {
            return "لم أجد في الموسوعة أي عشبة ذُكر في معلوماتها شيء عن $who، " +
                "ولذلك لا أستطيع أن أقول لك أي الأعشاب آمنة. غياب المعلومة لا يعني الأمان، " +
                "فاسأل طبيبك أو الصيدلاني قبل استخدام أي عشبة."
        }

        return buildString {
            append("🌿 أعشاب ورد في الموسوعة ذكر لـ$who:\n")
            append("📌 ${avoid.size} منها بتحذير صريح، ${caution.size} بحذر، ${safe.size} منصوص على أنها لا بأس بها.\n\n")
            append(section("🚫 تحذير صريح (الأفضل تجنّبها):", avoid, 8))
            append(section("⚠️ بحذر أو بكمية محدودة:", caution, 6))
            if (safe.isNotEmpty()) {
                append(section("✅ ذُكر أنها لا بأس بها:", safe, 6))
            } else {
                append("✅ لا توجد في الموسوعة عشبة منصوص صراحةً على أنها آمنة لـ$who.\n\n")
            }
            append("أي عشبة غير مذكورة أعلاه ليس عندي عنها معلومة تخص $who، وهذا لا يعني أنها آمنة. ")
            append("اسألني عن عشبة بعينها وأعطيك تحذيراتها كاملة.")
        }.trim()
    }
}
