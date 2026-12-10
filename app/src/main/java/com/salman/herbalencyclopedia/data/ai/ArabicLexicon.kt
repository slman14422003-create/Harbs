package com.salman.herbalencyclopedia.data.ai

/**
 * "قاموس" سيمو للغة العربية — بديل محلي وخفيف عن ملف قاموس ضخم يحوي كل
 * الكلمات: بدل حفظ مئات آلاف الكلمات (وهو ما يحتاج تحميل ملف كبير من
 * الإنترنت لا يمكن تضمينه هنا فعلياً)، هذا الصف يطبّق "تجذيراً خفيفاً"
 * (light stemming) يزيل أشهر السوابق واللواحق العربية عن أي كلمة عربية —
 * فيتعرّف عملياً على *كل* الكلمات العربية بصيغها المختلفة (جمع، تأنيث،
 * أدوات تعريف، ضمائر متصلة...) دون الحاجة لسردها واحدة واحدة، وهذا مجاني
 * بالكامل ويعمل بلا إنترنت.
 *
 * يُستخدم هذا فقط لتوسيع كلمات سؤال المستخدم في البحث الحر (إضافة احتمالات
 * أكثر للمطابقة)، ولا يستبدل [normalize]/wordsOf الأساسية في باقي التطبيق
 * (المقارنة المنظمة مثلاً) تفادياً لأي أثر جانبي غير مقصود على ميزات تعمل
 * أصلاً بشكل جيد.
 *
 * ملاحظة ترخيص مهمة: طُلب فحص مشاريع تجذيع عربية جاهزة (Tashaphyne،
 * Arabic-Stemmers/ARLSTem) للاستفادة منها هنا. كلا المشروعين مرخَّصان
 * بـ GPLv2/GPLv3 — نسخ أكوادهما أو قوائم زوائدهما حرفياً داخل هذا التطبيق
 * (غير المرخَّص GPL) يُلزم قانونياً بفتح مصدر الجزء المتأثر (وربما التطبيق
 * كاملاً) بنفس الترخيص، وهو التزام لا رجعة فيه لا ينبغي فرضه دون قرار
 * صريح منك. لذلك القوائم أدناه *لم تُنسخ* من أي منهما؛ هي إعادة كتابة
 * كاملة مبنية على قواعد الصرف العربي العامة المعروفة أكاديمياً (بادئات
 * حروف الجر/العطف + أداة التعريف، ولواحق الضمائر المتصلة وعلامات الجمع/
 * التثنية) — نفس الفكرة العلمية العامة (غير قابلة للحماية بحقوق نشر) دون
 * أي التزام ترخيصي جديد على المشروع.
 *
 * التحسين الفعلي المستفاد من مراجعة تلك المشاريع: تطبيق التجذيع على
 * مرحلتين متتاليتين (سابقة ثم لاحقة) بدل جهة واحدة فقط، مع اختيار *أطول*
 * سابقة/لاحقة مطابقة فعلياً (لا أول مطابقة حسب ترتيب القائمة) — فكلمة مثل
 * "وبالأعشاب" (و + بال + أعشاب) أو "لأدويتهم" (ل + أدوية + هم) تحتاج قص
 * الجهتين معاً، وبأطول زائدة مركّبة ممكنة، لتصل لجذر مفيد فعلاً للمطابقة.
 */
internal object ArabicLexicon {

    private val prefixes = listOf(
        // زوائد مركّبة (حرف عطف/جر + أداة تعريف) يجب اختبارها كوحدة واحدة
        // حتى لا يُقصّ جزء منها فقط ويبقى الباقي ملتصقاً بالكلمة خطأً.
        "فبال", "وبال", "كبال", "وكال", "فكال", "وسال", "فسال",
        "بال", "كال", "فال", "وال", "سال", "لل",
        "ال", "بـ", "كـ", "فـ", "لـ", "وـ",
        "و", "ف", "ب", "ك", "ل"
    )

    private val suffixes = listOf(
        // ضمائر متصلة مركّبة مع جمع مؤنث سالم أولاً (أطول فأطول)، ثم
        // لواحق مفردة، حتى يختار stripSuffix أطول تطابق فعلي دوماً.
        "اتهما", "اتكما",
        "اتها", "اتهم", "اتهن", "اتكم", "اتكن", "اتنا", "اتك", "اتي",
        "ياتي", "كما", "هما", "تين", "ات", "ون", "ين", "ان",
        "ية", "تي", "كم", "كن", "هم", "هن", "ها", "نا", "ني", "ه", "ي", "ة"
    )

    /** أقل طول للكلمة بعد التجذير كي لا تختفي كلمات قصيرة أصلاً (تفادي الإفراط في القص). */
    private const val MIN_STEM_LENGTH = 2

    /** يزيل أطول سابقة معروفة تُطابق فعلياً بداية الكلمة (لا أول مطابقة حسب ترتيب القائمة). */
    private fun stripPrefix(word: String): String {
        val prefix = prefixes
            .filter { word.startsWith(it) && word.length - it.length >= MIN_STEM_LENGTH }
            .maxByOrNull { it.length }
        return if (prefix != null) word.removePrefix(prefix) else word
    }

    /** نظير [stripPrefix] للاحقة: أطول لاحقة معروفة تُطابق فعلياً نهاية الكلمة. */
    private fun stripSuffix(word: String): String {
        val suffix = suffixes
            .filter { word.endsWith(it) && word.length - it.length >= MIN_STEM_LENGTH }
            .maxByOrNull { it.length }
        return if (suffix != null) word.removeSuffix(suffix) else word
    }

    /**
     * يعيد جذراً تقريبياً واحداً للكلمة، بعد إزالة أطول سابقة مطابقة ثم
     * أطول لاحقة مطابقة على التوالي (مرحلتان، لا مرحلة واحدة فقط كما كان
     * سابقاً) — يغطي كلمات ملتصقة بزائدتين معاً من الجهتين. يعيد الكلمة
     * كما هي إذا كانت قصيرة أصلاً أو لم يوجد ما يُزال.
     */
    fun lightStem(word: String): String {
        if (word.length <= MIN_STEM_LENGTH + 1) return word
        val w = stripSuffix(stripPrefix(word))
        return w.ifBlank { word }
    }

    /** يوسّع مجموعة كلمات (إضافة الجذور التقريبية لها) دون حذف الكلمات الأصلية. */
    fun expand(words: Set<String>): Set<String> {
        if (words.isEmpty()) return words
        val stems = words.map { lightStem(it) }.filter { it.length >= MIN_STEM_LENGTH }
        return words + stems
    }

    // ═══════════════════════════════════════════════════════════════════
    // إضافات (تحسين البحث والفهم) — لا تُغيّر سلوك [lightStem]/[expand]
    // القديمين عمداً: [HerbAssistant.learningKey] (معرّف مستندات التعلّم
    // المشترك في Firestore) يعتمد عليهما، وتغييرهما كان سيُغيّر المعرّفات
    // ويفصل أصوات الحالات المتعلَّمة سابقاً عن الجديدة ويكسر التصويت السلبي.
    // ═══════════════════════════════════════════════════════════════════

    /** Combining marks (all Arabic harakat/Quranic signs are Mn), tatweel, and invisible format chars (ZWNJ/ZWJ/bidi marks/soft hyphen). */
    private val STRIP_RE = Regex("[\\p{Mn}\\p{Cf}\\u0640]")
    private val NON_WORD_RE = Regex("[^\\p{L}\\p{N}\\s]")
    private val PAREN_RE = Regex("[\\(\\[][^)\\]]*[\\)\\]]")
    private val SPACES_RE = Regex("\\s+")

    /** Upper bound for any user query handled by the search engines (characters). */
    const val MAX_QUERY_CHARS = 600

    /**
     * Bounds a user query: never splits a surrogate pair, prefers cutting on a word boundary.
     * Every search entry point must call this so a pathological paste cannot stall the engines.
     */
    fun clampQuery(text: String, max: Int = MAX_QUERY_CHARS): String {
        if (text.length <= max) return text
        var end = max
        if (end > 0 && Character.isHighSurrogate(text[end - 1])) end--
        val cut = text.substring(0, end)
        val lastSpace = cut.lastIndexOf(' ')
        return (if (lastSpace > end / 2) cut.substring(0, lastSpace) else cut).trimEnd()
    }

    private fun needsCompatNormalization(text: String): Boolean {
        for (ch in text) {
            if ((ch in '\uFB50'..'\uFDFF') || (ch in '\uFE70'..'\uFEFF') || (ch in '\uFF00'..'\uFFEF')) return true
        }
        return false
    }

    /**
     * تطبيع عربي موحَّد (يستخدمه سيمو والبحث المباشر معاً كي يتطابقا دوماً):
     * NFKC لأشكال العرض العربية (ﻻ، ﺑ...) والأحرف عريضة العرض، إزالة كل علامات
     * التشكيل/الوقف القرآنية والتطويل والأحرف الشكلية غير المرئية (ZWNJ/ZWJ/علامات
     * الاتجاه) *بحذفها لا باستبدالها بمسافة* كي لا تنكسر الكلمة، توحيد الألف
     * (أ إ آ ٱ → ا)/الياء/التاء المربوطة/الهاء الفارسية/الكاف الفارسية، تحويل
     * الأرقام العربية-الهندية والفارسية إلى لاتينية، استبدال الرموز بمسافة، دمج
     * المسافات المتتالية، ثم تصغير الحروف اللاتينية.
     *
     * عمداً لا تُوحَّد هنا همزة الواو/الياء (ؤ ئ) ولا الهمزة المنفردة: [HerbAssistant.learningKey]
     * (معرّف مستندات التعلّم المشترك في Firestore) يمرّ بهذا التطبيع، و"فوائد" تحوي "ئ"،
     * فتوحيدها كان سيغيّر معرّف تقريباً كل سؤال متعلَّم ويفصل أصواته. هذا التوحيد يحدث بدلاً
     * من ذلك في [formsOf] (إضافة فقط، يُستخدم للمطابقة لا للمعرّفات).
     * بالنسبة للنص العادي (بلا أشكال عرض ولا أحرف غير مرئية ولا ألف وصل) المخرج مطابق تماماً
     * لما كان قبل هذا التعديل، فتبقى المعرّفات القديمة كما هي.
     */
    fun normalizeText(text: String): String {
        if (text.isEmpty()) return text
        val compat = if (needsCompatNormalization(text))
            java.text.Normalizer.normalize(text, java.text.Normalizer.Form.NFKC) else text
        val clean = STRIP_RE.replace(compat, "")
        val sb = StringBuilder(clean.length)
        for (ch in clean) {
            sb.append(
                when (ch) {
                    '\u0623', '\u0625', '\u0622', '\u0671' -> '\u0627'
                    '\u0649', '\u06CC' -> '\u064A'
                    '\u0629' -> '\u0647'
                    '\u06BE', '\u06C1' -> '\u0647'
                    '\u06A9' -> '\u0643'
                    in '\u0660'..'\u0669' -> '0' + (ch - '\u0660')
                    in '\u06F0'..'\u06F9' -> '0' + (ch - '\u06F0')
                    else -> ch
                }
            )
        }
        val spaced = NON_WORD_RE.replace(sb.toString(), " ")
        return SPACES_RE.replace(spaced, " ").trim().lowercase()
    }

    /** Folds hamza carriers for *matching only* (ؤ→و، ئ→ي، ء removed). See [normalizeText] for why this is not in normalizeText. */
    fun foldHamzaCarriers(s: String): String {
        var hit = false
        for (ch in s) if (ch == '\u0624' || ch == '\u0626' || ch == '\u0621') { hit = true; break }
        if (!hit) return s
        val sb = StringBuilder(s.length)
        for (ch in s) {
            when (ch) {
                '\u0624' -> sb.append('\u0648')
                '\u0626' -> sb.append('\u064A')
                '\u0621' -> Unit
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    /** الاسم العربي الفعلي لعشبة: يحذف ما بين الأقواس والكلمات اللاتينية (الاسم العلمي/الإنجليزي). */
    fun arabicNameCore(name: String): String {
        val withoutParens = name.replace(PAREN_RE, " ")
        val arabicOnly = withoutParens.split(SPACES_RE)
            .filter { it.isNotBlank() }
            .filterNot { token -> token.none { ch -> ch in '\u0600'..'\u06FF' } }
        return arabicOnly.joinToString(" ").ifBlank { name }
    }

    /** يزيل "ال" التعريف من بداية كلمة (إن بقي بعدها حرفان على الأقل). */
    fun stripAl(word: String): String =
        if (word.startsWith("ال") && word.length - 2 >= 2) word.substring(2) else word

    // سوابق ولواحق عربية شائعة بعد التطبيع (ة→ه، ى→ي، أإآ→ا) — لا تُنسخ من أي مشروع
    // GPL (انظر ملاحظة الترخيص أعلى الملف)، بل قواعد صرفية عامة.
    /**
     * أسماء بديلة/عامية/أجنبية شائعة لنفس العشبة (كل مجموعة = عشبة واحدة)، مشتركة
     * الآن بين سيمو ([com.salman.herbalencyclopedia.data.ai.HerbAssistant]) ومحرك
     * البحث المباشر ([com.salman.herbalencyclopedia.data.search.HerbSearch]) —
     * قائمة واحدة بدل نسختين كانتا لتنحرفا عن بعضهما مع أي تحديث مستقبلي. القيم
     * هنا نصوص خام غير مُطبَّعة عمداً؛ كل مستخدم للقائمة يطبّعها بدالة normalize
     * الخاصة به (كلا الملفين يعتمدان فعلياً على [normalizeText] أعلاه).
     */
    val herbAliasGroups: List<List<String>> = listOf(
        listOf("حبة البركة", "الحبة السوداء", "حبة سوداء", "الشونيز", "nigella", "black seed", "habbat al baraka", "habet el baraka"),
        listOf("يانسون", "ينسون", "أنيسون", "انيسون", "anise", "aniseed", "yansoon", "yanisoon"),
        listOf("قرفة", "دارسين", "cinnamon", "qirfa", "kirfe"),
        listOf("كركديه", "كركدية", "ورد النيل", "hibiscus"),
        listOf("بابونج", "بابونك", "كاموميل", "chamomile", "camomile", "matricaria", "babunaj", "babounej"),
        listOf("نعناع", "نعنع", "mint", "peppermint", "naana", "nana"),
        listOf("زنجبيل", "جنزبيل", "ginger", "zingiber", "zanjabil"),
        listOf("كمون", "cumin"),
        listOf("كزبرة", "كسبرة", "coriander"),
        listOf("حلبة", "fenugreek", "helba"),
        listOf("شمر", "شومر", "fennel"),
        listOf("مريمية", "ميرمية", "مرمرية", "salvia", "sage", "maramiya", "meramiyeh"),
        listOf("زعتر", "صعتر", "thyme", "thymus", "zaatar", "zatar"),
        // oregano is a different plant from thyme: keep it in its own group so "thyme vs oregano" resolves to two herbs.
        listOf("أوريجانو", "اوريغانو", "اوريجانو", "oregano", "origanum"),
        listOf("إكليل الجبل", "اكليل الجبل", "روزماري", "rosemary", "iklil al jabal", "iklil aljabal", "eklil el jabal"),
        listOf("خزامى", "لافندر", "lavender"),
        listOf("قرنفل", "clove"),
        listOf("هيل", "حبهان", "cardamom"),
        listOf("زعفران", "saffron"),
        listOf("كركم", "تورمريك", "turmeric", "curcuma"),
        listOf("ثوم", "garlic"),
        listOf("عرق سوس", "سوس", "licorice", "liquorice"),
        listOf("ريحان", "حبق", "basil"),
        listOf("كينا", "أوكالبتوس", "اوكاليبتوس", "eucalyptus"),
        listOf("جنسنغ", "جينسنغ", "ginseng"),
        listOf("كراوية", "كراويا", "caraway"),
        listOf("لسان الحمل", "قطونة", "بزر قطونة", "plantain", "psyllium"),
        listOf("بذور الكتان", "بزر الكتان", "كتان", "flaxseed", "flax"),
        listOf("شيح", "artemisia", "wormwood"),
        listOf("ورق الغار", "غار", "laurel", "bay leaf"),
        listOf("هندباء", "هندبا", "chicory", "dandelion"),
        listOf("حشيشة الليمون", "عشبة الليمون", "ليمون غراس", "lemongrass"),
        listOf("عناب", "jujube"),
        listOf("لبان", "لبان دكر", "frankincense"),
        listOf("سنا مكي", "سنامكي", "senna"),
        listOf("صبار", "ألوفيرا", "الوفيرا", "aloe vera", "aloe"),
        listOf("مورينجا", "مورنجا", "moringa"),
        listOf("بادرنجبويه", "ترنجان", "melissa", "lemon balm"),
        listOf("شبت", "dill"),
        listOf("عرعر", "juniper"),
        listOf("تمر هندي", "tamarind"),
        listOf("جنكة", "جنكو", "ginkgo")
    )

    private val formPrefixes = listOf(
        "وبال", "فبال", "كبال", "وكال", "فكال", "وال", "فال", "بال", "كال", "لل", "ال",
        "و", "ف", "ب", "ك", "ل"
    )
    private val formSuffixes = listOf(
        "اتهما", "اتكما", "اتها", "اتهم", "اتهن", "اتكم", "اتكن", "اتنا", "اتك", "اتي",
        "هما", "كما", "تين", "ات", "ون", "ين", "ان", "يه", "ته", "تها", "تهم", "ها", "هم", "هن",
        "كم", "كن", "نا", "ني", "ه", "ي"
    )

    private const val MAX_TOKEN_CHARS = 64

    private val formsCache = java.util.concurrent.ConcurrentHashMap<String, Set<String>>()

    /**
     * "أشكال" كلمة مُطبَّعة: الكلمة نفسها + كل صيغها بعد إزالة سابقة صالحة و/أو
     * لاحقة صالحة (بشرط ألا يقل الباقي عن ٣ أحرف). الفكرة: مطابقة **كلمة بكلمة**
     * عبر تقاطع مجموعتي أشكال (الزنجبيل ↔ زنجبيل، وبالأعشاب ↔ أعشاب، فوائدها ↔ فوائد)
     * بدل المطابقة بسلسلة فرعية حرفية التي كانت تُنتج نتائج غير مرتبطة (مثال:
     * الجذر "مون" المستخرج من "كمون" كان يُطابق "ليمون" فيظهر الليمون جواباً عن الكمون).
     * النتيجة مخزَّنة مؤقتاً لأن مفردات الموسوعة محدودة.
     */
    fun formsOf(token: String): Set<String> {
        if (token.length < 3) return setOf(token)
        if (token.length > MAX_TOKEN_CHARS) return setOf(token)
        formsCache[token]?.let { return it }
        val afterPrefix = LinkedHashSet<String>()
        afterPrefix += token
        for (p in formPrefixes) {
            if (token.startsWith(p) && token.length - p.length >= 3) afterPrefix += token.substring(p.length)
        }
        val out = LinkedHashSet<String>(afterPrefix)
        for (base in afterPrefix) {
            for (s in formSuffixes) {
                if (base.endsWith(s) && base.length - s.length >= 3) out += base.substring(0, base.length - s.length)
            }
        }
        val folded = ArrayList<String>(0)
        for (f in out) {
            val g = foldHamzaCarriers(f)
            if (g !== f && g.length >= 2 && g !in out) folded += g
        }
        out.addAll(folded)
        val result: Set<String> = out
        if (formsCache.size > 60_000) formsCache.clear()
        formsCache[token] = result
        return result
    }

    /** يوسّع مجموعة كلمات بكل أشكالها ([formsOf]) دون حذف الأصل. */
    fun expandForms(words: Collection<String>): Set<String> {
        if (words.isEmpty()) return emptySet()
        val out = LinkedHashSet<String>()
        for (w in words) out += formsOf(w)
        return out
    }

    /**
     * مسافة تحرير (Levenshtein) بسقف: تعيد `max + 1` فور تجاوز السقف (توقف مبكر)،
     * فتبقى رخيصة حتى عند مسح آلاف كلمات المفردات لاقتراح تصحيح إملائي.
     */
    fun editDistanceAtMost(a: String, b: String, max: Int): Int {
        if (a == b) return 0
        if (kotlin.math.abs(a.length - b.length) > max) return max + 1
        var prev = IntArray(b.length + 1) { it }
        var cur = IntArray(b.length + 1)
        for (i in 1..a.length) {
            cur[0] = i
            var rowMin = cur[0]
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                cur[j] = minOf(prev[j] + 1, cur[j - 1] + 1, prev[j - 1] + cost)
                if (cur[j] < rowMin) rowMin = cur[j]
            }
            if (rowMin > max) return max + 1
            val tmp = prev
            prev = cur
            cur = tmp
        }
        return prev[b.length]
    }
}
