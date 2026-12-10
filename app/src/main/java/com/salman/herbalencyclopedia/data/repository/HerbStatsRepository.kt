package com.salman.herbalencyclopedia.data.repository

import android.util.Log
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.tasks.await
import java.util.Collections

/**
 * Aggregate "search hit" counters (herb_stats/{herbId}.search_hits): how many times a herb was opened from search
 * results. Anonymous, one number per herb, no user data. A hit is counted at most once per herb per app process.
 */
class HerbStatsRepository(private val db: FirebaseFirestore = FirebaseFirestore.getInstance()) {

    private val countedThisSession: MutableSet<String> = Collections.synchronizedSet(HashSet())

    /** Top herbs by hits (herbId -> hits). Throws on failure so the caller can log it; empty map = no data yet. */
    suspend fun fetchTop(limit: Long = 30): Map<String, Long> {
        val snapshot = db.collection("herb_stats").orderBy("search_hits", Query.Direction.DESCENDING).limit(limit).get().await()
        val out = LinkedHashMap<String, Long>()
        for (doc in snapshot.documents) {
            val hits = doc.getLong("search_hits") ?: continue
            if (hits > 0) out[doc.id] = hits
        }
        return out
    }

    suspend fun recordSearchHit(herbId: String) {
        if (herbId.isBlank() || !countedThisSession.add(herbId)) return
        try {
            db.collection("herb_stats").document(herbId).set(
                hashMapOf<String, Any>("search_hits" to FieldValue.increment(1), "updated_at" to FieldValue.serverTimestamp()),
                SetOptions.merge()
            ).await()
        } catch (e: Exception) {
            countedThisSession.remove(herbId)
            Log.w("HerbStatsRepository", "could not record search hit for $herbId", e)
        }
    }
}
