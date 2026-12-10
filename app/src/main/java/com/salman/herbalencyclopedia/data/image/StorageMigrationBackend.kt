package com.salman.herbalencyclopedia.data.image

import com.salman.herbalencyclopedia.data.repository.HerbRepository

/** Production wiring: verified Firebase Storage upload + compare-and-set Firestore write. */
class StorageMigrationBackend(
    private val uploader: ImageStorageUploader,
    private val repository: HerbRepository
) : InlineImageMigrationBackend {

    override suspend fun upload(collection: String, bytes: ByteArray): VerifiedUpload =
        uploader.uploadVerified(ImageStorageUploader.folderFor(collection), bytes)

    override suspend fun replaceIfUnchanged(collection: String, id: String, expectedOld: String, newUrl: String): ReplaceOutcome =
        try {
            repository.replaceImageUrlIfUnchanged(collection, id, expectedOld, newUrl)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            throw RecordWriteException(HerbRepository.describeError(e), e, retryable = HerbRepository.isTransientError(e))
        }
}
