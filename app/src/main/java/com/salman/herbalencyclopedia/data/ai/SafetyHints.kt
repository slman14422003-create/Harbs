package com.salman.herbalencyclopedia.data.ai

import com.salman.herbalencyclopedia.data.model.Herb

internal val pureGreetingPhrases = listOf(
    "مرحبا", "مرحباً", "مرحبتين", "اهلا", "أهلا", "هلا", "هلا بيك", "هلا فيك",
    "السلام عليكم", "hello", "hi", "hey"
)

internal val thanksPhrases = listOf("شكرا", "شكراً", "تسلم", "يعطيك العافية", "مشكور")

internal fun isPureGreeting(qNorm: String): Boolean = isShortExactPhraseMatch(qNorm, pureGreetingPhrases, maxWords = 5)

internal val negationTriggers: Set<String> by lazy {
    normSet("لا", "مو", "مب", "مش", "بدون", "غير", "عدا", "ماعدا", "إلا", "باستثناء", "استثناء", "ماابي", "ماريد", "مابدي", "بلاش", "تجنب")
}

internal fun isNegatedMention(qNorm: String, term: String): Boolean {
    val termCore = normalize(ArabicLexicon.arabicNameCore(term))
    if (termCore.isBlank()) return false
    val words = tokensOf(qNorm)
    val firstName = tokensOf(termCore).map { ArabicLexicon.stripAl(it) }.firstOrNull { it.length >= 3 } ?: return false
    val idx = words.indexOfFirst { w -> firstName == ArabicLexicon.stripAl(w) || firstName in ArabicLexicon.formsOf(w) }
    if (idx < 0) return false
    val windowStart = (idx - 3).coerceAtLeast(0)
    return (windowStart until idx).any { words[it] in negationTriggers }
}

internal val childWordSet: Set<String> by lazy {
    normSet("طفل", "أطفال", "رضيع", "رضع", "صغير", "صغيرة", "ابني", "ابنتي", "بنتي", "ولدي", "طفلي", "طفلتي", "طفلة", "بيبي", "مولود", "مراهق", "مراهقة",
        "child", "children", "kid", "kids", "baby", "babies", "infant", "toddler", "newborn")
}

internal val pregnancyWordSet: Set<String> by lazy {
    normSet("حامل", "حمل", "حوامل", "رضاعة", "ارضع", "مرضع", "مرضعة", "حملي",
        "pregnant", "pregnancy", "breastfeeding", "nursing", "lactating", "lactation")
}

internal val medicationWordSet: Set<String> by lazy {
    normSet("دواء", "دوا", "أدوية", "ادويتي", "دوائي", "وارفارين", "مميع", "مميعات", "اسبرين", "انسولين", "كورتيزون", "كيماوي", "ليثيوم", "ديجوكسين", "باراسيتامول", "ايبوبروفين", "ميتفورمين", "ستاتين",
        "medication", "medications", "medicine", "drug", "drugs", "warfarin", "aspirin", "insulin", "metformin", "statin")
}

internal val surgeryWordSet: Set<String> by lazy { normSet("جراحة", "جراحية", "تخدير", "surgery", "anesthesia", "anaesthesia") }

internal val durationWordSet: Set<String> by lazy { normSet("اسبوع", "اسبوعين", "اسابيع", "أسابيع", "شهرين", "أشهر", "شهور") }

internal val ageNumberRe = Regex("\\d+\\s*(سنه|سنوات|سنين|شهر|اشهر|شهور|يوم|ايام)")

internal fun hintsFor(qNorm: String, includePregnancy: Boolean): List<String> {
    if (qNorm.isBlank()) return emptyList()
    val forms = formsSetOf(qNorm)
    val hints = ArrayList<String>(3)
    val hasChild = childWordSet.any { it in forms }
    val hasAge = ageNumberRe.containsMatchIn(qNorm)
    val hasDuration = durationWordSet.any { it in forms }
    if (hasChild || hasAge) {
        hints.add("📌 لاحظت إنك بتسأل عن حالة عمرية محدَّدة (طفل/عمر معيّن) — بيانات الموسوعة عامة وغير مفصَّلة حسب العمر، فاستشارة طبيب أو صيدلاني هون أهم من العادة.")
    } else if (hasDuration) {
        hints.add("📌 لاحظت إنك ذكرت مدة استخدام محدَّدة — الموسوعة لا تحدد مدة استخدام آمنة بدقة، يُفضَّل تأكيدها من مختص قبل الالتزام بها.")
    }
    if (includePregnancy && pregnancyWordSet.any { it in forms }) {
        hints.add("🤰 ذكرتَ الحمل أو الرضاعة — بعض الأعشاب لا تناسبهما، فاستشر طبيبك قبل استخدام أي عشبة خلال هذه الفترة.")
    }
    if (medicationWordSet.any { it in forms }) {
        hints.add("💊 ذكرتَ دواءً أو علاجاً — بعض الأعشاب تتداخل مع الأدوية (خصوصاً أدوية الضغط والسكر والسيولة والقلب)، فاسأل الصيدلاني أو الطبيب قبل الجمع بينهما.")
    }
    if (surgeryWordSet.any { it in forms }) {
        hints.add("🏥 ذكرتَ عملية أو تخديراً — يُنصح بإيقاف كثير من الأعشاب قبلها بمدة، فاسأل طبيبك عن ذلك.")
    }
    return hints
}

internal fun withHints(text: String, qNorm: String, includePregnancy: Boolean = true): String {
    val hints = hintsFor(qNorm, includePregnancy)
    return if (hints.isEmpty()) text else text + "\n\n" + hints.joinToString("\n")
}

internal fun withContextHint(text: String, question: String, herbs: List<Herb> = emptyList()): String =
    withHints(text, qNormWithoutHerbNames(normalize(question), herbs))

internal val crisisPhrases: List<String> by lazy {
    listOf(
        "انتحر", "اقتل نفسي", "اقتل حالي", "اذي نفسي", "اؤذي نفسي", "ابغى اموت", "ابي اموت",
        "اريد ان اموت", "بدي اموت", "انهي حياتي", "انهاء حياتي", "اخلص من حياتي", "ما ابغى اعيش", "ما اريد اعيش"
    ).map { normalize(it) }
}

internal fun crisisReply(qNorm: String): String? {
    if (crisisPhrases.none { qNorm.contains(it) }) return null
    return "أنا آسف جداً أنك تشعر بهذا 💚 ما تمرّ به يستحق دعماً حقيقياً، وأنا مجرد مساعد للأعشاب ولا أستطيع أن أكون هذا الدعم.\n\n" +
        "من فضلك تواصل الآن مع شخص تثق به (فرد من العائلة أو صديق قريب)، وإن كنت في خطر فوري فاتصل بخدمات الطوارئ في بلدك أو توجّه لأقرب مستشفى.\n\n" +
        "وإن رغبت أن تحكي لي ما يحدث فأنا هنا أسمعك."
}

internal val redFlagPhrases: List<String> by lazy {
    listOf(
        "الم في الصدر", "الم بالصدر", "الم صدر", "ضيق تنفس", "ضيق في التنفس", "صعوبه في التنفس", "صعوبه تنفس",
        "اختناق", "فقدان الوعي", "فقدت الوعي", "اغماء", "نزيف شديد", "نزيف حاد", "قيء دم", "تقيا دم", "دم في البراز",
        "تسمم", "جرعه زايده", "جرعه زائده", "تورم الوجه", "تورم الشفه", "تورم الحلق", "حساسيه شديده", "نوبه صرع", "تشنجات", "جلطه", "سكته"
    ).map { normalize(it) }
}

internal fun redFlagNotice(qNorm: String): String? =
    if (redFlagPhrases.any { qNorm.contains(it) })
        "🚨 ما ذكرته قد يدل على حالة طبية طارئة. لا تعتمد على الأعشاب هنا — توجّه لأقرب طوارئ أو اتصل بالإسعاف فوراً."
    else null

internal val chronicWordSet: Set<String> by lazy {
    normSet("سكر", "سكري", "السكري", "ضغط", "قلب", "كلى", "كلية", "كبد", "مزمن", "مزمنة", "صرع", "ربو", "غدة", "سرطان", "جلطة", "كوليسترول", "فشل",
        "diabetes", "diabetic", "pressure", "hypertension", "hypotension", "heart", "kidney", "liver", "cancer", "asthma", "epilepsy", "thyroid", "cholesterol")
}

internal fun qNormWithoutHerbNames(qNorm: String, herbs: List<Herb>): String {
    var result = qNorm
    herbs.forEach { herb ->
        val full = normalize(herb.name)
        if (full.isNotBlank()) result = result.replace(full, " ")
        herb.name.split(NAME_ALT_SPLIT).forEach { part ->
            val alt = normalize(ArabicLexicon.arabicNameCore(part))
            if (alt.length >= 3) result = result.replace(alt, " ")
        }
    }
    return result
}
