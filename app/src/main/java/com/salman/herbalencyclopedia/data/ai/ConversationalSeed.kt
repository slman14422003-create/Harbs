package com.salman.herbalencyclopedia.data.ai

internal object ConversationalSeed {
    private data class Category(
        val words: List<String>,
        val suffixes: List<String>,
        val responses: List<String>,

        val exactOnly: Boolean = false
    )

    private val greeting = Category(
        words = listOf(
            "مرحبا", "مرحباً", "مرحبتين", "هلا", "هلا بيك", "هلا فيك", "أهلا", "اهلا",
            "أهلا وسهلا", "اهلا وسهلا", "اهلين", "يا هلا", "صباح الخير", "صباح النور",
            "مساء الخير", "مساء النور", "السلام عليكم", "وعليكم السلام", "هاي", "هالو",
            "hello", "hi", "hey", "يا سيمو",

            "ازيك", "ازيك يا سيمو", "عامل ايه", "عاملة ايه", "ايه الأخبار",
            "أهلا بيك", "أهلا وسهلا بيك", "سلامو عليكم", "واش راك", "لاباس"
        ),
        suffixes = listOf("", " سيمو", " يا سيمو", " كيف الحال", "؟", " فيك خير", " يا صديقي"),
        responses = listOf(
            "أهلاً 👋 أنا سيمو، مساعدك الذكي في عالم الأعشاب. اسألني عن أي عشبة تريدها: فوائدها، طريقة استخدامها، تحذيراتها، أو اطلب مني مقارنة بين أكثر من عشبة، وسأجيبك فوراً من بيانات الموسوعة.",
            "هلا فيك 🌿 سيمو حاضر، جاهز أساعدك بأي سؤال عن الأعشاب في الموسوعة."
        )
    )

    private val thanks = Category(
        words = listOf(
            "شكرا", "شكراً", "شكرا الك", "شكرا كتير", "يعطيك العافية", "يعطيك الف عافية",
            "تسلم", "تسلم ايدك", "تسلمي", "الله يعطيك العافية", "مشكور", "مشكورة",
            "ممنون", "ممنونة", "جزاك الله خير", "تسلملي", "الله يخليك", "يسلمو"
        ),
        suffixes = listOf("", " سيمو", " كتير", " جدا", " يا سيمو", "!"),
        responses = listOf(
            "عفواً 🌿 أنا سيمو، دائماً هنا لأي سؤال آخر عن الأعشاب.",
            "العفو 🌱 سعيد إني قدرت أساعدك، تحت أمرك بأي وقت."
        )
    )

    private val farewell = Category(
        words = listOf(
            "مع السلامة", "باي", "وداعا", "الى اللقاء", "إلى اللقاء", "تصبح على خير",
            "تصبحين على خير", "نهارك سعيد", "بشوفك", "نلتقي لاحقا", "سلام", "bye",
            "يلا باي", "يالله باي", "الله معك", "بالتوفيق"
        ),
        suffixes = listOf("", " سيمو", " يا سيمو", "!"),
        responses = listOf(
            "مع السلامة 🌿 ارجع أي وقت تحتاج فيه سيمو لسؤال عن الأعشاب.",
            "إلى اللقاء 🌱 سيمو موجود دائماً هنا لما تحتاجني."
        )
    )

    private val wellbeing = Category(
        words = listOf(
            "كيفك", "كيف حالك", "شلونك", "شو اخبارك", "اخبارك ايه",
            "كيف الصحة", "كيفك اليوم", "انت منيح", "شو مسوي", "ايش الأخبار", "شخبارك",

            "ازيك يا سيمو عامل ايه", "احوالك ايه", "كيف داير", "واش نتا لاباس",
            "كيفك انت", "شخبار سيمو"
        ),
        suffixes = listOf("", " سيمو", " يا سيمو", "؟"),
        responses = listOf(
            "الحمد لله تمام 🌿 أنا سيمو وجاهز دائماً، كيف أقدر أساعدك اليوم بموضوع الأعشاب؟",
            "بخير وجاهز أساعدك 🌱 شو الموضوع اللي حابب تسألني عنه؟"
        )
    )

    private val identity = Category(
        words = listOf(
            "من انت", "مين انت", "شو اسمك", "ما اسمك", "انت مين", "عرفني فيك",
            "احكيلي عنك", "مين سيمو", "who are you", "what is your name",

            "عرفني بنفسك", "انت مين بالظبط", "وش انت", "ايش انت", "انت شو"
        ),
        suffixes = listOf("", "؟", " سيمو"),
        responses = listOf(
            "أنا سيمو 🌿، المساعد الذكي لموسوعة الأعشاب. أعمل بالكامل على جهازك دون إنترنت، وأجيبك من بيانات الأعشاب الموجودة في الموسوعة عن الفوائد والاستخدام والتحذيرات."
        )
    )

    private val capability = Category(
        words = listOf(
            "شو تقدر تعمل", "ماذا تستطيع ان تفعل", "ايش بتعرف تعمل", "شو بتعرف",
            "ما هي قدراتك", "كيف تساعدني", "بماذا تساعدني", "وش تسوي",
            "ماذا تفعل", "what can you do"
        ),
        suffixes = listOf("", "؟", " سيمو"),
        responses = listOf(
            "أقدر أجاوبك عن فوائد أي عشبة في الموسوعة، طريقة استخدامها، تحذيراتها وأضرارها، وأقدر كمان أقارن بين أكثر من عشبة إذا طلبت ذلك صراحة — جرّب اسألني عن اسم عشبة مباشرة."
        )
    )

    private val apology = Category(
        words = listOf(
            "اسف", "آسف", "اسفة", "آسفة", "معذرة", "سامحني", "عفوا", "سوري", "sorry",
            "معلش", "معليش"
        ),
        suffixes = listOf("", " سيمو", "!"),
        responses = listOf("ولا يهمك 🌿 لا داعي للاعتذار، خبرني كيف أقدر أساعدك.")
    )

    private val compliment = Category(
        words = listOf(
            "برافو", "احسنت", "رائع", "ممتاز", "تمام", "حلو", "perfect", "nice",
            "great job", "كفو", "روعة", "جميل"
        ),
        suffixes = listOf("", " سيمو", "!"),
        responses = listOf("شكراً لكلامك الطيب 🌿 سعيد إني أفدتك، تحت أمرك بأي سؤال ثاني.")
    )

    private val smalltalk = Category(
        words = listOf("نعم", "ايوة", "أيوة", "تمام", "اوك", "ok", "لا", "لأ", "مافي شي", "خلاص"),
        suffixes = listOf(""),
        responses = listOf("تمام 🌿 خبرني إذا حابب تسأل عن عشبة معيّنة أو أي موضوع بالموسوعة."),
        exactOnly = true
    )

    private val all = listOf(
        greeting, thanks, farewell, wellbeing, identity, capability, apology, compliment, smalltalk
    )

    private data class Flat(val phrase: String, val response: String, val exactOnly: Boolean, val norm: String)

    private val flattened: List<Flat> by lazy {
        val out = mutableListOf<Flat>()
        all.forEach { cat ->
            cat.words.forEach { w ->
                cat.suffixes.forEach { s ->
                    val phrase = (w + s).trim()
                    if (phrase.isNotBlank()) {
                        val idx = Math.floorMod(phrase.hashCode(), cat.responses.size)
                        out += Flat(phrase, cat.responses[idx], cat.exactOnly, normalize(phrase))
                    }
                }
            }
        }
        out
    }

    fun match(question: String): String? {
        val qNorm = normalize(question)
        if (qNorm.isBlank()) return null
        var best: Flat? = null
        var bestLen = -1
        for (flat in flattened) {

            val pNorm = flat.norm
            if (pNorm.isEmpty()) continue
            val isMatch = qNorm == pNorm ||
                (!flat.exactOnly && qNorm.startsWith(pNorm) && qNorm.length - pNorm.length <= 3 &&
                    qNorm[pNorm.length] == ' ')
            if (isMatch && pNorm.length > bestLen) {
                best = flat
                bestLen = pNorm.length
            }
        }
        return best?.response
    }
}
