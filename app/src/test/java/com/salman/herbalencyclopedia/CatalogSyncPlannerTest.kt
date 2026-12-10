package com.salman.herbalencyclopedia

import com.salman.herbalencyclopedia.data.sync.CatalogMerger
import com.salman.herbalencyclopedia.data.sync.CatalogSyncPlanner
import com.salman.herbalencyclopedia.data.sync.CatalogSyncPlanner.FullReason
import com.salman.herbalencyclopedia.data.sync.CatalogSyncPlanner.LocalState
import com.salman.herbalencyclopedia.data.sync.CatalogSyncPlanner.Plan
import com.salman.herbalencyclopedia.data.sync.CatalogSyncPlanner.RemoteMeta
import com.salman.herbalencyclopedia.data.sync.SingleFlightRunner
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

class CatalogSyncPlannerTest {

    private val now = 10_000_000_000L
    private val hour = 3_600_000L

    private fun local(
        complete: Boolean = true,
        version: Long? = 5L,
        max: Long = 9_000_000_000L,
        lastSync: Long = now - hour
    ) = LocalState(complete, version, max, lastSync)

    @Test fun noCache_isFullSync() {
        val p = CatalogSyncPlanner.plan(local(complete = false), RemoteMeta(5, null), now)
        assertEquals(Plan.Full(FullReason.NO_CACHE), p)
    }

    @Test fun noCache_andRemoteUnreachable_isFullWithDistinctReason() {
        val p = CatalogSyncPlanner.plan(local(complete = false), null, now)
        assertEquals(Plan.Full(FullReason.REMOTE_META_UNAVAILABLE_NO_CACHE), p)
    }

    @Test fun forced_alwaysFull() {
        val p = CatalogSyncPlanner.plan(local(), RemoteMeta(5, null), now, forceFull = true)
        assertEquals(Plan.Full(FullReason.FORCED), p)
    }

    @Test fun legacyCacheWithoutStamp_needsOneFullSync() {
        val p = CatalogSyncPlanner.plan(local(max = 0L), RemoteMeta(5, null), now)
        assertEquals(Plan.Full(FullReason.LEGACY_CACHE_WITHOUT_STAMPS), p)
    }

    @Test fun sameVersionAndFresh_isNoChange() {
        assertEquals(Plan.NoChange, CatalogSyncPlanner.plan(local(), RemoteMeta(5, null), now))
    }

    @Test fun sameVersionButStale_runsDeltaToCatchSilentChanges() {
        val p = CatalogSyncPlanner.plan(local(lastSync = now - 2 * CatalogSyncPlanner.FRESHNESS_WINDOW_MS), RemoteMeta(5, null), now)
        assertTrue(p is Plan.Delta)
    }

    @Test fun newerVersion_isDeltaWithOverlap() {
        val max = 9_000_000_000L
        val p = CatalogSyncPlanner.plan(local(max = max), RemoteMeta(6, null), now) as Plan.Delta
        assertEquals(max - CatalogSyncPlanner.OVERLAP_MS, p.sinceMs)
    }

    @Test fun missingStoredVersion_isDelta() {
        assertTrue(CatalogSyncPlanner.plan(local(version = null), RemoteMeta(6, null), now) is Plan.Delta)
    }

    @Test fun offline_withCache_keepsCache() {
        assertEquals(Plan.Offline, CatalogSyncPlanner.plan(local(), null, now))
        assertEquals(Plan.Offline, CatalogSyncPlanner.plan(local(), RemoteMeta(null, null), now))
    }

    @Test fun clockInTheFuture_isNotTreatedAsFresh() {
        val p = CatalogSyncPlanner.plan(local(lastSync = now + hour), RemoteMeta(5, null), now)
        assertTrue(p is Plan.Delta)
    }

    @Test fun deltaSince_neverBelowBaseline() {
        assertEquals(CatalogSyncPlanner.LEGACY_BASELINE_MS, CatalogSyncPlanner.deltaSince(1L))
        assertEquals(CatalogSyncPlanner.LEGACY_BASELINE_MS, CatalogSyncPlanner.deltaSince(CatalogSyncPlanner.OVERLAP_MS))
    }

    @Test fun countMismatch_forcesFull_matchAccepts_unknownDoesNot() {
        assertTrue(CatalogSyncPlanner.needsFullResync(10, 11))
        assertTrue(CatalogSyncPlanner.needsFullResync(10, 9))
        assertFalse(CatalogSyncPlanner.needsFullResync(10, 10))
        assertFalse(CatalogSyncPlanner.needsFullResync(10, null))
    }

    @Test fun baselineAfterFull_usesMaxOrLegacySentinel() {
        assertEquals(777L, CatalogSyncPlanner.baselineAfterFull(777L))
        assertEquals(CatalogSyncPlanner.LEGACY_BASELINE_MS, CatalogSyncPlanner.baselineAfterFull(0L))
    }

    @Test fun maxAfterDelta_neverMovesBackwards() {
        assertEquals(50L, CatalogSyncPlanner.maxAfterDelta(50L, listOf(10L, 20L)))
        assertEquals(90L, CatalogSyncPlanner.maxAfterDelta(50L, listOf(10L, 90L)))
        assertEquals(50L, CatalogSyncPlanner.maxAfterDelta(50L, emptyList()))
    }

    // ---- merger ----

    private data class R(val id: String, val v: Int)

    @Test fun merge_replacesInPlace_appendsNewSortedById() {
        val local = listOf(R("b", 1), R("a", 1), R("c", 1))
        val changed = listOf(R("z", 9), R("a", 2), R("m", 9))
        val out = CatalogMerger.merge(local, changed) { it.id }
        assertEquals(listOf(R("b", 1), R("a", 2), R("c", 1), R("m", 9), R("z", 9)), out)
    }

    @Test fun merge_isIdempotent() {
        val local = listOf(R("a", 1), R("b", 1))
        val changed = listOf(R("b", 2), R("c", 3))
        val once = CatalogMerger.merge(local, changed) { it.id }
        val twice = CatalogMerger.merge(once, changed) { it.id }
        assertEquals(once, twice)
    }

    @Test fun merge_duplicatesInChanged_lastWins() {
        val out = CatalogMerger.merge(listOf(R("a", 1)), listOf(R("a", 2), R("a", 3))) { it.id }
        assertEquals(listOf(R("a", 3)), out)
    }

    @Test fun merge_emptyChanged_returnsSameList() {
        val local = listOf(R("a", 1))
        assertTrue(local === CatalogMerger.merge(local, emptyList()) { it.id })
    }

    @Test fun merge_dropsDuplicateIdsAlreadyInLocal() {
        val out = CatalogMerger.merge(listOf(R("a", 1), R("a", 5)), listOf(R("b", 1))) { it.id }
        assertEquals(listOf(R("a", 1), R("b", 1)), out)
    }

    @Test fun deletionDetection_scenario() {
        // Server deleted "b"; delta returns nothing, merged size (3) != remote count (2) => full resync.
        val local = listOf(R("a", 1), R("b", 1), R("c", 1))
        val merged = CatalogMerger.merge(local, emptyList()) { it.id }
        assertTrue(CatalogSyncPlanner.needsFullResync(merged.size, 2))
    }

    // ---- single flight ----

    @Test fun singleFlight_neverRunsConcurrently_andCoalescesQueuedRequests() = runBlocking {
        val running = AtomicInteger(0)
        val maxParallel = AtomicInteger(0)
        val runs = AtomicInteger(0)
        val firstStarted = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val runner = SingleFlightRunner {
            val n = running.incrementAndGet()
            maxParallel.updateAndGet { maxOf(it, n) }
            val index = runs.incrementAndGet()
            if (index == 1) {
                firstStarted.complete(Unit)
                release.await()
            }
            running.decrementAndGet()
        }
        val first = async(kotlinx.coroutines.Dispatchers.Default) { runner.run() }
        firstStarted.await()
        // Five more requests while the first run is active: all return immediately, none starts a second run.
        val queued = (1..5).map { async(kotlinx.coroutines.Dispatchers.Default) { runner.run() } }.map { it.await() }
        assertTrue(queued.all { !it })
        release.complete(Unit)
        assertTrue(first.await())
        assertEquals(1, maxParallel.get())
        assertEquals("one run plus exactly one coalesced follow-up", 2, runs.get())
    }

    @Test fun singleFlight_afterFailure_nextRunWorks() = runBlocking {
        var fail = true
        val runs = AtomicInteger(0)
        val runner = SingleFlightRunner {
            runs.incrementAndGet()
            if (fail) throw IllegalStateException("boom")
        }
        try { runner.run(); org.junit.Assert.fail("expected exception") } catch (_: IllegalStateException) { }
        fail = false
        assertTrue(runner.run())
        assertEquals(2, runs.get())
    }
}
