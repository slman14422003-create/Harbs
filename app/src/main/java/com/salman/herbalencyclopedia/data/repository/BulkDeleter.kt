package com.salman.herbalencyclopedia.data.repository

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

/** Outcome of a bulk delete. [complete] is true only when the collection was fully drained. */
class BulkDeleteResult(val deleted: Int, val error: Throwable?) {
    val complete: Boolean get() = error == null
}

/** Thrown by repository APIs when a bulk delete stopped midway: [deleted] documents are already gone. */
class PartialDeleteException(val deleted: Int, cause: Throwable) :
    Exception("Deleted $deleted document(s) before failing: ${cause.message}", cause)

/**
 * Pages through a collection and deletes it in batches of at most [MAX_BATCH] (the Firestore batch-write limit),
 * holding only one page in memory. Success is reported only once a fetch returns an empty page. A failing batch is
 * retried for transient errors; any other failure stops the run and reports how many documents were already deleted.
 * Backend-agnostic so it can be unit-tested without Firestore (see FirestoreBulkDelete for the real adapter).
 */
object BulkDeleter {
    const val MAX_BATCH = 500

    suspend fun <R> run(
        pageSize: Int = MAX_BATCH,
        maxRetries: Int = 3,
        backoffMs: Long = 500,
        isTransient: (Throwable) -> Boolean = { false },
        pause: suspend (Long) -> Unit = { delay(it) },
        fetchPage: suspend (limit: Int) -> List<R>,
        idOf: (R) -> String,
        deleteBatch: suspend (List<R>) -> Unit
    ): BulkDeleteResult {
        val size = pageSize.coerceIn(1, MAX_BATCH)
        var deleted = 0
        var previousFirstId: String? = null
        try {
            while (true) {
                val page = withRetry(maxRetries, backoffMs, isTransient, pause) { fetchPage(size) }
                if (page.isEmpty()) return BulkDeleteResult(deleted, null)
                if (page.size > size) throw IllegalStateException("fetchPage returned ${page.size} > $size documents")
                val firstId = idOf(page.first())
                if (firstId == previousFirstId) {
                    throw IllegalStateException("document $firstId still exists after being deleted; stopping to avoid an endless loop")
                }
                withRetry(maxRetries, backoffMs, isTransient, pause) { deleteBatch(page) }
                deleted += page.size
                previousFirstId = firstId
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            return BulkDeleteResult(deleted, e)
        }
    }

    private suspend fun <T> withRetry(
        maxRetries: Int,
        backoffMs: Long,
        isTransient: (Throwable) -> Boolean,
        pause: suspend (Long) -> Unit,
        block: suspend () -> T
    ): T {
        var attempt = 0
        while (true) {
            try {
                return block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                if (attempt >= maxRetries || !isTransient(e)) throw e
                pause(backoffMs shl attempt)
                attempt++
            }
        }
    }
}
