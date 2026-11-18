package com.salman.herbalencyclopedia.data.ai

import com.salman.herbalencyclopedia.data.model.Herb

internal data class ComparisonPoint(val text: String, val herbIndexes: List<Int>)

internal const val FOCUS_BENEFITS = "benefits"
internal const val FOCUS_USAGE = "usage"
internal const val FOCUS_CAUTIONS = "cautions"

private const val CONTAINMENT_THRESHOLD = 0.8
private const val NO_DATA_MARK = "—"

internal fun cautionPointsOf(herb: Herb): List<String> = splitPoints(herb.warnings) + splitPoints(herb.harms)

internal fun benefitPointsOf(herb: Herb): List<String> = splitPoints(herb.benefits)

private fun recordedText(text: String): String? = text.trim().takeIf { it.isNotBlank() && it != NO_DATA_MARK }

private fun pointSimilarity(index: CorpusIndex, a: Set<String>, b: Set<String>): Double {
    if (a.isEmpty() || b.isEmpty()) return 0.0
    val overlap = a intersect b
    if (overlap.isEmpty()) return 0.0
    val weighted = weightedSimilarity(index, a, b)
    if (weighted >= AiConfig.similarityThreshold) return weighted
    if (overlap.size < 2) return 0.0
    val minWeight = minOf(a.sumOf { index.weightOf(it) }, b.sumOf { index.weightOf(it) })
    if (minWeight <= 0.0) return 0.0
    val containment = overlap.sumOf { index.weightOf(it) } / minWeight
    return if (containment >= CONTAINMENT_THRESHOLD) containment else 0.0
}

internal fun comparePoints(herbs: List<Herb>, pointsOf: (Herb) -> List<String>): List<ComparisonPoint> {
    val perHerb = herbs.map(pointsOf)
    val words = perHerb.map { pts -> pts.map { pointInfo(it).words } }
    val index = CorpusIndex(perHerb.flatten())
    val used = perHerb.map { BooleanArray(it.size) }
    val results = ArrayList<ComparisonPoint>()

    for (hi in herbs.indices) {
        for (pi in perHerb[hi].indices) {
            if (used[hi][pi]) continue
            used[hi][pi] = true
            val matched = arrayListOf(hi)
            for (hj in herbs.indices) {
                if (hj == hi) continue
                var best = -1
                var bestSim = 0.0
                for (pj in perHerb[hj].indices) {
                    if (used[hj][pj]) continue
                    val sim = pointSimilarity(index, words[hi][pi], words[hj][pj])
                    if (sim > bestSim) {
                        bestSim = sim
                        best = pj
                    }
                }
                if (best >= 0) {
                    used[hj][best] = true
                    matched += hj
                }
            }
            results += ComparisonPoint(perHerb[hi][pi], matched)
        }
    }
    return results
}

private fun sharedByAll(points: List<ComparisonPoint>, herbCount: Int): List<ComparisonPoint> =
    points.filter { it.herbIndexes.size == herbCount }

private fun herbsWithoutPoints(herbs: List<Herb>, points: List<ComparisonPoint>): List<Herb> =
    herbs.filterIndexed { i, _ -> points.none { i in it.herbIndexes } }

internal fun renderComparison(
    herbs: List<Herb>,
    points: List<ComparisonPoint>,
    sharedLimit: Int,
    uniqueLimit: Int,
    missingLabel: String,
    emptyMessage: String
): String {
    val missing = herbsWithoutPoints(herbs, points)
    if (missing.size == herbs.size) return "• $emptyMessage"
    val lines = ArrayList<String>()

    val shared = sharedByAll(points, herbs.size)
    if (shared.isNotEmpty()) {
        lines += "• مشترك بينها: ${shared.take(sharedLimit).joinToString("، ") { it.text }}"
    }
    if (herbs.size > 2) {
        val partial = points.filter { it.herbIndexes.size in 2 until herbs.size }
            .groupBy { it.herbIndexes.toSet() }
        for ((ids, group) in partial) {
            val names = herbNames(herbs.filterIndexed { i, _ -> i in ids })
            lines += "• مشترك بين $names: ${group.take(sharedLimit).joinToString("، ") { it.text }}"
        }
    }
    herbs.forEachIndexed { i, herb ->
        val unique = points.filter { it.herbIndexes.size == 1 && it.herbIndexes[0] == i }
        if (unique.isNotEmpty()) {
            lines += "• تنفرد ${herb.name} بـ: ${unique.take(uniqueLimit).joinToString("، ") { it.text }}"
        }
    }
    if (missing.isNotEmpty()) {
        lines += "• $missingLabel ${herbNames(missing)}."
    }
    return lines.joinToString("\n")
}

internal fun buildBenefitsComparison(herbs: List<Herb>): String =
    renderComparison(
        herbs,
        comparePoints(herbs, ::benefitPointsOf),
        sharedLimit = 3,
        uniqueLimit = 3,
        missingLabel = "لا توجد فوائد مسجّلة لـ",
        emptyMessage = "لا توجد فوائد مسجّلة لهذه الأعشاب في الموسوعة بعد."
    )

private fun usageSection(herbs: List<Herb>): String =
    herbs.joinToString("\n") { herb ->
        "• ${herb.name}: ${recordedText(herb.usage) ?: "لا توجد طريقة استخدام مسجّلة."}"
    }

private fun cautionsSection(herbs: List<Herb>, points: List<ComparisonPoint>): String {
    val counts = herbs.map { cautionPointsOf(it).size }
    val withData = herbs.indices.filter { counts[it] > 0 }
    val body = renderComparison(
        herbs,
        points,
        sharedLimit = 2,
        uniqueLimit = 2,
        missingLabel = "لا توجد تحذيرات مسجّلة لـ",
        emptyMessage = "لا توجد تحذيرات أو أضرار مسجّلة لهذه الأعشاب في الموسوعة."
    )
    val missing = herbsWithoutPoints(herbs, points)
    val missingNote = if (missing.isNotEmpty() && missing.size < herbs.size)
        "\n• غياب التحذيرات المسجّلة لا يعني خلوّ العشبة من المخاطر."
    else ""
    val countNote = if (withData.size >= 2 && withData.map { counts[it] }.distinct().size > 1) {
        val list = withData.joinToString("، ") { "${herbs[it].name} (${counts[it]})" }
        "\n• عدد التحذيرات المسجّلة: $list — وهذا لا يعني أن الأقل عدداً هو الأنسب لحالتك؛ استشر مختصاً دوماً."
    } else ""
    return body + missingNote + countNote
}

private fun focusLabel(focus: String): String = when (focus) {
    FOCUS_BENEFITS -> "الفوائد"
    FOCUS_USAGE -> "طريقة الاستخدام"
    else -> "التحذيرات والأضرار"
}

private fun summaryLine(
    herbs: List<Herb>,
    benefitPoints: List<ComparisonPoint>?,
    cautionPoints: List<ComparisonPoint>?
): String {
    val names = herbNames(herbs)
    val parts = ArrayList<String>()
    if (benefitPoints != null) {
        val shared = sharedByAll(benefitPoints, herbs.size).size
        parts += when {
            benefitPoints.isEmpty() -> "لا تتوفر فوائد مسجّلة كافية للمقارنة"
            shared > 0 -> "تتشارك $names في $shared من أصل ${benefitPoints.size} نقطة من الفوائد المسجّلة"
            else -> "لا تتشارك $names نقاط فوائد متطابقة في الموسوعة، ولكل منها فوائدها"
        }
    }
    if (cautionPoints != null && cautionPoints.isNotEmpty()) {
        val shared = sharedByAll(cautionPoints, herbs.size).size
        parts += if (shared > 0) "وتتشارك في $shared من التحذيرات المسجّلة" else "ولكل منها تحذيراتها الخاصة"
    }
    if (parts.isEmpty()) return ""
    return "📌 باختصار: ${parts.joinToString("، ")}. المقارنة مبنية على بيانات الموسوعة فقط ولا تغني عن استشارة مختص."
}

internal fun buildOverview(herbs: List<Herb>, focus: Set<String> = emptySet()): String {
    if (herbs.size < 2) return ""
    val wantBenefits = focus.isEmpty() || FOCUS_BENEFITS in focus
    val wantUsage = focus.isEmpty() || FOCUS_USAGE in focus
    val wantCautions = focus.isEmpty() || FOCUS_CAUTIONS in focus

    val benefitPoints = if (wantBenefits) comparePoints(herbs, ::benefitPointsOf) else null
    val cautionPoints = if (wantCautions) comparePoints(herbs, ::cautionPointsOf) else null

    val intro = if (focus.isEmpty()) {
        "قارنتُ بين ${herbNames(herbs)} بالاعتماد على ما هو مسجَّل عنها في الموسوعة (الفوائد، الاستخدام، والتحذيرات):"
    } else {
        val labels = listOf(FOCUS_BENEFITS, FOCUS_USAGE, FOCUS_CAUTIONS).filter { it in focus }.joinToString(" و") { focusLabel(it) }
        "قارنتُ بين ${herbNames(herbs)} من حيث $labels بالاعتماد على ما هو مسجَّل في الموسوعة:"
    }

    val sections = ArrayList<String>()
    if (benefitPoints != null) {
        sections += "🌿 الفوائد:\n" + renderComparison(
            herbs,
            benefitPoints,
            sharedLimit = 3,
            uniqueLimit = 2,
            missingLabel = "لا توجد فوائد مسجّلة لـ",
            emptyMessage = "لا تتوفر بيانات فوائد كافية بعد للمقارنة بينها."
        )
    }
    if (wantUsage) sections += "💊 طريقة الاستخدام:\n" + usageSection(herbs)
    if (cautionPoints != null) sections += "⚠️ التحذيرات والأضرار:\n" + cautionsSection(herbs, cautionPoints)

    val summary = summaryLine(herbs, benefitPoints, cautionPoints)
    return buildString {
        append(intro)
        append("\n\n")
        append(sections.joinToString("\n\n"))
        if (summary.isNotEmpty()) {
            append("\n\n")
            append(summary)
        }
    }
}
