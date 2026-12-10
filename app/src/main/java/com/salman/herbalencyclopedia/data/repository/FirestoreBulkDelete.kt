package com.salman.herbalencyclopedia.data.repository

import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.FieldPath
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Source
import kotlinx.coroutines.tasks.await

/** Firestore adapter for [BulkDeleter]: server-side pages of <= 500 refs, one write batch per page. */
object FirestoreBulkDelete {

    private fun isTransient(e: Throwable): Boolean {
        val code = (e as? FirebaseFirestoreException)?.code ?: return false
        return code == FirebaseFirestoreException.Code.UNAVAILABLE ||
            code == FirebaseFirestoreException.Code.DEADLINE_EXCEEDED ||
            code == FirebaseFirestoreException.Code.ABORTED
    }

    suspend fun deleteCollection(db: FirebaseFirestore, collection: CollectionReference): BulkDeleteResult =
        BulkDeleter.run(
            isTransient = ::isTransient,
            fetchPage = { limit ->
                collection.orderBy(FieldPath.documentId()).limit(limit.toLong())
                    .get(Source.SERVER).await().documents.map { it.reference }
            },
            idOf = { (it as DocumentReference).path },
            deleteBatch = { refs ->
                val batch = db.batch()
                refs.forEach { batch.delete(it) }
                batch.commit().await()
            }
        )

    /** Throws [PartialDeleteException] unless the whole collection was deleted; returns the deleted count. */
    suspend fun deleteCollectionOrThrow(db: FirebaseFirestore, collection: CollectionReference): Int {
        val r = deleteCollection(db, collection)
        r.error?.let { throw PartialDeleteException(r.deleted, it) }
        return r.deleted
    }
}
