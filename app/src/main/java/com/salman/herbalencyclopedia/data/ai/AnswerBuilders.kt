package com.salman.herbalencyclopedia.data.ai

import com.salman.herbalencyclopedia.data.model.Herb

internal fun buildCombinedAnswer(intents: List<String>, herbs: List<Herb>, qNorm: String): String {
    val sectionTitles = mapOf(
        "safety" to "⚠️ التحذيرات والأضرار",
        "usage" to "💊 طريقة الاستخدام",
        "compare" to "🔍 المقارنة",
        "benefits" to "🌿 الفوائد"
    )
    return intents.joinToString("\n\n") { intent ->
        val title = sectionTitles[intent] ?: intent
        val body = when (intent) {
            "safety" -> buildSafetyAnswer(herbs, qNorm)
            "usage" -> buildUsageAnswer(herbs)
            "compare" -> buildOverview(herbs)
            else -> buildBenefitsAnswer(herbs, qNorm)
        }
        "$title:\n${body.trim()}"
    }
}

internal fun buildCombineAnswer(herbs: List<Herb>): String = buildString {
    append("لا تحتوي الموسوعة على قاعدة بيانات مخصّصة لتفاعلات الأعشاب مع بعضها، لذا لا يمكنني الجزم بأمان الجمع بين ${herbNames(herbs)}.\n\n")
    append("أبرز التحذيرات المسجّلة لكل عشبة على حدة:\n")
    herbs.forEach { herb ->
        val cautions = (splitPoints(herb.warnings) + splitPoints(herb.harms)).take(2)
        append("🔸 ${herb.name}: ")
        append(if (cautions.isNotEmpty()) cautions.joinToString("، ") else "لا توجد تحذيرات مسجّلة")
        append("\n")
    }
    append("\nالأفضل استشارة طبيب أو صيدلاني قبل الجمع بينهما، خصوصاً مع وجود أدوية أو حالة صحية.")
}

private val pregnancyTerms = listOf("حامل", "حمل", "رضاعة", "رضاعه", "رضع")

internal fun buildSafetyAnswer(herbs: List<Herb>, qNorm: String): String {
    val pregnancyAsked = containsAnyWord(qNorm, pregnancyTerms)
    return buildString {
        herbs.forEach { herb ->
            val points = splitPoints(herb.warnings) + splitPoints(herb.harms)
            append("🔸 ${herb.name}:\n")
            if (points.isEmpty()) {
                append("لا توجد تحذيرات أو أضرار مسجّلة في الموسوعة لهذه العشبة.\n")
            } else {
                val relevant = if (pregnancyAsked)
                    points.filter { containsAnyWord(normalize(it), pregnancyTerms) }
                else points
                val toShow = relevant.ifEmpty { points }.take(3)
                toShow.forEach { append("• $it\n") }
                if (pregnancyAsked && relevant.isEmpty()) {
                    append("(لم يُذكر صراحةً الحمل أو الرضاعة، يُستحسن استشارة الطبيب للتأكد)\n")
                }
            }
        }
        append("\nهذه المعلومات للاطلاع فقط ولا تُغني عن استشارة مختص.")
    }
}

internal fun buildUsageAnswer(herbs: List<Herb>): String = buildString {
    herbs.forEach { herb ->
        append("🔸 ${herb.name}: ")
        append(herb.usage.ifBlank { "لا توجد طريقة استخدام مسجّلة." })
        append("\n")
    }
}

internal fun buildPlanAnswer(herbs: List<Herb>): String = buildString {
    append("خطة استرشادية للاستخدام (ليست وصفة طبية):\n\n")
    herbs.forEach { herb ->
        append("🔸 ${herb.name}:\n")
        append("• طريقة الاستخدام: ${herb.usage.ifBlank { "غير مسجّلة في الموسوعة" }}\n")
        splitPoints(herb.benefits).firstOrNull()?.let { append("• الهدف الأساسي: $it\n") }
        (splitPoints(herb.warnings) + splitPoints(herb.harms)).firstOrNull()?.let { append("• انتبه: $it\n") }
        append("• نصيحة عامة: ابدأ بكمية أقل من المعتاد أول مرة وراقب استجابة جسمك قبل الاعتماد عليها ضمن روتين يومي ثابت.\n\n")
    }
    append("هذه خطة عامة مبنية على بيانات الموسوعة فقط، ولا تغني عن استشارة طبيب أو أخصائي أعشاب قبل الالتزام بها.")
}.trimEnd()

internal fun buildBenefitsAnswer(herbs: List<Herb>, qNorm: String = ""): String {
    if (herbs.size < 2) {
        val herb = herbs.firstOrNull() ?: return ""
        val points = splitPoints(herb.benefits)
        if (points.isEmpty()) {
            return "🔸 ${herb.name}: لا توجد فوائد مسجّلة لهذه العشبة في الموسوعة بعد."
        }
        val topic = HealthTopicSynonyms.clusterMentionedIn(qNorm)
        val relevant = if (topic != null) points.filter { containsAny(normalize(it), topic.toList()) } else emptyList()
        val topicLabel = if (relevant.isNotEmpty()) HealthTopicSynonyms.labelMentionedIn(qNorm) else null
        return if (relevant.isNotEmpty()) {
            val prefix = if (topicLabel != null) "🔸 ${herb.name} (بخصوص $topicLabel):\n" else "🔸 ${herb.name}:\n"
            prefix + relevant.joinToString("\n") { "• $it" }
        } else {
            "🔸 ${herb.name}: ${herb.benefits}"
        }
    }
    val points = compareField(herbs) { it.benefits }
    val shared = points.filter { it.herbIds.size == herbs.size }
    return buildString {
        if (shared.isNotEmpty()) {
            append("مشترك بين ${herbNames(herbs)}: ${shared.joinToString("، ") { it.text }}\n\n")
        }
        herbs.forEach { herb ->
            val mine = points.filter { it.herbIds.size < herbs.size && herb.id in it.herbIds }
            if (mine.isNotEmpty()) {
                append("🔸 ${herb.name} تنفرد بـ: ${mine.joinToString("، ") { it.text }}\n")
            }
        }
        if (shared.isEmpty() && herbs.all { herb -> points.none { herb.id in it.herbIds } }) {
            append("لا توجد فوائد مسجّلة لهذه الأعشاب في الموسوعة بعد.")
        }
    }
}

internal fun clarifyAnswer(candidates: List<Herb>): String {
    val names = candidates.take(3).joinToString(" أو ") { it.name }
    return "لست متأكداً أن ما وجدته يجيب سؤالك بدقة" +
        (if (names.isNotBlank()) "، وأقرب ما وجدته: $names. هل تقصد إحداها؟" else ".") +
        " جرّب ذكر اسم العشبة، أو اسأل بصياغة أوضح (فوائد/استخدام/تحذيرات)."
}

internal fun fallbackHelp(herbs: List<Herb>, question: String = ""): String {
    val suggestions = if (question.isNotBlank()) suggestSimilarHerbNames(question, herbs) else emptyList()
    val suggestionLine = if (suggestions.isNotEmpty())
        "\n\nهل تقصد ${suggestions.joinToString(" أو ")}؟ جرّب السؤال باسمها هكذا."
    else ""
    return if (herbs.size <= 3)
        "لم أجد إجابة مباشرة لسؤالك ضمن بيانات ${herbNames(herbs)}. جرّب أن تسأل عن: الفوائد، الاستخدام، التحذيرات، أو الفرق بينها إن ذكرت أكثر من عشبة." + suggestionLine
    else
        "لم أجد إجابة مباشرة لسؤالك في الموسوعة. جرّب ذكر اسم عشبة معيّنة، أو اسأل عن أعراض/فائدة محددة تبحث عن عشبة لها." + suggestionLine
}

internal fun trigramsOf(word: String): Set<String> {
    if (word.length < 3) return setOf(word)
    return (0..word.length - 3).map { word.substring(it, it + 3) }.toSet()
}

internal fun suggestSimilarHerbNames(question: String, herbs: List<Herb>): List<String> {
    val qWords = normalize(question).split(Regex("\\s+")).filter { it.length > 2 }
    if (qWords.isEmpty()) return emptyList()
    val qTrigrams = qWords.map { trigramsOf(it) }
    val scored = herbs.mapNotNull { herb ->
        val nameWords = normalize(herb.name).split(Regex("[\\s,()]+")).filter { it.length > 2 }
        if (nameWords.isEmpty()) return@mapNotNull null
        val best = nameWords.maxOf { nw ->
            val nwTrigrams = trigramsOf(nw)
            qTrigrams.maxOf { qt -> jaccard(qt, nwTrigrams) }
        }
        if (best >= 0.4) herb.name to best else null
    }
    return scored.sortedByDescending { it.second }.take(2).map { it.first }
}
