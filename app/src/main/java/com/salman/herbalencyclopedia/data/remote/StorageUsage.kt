package com.salman.herbalencyclopedia.data.remote

import android.content.Context
import com.google.firebase.firestore.AggregateSource
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldPath
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.GeoPoint
import com.google.firebase.firestore.Source
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.File

object StorageUsage {
    const val FREE_QUOTA_BYTES = 1024L * 1024 * 1024

    private const val FULL_READ_LIMIT = 500
    private const val SAMPLE_SIZE = 150
    private const val PAGE_SIZE = 100
    private const val INLINE_IMAGE_PREFIX = "data:image"

    private val collections = listOf(
        "herbs",
        "categories",
        "blends",
        "meta",
        "app_config",
        "feedback",
        "blocked_users",
        "crash_logs",
        "devices",
        "semo_learned",
        "semo_trained",
        "semo_unanswered",
        "semo_web_herbs"
    )

    class CollectionUsage(
        val name: String,
        val docs: Long,
        val bytes: Long,
        val inlineImageBytes: Long,
        val estimated: Boolean,
        val error: String?
    )

    class Report(
        val collections: List<CollectionUsage>,
        val totalBytes: Long,
        val localFirestoreBytes: Long,
        val imageCacheBytes: Long,
        val measuredAt: Long
    )

    suspend fun measure(context: Context, onProgress: (String) -> Unit): Report {
        val db = FirebaseFirestore.getInstance()
        val results = ArrayList<CollectionUsage>()
        for (name in collections) {
            onProgress(name)
            results += measureCollection(db, name)
        }
        val app = context.applicationContext
        val local = withContext(Dispatchers.IO) {
            val dbDir = File(app.dataDir, "databases")
            val firestoreFiles = dbDir.listFiles { f -> f.name.startsWith("firestore") }.orEmpty()
            firestoreFiles.sumOf { it.length() }
        }
        val images = withContext(Dispatchers.IO) { dirSize(File(app.cacheDir, "image_cache")) }
        return Report(
            collections = results,
            totalBytes = results.sumOf { it.bytes },
            localFirestoreBytes = local,
            imageCacheBytes = images,
            measuredAt = System.currentTimeMillis()
        )
    }

    private suspend fun measureCollection(db: FirebaseFirestore, name: String): CollectionUsage {
        return try {
            val count = db.collection(name).count().get(AggregateSource.SERVER).await().count
            if (count == 0L) return CollectionUsage(name, 0, 0, 0, false, null)
            val readAll = count <= FULL_READ_LIMIT
            val limit = if (readAll) Long.MAX_VALUE else SAMPLE_SIZE.toLong()
            var read = 0L
            var bytes = 0L
            var images = 0L
            var last: DocumentSnapshot? = null
            while (read < limit) {
                val pageLimit = minOf(PAGE_SIZE.toLong(), limit - read)
                var query = db.collection(name).orderBy(FieldPath.documentId()).limit(pageLimit)
                val cursor = last
                if (cursor != null) query = query.startAfter(cursor)
                val snapshot = query.get(Source.SERVER).await()
                if (snapshot.isEmpty) break
                val page = withContext(Dispatchers.Default) {
                    var b = 0L
                    var i = 0L
                    for (doc in snapshot.documents) {
                        b += documentSize(name, doc.id, doc.data.orEmpty())
                        doc.data.orEmpty().values.forEach { v ->
                            if (v is String && v.startsWith(INLINE_IMAGE_PREFIX)) i += utf8(v) + 1
                        }
                    }
                    b to i
                }
                bytes += page.first
                images += page.second
                read += snapshot.size()
                last = snapshot.documents.last()
                if (snapshot.size() < pageLimit) break
            }
            if (readAll || read == 0L) {
                CollectionUsage(name, count, bytes, images, false, null)
            } else {
                val factor = count.toDouble() / read
                CollectionUsage(name, count, (bytes * factor).toLong(), (images * factor).toLong(), true, null)
            }
        } catch (e: Exception) {
            CollectionUsage(name, 0, 0, 0, false, FetchDiagnostics.describeThrowable(e).lineSequence().first())
        }
    }

    private fun documentSize(collection: String, id: String, data: Map<String, Any?>): Long {
        val nameSize = utf8(collection) + 1 + utf8(id) + 1 + 16
        return nameSize + mapSize(data) + 32
    }

    private fun mapSize(map: Map<*, *>): Long {
        var total = 0L
        for ((k, v) in map) total += utf8(k.toString()) + 1 + valueSize(v)
        return total
    }

    private fun valueSize(v: Any?): Long = when (v) {
        null -> 1L
        is String -> utf8(v) + 1
        is Boolean -> 1L
        is Number -> 8L
        is com.google.firebase.Timestamp -> 8L
        is GeoPoint -> 16L
        is Map<*, *> -> mapSize(v)
        is List<*> -> v.sumOf { valueSize(it) }
        is com.google.firebase.firestore.DocumentReference -> utf8(v.path) + 16L
        else -> 8L
    }

    private fun utf8(s: String): Long {
        var n = 0L
        for (ch in s) {
            n += when {
                ch.code < 0x80 -> 1
                ch.code < 0x800 -> 2
                Character.isSurrogate(ch) -> 2
                else -> 3
            }
        }
        return n
    }

    private fun dirSize(dir: File): Long {
        if (!dir.exists()) return 0L
        return dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }
}
