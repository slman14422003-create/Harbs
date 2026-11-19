package com.salman.herbalencyclopedia.data.remote

import android.content.Context
import android.os.SystemClock
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.AggregateSource
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Source
import com.salman.herbalencyclopedia.data.model.Blend
import com.salman.herbalencyclopedia.data.model.Category
import com.salman.herbalencyclopedia.data.model.Herb
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.net.ConnectException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException
import java.util.concurrent.TimeoutException
import javax.net.ssl.SSLException

object FetchDiagnostics {

    class CheckResult(
        val ok: Boolean,
        val summary: String,
        val herbs: Int = -1,
        val categories: Int = -1,
        val blends: Int = -1
    )

    private class Step(val ok: Boolean, val title: String, val detail: String)

    private class ProbeOutcome(
        val ok: Boolean,
        val title: String,
        val detail: String,
        val reason: String,
        val herbs: Int = -1,
        val categories: Int = -1,
        val blends: Int = -1
    )

    private const val FIREBASE_STEP_TIMEOUT_MS = 20_000L
    private val firebaseCollections = listOf("categories", "herbs", "blends")

    fun describeThrowable(e: Throwable): String {
        val root = rootCause(e)
        val hint = when {
            e is FirebaseFirestoreException -> firestoreHint(e.code)
            e is TimeoutCancellationException || e is TimeoutException || root is SocketTimeoutException ->
                "انتهت مهلة الاتصال قبل وصول الرد"
            root is UnknownHostException ->
                "تعذّر الوصول إلى الخادم (DNS): لا يوجد إنترنت أو النطاق محجوب"
            root is ConnectException ->
                "رفض الخادم الاتصال أو لا توجد شبكة"
            root is SSLException ->
                "فشل التحقق من شهادة SSL، تأكد من تاريخ ووقت الجهاز"
            e is IllegalStateException && e.message == "empty catalog" ->
                "الملف صالح لكن مصفوفة herbs فارغة أو بلا عناصر صالحة"
            e is JSONException || root is JSONException ->
                "محتوى الملف ليس JSON صالحاً"
            e is IOException || root is IOException ->
                "خطأ شبكة أثناء الاتصال أو القراءة"
            else -> "خطأ غير متوقع"
        }
        val technical = if (e is FirebaseFirestoreException) {
            "${e.code.name}: ${e.message}"
        } else {
            "${e.javaClass.name}: ${e.message}"
        }
        return hint + "\n" + technical
    }

    fun httpReason(code: Int): String = when (code) {
        301, 302, 307, 308 -> "إعادة توجيه لم تكتمل"
        400 -> "طلب غير صالح"
        401, 403 -> "ممنوع: المستودع خاص أو تم تجاوز حد الطلبات"
        404 -> "الملف أو المستودع غير موجود: تحقق من المالك والمستودع والفرع واسم الملف (حالة الأحرف مهمة)"
        429 -> "تم تجاوز حد الطلبات، حاول لاحقاً"
        in 500..599 -> "خطأ في خادم الاستضافة، حاول لاحقاً"
        else -> "رد غير متوقع من الخادم"
    }

    fun sourceLabel(url: String): String = when {
        url.contains("raw.githubusercontent.com") -> "GitHub Raw"
        url.contains("cdn.jsdelivr.net") -> "jsDelivr"
        else -> url.substringAfter("://").substringBefore('/')
    }

    private fun rootCause(e: Throwable): Throwable {
        var current = e
        var depth = 0
        while (current.cause != null && current.cause !== current && depth < 8) {
            current = current.cause!!
            depth++
        }
        return current
    }

    private fun firestoreHint(code: FirebaseFirestoreException.Code): String = when (code) {
        FirebaseFirestoreException.Code.PERMISSION_DENIED ->
            "الخادم رفض القراءة: قواعد Firestore أو App Check أو عدم تسجيل الدخول"
        FirebaseFirestoreException.Code.UNAUTHENTICATED ->
            "المستخدم غير مسجّل الدخول أو انتهت صلاحية الجلسة"
        FirebaseFirestoreException.Code.UNAVAILABLE ->
            "لا يمكن الوصول إلى خادم Firebase: لا يوجد إنترنت أو الخدمة غير متاحة"
        FirebaseFirestoreException.Code.DEADLINE_EXCEEDED ->
            "انتهت مهلة الاتصال بخادم Firebase"
        FirebaseFirestoreException.Code.NOT_FOUND ->
            "المستند أو المجموعة غير موجودة"
        FirebaseFirestoreException.Code.FAILED_PRECONDITION ->
            "الاستعلام يحتاج فهرساً (Index) أو الإعداد غير مكتمل"
        FirebaseFirestoreException.Code.RESOURCE_EXHAUSTED ->
            "تم تجاوز حصة Firestore"
        else -> "خطأ من Firebase"
    }

    suspend fun checkGithub(context: Context): CheckResult {
        val app = context.applicationContext
        val outcomes = coroutineScope {
            CatalogCdn.urls.map { url -> async(Dispatchers.IO) { probe(url) } }.awaitAll()
        }
        outcomes.asReversed().forEach { FetchLog.add(app, FetchLog.Source.GITHUB, it.ok, it.title, it.detail) }
        val good = outcomes.filter { it.ok }
        val path = "${CatalogCdn.OWNER}/${CatalogCdn.REPO} @ ${CatalogCdn.BRANCH} / ${CatalogCdn.FILE}"
        val result = if (good.isNotEmpty()) {
            val best = good.first()
            CheckResult(
                true,
                "ملف جيتهاب يُجلب بنجاح (${good.size} من ${outcomes.size} روابط)",
                best.herbs,
                best.categories,
                best.blends
            )
        } else {
            CheckResult(false, "فشل جلب ملف جيتهاب من كل الروابط: " + outcomes.first().reason.lineSequence().first())
        }
        FetchLog.add(app, FetchLog.Source.GITHUB, result.ok, "ملخص فحص جيتهاب", path + "\n" + result.summary)
        return result
    }

    suspend fun checkFirebase(context: Context): CheckResult {
        val app = context.applicationContext
        val db = FirebaseFirestore.getInstance()
        val steps = ArrayList<Step>()
        val counts = HashMap<String, Int>()

        val user = FirebaseAuth.getInstance().currentUser
        steps += Step(
            user != null,
            "حالة تسجيل الدخول",
            if (user != null) "uid: ${user.uid}" + (if (user.isAnonymous) " (مجهول)" else "")
            else "لا يوجد مستخدم مسجّل، وقد ترفض قواعد Firestore القراءة"
        )

        steps += step("رقم نسخة الكتالوج (meta/catalog)") {
            val snap = db.collection("meta").document("catalog").get(Source.SERVER).await()
            if (!snap.exists()) "المستند meta/catalog غير موجود" else "version = ${snap.getLong("version")}"
        }

        for (collection in firebaseCollections) {
            steps += step("عدد مستندات $collection من الخادم") {
                val n = db.collection(collection).count().get(AggregateSource.SERVER).await().count.toInt()
                counts[collection] = n
                "العدد: $n"
            }
            if ((counts[collection] ?: 0) > 0) {
                steps += step("قراءة مستند من $collection وتحويله") {
                    val snap = db.collection(collection).limit(1).get(Source.SERVER).await()
                    val doc = snap.documents.firstOrNull() ?: return@step "المجموعة فارغة"
                    val name: String? = when (collection) {
                        "herbs" -> doc.toObject(Herb::class.java)?.name
                        "categories" -> doc.toObject(Category::class.java)?.name
                        else -> doc.toObject(Blend::class.java)?.name
                    }
                    if (name.isNullOrBlank()) {
                        throw IllegalStateException("المستند ${doc.id} بلا حقل name صالح، تحقق من أسماء الحقول")
                    }
                    "المستند ${doc.id} · الاسم: $name"
                }
            }
        }

        val failed = steps.filter { !it.ok }
        val ok = failed.isEmpty()
        val summary = if (ok) {
            "فايربيس يعمل: أعشاب ${counts["herbs"] ?: 0} · تصنيفات ${counts["categories"] ?: 0} · خلطات ${counts["blends"] ?: 0}"
        } else {
            "فشل فحص فايربيس: " + failed.first().title + " — " + failed.first().detail.lineSequence().first()
        }
        steps.asReversed().forEach { FetchLog.add(app, FetchLog.Source.FIREBASE, it.ok, it.title, it.detail) }
        FetchLog.add(app, FetchLog.Source.FIREBASE, ok, "ملخص فحص فايربيس", summary)
        return CheckResult(ok, summary, counts["herbs"] ?: -1, counts["categories"] ?: -1, counts["blends"] ?: -1)
    }

    suspend fun checkBoth(context: Context): CheckResult {
        val app = context.applicationContext
        val github = checkGithub(app)
        val firebase = checkFirebase(app)
        if (!github.ok || !firebase.ok) {
            val summary = "تعذّرت المقارنة. جيتهاب: ${if (github.ok) "يعمل" else "فشل"} · فايربيس: ${if (firebase.ok) "يعمل" else "فشل"}"
            FetchLog.add(app, FetchLog.Source.COMPARE, false, "المقارنة", summary + "\n" + github.summary + "\n" + firebase.summary)
            return CheckResult(false, summary)
        }
        val diffs = ArrayList<String>()
        if (github.herbs != firebase.herbs) diffs += "الأعشاب: جيتهاب ${github.herbs} / فايربيس ${firebase.herbs}"
        if (github.categories != firebase.categories) diffs += "التصنيفات: جيتهاب ${github.categories} / فايربيس ${firebase.categories}"
        if (github.blends != firebase.blends) diffs += "الخلطات: جيتهاب ${github.blends} / فايربيس ${firebase.blends}"
        val same = diffs.isEmpty()
        val summary = if (same) {
            "الملف في جيتهاب مطابق لفايربيس من حيث الأعداد"
        } else {
            "الملف في جيتهاب يختلف عن فايربيس، حدّث النسخة الاحتياطية"
        }
        FetchLog.add(app, FetchLog.Source.COMPARE, same, "المقارنة", if (same) summary else summary + "\n" + diffs.joinToString("\n"))
        return CheckResult(same, summary, firebase.herbs, firebase.categories, firebase.blends)
    }

    private suspend fun step(title: String, block: suspend () -> String): Step {
        val started = SystemClock.elapsedRealtime()
        return try {
            val text = withTimeout(FIREBASE_STEP_TIMEOUT_MS) { block() }
            Step(true, title, text + "\n" + (SystemClock.elapsedRealtime() - started) + "ms")
        } catch (e: TimeoutCancellationException) {
            Step(false, title, describeThrowable(e) + "\n" + (SystemClock.elapsedRealtime() - started) + "ms")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            Step(false, title, describeThrowable(e) + "\n" + (SystemClock.elapsedRealtime() - started) + "ms")
        }
    }

    private fun failure(label: String, url: String, headline: String, reason: String, ms: Long): ProbeOutcome =
        ProbeOutcome(false, "$label — فشل", "$url\n$headline\n$reason\n${ms}ms", reason)

    private fun probe(url: String): ProbeOutcome {
        val label = sourceLabel(url)
        val started = SystemClock.elapsedRealtime()
        val connection = try {
            (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 10_000
                readTimeout = 25_000
                instanceFollowRedirects = true
                setRequestProperty("Accept", "application/json")
                setRequestProperty("Cache-Control", "no-cache")
            }
        } catch (e: Exception) {
            return failure(label, url, "رابط غير صالح", describeThrowable(e), SystemClock.elapsedRealtime() - started)
        }
        try {
            val code = connection.responseCode
            if (code != 200) {
                val snippet = try {
                    connection.errorStream?.bufferedReader(Charsets.UTF_8)?.use { it.readText().take(160) }
                } catch (_: Exception) {
                    null
                }
                val reason = httpReason(code) + (if (!snippet.isNullOrBlank()) "\nرد الخادم: $snippet" else "")
                return failure(label, url, "HTTP $code", reason, SystemClock.elapsedRealtime() - started)
            }
            val length = connection.contentLengthLong
            if (length > CatalogCdn.MAX_BYTES) {
                val reason = "حجم الملف ${length / (1024 * 1024)} MB يتجاوز الحد المسموح ${CatalogCdn.MAX_BYTES / (1024 * 1024)} MB"
                return failure(label, url, "HTTP 200", reason, SystemClock.elapsedRealtime() - started)
            }
            val body = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            return inspect(
                label,
                url,
                body,
                SystemClock.elapsedRealtime() - started,
                connection.getHeaderField("ETag"),
                connection.getHeaderField("Last-Modified")
            )
        } catch (e: Exception) {
            return failure(label, url, "فشل الاتصال", describeThrowable(e), SystemClock.elapsedRealtime() - started)
        } finally {
            connection.disconnect()
        }
    }

    private fun inspect(label: String, url: String, body: String, ms: Long, etag: String?, lastModified: String?): ProbeOutcome {
        val text = body.trim()
        if (text.isEmpty()) {
            return failure(label, url, "HTTP 200", "الملف فارغ، تأكد أن المحتوى مرفوع على جيتهاب", ms)
        }
        if (text.startsWith("<")) {
            return failure(label, url, "HTTP 200", "الرد صفحة HTML وليس JSON، بداية الرد: ${text.take(80)}", ms)
        }
        if (text.startsWith("version https://git-lfs")) {
            return failure(label, url, "HTTP 200", "الملف مخزَّن عبر Git LFS ولا يُقدَّم كنص", ms)
        }
        val root = try {
            JSONObject(text)
        } catch (e: JSONException) {
            return failure(label, url, "HTTP 200", "الملف ليس JSON صالحاً: ${e.message}", ms)
        }

        val notes = ArrayList<String>()
        fun rawCount(key: String): Int {
            val value = root.opt(key)
            return when {
                value == null -> {
                    notes += "المفتاح \"$key\" غير موجود"
                    0
                }
                value is JSONArray -> value.length()
                else -> {
                    notes += "\"$key\" ليس مصفوفة"
                    0
                }
            }
        }
        val rawHerbs = rawCount("herbs")
        rawCount("categories")
        rawCount("blends")

        val data = try {
            CatalogCdn.parse(text)
        } catch (e: Exception) {
            val reason = if (rawHerbs == 0) {
                "مصفوفة herbs فارغة أو غير موجودة" + (if (notes.isNotEmpty()) " (" + notes.joinToString("، ") + ")" else "")
            } else {
                "قارئ التطبيق رفض الملف: ${e.message}"
            }
            return failure(label, url, "HTTP 200", reason, ms)
        }

        val skipped = rawHerbs - data.herbs.size
        if (skipped > 0) notes += "تم تجاهل $skipped عشبة بلا id أو بلا اسم"
        val categoryIds = data.categories.map { it.id }.toSet()
        val orphans = data.herbs.count { it.categoryId != null && it.categoryId !in categoryIds }
        if (orphans > 0) notes += "$orphans عشبة تشير إلى تصنيف غير موجود"

        val lines = ArrayList<String>()
        lines += url
        lines += "HTTP 200 · ${body.length / 1024} KB · ${ms}ms"
        lines += "أعشاب: ${data.herbs.size} · تصنيفات: ${data.categories.size} · خلطات: ${data.blends.size}"
        if (!etag.isNullOrBlank()) lines += "ETag: $etag"
        if (!lastModified.isNullOrBlank()) lines += "Last-Modified: $lastModified"
        if (notes.isNotEmpty()) lines += "ملاحظات: " + notes.joinToString("، ")
        return ProbeOutcome(
            true,
            "$label — نجح",
            lines.joinToString("\n"),
            "",
            data.herbs.size,
            data.categories.size,
            data.blends.size
        )
    }
}
