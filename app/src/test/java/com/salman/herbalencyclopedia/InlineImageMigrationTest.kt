package com.salman.herbalencyclopedia

import com.salman.herbalencyclopedia.data.image.ImageStorageUploader
import com.salman.herbalencyclopedia.data.image.InlineImageMigrationBackend
import com.salman.herbalencyclopedia.data.image.InlineImageMigrationRunner
import com.salman.herbalencyclopedia.data.image.InlineImageTarget
import com.salman.herbalencyclopedia.data.image.MigrationStage
import com.salman.herbalencyclopedia.data.image.RecordResult
import com.salman.herbalencyclopedia.data.image.RecordWriteException
import com.salman.herbalencyclopedia.data.image.ReplaceOutcome
import com.salman.herbalencyclopedia.data.image.VerifiedUpload
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** In-memory "Firestore + Storage" so the whole state machine runs without Android or Firebase. */
private class FakeWorld(private val uploader: ImageStorageUploader, val storage: FakeStorage) : InlineImageMigrationBackend {
    val docs = HashMap<String, String?>()     // "collection/id" -> image_url
    var failWritesTimes = 0
    var permanentWriteFailure = false
    var writeCalls = 0
    var beforeWrite: ((String) -> Unit)? = null
    val events = ArrayList<String>()

    override suspend fun upload(collection: String, bytes: ByteArray): VerifiedUpload {
        events += "upload"
        return uploader.uploadVerified(ImageStorageUploader.folderFor(collection), bytes)
    }

    override suspend fun replaceIfUnchanged(collection: String, id: String, expectedOld: String, newUrl: String): ReplaceOutcome {
        writeCalls++
        events += "write"
        if (permanentWriteFailure) throw RecordWriteException("permission denied", retryable = false)
        if (failWritesTimes > 0) { failWritesTimes--; throw RecordWriteException("unavailable") }
        val key = "$collection/$id"
        beforeWrite?.invoke(key)
        if (!docs.containsKey(key)) return ReplaceOutcome.MISSING
        if (docs[key] != expectedOld) return ReplaceOutcome.CHANGED
        docs[key] = newUrl
        return ReplaceOutcome.REPLACED
    }
}

class InlineImageMigrationTest {

    private val storage = FakeStorage()
    private val uploader = ImageStorageUploader(storage, JvmBase64Codec)
    private val world = FakeWorld(uploader, storage)
    private val sleeps = ArrayList<Long>()
    private val runner = InlineImageMigrationRunner(world, JvmBase64Codec, maxAttempts = 3, baseDelayMs = 10) { sleeps += it }

    private fun dataUrl(bytes: ByteArray) = "data:image/webp;base64," + java.util.Base64.getEncoder().encodeToString(bytes)

    private fun target(collection: String, id: String, bytes: ByteArray = fakeWebp(100 + id.length)): InlineImageTarget {
        val url = dataUrl(bytes)
        world.docs["$collection/$id"] = url
        return InlineImageTarget(collection, id, url)
    }

    @Test fun migratesHerbsAndBlends_andStoresOnlyUrls() = runBlocking {
        val t = listOf(target("herbs", "h1"), target("blends", "b1"))
        val report = runner.run(t)
        assertTrue(report.allSucceeded)
        assertEquals(2, report.migrated)
        assertTrue(world.docs["herbs/h1"]!!.startsWith("https://"))
        assertTrue(world.docs["blends/b1"]!!.contains("blend_images/"))
        assertEquals(2, storage.objects.size)
    }

    @Test fun neverReplacesBeforeUploadIsVerified() = runBlocking {
        storage.tamper = { com.salman.herbalencyclopedia.data.image.StoredObjectMeta(it.sizeBytes, "wrong", it.contentType) }
        val t = target("herbs", "h1")
        val report = runner.run(listOf(t))
        assertEquals(1, report.failed)
        assertEquals("original data URL must stay untouched", t.dataUrl, world.docs["herbs/h1"])
        assertEquals("no write was attempted", 0, world.writeCalls)
        assertEquals(MigrationStage.UPLOAD, (report.outcomes.single().result as RecordResult.Failed).stage)
    }

    @Test fun idempotent_secondRunSkipsFinishedRecords() = runBlocking {
        val t = target("herbs", "h1")
        runner.run(listOf(t))
        val uploadsAfterFirst = storage.putCalls
        // The second run re-selects targets from current documents: migrated ones are no longer data:image.
        val second = runner.run(listOf(InlineImageTarget("herbs", "h1", world.docs["herbs/h1"]!!)))
        assertEquals(RecordResult.NotInline, second.outcomes.single().result)
        assertEquals(uploadsAfterFirst, storage.putCalls)
    }

    @Test fun resumable_afterCrashBetweenUploadAndWrite_rerunReusesSameObject() = runBlocking {
        val t = target("herbs", "h1")
        world.failWritesTimes = 99          // every write fails: simulates the app dying after the upload
        val first = runner.run(listOf(t))
        assertEquals(1, first.failed)
        assertEquals(t.dataUrl, world.docs["herbs/h1"])
        assertEquals(1, storage.objects.size)
        world.failWritesTimes = 0
        val second = runner.run(listOf(t))
        assertEquals(1, second.migrated)
        assertEquals("content-addressed path: no duplicate object", 1, storage.objects.size)
    }

    @Test fun transientUploadFailure_isRetriedWithBackoff() = runBlocking {
        storage.failPutTimes = 2
        val report = runner.run(listOf(target("herbs", "h1")))
        assertTrue(report.allSucceeded)
        assertEquals(listOf(10L, 20L), sleeps)
    }

    @Test fun uploadFailureAfterMaxAttempts_isReportedPerRecord_andOthersContinue() = runBlocking {
        storage.failPutTimes = 3                 // exhausts the first record only
        val report = runner.run(listOf(target("herbs", "h1"), target("herbs", "h2")))
        val first = report.outcomes[0].result as RecordResult.Failed
        assertEquals(MigrationStage.UPLOAD, first.stage)
        assertEquals(3, first.attempts)
        assertTrue(report.outcomes[1].result is RecordResult.Migrated)
        assertEquals(1, report.migrated)
        assertEquals(1, report.failed)
    }

    @Test fun transientWriteFailure_isRetried() = runBlocking {
        world.failWritesTimes = 1
        val report = runner.run(listOf(target("herbs", "h1")))
        assertTrue(report.allSucceeded)
        assertEquals(2, world.writeCalls)
    }

    @Test fun permanentWriteFailure_isNotRetried() = runBlocking {
        world.permanentWriteFailure = true
        val report = runner.run(listOf(target("herbs", "h1")))
        val f = report.outcomes.single().result as RecordResult.Failed
        assertEquals(MigrationStage.WRITE, f.stage)
        assertEquals(1, f.attempts)
        assertEquals(1, world.writeCalls)
    }

    @Test fun editedMeanwhile_isNotOverwritten() = runBlocking {
        val t = target("herbs", "h1")
        world.beforeWrite = { key -> world.docs[key] = "https://admin-edited-image" }
        val report = runner.run(listOf(t))
        assertEquals(RecordResult.SkippedChangedMeanwhile, report.outcomes.single().result)
        assertEquals("https://admin-edited-image", world.docs["herbs/h1"])
    }

    @Test fun deletedMeanwhile_isSkipped() = runBlocking {
        val t = target("herbs", "h1")
        world.docs.remove("herbs/h1")
        assertEquals(RecordResult.SkippedMissing, runner.run(listOf(t)).outcomes.single().result)
    }

    @Test fun invalidDataUrls_failAtDecodeWithoutUploading() = runBlocking {
        val bad = listOf(
            InlineImageTarget("herbs", "a", "data:image/webp;base64,"),
            InlineImageTarget("herbs", "b", "data:image/webp,raw"),
            InlineImageTarget("herbs", "c", "data:image/webp;base64,@@@not base64@@@")
        )
        val report = runner.run(bad)
        assertEquals(3, report.failed)
        assertTrue(report.failures.all { (it.result as RecordResult.Failed).stage == MigrationStage.DECODE })
        assertEquals(0, storage.putCalls)
    }

    @Test fun oversizeOrNonImagePayload_failsValidationAndKeepsOriginal() = runBlocking {
        val huge = target("herbs", "big", fakeWebp(ImageStorageUploader.MAX_UPLOAD_BYTES + 10))
        val notImage = target("herbs", "txt", "hello world, not an image".toByteArray())
        val report = runner.run(listOf(huge, notImage))
        assertTrue(report.failures.all { (it.result as RecordResult.Failed).stage == MigrationStage.VALIDATE })
        assertEquals(huge.dataUrl, world.docs["herbs/big"])
        assertEquals(notImage.dataUrl, world.docs["herbs/txt"])
        assertEquals(0, storage.putCalls)
    }

    @Test fun nonInlineValues_areNotTouched() = runBlocking {
        val report = runner.run(listOf(
            InlineImageTarget("herbs", "x", "https://example.com/a.webp"),
            InlineImageTarget("herbs", "y", "")
        ))
        assertTrue(report.outcomes.all { it.result == RecordResult.NotInline })
        assertEquals(0, storage.putCalls)
    }

    @Test fun progressIsReportedForEveryRecord_andReportDescribesFailures() = runBlocking {
        val seen = ArrayList<Pair<Int, Int>>()
        storage.failPutTimes = 3
        val report = runner.run(listOf(target("herbs", "h1"), target("herbs", "h2"))) { d, t -> seen += d to t }
        assertEquals(listOf(1 to 2, 2 to 2), seen)
        val text = report.describe()
        assertTrue(text.startsWith("1 / 2"))
        assertTrue(text.contains("herbs/h1"))
        assertFalse(text.contains("herbs/h2:"))
    }

    @Test fun writesOnlyHappenAfterUploads_perRecord() = runBlocking {
        runner.run(listOf(target("herbs", "h1"), target("herbs", "h2")))
        assertEquals(listOf("upload", "write", "upload", "write"), world.events)
    }
}
