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
}
