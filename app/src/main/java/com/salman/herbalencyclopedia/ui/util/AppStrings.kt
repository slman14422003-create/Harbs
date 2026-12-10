package com.salman.herbalencyclopedia.ui.util

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.salman.herbalencyclopedia.data.translate.TranslationRepository

/**
 * قاموس ثابت لأكثر عبارات واجهة التطبيق (الأزرار، التبويبات، العناوين
 * الأساسية) تكراراً. التراجم هنا يدوية ومضبوطة بعناية بدل تمريرها دوماً
 * على ترجمة جوجل، لأنها عبارات قصيرة متكررة تظهر في كل شاشة تقريباً
 * وتستحق دقة أعلى وسرعة فورية بلا أي طلب شبكة. أي نص عربي غير موجود هنا
 * يُترجم تلقائياً وحيّاً عبر [TranslationRepository] (ترجمة ML Kit على الجهاز، وتُوسَم كترجمة آلية) ويُخزَّن مؤقتاً في SQLite بعد أول ترجمة — راجع [tr].
 */
private val staticDictionary: Map<String, String> = mapOf(
    // ── إعادة تصميم الواجهة ──
    "التصنيفات" to "Categories",
    "الكل" to "All",
    "عشبة" to "herbs",
    "تصنيف" to "categories",
    "ابحث في الأعشاب" to "Search herbs",
    "ابحث في التصنيفات" to "Search categories",
    "لا توجد تصنيفات بعد" to "No categories yet",
    "لا توجد أعشاب" to "No herbs",
    "لا توجد أعشاب في هذا التصنيف بعد" to "No herbs in this category yet",
    "اقتراحات" to "Suggestions",
    "تحديث الأعشاب" to "Refresh herbs",
    "عشبة اليوم" to "Herb of the Day",
    "المفضلة الأخيرة" to "Recent favorites",
    "شوهدت مؤخراً" to "Recently viewed",
    "عرض الكل" to "View all",
    "تصفّح التصنيفات" to "Browse categories",
    "ابدأ باستكشاف الأعشاب، وستظهر هنا مفضلتك وما شاهدته مؤخراً." to "Start exploring herbs — your favorites and recently viewed herbs will show up here.",
    "الحمل والرضاعة" to "Pregnancy & nursing",
    "الأطفال" to "Children",
    "تداخل دوائي" to "Drug interactions",
    "ما الأعشاب المهدئة؟" to "Which herbs are calming?",
    "أعشاب مفيدة للمعدة" to "Herbs good for the stomach",
    "أعشاب آمنة للأطفال؟" to "Herbs safe for children?",
    "أعشاب تقوّي المناعة" to "Immunity-boosting herbs",
    "ما فوائد النعناع؟" to "What are the benefits of mint?",
    "موسوعة الأعشاب" to "Herbal Encyclopedia",
    "دليلك الطبيعي للمعرفة بالأعشاب" to "Your natural guide to herbal knowledge",
    "جاري تحميل البيانات..." to "Loading data...",
    "تعذّر تحميل البيانات" to "Couldn't load data",
    "جاري الاتصال بالخادم..." to "Connecting to server...",
    "جاري تحميل الأعشاب والتصنيفات..." to "Loading herbs and categories...",
    "جاري حفظ البيانات..." to "Saving data...",
    "اكتمل التحميل" to "Download complete",
    "تحقق من الإنترنت، وسنعيد المحاولة تلقائيًا" to "Check your internet, we will retry automatically",
    "إعادة المحاولة" to "Retry",
    "مساحة تخزين فايربيس" to "Firebase storage usage",
    "حجم المستندات الفعلي في Firestore محسوباً من الخادم" to "Actual Firestore document size computed from the server",
    "من الحصة المجانية" to "of the free quota",
    "صور مضمّنة" to "Inline images",
    "كاش Firestore على هذا الجهاز" to "Firestore cache on this device",
    "كاش الصور" to "Image cache",
    "اضغط تحديث لقياس المساحة" to "Tap refresh to measure usage",
    "اختيار ملف JSON يدوياً" to "Choose JSON file manually",
    "نتيجة اختبار الملف" to "File test result",
    "الملف سليم ويمكن تحميله" to "The file is valid and can be loaded",
    "أعشاب" to "Herbs",
    "تصنيفات" to "Categories",
    "خلطات" to "Blends",
    "أعشاب متجاهلة" to "Skipped herbs",
    "أعشاب بتصنيف غير موجود" to "Herbs with missing category",
    "تحميل وحفظ محلياً" to "Load and save locally",
    "تعذّرت قراءة الملف" to "Could not read the file",
    "الملف فارغ" to "The file is empty",
    "الملف صفحة HTML وليس JSON" to "The file is an HTML page, not JSON",
    "الملف مؤشر Git LFS وليس الملف الفعلي" to "The file is a Git LFS pointer, not the real file",
    "محتوى الملف ليس JSON صالحاً" to "The file content is not valid JSON",
    "مصفوفة herbs غير موجودة أو فارغة" to "The herbs array is missing or empty",
    "الملف لا يحتوي أعشاباً صالحة (id و name مطلوبان)" to "The file has no valid herbs (id and name required)",
    "إغلاق" to "Close",
    // التنقل الرئيسي
    "الرئيسية" to "Home",
    "بحث" to "Search",
    "بحث..." to "Search...",
    "سيمو" to "Semo",
    "الخلطات" to "Blends",
    "كل الأعشاب" to "All Herbs",
    "الأعشاب" to "Herbs",
    "المفضلة" to "Favorites",
    "الإعدادات" to "Settings",
    "المساعدة" to "Help",
    "الدعم الفني" to "Support",
    "سياسة الخصوصية" to "Privacy Policy",
    "الشروط والأحكام" to "Terms & Conditions",

    // أفعال/أزرار شائعة
    "رجوع" to "Back",
    "حفظ" to "Save",
    "إلغاء" to "Cancel",
    "مسح" to "Clear",
    "تعديل" to "Edit",
    "حذف" to "Delete",
    "إضافة" to "Add",
    "إغلاق المعاينة" to "Close preview",

    // الرئيسية
    "موسوعة الأعشاب الطبية" to "Herbal Encyclopedia",
    // تحية الشريط العلوي — راجع greetingForNow في HomeScreen.kt لسبب وجود
    // عدة صيغ لكل فترة يومية بدل جملتين ثابتتين فقط.
    "أهلاً بك، صباح الخير" to "Welcome, good morning",
    "صباح الخير، يومك مليء بالنشاط" to "Good morning, have an energetic day",
    "صباح النور، أهلاً بعودتك" to "Good morning, welcome back",
    "أهلاً بك، بداية موفّقة ليومك" to "Welcome, here's to a great start to your day",
    "أهلاً بك، نهارك سعيد" to "Welcome, have a great day",
    "طاب نهارك، أهلاً بعودتك" to "Good day, welcome back",
    "أهلاً بك، وقت رائع لاستكشاف الأعشاب" to "Welcome, a great time to explore herbs",
    "نهارك مليء بالصحة والعافية" to "Wishing you a healthy, wonderful day",
    "أهلاً بك، مساء الخير" to "Welcome, good evening",
    "مساء النور، أهلاً بعودتك" to "Good evening, welcome back",
    "أهلاً بك، أمسية طيبة" to "Welcome, have a pleasant evening",
    "مساء الخير، وقت هادئ لتصفّح الموسوعة" to "Good evening, a calm time to browse the encyclopedia",
    "أهلاً بك، ليلة سعيدة" to "Welcome, good night",
    "طابت ليلتك، أهلاً بعودتك" to "Good night, welcome back",
    "أهلاً بك، سهرة هادئة معك" to "Welcome, wishing you a calm evening",
    "ليلتك طيبة، أهلاً بك من جديد" to "Good night, welcome back again",
    "لوحة التحكم" to "Admin Panel",

    // شاشة تفاصيل العشبة
    "الفوائد" to "Benefits",
    "طريقة الاستخدام" to "How to Use",
    "التحذيرات" to "Warnings",
    "الأضرار المحتملة" to "Possible Harms",
    "ملاحظات إضافية" to "Additional Notes",
    "الإبلاغ عن خطأ بالمعلومات" to "Report incorrect information",

    // شاشة إضافة/تعديل العشبة (المطوّر)
    "التصنيف" to "Category",
    "اسم العشبة" to "Herb Name",
    "صورة العشبة" to "Herb Image",
    "اختيار صورة" to "Choose Image",
    "جاري ضغط الصورة..." to "Compressing image...",
    "جاري تحميل بيانات الموسوعة..." to "Loading encyclopedia data...",
    "جاري تحميل الأعشاب..." to "Loading herbs...",
    "بدون تصنيف" to "Uncategorized",

    // الإعدادات
    "المظهر" to "Appearance",
    "الأداء" to "Performance",
    "التحديثات" to "Updates",
    "الحساب" to "Account",
    "اللغة" to "Language",
    "لغة التطبيق" to "App Language",
    "يترجم محتوى التطبيق تلقائياً عبر ترجمة جوجل" to "Automatically translates app content via Google Translate",
    "العربية" to "Arabic",
    "الإنجليزية" to "English"
)

private val patternRules: List<Pair<Regex, (MatchResult) -> String>> = listOf(
    Regex("^(\\d+) عشبة في الموسوعة$") to { m: MatchResult -> "${m.groupValues[1]} herbs in the encyclopedia" },
    Regex("^(\\d+) عشبة محفوظة$") to { m: MatchResult -> "${m.groupValues[1]} saved herbs" },
    Regex("^(\\d+) خلطة من الأعشاب$") to { m: MatchResult -> "${m.groupValues[1]} herbal blends" },
    Regex("^لا توجد نتائج لـ \"(.*)\"$") to { m: MatchResult -> "No results for \"${m.groupValues[1]}\"" },
    Regex("^حذف \"(.*)\"؟$") to { m: MatchResult -> "Delete \"${m.groupValues[1]}\"?" },
    Regex("^🧠 يتابع الحديث عن: (.*)$") to { m: MatchResult -> "🧠 Following the conversation about: " + m.groupValues[1].replace(" و", " & ") },
    Regex("^اسأل عن (.*)$") to { m: MatchResult -> "Ask about " + m.groupValues[1].replace(" أو ", " or ") },
    Regex("^يفيد إرفاق عشبة أو أكثر \\(حتى (\\d+)\\) .*$") to { m: MatchResult ->
        "Attaching one or more herbs (up to ${m.groupValues[1]}) helps narrow Semo's answers and lets you ask for an explicit comparison. It's not required to start chatting."
    }
)

private fun lookupStatic(arabic: String): String? {
    staticDictionary[arabic]?.let { return it }
    extraDictionary[arabic]?.let { return it }
    for ((regex, build) in patternRules) {
        val match = regex.matchEntire(arabic) ?: continue
        return build(match)
    }
    return null
}

@Composable
fun tr(arabic: String): String {
    val language = LocalAppLanguage.current
    if (language == AppLanguage.ARABIC || arabic.isBlank()) return arabic
    return lookupStatic(arabic) ?: arabic
}

@Composable
fun trData(arabic: String): String {
    val language = LocalAppLanguage.current
    if (language == AppLanguage.ARABIC || arabic.isBlank()) return arabic
    lookupStatic(arabic)?.let { return it }

    val context = LocalContext.current
    val repository = remember(context) { TranslationRepository.shared(context) }
    val translated by produceState(initialValue = arabic, arabic, language) {
        value = repository.translate(arabic, targetLang = "en", sourceLang = "ar")
    }
    return translated
}

/** Like [trData] but keeps provenance, so callers can label machine output and offer the original. */
@Composable
fun trDataDetailed(arabic: String): com.salman.herbalencyclopedia.data.translate.TranslatedText {
    val language = LocalAppLanguage.current
    val unchanged = com.salman.herbalencyclopedia.data.translate.TranslatedText(arabic, arabic, com.salman.herbalencyclopedia.data.translate.Provenance.ORIGINAL)
    if (language == AppLanguage.ARABIC || arabic.isBlank()) return unchanged
    lookupStatic(arabic)?.let {
        return com.salman.herbalencyclopedia.data.translate.TranslatedText(arabic, it, com.salman.herbalencyclopedia.data.translate.Provenance.REVIEWED)
    }
    val context = LocalContext.current
    val repository = remember(context) { TranslationRepository.shared(context) }
    val translated by produceState(initialValue = unchanged, arabic, language) {
        value = repository.translateDetailed(arabic, targetLang = "en", sourceLang = "ar")
    }
    return translated
}
