package com.salman.herbalencyclopedia.data.sync

/**
 * Pure Kotlin (no Android / Firebase types) so every decision below is unit-testable on the JVM.
 *
 * Model
 * - The server keeps `meta/catalog` = { version, updated_at }. Every admin write bumps `version`.
 * - Every herb carries `updated_at` (server timestamp). Legacy herbs created before this change have none.
 * - A client that already holds a complete, delta-ready cache only downloads herbs whose `updated_at`
 *   is >= (its stored max - [OVERLAP_MS]); the merge by id is idempotent so the overlap is harmless.
 * - Deletions and creations made by an old app version (no `updated_at`) cannot be seen by a delta query,
 *   so after every delta the remote `count()` is compared with the merged size; a mismatch forces a full resync.
 */
object CatalogSyncPlanner {

    /** Re-reads this much history on every delta so that out-of-order commit visibility never loses a write. */
    const val OVERLAP_MS = 120_000L

    /** Stored in the cache after a full sync of a catalog whose herbs have no `updated_at` at all (legacy data). */
    const val LEGACY_BASELINE_MS = 1L

    /** Even when the version is unchanged, a count check + delta is run at least this often. */
    const val FRESHNESS_WINDOW_MS = 24L * 60 * 60 * 1000

    data class LocalState(
        val hasCompleteCache: Boolean,
        val storedVersion: Long?,
        /** 0 = the cache was written before delta sync existed (or never) and must be rebuilt once. */
        val maxHerbUpdatedAtMs: Long,
        val lastSyncAtMs: Long
    )

    data class RemoteMeta(val version: Long?, val updatedAtMs: Long?)

    enum class FullReason {
        NO_CACHE,
        FORCED,
        LEGACY_CACHE_WITHOUT_STAMPS,
        REMOTE_META_UNAVAILABLE_NO_CACHE,
        COUNT_MISMATCH
    }

    sealed class Plan {
        /** Nothing to download. */
        object NoChange : Plan()

        /** Download herbs with updated_at >= [sinceMs], then verify count. */
        data class Delta(val sinceMs: Long) : Plan()

        data class Full(val reason: FullReason) : Plan()

        /** Remote could not be reached and a usable cache exists: keep showing it, retry later. */
        object Offline : Plan()
    }

    fun plan(
        local: LocalState,
        remote: RemoteMeta?,
        nowMs: Long,
        forceFull: Boolean = false
    ): Plan {
        if (forceFull) return Plan.Full(FullReason.FORCED)
        if (!local.hasCompleteCache) {
            return Plan.Full(if (remote == null) FullReason.REMOTE_META_UNAVAILABLE_NO_CACHE else FullReason.NO_CACHE)
        }
        if (local.maxHerbUpdatedAtMs <= 0L) return Plan.Full(FullReason.LEGACY_CACHE_WITHOUT_STAMPS)
        if (remote == null || remote.version == null) return Plan.Offline

        val versionSame = local.storedVersion != null && local.storedVersion == remote.version
        val fresh = nowMs - local.lastSyncAtMs in 0 until FRESHNESS_WINDOW_MS
        if (versionSame && fresh) return Plan.NoChange
        return Plan.Delta(deltaSince(local.maxHerbUpdatedAtMs))
    }

    fun deltaSince(maxUpdatedAtMs: Long): Long = (maxUpdatedAtMs - OVERLAP_MS).coerceAtLeast(LEGACY_BASELINE_MS)

    /** After a delta merge: true when the merged record count disagrees with the server's count. */
    fun needsFullResync(mergedCount: Int, remoteCount: Int?): Boolean = remoteCount != null && remoteCount != mergedCount

    /** Stamp to persist after a successful full sync (see [LEGACY_BASELINE_MS]). */
    fun baselineAfterFull(maxSeenUpdatedAtMs: Long): Long =
        if (maxSeenUpdatedAtMs > 0L) maxSeenUpdatedAtMs else LEGACY_BASELINE_MS

    /** Stamp to persist after a delta: never moves backwards. */
    fun maxAfterDelta(previousMax: Long, fetchedStamps: Collection<Long>): Long =
        maxOf(previousMax, fetchedStamps.maxOrNull() ?: 0L)
}

/** Idempotent, order-stable merge of a delta into a full list. */
object CatalogMerger {

    /**
     * Keeps the order of [local]; replaces records that were re-downloaded; appends new ones in the order of
     * [changed] (sorted by id for determinism when the source order is not guaranteed). Duplicates inside
     * [changed] resolve to the last occurrence.
     */
    fun <T> merge(local: List<T>, changed: List<T>, idOf: (T) -> String): List<T> {
        if (changed.isEmpty()) return local
        val latest = LinkedHashMap<String, T>()
        for (item in changed) latest[idOf(item)] = item
        val seen = HashSet<String>()
        val out = ArrayList<T>(local.size + latest.size)
        for (item in local) {
            val id = idOf(item)
            val replacement = latest[id]
            if (seen.add(id)) out += replacement ?: item
        }
        val added = latest.filterKeys { it !in seen }.toSortedMap()
        out.addAll(added.values)
        return out
    }
}

/**
 * Runs [block] one at a time. A call made while a run is active does not start a second run; it asks for exactly
 * one more run after the current one finishes (coalescing any number of requests into one follow-up).
 */
class SingleFlightRunner(private val block: suspend () -> Unit) {
    private val lock = Any()
    private var running = false
    private var again = false

    /** @return true when this call executed [block] (at least once); false when it only queued a follow-up. */
    suspend fun run(): Boolean {
        synchronized(lock) {
            if (running) {
                again = true
                return false
            }
            running = true
        }
        try {
            while (true) {
                block()
                // Decide atomically so a request arriving right now is either seen here or starts its own run.
                val repeat = synchronized(lock) {
                    if (again) {
                        again = false
                        true
                    } else {
                        running = false
                        false
                    }
                }
                if (!repeat) break
            }
        } catch (t: Throwable) {
            synchronized(lock) { running = false; again = false }
            throw t
        }
        return true
    }
}
