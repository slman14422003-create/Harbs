package com.salman.herbalencyclopedia.data.image

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

data class InlineImageTarget(val collection: String, val id: String, val dataUrl: String)

enum class ReplaceOutcome { REPLACED, CHANGED, MISSING }

/** Thrown by the write side of a migration backend; [retryable] = false e.g. for permission errors. */
class RecordWriteException(message: String, cause: Throwable? = null, val retryable: Boolean = true) : Exception(message, cause)

interface InlineImageMigrationBackend {
    /** Verified upload (see [ImageStorageUploader]); throws [ImageUploadException]. */
    suspend fun upload(collection: String, bytes: ByteArray): VerifiedUpload

    /**
     * Atomically sets image_url to [newUrl] only if it still equals [expectedOld] (compare-and-set), so an admin edit that
     * happened during the migration is never overwritten. Throws [RecordWriteException].
     */
    suspend fun replaceIfUnchanged(collection: String, id: String, expectedOld: String, newUrl: String): ReplaceOutcome
}

enum class MigrationStage { DECODE, VALIDATE, UPLOAD, WRITE }

sealed class RecordResult {
    data class Migrated(val url: String, val path: String) : RecordResult()
    object NotInline : RecordResult()
    object SkippedChangedMeanwhile : RecordResult()
    object SkippedMissing : RecordResult()
    data class Failed(val stage: MigrationStage, val message: String, val attempts: Int) : RecordResult()
}

data class RecordOutcome(val target: InlineImageTarget, val result: RecordResult)

data class MigrationReport(val outcomes: List<RecordOutcome>) {
    val total: Int get() = outcomes.size
    val migrated: Int get() = outcomes.count { it.result is RecordResult.Migrated }
    val failed: Int get() = outcomes.count { it.result is RecordResult.Failed }
    val skipped: Int get() = total - migrated - failed
    val allSucceeded: Boolean get() = failed == 0
    val failures: List<RecordOutcome> get() = outcomes.filter { it.result is RecordResult.Failed }

    fun describe(maxFailures: Int = 5): String = buildString {
        append("$migrated / $total")
        if (skipped > 0) append(" (skipped $skipped)")
        if (failed > 0) {
            append(" (failed $failed)")
            failures.take(maxFailures).forEach {
                val f = it.result as RecordResult.Failed
                append("\n${it.target.collection}/${it.target.id}: ${f.stage} after ${f.attempts} attempt(s): ${f.message}")
            }
            if (failed > maxFailures) append("\n... and ${failed - maxFailures} more")
        }
    }
}

/**
 * Moves `data:image/...;base64,...` values out of Firestore documents into Firebase Storage.
 *
 * Properties
 * - Idempotent: only values that still start with `data:image/` are processed; a migrated record no longer matches, and
 *   the storage path is content-addressed, so re-uploading identical bytes is harmless.
 * - Resumable: no private state; the source of truth is the documents themselves, so a crashed run is simply run again.
 * - Safe: the original data URL is replaced only after [InlineImageMigrationBackend.upload] verified the stored object,
 *   and only by compare-and-set; nothing is ever deleted.
 * - Honest: every record gets an explicit [RecordResult]; failures keep stage, message and attempt count.
 */
class InlineImageMigrationRunner(
    private val backend: InlineImageMigrationBackend,
    private val base64: Base64Codec,
    private val maxAttempts: Int = 3,
    private val baseDelayMs: Long = 1_000L,
    private val sleep: suspend (Long) -> Unit = { delay(it) }
) {
    init { require(maxAttempts >= 1) }

    suspend fun run(
        targets: List<InlineImageTarget>,
        onProgress: (done: Int, total: Int) -> Unit = { _, _ -> }
    ): MigrationReport {
        val outcomes = ArrayList<RecordOutcome>(targets.size)
        for ((index, target) in targets.withIndex()) {
            outcomes += RecordOutcome(target, migrateOne(target))
            onProgress(index + 1, targets.size)
        }
        return MigrationReport(outcomes)
    }

    private suspend fun migrateOne(target: InlineImageTarget): RecordResult {
        if (!target.dataUrl.startsWith("data:image/")) return RecordResult.NotInline
        val bytes = try {
            decode(target.dataUrl)
        } catch (e: IllegalArgumentException) {
            return RecordResult.Failed(MigrationStage.DECODE, e.message ?: "invalid data URL", 1)
        }

        var uploaded: VerifiedUpload? = null
        var attempt = 0
        while (uploaded == null) {
            attempt++
            try {
                uploaded = backend.upload(target.collection, bytes)
            } catch (e: CancellationException) {
                throw e
            } catch (e: ImageUploadException) {
                val stage = if (e.stage == ImageUploadException.Stage.VALIDATE) MigrationStage.VALIDATE else MigrationStage.UPLOAD
                if (!e.retryable || attempt >= maxAttempts) return RecordResult.Failed(stage, e.message ?: "upload failed", attempt)
                sleep(backoff(attempt))
            }
        }

        var writeAttempt = 0
        while (true) {
            writeAttempt++
            try {
                return when (backend.replaceIfUnchanged(target.collection, target.id, target.dataUrl, uploaded.url)) {
                    ReplaceOutcome.REPLACED -> RecordResult.Migrated(uploaded.url, uploaded.path)
                    ReplaceOutcome.CHANGED -> RecordResult.SkippedChangedMeanwhile
                    ReplaceOutcome.MISSING -> RecordResult.SkippedMissing
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: RecordWriteException) {
                if (!e.retryable || writeAttempt >= maxAttempts) {
                    return RecordResult.Failed(MigrationStage.WRITE, e.message ?: "write failed", writeAttempt)
                }
                sleep(backoff(writeAttempt))
            }
        }
    }

    private fun backoff(attempt: Int): Long = baseDelayMs shl (attempt - 1).coerceIn(0, 6)

    private fun decode(dataUrl: String): ByteArray {
        val comma = dataUrl.indexOf(',')
        require(comma > 0) { "data URL has no payload" }
        val header = dataUrl.substring(0, comma)
        require(header.endsWith(";base64")) { "data URL is not base64 encoded" }
        val bytes = base64.decode(dataUrl.substring(comma + 1))
        require(bytes.isNotEmpty()) { "data URL payload is empty" }
        return bytes
    }
}
