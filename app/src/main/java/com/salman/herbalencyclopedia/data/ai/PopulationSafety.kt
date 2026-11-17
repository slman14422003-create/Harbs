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
    ).map { normalize(it) }.distinct()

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

    private fun classify(point: String): Level {
        val n = normalize(point)
        val hasAvoid = avoidMarkers.any { n.contains(it) }
        if (hasAvoid) {
            val onlySoft = cautionMarkers.any { n.contains(it) } &&
                !listOf("تجنب", "يمنع", "ممنوع", "لا تناسب", "لا يناسب", "لا يجوز", "اجهاض", "انقباض", "غير امن")
                    .map { normalize(it) }.any { n.contains(it) }
            return if (onlySoft) Level.CAUTION else Level.AVOID
        }
        val cleaned = n.replace("لا باس", "").replace("لا ضرر", "")
        val negated = tokensOf(cleaned).any { it in negationTriggers }
        if (!negated && safeMarkers.any { containsWord(cleaned, it) }) return Level.SAFE
        return Level.MENTION
    }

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
