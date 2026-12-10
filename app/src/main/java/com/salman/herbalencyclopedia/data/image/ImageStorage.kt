package com.salman.herbalencyclopedia.data.image

import kotlinx.coroutines.CancellationException
import java.security.MessageDigest

/** Base64 behind an interface: android.util.Base64 in the app, java.util.Base64 in JVM unit tests. */
interface Base64Codec {
    fun encode(bytes: ByteArray): String

    /** @throws IllegalArgumentException when [text] is not valid base64. */
    fun decode(text: String): ByteArray
}

object AndroidBase64Codec : Base64Codec {
    override fun encode(bytes: ByteArray): String = android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP)
    override fun decode(text: String): ByteArray = android.util.Base64.decode(text, android.util.Base64.DEFAULT)
}

enum class ImageFormat(val mime: String, val extension: String) {
    WEBP("image/webp", "webp"),
    JPEG("image/jpeg", "jpg"),
    PNG("image/png", "png")
}

/** Decides the real format from the magic bytes; the declared MIME type of a data URL is never trusted. */
object ImageSniffer {
    fun detect(b: ByteArray): ImageFormat? {
        fun at(i: Int) = b[i].toInt() and 0xFF
        if (b.size >= 12 &&
            at(0) == 'R'.code && at(1) == 'I'.code && at(2) == 'F'.code && at(3) == 'F'.code &&
            at(8) == 'W'.code && at(9) == 'E'.code && at(10) == 'B'.code && at(11) == 'P'.code
        ) return ImageFormat.WEBP
        if (b.size >= 3 && at(0) == 0xFF && at(1) == 0xD8 && at(2) == 0xFF) return ImageFormat.JPEG
        if (b.size >= 8 && at(0) == 0x89 && at(1) == 0x50 && at(2) == 0x4E && at(3) == 0x47 &&
            at(4) == 0x0D && at(5) == 0x0A && at(6) == 0x1A && at(7) == 0x0A
        ) return ImageFormat.PNG
        return null
    }
}

class StoredObjectMeta(val sizeBytes: Long, val md5Base64: String?, val contentType: String?)

/** The few Firebase Storage operations the uploader needs; the Firebase implementation is in [FirebaseStorageBackend]. */
interface ImageStorageBackend {
    suspend fun putBytes(path: String, bytes: ByteArray, contentType: String)
    suspend fun metadata(path: String): StoredObjectMeta
    suspend fun downloadUrl(path: String): String
}

/** Thrown by a backend adapter; [retryable] = false for authorization / quota style failures. */
class StorageBackendException(message: String, cause: Throwable? = null, val retryable: Boolean = true) :
    Exception(message, cause)

class ImageUploadException(
    val stage: Stage,
    message: String,
    cause: Throwable? = null,
    val retryable: Boolean = false
) : Exception("[$stage] $message", cause) {
    enum class Stage { VALIDATE, UPLOAD, VERIFY, URL }
}

class VerifiedUpload(val path: String, val url: String, val sizeBytes: Int)

/**
 * Uploads one image and proves it is really stored before returning its URL:
 *  1. validates size (< the 1.5 MiB limit of storage.rules) and the real image format,
 *  2. puts the bytes at a content-addressed path (same bytes -> same path, so retries and re-runs are idempotent),
 *  3. reads the object metadata back and checks size, MD5 and content type against the local bytes,
 *  4. obtains the download URL.
 * Only after all four succeed does the caller get a [VerifiedUpload]; nothing here touches Firestore or deletes anything.
 */
class ImageStorageUploader(
    private val backend: ImageStorageBackend,
    private val base64: Base64Codec
) {
    suspend fun uploadVerified(folder: String, bytes: ByteArray): VerifiedUpload {
        if (folder !in ALLOWED_FOLDERS) throw ImageUploadException(ImageUploadException.Stage.VALIDATE, "folder not allowed: $folder")
        if (bytes.isEmpty()) throw ImageUploadException(ImageUploadException.Stage.VALIDATE, "empty image")
        if (bytes.size > MAX_UPLOAD_BYTES) {
            throw ImageUploadException(ImageUploadException.Stage.VALIDATE, "image is ${bytes.size} bytes; the limit is $MAX_UPLOAD_BYTES")
        }
        val format = ImageSniffer.detect(bytes)
            ?: throw ImageUploadException(ImageUploadException.Stage.VALIDATE, "not a WebP/JPEG/PNG image")
        val path = "$folder/${hex(digest("SHA-256", bytes)).take(40)}.${format.extension}"

        step(ImageUploadException.Stage.UPLOAD) { backend.putBytes(path, bytes, format.mime) }

        val meta = step(ImageUploadException.Stage.VERIFY) { backend.metadata(path) }
        if (meta.sizeBytes != bytes.size.toLong()) {
            throw ImageUploadException(ImageUploadException.Stage.VERIFY, "stored size ${meta.sizeBytes} != ${bytes.size}", retryable = true)
        }
        val expectedMd5 = base64.encode(digest("MD5", bytes))
        val storedMd5 = meta.md5Base64
            ?: throw ImageUploadException(ImageUploadException.Stage.VERIFY, "server reported no MD5; upload cannot be verified", retryable = true)
        if (storedMd5 != expectedMd5) {
            throw ImageUploadException(ImageUploadException.Stage.VERIFY, "MD5 mismatch (stored $storedMd5, expected $expectedMd5)", retryable = true)
        }
        if (!meta.contentType.equals(format.mime, ignoreCase = true)) {
            throw ImageUploadException(ImageUploadException.Stage.VERIFY, "content type ${meta.contentType} != ${format.mime}")
        }

        val url = step(ImageUploadException.Stage.URL) { backend.downloadUrl(path) }
        if (!url.startsWith("https://")) {
            throw ImageUploadException(ImageUploadException.Stage.URL, "download URL is not https: $url")
        }
        return VerifiedUpload(path, url, bytes.size)
    }

    private suspend fun <T> step(stage: ImageUploadException.Stage, block: suspend () -> T): T = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: ImageUploadException) {
        throw e
    } catch (e: StorageBackendException) {
        throw ImageUploadException(stage, e.message ?: "storage error", e, retryable = e.retryable)
    } catch (e: Exception) {
        throw ImageUploadException(stage, e.message ?: e.javaClass.simpleName, e, retryable = true)
    }

    companion object {
        const val FOLDER_HERBS = "herb_images"
        const val FOLDER_BLENDS = "blend_images"
        val ALLOWED_FOLDERS = setOf(FOLDER_HERBS, FOLDER_BLENDS)

        /** storage.rules: request.resource.size < 1572864 (1.5 MiB). */
        const val MAX_UPLOAD_BYTES = 1_572_863

        fun folderFor(collection: String): String = when (collection) {
            "herbs" -> FOLDER_HERBS
            "blends" -> FOLDER_BLENDS
            else -> throw IllegalArgumentException("no image folder for collection $collection")
        }

        private fun digest(algorithm: String, bytes: ByteArray): ByteArray = MessageDigest.getInstance(algorithm).digest(bytes)
        private fun hex(bytes: ByteArray): String = bytes.joinToString("") { "%02x".format(it) }
    }
}
