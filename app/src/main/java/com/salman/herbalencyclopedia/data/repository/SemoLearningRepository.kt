package com.salman.herbalencyclopedia.data.repository

import android.util.Log
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.Source
import com.salman.herbalencyclopedia.data.ai.HerbAssistant
import com.salman.herbalencyclopedia.data.ai.SharedLearned
import com.salman.herbalencyclopedia.data.ai.TrainedExample
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

/** Raw semo_learned record as stored in Firestore, for the moderation screens. */
data class RemoteLearned(
    val id: String,
    val pattern: String,
    val response: String,
    val upvotes: Long,
    val downvotes: Long,
    val voters: Int,
    val status: String = ""
)

/**
 * Cloud-shared learned answers with mandatory moderation.
 *
 * - Users can only create documents with status "pending"; other users never receive them.
 * - Only documents with status "approved" (set by the administrator, audited in semo_audit) are read.
 * - Votes are one per uid and are enforced by firestore.rules.
 * - Questions that touch pregnancy, breastfeeding, children, medication, chronic disease, surgery
 *   or emergencies are never contributed and never accepted from the cloud
 *   (see [HerbAssistant.isLearnedAnswerAllowed]).
 */
class SemoLearningRepository(
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance()
) {
    private val collection get() = db.collection(COLLECTION)

    private companion object {
        const val TAG = "SemoLearning"
        const val COLLECTION = "semo_learned"
        const val AUDIT = "semo_audit"
        const val REMOTE_LIMIT = 300L
        const val STATUS_PENDING = "pending"
        const val STATUS_APPROVED = "approved"
        const val STATUS_REJECTED = "rejected"
    }

    /**
     * Live stream of approved shared answers. Never completes silently: errors are propagated so the
     * collector can log them, and [retryWithBackoff] performs a bounded retry first.
     */
    fun observeSharedLearnedExamples(): Flow<SharedLearned> = callbackFlow {
        val registration = collection
            .whereEqualTo("status", STATUS_APPROVED)
            .limit(REMOTE_LIMIT)
            .addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
                if (error != null) {
                    close(error)
                    return@addSnapshotListener
                }
                if (snapshot == null) return@addSnapshotListener
                if (snapshot.metadata.isFromCache && snapshot.isEmpty) {
                    trySend(SharedLearned.Unavailable)
                    return@addSnapshotListener
                }
                val examples = snapshot.documents.mapNotNull { doc ->
                    if (doc.getString("status") != STATUS_APPROVED) return@mapNotNull null
                    val pattern = doc.getString("pattern") ?: return@mapNotNull null
                    val response = doc.getString("response") ?: return@mapNotNull null
                    val upvotes = doc.getLong("upvotes") ?: 0L
                    val downvotes = doc.getLong("downvotes") ?: 0L
                    if (downvotes >= upvotes) return@mapNotNull null
                    if (!HerbAssistant.isLearnedAnswerAllowed(pattern)) return@mapNotNull null
                    upvotes to TrainedExample(pattern, response)
                }.sortedByDescending { it.first }.map { it.second }
                trySend(SharedLearned.Available(examples))
            }
        awaitClose { registration.remove() }
    }.retryWithBackoff(TAG)

    /** Submits (or upvotes) a pending learned answer. Returns true only if a write was committed. */
    suspend fun contribute(question: String, response: String): Boolean {
        val q = question.trim()
        val r = response.trim()
        if (q.length < 3 || r.length < 3 || q.length > 500 || r.length > 5000) return false
        if (!HerbAssistant.isLearnedAnswerAllowed(q)) return false
        val uid = FirebaseAuth.getInstance().currentUser?.uid ?: return false
        val doc = collection.document(HerbAssistant.learningKey(q))
        return try {
            db.runTransaction { tx ->
                val snapshot = tx.get(doc)
                if (!snapshot.exists()) {
                    tx.set(
                        doc,
                        hashMapOf(
                            "pattern" to q,
                            "response" to r,
                            "status" to STATUS_PENDING,
                            "submitted_by" to uid,
                            "upvotes" to 1L,
                            "downvotes" to 0L,
                            "voters" to listOf(uid),
                            "down_voters" to emptyList<String>(),
                            "created_at" to FieldValue.serverTimestamp(),
                            "updated_at" to FieldValue.serverTimestamp()
                        )
                    )
                    true
                } else {
                    val voters = (snapshot.get("voters") as? List<*>)?.filterIsInstance<String>().orEmpty()
                    val downVoters = (snapshot.get("down_voters") as? List<*>)?.filterIsInstance<String>().orEmpty()
                    val status = snapshot.getString("status")
                    if (status == STATUS_REJECTED || uid in voters || uid in downVoters) {
                        false
                    } else {
                        tx.update(
                            doc,
                            mapOf(
                                "upvotes" to FieldValue.increment(1),
                                "voters" to FieldValue.arrayUnion(uid),
                                "updated_at" to FieldValue.serverTimestamp()
                            )
                        )
                        true
                    }
                }
            }.await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "contribute failed", e)
            false
        }
    }

    /** One downvote per uid on an existing shared answer. Returns true only if a write was committed. */
    suspend fun demote(question: String): Boolean {
        val q = question.trim()
        if (q.isEmpty()) return false
        val uid = FirebaseAuth.getInstance().currentUser?.uid ?: return false
        val doc = collection.document(HerbAssistant.learningKey(q))
        return try {
            db.runTransaction { tx ->
                val snapshot = tx.get(doc)
                if (!snapshot.exists()) return@runTransaction false
                val voters = (snapshot.get("voters") as? List<*>)?.filterIsInstance<String>().orEmpty()
                val downVoters = (snapshot.get("down_voters") as? List<*>)?.filterIsInstance<String>().orEmpty()
                if (uid in downVoters || uid in voters) return@runTransaction false
                tx.update(
                    doc,
                    mapOf(
                        "downvotes" to FieldValue.increment(1),
                        "down_voters" to FieldValue.arrayUnion(uid),
                        "updated_at" to FieldValue.serverTimestamp()
                    )
                )
                true
            }.await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "demote failed", e)
            false
        }
    }

    // Administrator operations (firestore.rules reject them for everyone else).

    suspend fun listAll(): List<RemoteLearned> = try {
        collection.limit(1000).get(Source.SERVER).await().documents.mapNotNull { doc ->
            val pattern = doc.getString("pattern") ?: return@mapNotNull null
            RemoteLearned(
                id = doc.id,
                pattern = pattern,
                response = doc.getString("response").orEmpty(),
                upvotes = doc.getLong("upvotes") ?: 0L,
                downvotes = doc.getLong("downvotes") ?: 0L,
                voters = (doc.get("voters") as? List<*>)?.size ?: 0,
                status = doc.getString("status") ?: "legacy"
            )
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w(TAG, "listAll failed", e)
        emptyList()
    }

    /** Approves or rejects a submission and writes an audit entry in the same atomic batch. */
    suspend fun moderate(docId: String, approve: Boolean, reason: String? = null): Boolean {
        val admin = FirebaseAuth.getInstance().currentUser?.uid ?: return false
        return try {
            val ref = collection.document(docId)
            val update = hashMapOf<String, Any>(
                "status" to if (approve) STATUS_APPROVED else STATUS_REJECTED,
                "reviewed_by" to admin,
                "reviewed_at" to FieldValue.serverTimestamp(),
                "updated_at" to FieldValue.serverTimestamp()
            )
            if (!approve && !reason.isNullOrBlank()) update["rejection_reason"] = reason.trim().take(500)
            val batch = db.batch()
            batch.update(ref, update)
            batch.set(db.collection(AUDIT).document(), auditEntry(if (approve) "approve" else "reject", docId, admin, reason))
            batch.commit().await()
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "moderate failed", e)
            false
        }
    }

    suspend fun deleteForever(docId: String): Boolean {
        val admin = FirebaseAuth.getInstance().currentUser?.uid ?: return false
        return try {
            val batch = db.batch()
            batch.delete(collection.document(docId))
            batch.set(db.collection(AUDIT).document(), auditEntry("delete", docId, admin, null))
            batch.commit().await()
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "deleteForever failed", e)
            false
        }
    }

    /** Deletes every document page by page (<= 500 per batch); returns the deleted count, or -1 if it stopped early. */
    suspend fun deleteAll(): Int {
        val r = FirestoreBulkDelete.deleteCollection(db, collection)
        if (r.error == null) return r.deleted
        Log.w(TAG, "deleteAll stopped after ${r.deleted} deleted documents", r.error)
        return -1
    }

    private fun auditEntry(action: String, targetId: String, actor: String, note: String?): HashMap<String, Any> {
        val entry = hashMapOf<String, Any>(
            "action" to action,
            "collection" to COLLECTION,
            "target_id" to targetId,
            "actor" to actor,
            "at" to FieldValue.serverTimestamp()
        )
        if (!note.isNullOrBlank()) entry["note"] = note.trim().take(500)
        return entry
    }
}
