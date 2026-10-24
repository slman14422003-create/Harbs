package com.salman.herbalencyclopedia.data.ai

import com.salman.herbalencyclopedia.data.model.Herb

internal data class ComparisonPoint(val text: String, val herbIds: List<String>)

internal fun compareField(herbs: List<Herb>, field: (Herb) -> String): List<ComparisonPoint> {
    val index = corpusIndexFor(herbs)
    val perHerbPoints = herbs.map { it.id to splitPoints(field(it)) }
    val usedFlags = perHerbPoints.map { (_, pts) -> BooleanArray(pts.size) }
    val results = mutableListOf<ComparisonPoint>()
    val threshold = AiConfig.similarityThreshold

    for (hi in herbs.indices) {
        val (herbId, points) = perHerbPoints[hi]
        for (pi in points.indices) {
            if (usedFlags[hi][pi]) continue
            usedFlags[hi][pi] = true
            val point = points[pi]
            val matched = mutableListOf(herbId)
            val pw = pointInfo(point).words
            for (hj in herbs.indices) {
                if (hj == hi) continue
                val (otherId, otherPoints) = perHerbPoints[hj]

                var bestPj = -1
                var bestSim = 0.0
                for (pj in otherPoints.indices) {
                    if (usedFlags[hj][pj]) continue
                    val sim = weightedSimilarity(index, pw, pointInfo(otherPoints[pj]).words)
                    if (sim >= threshold && sim > bestSim) {
                        bestSim = sim
                        bestPj = pj
                    }
                }
                if (bestPj >= 0) {
                    usedFlags[hj][bestPj] = true
                    if (otherId !in matched) matched += otherId
                }
            }
            results += ComparisonPoint(point, matched)
        }
    }
    return results
}

internal fun buildOverview(herbs: List<Herb>): String {
    if (herbs.size < 2) return ""

    fun cautionsOf(herb: Herb): String =
        listOf(herb.warnings, herb.harms).filter { it.isNotBlank() && it.trim() != "—" }.joinToString("، ")

    val benefitPoints = compareField(herbs) { it.benefits }
    val cautionPoints = compareField(herbs, ::cautionsOf)
    val sharedBenefits = benefitPoints.filter { it.herbIds.size == herbs.size }
    val sharedCautions = cautionPoints.filter { it.herbIds.size == herbs.size }

    return buildString {
        append("قارنتُ بين ${herbNames(herbs)} بالاعتماد على كل ما هو مسجَّل عنها في الموسوعة (الفوائد، الاستخدام، والتحذيرات):\n\n")

        append("🌿 الفوائد:\n")
        if (sharedBenefits.isNotEmpty()) {
            append("• مشترك بينها: ${sharedBenefits.take(3).joinToString("، ") { it.text }}\n")
        }
        herbs.forEach { herb ->
            val unique = benefitPoints.filter { it.herbIds.size == 1 && it.herbIds.first() == herb.id }
            if (unique.isNotEmpty()) append("• تنفرد ${herb.name} بـ: ${unique.take(2).joinToString("، ") { it.text }}\n")
        }
        if (sharedBenefits.isEmpty() && herbs.all { herb -> benefitPoints.none { herb.id in it.herbIds } }) {
            append("• لا تتوفر بيانات فوائد كافية بعد للمقارنة بينها.\n")
        }

        append("\n💊 طريقة الاستخدام:\n")
        herbs.forEach { herb -> append("• ${herb.name}: ${herb.usage.trim().ifBlank { "لا توجد طريقة استخدام مسجّلة." }}\n") }

        append("\n⚠️ التحذيرات والأضرار:\n")
        if (sharedCautions.isNotEmpty()) {
            append("• مشترك بينها: ${sharedCautions.take(2).joinToString("، ") { it.text }}\n")
        }
        herbs.forEach { herb ->
            val unique = cautionPoints.filter { it.herbIds.size == 1 && it.herbIds.first() == herb.id }
            if (unique.isNotEmpty()) append("• تنفرد ${herb.name} بـ: ${unique.take(2).joinToString("، ") { it.text }}\n")
        }
        val counts = herbs.associateWith { splitPoints(it.warnings).size + splitPoints(it.harms).size }
        val minCount = counts.values.minOrNull() ?: 0
        val safest = counts.entries.firstOrNull { it.value == minCount }?.key
        if (safest != null && counts.values.distinct().size > 1) {
            append("• من ناحية عدد التحذيرات المسجّلة فقط، تبدو ${safest.name} الأقل تحذيرات — لكن هذا لا يعني أنها الأنسب لحالتك؛ استشر مختصاً دوماً.\n")
        } else if (sharedCautions.isEmpty() && herbs.all { herb -> cautionPoints.none { herb.id in it.herbIds } }) {
            append("• لا توجد تحذيرات أو أضرار مسجّلة لهذه الأعشاب في الموسوعة.\n")
        }

        append("\n📌 باختصار: ")
        if (sharedBenefits.isNotEmpty()) {
            append("${herbNames(herbs)} متقاربتان في فوائدهما الأساسية، ")
        } else {
            append("${herbNames(herbs)} تختلفان أكثر مما تتشابهان من ناحية الفوائد المسجَّلة، ")
        }
        if (safest != null && counts.values.distinct().size > 1) {
            append("وتبدو ${safest.name} الخيار الأخف من ناحية التحذيرات.")
        } else {
            append("وتحذيراتهما متقاربة، فالاختيار بينهما يعتمد أكثر على الفائدة المحدَّدة التي تبحث عنها.")
        }
    }
}
