package com.salman.herbalencyclopedia.data.ai

internal val combineIntentWords = listOf("جمع", "دمج", "معا", "معاً", "سوية", "سويا", "نفس الوقت", "تفاعل", "خلط")

internal val safetyIntentWords = listOf("خطر", "اضرار", "أضرار", "تحذير", "حامل", "حمل", "رضاعة", "رضاعه", "طفل", "اطفال", "أطفال", "امان", "أمان", "اثار جانبية", "آثار جانبية",
    "safe", "safety", "warning", "warnings", "risk", "risks", "harm", "harms", "dangerous", "side effects", "pregnant", "pregnancy", "breastfeeding", "children", "child", "kids")

internal val usageIntentWords = listOf("استخدام", "استعمال", "طريقة", "طريقه", "كيف استخدم", "جرعة", "جرعه", "مقدار", "how to use", "usage", "dose", "dosage", "prepare")

internal val strictCompareWords = listOf("فرق", "يختلف", "اختلاف", "ايهما", "أيهما", "قارن", "مقارنة")

internal val compareIntentWords = strictCompareWords + listOf("افضل", "أفضل", "احسن", "أحسن")

internal val benefitsIntentWords = listOf(
    "فائدة", "فائده", "فوائد", "يفيد", "علاج", "يعالج", "مفيد",
    "خواص", "خاصية", "منافع", "منفعة", "يشفي", "شافي", "شافية", "علاجي", "علاجية",
    "benefit", "benefits", "good for", "helps", "treat", "treats"
)

internal val planIntentWords = listOf(
    "خطة", "خطه", "روتين", "برنامج", "جدول", "كيف ابدا", "كيف أبدأ",
    "خطة استخدام", "برنامج استخدام", "طريقة يومية", "طريقه يوميه"
)

internal fun rankedIntents(qNorm: String): List<String> {
    val priorityOrder = listOf("combine", "plan", "safety", "usage", "compare", "benefits")
    val scores = mapOf(
        "combine" to combineIntentWords.count { containsWord(qNorm, it) },
        "plan" to planIntentWords.count { containsWord(qNorm, it) },
        "safety" to safetyIntentWords.count { containsWord(qNorm, it) },
        "usage" to usageIntentWords.count { containsWord(qNorm, it) },
        "compare" to compareIntentWords.count { containsWord(qNorm, it) },
        "benefits" to (benefitsIntentWords + HealthTopicSynonyms.allWords).count { containsWord(qNorm, it) }
    )
    return priorityOrder.filter { (scores[it] ?: 0) > 0 }.sortedByDescending { scores[it] ?: 0 }
}

internal val suggestionFillerWords: Set<String> by lazy {
    listOf(
        "اقترح", "اقتراح", "اقترحلي", "رشح", "رشحلي", "رشحي", "انصح", "انصحني",
        "انصحيني", "أنصحني", "توصية", "اوصي", "أوصي", "توصي", "عشبة", "عشب",
        "اعشاب", "أعشاب", "نبات", "نبتة", "نباتات"
    ).map { normalize(it) }.toSet()
}

internal val suggestionForPattern = Regex("عشبه?\\s+ل(?!ها\\b|له\\b|لهم\\b|لهن\\b|لك\\b|لي\\b|لنا\\b)")

internal fun isSuggestionIntent(qNorm: String): Boolean =
    suggestionForPattern.containsMatchIn(qNorm) || containsAny(
        qNorm,
        listOf(
            "اقترح", "اقتراح", "رشح", "رشحلي", "رشحي", "انصح", "انصحني", "انصحيني",
            "أنصحني", "توصية", "اوصي", "أوصي", "توصي", "افضل عشبة", "أفضل عشبة",
            "احسن عشبة", "أحسن عشبة", "عشبة تساعد", "عشبة تفيد",
            "علاج طبيعي", "حل طبيعي", "دواء طبيعي", "وش تنصح", "وش ينفع", "شو ينفع لل"
        )
    )
