package com.salman.herbalencyclopedia.data.ai

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * قاموس مرادفات عربي عام، مبني مسبقاً من مصدرين حرّين ومفتوحين ومُدمَجين
 * بالكامل مع التطبيق — بنفس فلسفة [ArabicLexicon] بالضبط: بلا إنترنت، بلا
 * مفتاح API، وبلا أي تكلفة أو اشتراك أو حد استخدام:
 *
 * 1) **Rabih Dictionary** — قاموس مرادفات عربي عام.
 * 2) **Arabic WordNet v4** — الترجمة العربية لـ Open English WordNet؛
 *    تُستخرج منه فقط مجموعات الكلمات التي تقع ضمن نفس "synset" (أي تُعتبر
 *    مترادفة معنوياً)، بما فيها بعض المرادفات الإنجليزية الشائعة (مثل
 *    "thyme" لكلمة "زعتر") مما يساعد سيمو والبحث على فهم الاسم الأجنبي أو
 *    العلمي أيضاً.
 *
 * ## لماذا قاعدة بيانات SQLite غير مضغوطة، مُدمَجة كملف أصول عادي؟
 * كانت أول نسخة تقرأ ملف JSON مضغوط (~330 ألف مدخل) وتُفكّه بالكامل كسلسلة
 * نصية ~20 م.ب في الذاكرة ثم تبنيه ككائن JSONObject كامل ثم تحوّله لخريطة
 * HashMap ضخمة — عدة نسخ متزامنة من نفس البيانات في الذاكرة دفعة واحدة، وقد
 * ترمي `OutOfMemoryError` على أجهزة محدودة الرام (وهذا الخطأ تحديداً لا
 * يرثه `Exception` في كوتلن فيفلت من أي `catch (_: Exception)`).
 *
 * لإزالة أي احتمال فشل من هذا النوع نهائياً، القاموس الآن أبسط ما يمكن:
 * **ملف SQLite واحد غير مضغوط إطلاقاً** (`assets/lexicon/ar_synonyms.db`،
 * ~19 م.ب، مضغوط داخل الـ APK ويُقرأ عبر assets.open) يُنسخ بايتات-لبايت (بلا أي فكّ ضغط، بلا أي معالجة،
 * `InputStream.copyTo` مباشرة) إلى تخزين التطبيق الداخلي مرة واحدة فقط، ثم
 * يُفتَح كقاعدة بيانات حقيقية. كل استعلام بعدها (`SELECT ... WHERE word = ?`)
 * يمرّ عبر فهرس المفتاح الأساسي مباشرة (أقل من مللي ثانية)، بلا أي بنية
 * بيانات ضخمة مقيمة في الذاكرة طوال عمر التطبيق. النتيجة: نسخ بايتات بسيط
 * لا يحتاج فكّ أي شيء، واستحالة عملية لتكرار عطل الذاكرة القديم.
 *
 * ## القاموس لم يعد "يُحمَّل" بمعنى قد يفشل بصمت — بل جزء أساسي مُدمَج
 * أي فشل حقيقي (نادر جداً بعد هذا التبسيط: مساحة تخزين ممتلئة تماماً، أو
 * تلف فعلي بالملف) لا يبقى غامضاً بعد الآن: [preload] يُسجّل الخطأ الكامل
 * في Logcat تحت الوسم "DictionaryLexicon"، ويُتاح عبر [lastError] لعرضه في
 * واجهة أدوات المطور بدل مؤشر تحميل عالق للأبد بلا تفسير — و[loadAttempted]
 * يميّز "لا يزال يعمل" عن "انتهى (نجاحاً أو فشلاً)" كي لا تلتبس الحالتان.
 * حتى في حال الفشل، يستمر كل من [HerbAssistant] وشاشات البحث بالعمل بالضبط
 * كما كانا قبل إضافة هذا القاموس، فقط بلا توسيع مرادفات إضافي — لا يصل أي
 * استثناء للواجهة ولا تتعطّل أي ميزة أخرى.
 *
 * يُحمَّل مرة واحدة عند إقلاع التطبيق ([preload]، يُستدعى من
 * `HerbalApp.onCreate`) على خيط IO في الخلفية دون أي تأخير محسوس على بدء
 * التطبيق.
 */
object DictionaryLexicon {

    private const val TAG = "DictionaryLexicon"

    private const val ASSET_PATH = "lexicon/ar_synonyms.db"

    /**
     * اسم ملف قاعدة البيانات المنسوخة داخلياً. لا يحمل رقم إصدار في اسمه بعد الآن: الإصدار يُتتبَّع عبر
     * `assets/lexicon/ar_synonyms.db.sha256` وعلامة إصدار بجانب الملف المنسوخ ([LexiconInstaller])،
     * فيُنسخ القاموس فقط عند تغيّر البصمة (أو فقدان/تلف النسخة المحلية) ويُحذف الاسم القديم `ar_synonyms_v2.db`.
     * عند استبدال ملف القاموس المرفق يجب تحديث ملف `.sha256` (اختبار الوحدة يفشل إن لم يتطابقا).
     */
    private const val DB_FILE_NAME = "ar_synonyms.db"
    private const val ASSET_VERSION_PATH = "lexicon/ar_synonyms.db.sha256"

    @Volatile
    private var db: SQLiteDatabase? = null

    @Volatile
    var isReady: Boolean = false
        private set

    /** true بمجرد انتهاء محاولة التحميل (نجاحاً أو فشلاً) — يميّز "لا يزال يعمل" عن "انتهى". */
    @Volatile
    var loadAttempted: Boolean = false
        private set

    /** رسالة الفشل الأخيرة إن فشل التحميل (فارغة إن نجح أو لم تُحاول بعد بعد). مفيدة لعرضها في أدوات المطور. */
    @Volatile
    var lastError: String? = null
        private set

    @Volatile
    private var wordCount: Int = 0

    /** عدد الكلمات المحمَّلة فعلياً (مفيد لعرضه في "أدوات المطور" كتأكيد أن القاموس جاهز). */
    val loadedWordCount: Int
        get() = wordCount

    /**
     * ينسخ قاعدة البيانات من الأصول (إن لم تكن منسوخة أصلاً) ثم يفتحها.
     * آمن الاستدعاء أكثر من مرة (يتجاهل الاستدعاءات اللاحقة إن كانت جاهزة
     * أصلاً بنجاح). لا يرمي أي استثناء أو خطأ للخارج مهما حدث.
     */
    suspend fun preload(context: Context) {
        if (isReady) return
        withContext(Dispatchers.IO) {
            try {
                val installer = LexiconInstaller(
                    dir = context.getDatabasePath(DB_FILE_NAME).parentFile ?: context.filesDir,
                    openAsset = { context.assets.open(ASSET_PATH) },
                    assetVersion = { context.assets.open(ASSET_VERSION_PATH).use { it.readBytes().toString(Charsets.UTF_8) } },
                    validate = ::probe
                )
                when (val outcome = installer.install()) {
                    is LexiconInstaller.Outcome.Failed -> throw outcome.error
                    is LexiconInstaller.Outcome.Ready -> {
                        if (outcome.restored) Log.w(TAG, "تم استرجاع القاموس من الأصول (السبب: ${outcome.reason})")
                        val opened = SQLiteDatabase.openDatabase(outcome.file.path, null, SQLiteDatabase.OPEN_READONLY)
                        opened.rawQuery("SELECT COUNT(*) FROM synonyms", null).use { cursor ->
                            if (cursor.moveToFirst()) wordCount = cursor.getInt(0)
                        }
                        db = opened
                        lastError = null
                        isReady = true
                    }
                }
            } catch (t: Throwable) {
                // فشل هادئ ومقصود: البحث/سيمو يستمران بلا توسيع قاموس بدل تعطّل التطبيق.
                // Throwable (وليس Exception فقط) عمداً: يشمل OutOfMemoryError وأخطاء النظام.
                Log.e(TAG, "فشل تحميل قاموس المرادفات المحلي", t)
                try { db?.close() } catch (_: Throwable) { /* تجاهل */ }
                db = null
                wordCount = 0
                lastError = "${t::class.java.simpleName}: ${t.message ?: "بلا رسالة"}"
                isReady = false
            } finally {
                loadAttempted = true
            }
        }
    }

    /** Opens [file] read-only and checks it really is the synonyms table (a truncated/corrupt db throws or is empty). */
    private fun probe(file: File): Boolean {
        var database: SQLiteDatabase? = null
        return try {
            database = SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READONLY)
            database.rawQuery("SELECT COUNT(*) FROM synonyms", null).use { c -> c.moveToFirst() && c.getInt(0) > 0 }
        } catch (_: Throwable) {
            false
        } finally {
            try { database?.close() } catch (_: Throwable) { /* ignore */ }
        }
    }

    /** المرادفات المباشرة لكلمة واحدة مُطبَّعة مسبقاً (فارغة إن لم تُحمَّل بعد أو لم توجد). */
    fun synonymsOf(normalizedWord: String): List<String> {
        val database = db ?: return emptyList()
        if (normalizedWord.isBlank()) return emptyList()
        return try {
            database.rawQuery(
                "SELECT syns FROM synonyms WHERE word = ? LIMIT 1",
                arrayOf(normalizedWord)
            ).use { cursor ->
                if (cursor.moveToFirst()) {
                    cursor.getString(0).split('|').filter { it.isNotEmpty() }
                } else {
                    emptyList()
                }
            }
        } catch (_: Throwable) {
            emptyList()
        }
    }

    /**
     * يوسّع مجموعة كلمات مُطبَّعة بمرادفاتها من القاموس (بنفس نمط
     * [ArabicLexicon.expand]: إضافة فقط، لا حذف للكلمات الأصلية). يُستخدم في
     * كل من البحث الحر لسيمو ([HerbAssistant]) وشاشات البحث المباشر عن
     * الأعشاب.
     */
    fun expand(words: Set<String>): Set<String> {
        if (words.isEmpty() || db == null) return words
        val extra = words.flatMap { synonymsOf(it) }
        return if (extra.isEmpty()) words else words + extra
    }
}
