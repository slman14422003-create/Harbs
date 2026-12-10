package com.salman.herbalencyclopedia.data.repository

import android.util.Log
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.salman.herbalencyclopedia.data.ai.HerbAssistant
import com.salman.herbalencyclopedia.data.model.UnansweredQuestion
import com.salman.herbalencyclopedia.data.model.WebHerb
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

/**
 * معرفة سيمو المكتسبة من الإنترنت — منفصلة عمداً عن "semo_learned" (أسئلة/أجوبة):
 *  - semo_web_herbs: أعشاب جديدة وأسماء بديلة، تُنشأ من أي جهاز بحالة غير معتمدة،
 *    ويعتمدها/يحذفها المطوّر فقط (انظر firestore.rules).
 *  - semo_unanswered: عدّاد للأسئلة التي لم يعرف سيمو جوابها، للمطوّر فقط.
 * Firestore يحتفظ بنسخة محلية دائمة، فتبقى الأعشاب المتعلَّمة متاحة بلا إنترنت.
 */
class SemoWebHerbRepository(
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance()
) {
    private val herbs get() = db.collection("semo_web_herbs")
    private val unanswered get() = db.collection("semo_unanswered")

    private companion object { const val LIMIT = 500L }

    /**
     * Only administrator-approved entries are ever read (query constraint + rules + a second check
     * below), so pending, rejected or deleted entries can never reach Semo or the UI.
     * Errors are propagated (not swallowed) and retried with bounded exponential backoff.
     */
    fun observeAll(): Flow<List<WebHerb>> = callbackFlow {
        val registration = herbs.whereEqualTo("approved", true).limit(LIMIT).addSnapshotListener { snapshot, error ->
            if (error != null) {
                close(error)
                return@addSnapshotListener
            }
            if (snapshot == null) return@addSnapshotListener
            val list = snapshot.documents.mapNotNull { doc ->
                if (doc.getBoolean("approved") != true) return@mapNotNull null
                val name = doc.getString("name")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                @Suppress("UNCHECKED_CAST")
                val aliases = (doc.get("aliases") as? List<*>)?.filterIsInstance<String>() ?: emptyList()
                WebHerb(
                    id = doc.id,
                    name = name,
                    aliases = aliases,
                    latinName = doc.getString("latin_name") ?: "",
                    benefits = doc.getString("benefits") ?: "",
                    usage = doc.getString("usage") ?: "",
                    warnings = doc.getString("warnings") ?: "",
                    harms = doc.getString("harms") ?: "",
                    notes = doc.getString("notes") ?: "",
                    aliasOf = doc.getString("alias_of") ?: "",
                    approved = true,
                    grounded = doc.getBoolean("grounded") ?: true
                )
            }
            trySend(list)
        }
        awaitClose { registration.remove() }
    }.retryWithBackoff("SemoWebHerbs")

    /** إنشاء فقط: إن وُجد السجل مسبقاً ترفض القواعد التعديل ويبقى الأصلي كما هو. */
    /** Creates a pending (approved = false) submission owned by the signed-in uid. Returns true if committed. */
    suspend fun contribute(w: WebHerb): Boolean {
        if (w.id.isBlank() || w.name.isBlank()) return false
        val uid = FirebaseAuth.getInstance().currentUser?.uid ?: return false
        return try {
            herbs.document(w.id).set(
                hashMapOf(
                    "name" to w.name.take(200),
                    "aliases" to w.aliases.map { it.take(100) }.take(10),
                    "latin_name" to w.latinName.take(200),
                    "benefits" to w.benefits.take(5000),
                    "usage" to w.usage.take(5000),
                    "warnings" to w.warnings.take(5000),
                    "harms" to w.harms.take(5000),
                    "notes" to w.notes.take(3000),
                    "alias_of" to w.aliasOf.take(200),
                    "approved" to false,
                    "grounded" to w.grounded,
                    "submitted_by" to uid,
                    "created_at" to FieldValue.serverTimestamp()
                )
            ).await()
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("SemoWebHerbs", "contribute failed", e)
            false
        }
    }

    /** يزيد عدّاد سؤال لم يُجَب (create أو +1 عبر merge، وكلاهما مسموح بالقواعد). */
    suspend fun logUnanswered(question: String) {
        val q = question.trim().take(500)
        if (q.isEmpty()) return
        try {
            unanswered.document(HerbAssistant.learningKey(q)).set(
                hashMapOf(
                    "question" to q,
                    "count" to FieldValue.increment(1),
                    "updated_at" to FieldValue.serverTimestamp()
                ),
                SetOptions.merge()
            ).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("SemoWebHerbs", "logUnanswered failed", e)
        }
    }

    // ── للمطوّر فقط (القواعد ترفضها لغيره) ──────────────────────────────
    suspend fun approve(id: String): Boolean = try {
        herbs.document(id).update("approved", true).await()
        true
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w("SemoWebHerbs", "approve failed", e)
        false
    }

    /** Administrator view of the moderation queue (pending and approved). Rules reject it for others. */
    fun observePendingForAdmin(): Flow<List<WebHerb>> = callbackFlow {
        val registration = herbs.limit(LIMIT).addSnapshotListener { snapshot, error ->
            if (error != null) {
                close(error)
                return@addSnapshotListener
            }
            if (snapshot == null) return@addSnapshotListener
            trySend(snapshot.documents.mapNotNull { doc ->
                val name = doc.getString("name")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                WebHerb(
                    id = doc.id,
                    name = name,
                    aliases = (doc.get("aliases") as? List<*>)?.filterIsInstance<String>() ?: emptyList(),
                    latinName = doc.getString("latin_name") ?: "",
                    benefits = doc.getString("benefits") ?: "",
                    usage = doc.getString("usage") ?: "",
                    warnings = doc.getString("warnings") ?: "",
                    harms = doc.getString("harms") ?: "",
                    notes = doc.getString("notes") ?: "",
                    aliasOf = doc.getString("alias_of") ?: "",
                    approved = doc.getBoolean("approved") ?: false,
                    grounded = doc.getBoolean("grounded") ?: true
                )
            })
        }
        awaitClose { registration.remove() }
    }.retryWithBackoff("SemoWebHerbsAdmin")

    suspend fun delete(id: String): Boolean = try {
        herbs.document(id).delete().await()
        true
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w("SemoWebHerbs", "delete failed", e)
        false
    }

    fun observeUnanswered(): Flow<List<UnansweredQuestion>> = callbackFlow {
        val registration = unanswered.limit(200).addSnapshotListener { snapshot, error ->
            if (error != null) {
                close(error)
                return@addSnapshotListener
            }
            if (snapshot == null) return@addSnapshotListener
            trySend(
                snapshot.documents.mapNotNull { doc ->
                    val q = doc.getString("question") ?: return@mapNotNull null
                    UnansweredQuestion(doc.id, q, doc.getLong("count") ?: 1L)
                }.sortedByDescending { it.count }
            )
        }
        awaitClose { registration.remove() }
    }.retryWithBackoff("SemoUnanswered")

    suspend fun deleteUnanswered(id: String): Boolean = try {
        unanswered.document(id).delete().await()
        true
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w("SemoWebHerbs", "deleteUnanswered failed", e)
        false
    }

    /** حذف كل الأعشاب/الأسماء المتعلَّمة من الإنترنت؛ يعيد العدد أو -1 عند الفشل. */
    suspend fun deleteAllWebHerbs(): Int = deleteCollection(herbs)

    /** حذف كل الأسئلة غير المجابة؛ يعيد العدد أو -1 عند الفشل. */
    suspend fun deleteAllUnanswered(): Int = deleteCollection(unanswered)

    private suspend fun deleteCollection(ref: com.google.firebase.firestore.CollectionReference): Int {
        val r = FirestoreBulkDelete.deleteCollection(db, ref)
        if (r.error == null) return r.deleted
        Log.w("SemoWebHerbs", "deleteCollection stopped after ${r.deleted} deleted documents", r.error)
        return -1
    }
}
