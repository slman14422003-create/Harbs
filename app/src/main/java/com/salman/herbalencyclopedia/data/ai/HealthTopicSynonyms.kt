package com.salman.herbalencyclopedia.data.ai

internal object HealthTopicSynonyms {

    private val rawClusters: List<Pair<String, Set<String>>> = listOf(

        "إنقاص الوزن" to setOf(
            "تنحيف", "تخسيس", "رجيم", "دايت", "حمية", "انقاص", "إنقاص",
            "الوزن", "وزن", "دهون", "الدهون", "سمنة", "السمنة", "نحافة",
            "خسارة", "كرش", "الكرش"
        ),

        "تخفيف الألم" to setOf(
            "الم", "ألم", "الألم", "اوجاع", "أوجاع", "الأوجاع", "وجع", "الوجع",
            "وجعة", "مغص", "تشنج", "تشنجات", "مسكن", "مسكنات", "تسكين",
            "يسكن", "صداع", "الصداع", "المي", "وجعي", "اوجاعي"
        ),

        "تحسين النوم" to setOf(
            "نوم", "النوم", "أرق", "ارق", "الأرق", "سهر", "السهر", "مهدئ",
            "مهدئات", "منوم", "منومات"
        ),

        "الهضم" to setOf(
            "هضم", "الهضم", "غازات", "الغازات", "انتفاخ", "الانتفاخ",
            "قولون", "القولون", "امساك", "الامساك", "إمساك", "اسهال",
            "الاسهال", "إسهال", "غثيان", "الغثيان", "قيء", "القيء", "استفراغ"
        ),

        "تقوية المناعة" to setOf(
            "مناعة", "المناعة", "برد", "البرد", "زكام", "الزكام",
            "انفلونزا", "الانفلونزا", "رشح", "الرشح", "سعال", "كحة", "الكحة",
            "ربو", "الربو", "تنفس", "التنفس", "بلغم", "البلغم", "احتقان", "الاحتقان"
        ),

        "تهدئة التوتر والقلق" to setOf(
            "توتر", "التوتر", "قلق", "القلق", "عصبية", "العصبية",
            "اعصاب", "الأعصاب", "استرخاء"
        ),

        "ضغط الدم والقلب والسكري" to setOf(
            "ضغط", "الضغط", "قلب", "القلب", "كولسترول", "الكولسترول",
            "سكري", "السكري", "سكر", "السكر", "شرايين", "الشرايين"
        ),

        "الكبد والكلى" to setOf(
            "كبد", "الكبد", "كلى", "الكلى", "كلية", "الكلية", "سموم",
            "السموم", "تنقية", "تسمم"
        ),

        "البشرة والشعر" to setOf(
            "بشرة", "البشرة", "جلد", "الجلد", "حبوب", "الحبوب", "اكزيما",
            "الاكزيما", "حكة", "الحكة", "شعر", "الشعر", "تساقط",
            "قشرة", "القشرة"
        ),

        "الدورة الشهرية" to setOf(
            "طمث", "الطمث", "حيض", "الحيض", "رحم", "الرحم",
            "خصوبة", "الخصوبة", "هرمونات", "الهرمونات"
        )
    )

    private val clusters: List<Pair<String, Set<String>>> by lazy {
        rawClusters.map { (label, words) -> label to words.map { normalize(it) }.toSet() }
    }

    private val lookup: Map<String, Set<String>> by lazy {
        val map = mutableMapOf<String, MutableSet<String>>()
        clusters.forEach { (_, cluster) -> cluster.forEach { word -> map.getOrPut(word) { mutableSetOf() }.addAll(cluster) } }
        map
    }

    val allWords: List<String> by lazy { clusters.flatMap { it.second } }

    fun expand(words: Set<String>): Set<String> =
        if (words.isEmpty()) words else words + words.flatMap { lookup[it].orEmpty() }

    private fun wordTokensOf(qNorm: String): Set<String> {
        val toks = qNorm.split(SPACES).filter { it.isNotBlank() }
        val out = LinkedHashSet<String>(toks)

        for (t in toks) out.addAll(ArabicLexicon.formsOf(t))
        return out
    }

    fun clusterMentionedIn(qNorm: String): Set<String>? {
        val qWords = wordTokensOf(qNorm)
        if (qWords.isEmpty()) return null
        return clusters.firstOrNull { (_, cluster) -> cluster.any { it in qWords } }?.second
    }

    fun labelMentionedIn(qNorm: String): String? {
        val qWords = wordTokensOf(qNorm)
        if (qWords.isEmpty()) return null
        return clusters.firstOrNull { (_, cluster) -> cluster.any { it in qWords } }?.first
    }
}
