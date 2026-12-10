package com.salman.herbalencyclopedia.data.image

import com.google.firebase.storage.FirebaseStorage
import com.google.firebase.storage.StorageException
import com.google.firebase.storage.StorageMetadata
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await

/** [ImageStorageBackend] on the default Firebase Storage bucket (semoharbs.firebasestorage.app). */
class FirebaseStorageBackend(private val storage: FirebaseStorage = FirebaseStorage.getInstance()) : ImageStorageBackend {

    override suspend fun putBytes(path: String, bytes: ByteArray, contentType: String) {
        val metadata = StorageMetadata.Builder().setContentType(contentType).build()
        call("upload $path") { storage.reference.child(path).putBytes(bytes, metadata).await() }
    }

    override suspend fun metadata(path: String): StoredObjectMeta {
        val m = call("metadata $path") { storage.reference.child(path).metadata.await() }
        return StoredObjectMeta(m.sizeBytes, m.md5Hash, m.contentType)
    }

    override suspend fun downloadUrl(path: String): String =
        call("download url $path") { storage.reference.child(path).downloadUrl.await() }.toString()

    private suspend fun <T> call(what: String, block: suspend () -> T): T = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: StorageException) {
        val permanent = when (e.errorCode) {
            StorageException.ERROR_NOT_AUTHORIZED,
            StorageException.ERROR_NOT_AUTHENTICATED,
            StorageException.ERROR_BUCKET_NOT_FOUND,
            StorageException.ERROR_PROJECT_NOT_FOUND,
            StorageException.ERROR_QUOTA_EXCEEDED -> true
            else -> false
        }
        throw StorageBackendException("$what failed (code ${e.errorCode}, http ${e.httpResultCode}): ${e.message}", e, retryable = !permanent)
    }
}

/** Process-wide accessor so screens and the ViewModel share one uploader. */
object AppImageStorage {
    val uploader: ImageStorageUploader by lazy { ImageStorageUploader(FirebaseStorageBackend(), AndroidBase64Codec) }
}
