package com.salman.herbalencyclopedia

import com.salman.herbalencyclopedia.data.repository.BulkDeleter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BulkDeleterTest {

    private class FakeStore(n: Int) {
        val docs = ArrayList<String>((0 until n).map { "d%05d".format(it) })
        val fetchLimits = ArrayList<Int>()
        val batchSizes = ArrayList<Int>()
        var failBatchNumber = -1
        var failTimes = 0
        var transient = false
        var neverActuallyDelete = false
        var batchCalls = 0

        suspend fun fetch(limit: Int): List<String> { fetchLimits += limit; return docs.take(limit) }
        suspend fun delete(batch: List<String>) {
            batchCalls++
            if (failBatchNumber > 0 && batchCalls >= failBatchNumber && failTimes > 0) { failTimes--; throw IllegalStateException(if (transient) "transient" else "permanent") }
            batchSizes += batch.size
            if (!neverActuallyDelete) docs.removeAll(batch.toSet())
        }
    }

    private fun run(store: FakeStore, pageSize: Int = 500, retries: Int = 3, pauses: MutableList<Long> = ArrayList()) = runBlocking {
        BulkDeleter.run(
            pageSize = pageSize, maxRetries = retries, backoffMs = 10,
            isTransient = { it.message == "transient" }, pause = { pauses += it },
            fetchPage = store::fetch, idOf = { it }, deleteBatch = store::delete
        )
    }

    @Test fun deletesEverythingInBatchesOfAtMost500WithoutLoadingAll() {
        val s = FakeStore(1234)
        val r = run(s)
        assertTrue(r.complete); assertEquals(1234, r.deleted); assertTrue(s.docs.isEmpty())
        assertEquals(listOf(500, 500, 234), s.batchSizes)
        assertTrue("page limit must stay <= 500: ${s.fetchLimits}", s.fetchLimits.all { it <= 500 })
    }

    @Test fun pageSizeAbove500IsClamped() {
        val s = FakeStore(1200)
        run(s, pageSize = 10_000)
        assertTrue(s.batchSizes.all { it <= 500 })
        assertTrue(s.fetchLimits.all { it == 500 })
    }

    @Test fun exactMultipleOfBatchSizeAndEmptyCollection() {
        val s = FakeStore(1000)
        assertEquals(1000, run(s).deleted); assertEquals(listOf(500, 500), s.batchSizes)
        val empty = run(FakeStore(0))
        assertTrue(empty.complete); assertEquals(0, empty.deleted)
    }

    @Test fun permanentFailureReportsPartialProgressAndIsNotSuccess() {
        val s = FakeStore(1300).apply { failBatchNumber = 2; failTimes = 99 }
        val r = run(s)
        assertFalse(r.complete); assertEquals(500, r.deleted)
        assertEquals(800, s.docs.size)
        assertEquals("permanent", r.error?.message)
    }

    @Test fun transientFailureIsRetriedWithBackoffThenSucceeds() {
        val s = FakeStore(900).apply { failBatchNumber = 2; failTimes = 2; transient = true }
        val pauses = ArrayList<Long>()
        val r = run(s, pauses = pauses)
        assertTrue(r.complete); assertEquals(900, r.deleted)
        assertEquals(listOf(10L, 20L), pauses)
    }

    @Test fun transientFailureGivesUpAfterMaxRetries() {
        val s = FakeStore(900).apply { failBatchNumber = 1; failTimes = 99; transient = true }
        val r = run(s, retries = 2)
        assertFalse(r.complete); assertEquals(0, r.deleted)
    }

    @Test fun documentsThatReappearStopTheLoop() {
        val s = FakeStore(10).apply { neverActuallyDelete = true }
        val r = run(s)
        assertFalse(r.complete)
        assertEquals(10, r.deleted)
        assertTrue(r.error is IllegalStateException)
    }

    @Test fun cancellationIsNeverSwallowed() {
        val s = FakeStore(10)
        var thrown: Throwable? = null
        try {
            runBlocking {
                BulkDeleter.run<String>(fetchPage = { throw CancellationException("cancelled") }, idOf = { it }, deleteBatch = { })
            }
        } catch (e: CancellationException) { thrown = e }
        assertTrue(thrown is CancellationException)
        assertNull(null)
        assertEquals(10, s.docs.size)
    }

    @Test fun fetchFailureReportsErrorWithZeroDeleted() {
        val r = runBlocking {
            BulkDeleter.run<String>(fetchPage = { throw java.io.IOException("offline") }, idOf = { it }, deleteBatch = { })
        }
        assertFalse(r.complete); assertEquals(0, r.deleted)
    }
}
