package com.salman.herbalencyclopedia

import com.salman.herbalencyclopedia.data.image.Base64Codec
import com.salman.herbalencyclopedia.data.image.ImageFormat
import com.salman.herbalencyclopedia.data.image.ImageSniffer
import com.salman.herbalencyclopedia.data.image.ImageStorageBackend
import com.salman.herbalencyclopedia.data.image.ImageStorageUploader
import com.salman.herbalencyclopedia.data.image.ImageUploadException
import com.salman.herbalencyclopedia.data.image.StorageBackendException
import com.salman.herbalencyclopedia.data.image.StoredObjectMeta
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.security.MessageDigest

object JvmBase64Codec : Base64Codec {
    override fun encode(bytes: ByteArray): String = java.util.Base64.getEncoder().encodeToString(bytes)
    override fun decode(text: String): ByteArray = java.util.Base64.getMimeDecoder().decode(text)
}

fun fakeWebp(size: Int = 64): ByteArray {
    val b = ByteArray(size) { (it % 251).toByte() }
    "RIFF".toByteArray().copyInto(b, 0)
    "WEBP".toByteArray().copyInto(b, 8)
    return b
}

class FakeStorage : ImageStorageBackend {
    val objects = HashMap<String, Pair<ByteArray, String>>()
    var putCalls = 0
    var failPutTimes = 0
    var tamper: ((StoredObjectMeta) -> StoredObjectMeta)? = null
    var url: (String) -> String = { "https://storage.example/$it?alt=media&token=t" }

    override suspend fun putBytes(path: String, bytes: ByteArray, contentType: String) {
        putCalls++
        if (failPutTimes > 0) { failPutTimes--; throw StorageBackendException("network down") }
        objects[path] = bytes to contentType
    }

    override suspend fun metadata(path: String): StoredObjectMeta {
        val (bytes, type) = objects[path] ?: throw StorageBackendException("object not found")
        val md5 = java.util.Base64.getEncoder().encodeToString(MessageDigest.getInstance("MD5").digest(bytes))
        val meta = StoredObjectMeta(bytes.size.toLong(), md5, type)
        return tamper?.invoke(meta) ?: meta
    }

    override suspend fun downloadUrl(path: String): String = url(path)
}

class ImageStorageUploaderTest {

    private val storage = FakeStorage()
    private val uploader = ImageStorageUploader(storage, JvmBase64Codec)

    private fun fails(stage: ImageUploadException.Stage, block: suspend () -> Unit): ImageUploadException {
        try {
            runBlocking { block() }
        } catch (e: ImageUploadException) {
            assertEquals(stage, e.stage)
            return e
        }
        fail("expected ImageUploadException at $stage")
        throw IllegalStateException()
    }

    @Test fun sniffer_detectsRealFormats() {
        assertEquals(ImageFormat.WEBP, ImageSniffer.detect(fakeWebp()))
        assertEquals(ImageFormat.JPEG, ImageSniffer.detect(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte())))
        assertEquals(ImageFormat.PNG, ImageSniffer.detect(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0)))
        assertNull(ImageSniffer.detect("<svg></svg>".toByteArray()))
        assertNull(ImageSniffer.detect(ByteArray(0)))
    }

    @Test fun happyPath_returnsVerifiedUrl_andUsesContentAddressedPath() = runBlocking {
        val bytes = fakeWebp(200)
        val result = uploader.uploadVerified(ImageStorageUploader.FOLDER_HERBS, bytes)
        assertTrue(result.path.startsWith("herb_images/"))
        assertTrue(result.path.endsWith(".webp"))
        assertEquals("https://storage.example/${result.path}?alt=media&token=t", result.url)
        assertEquals(1, storage.objects.size)
        assertEquals("image/webp", storage.objects.values.single().second)
    }

    @Test fun sameBytes_sameKey_soRetriesAndRerunsAreIdempotent() = runBlocking {
        val a = uploader.uploadVerified(ImageStorageUploader.FOLDER_HERBS, fakeWebp(100))
        val b = uploader.uploadVerified(ImageStorageUploader.FOLDER_HERBS, fakeWebp(100))
        assertEquals(a.path, b.path)
        assertEquals(1, storage.objects.size)
    }

    @Test fun differentFolders_differentPaths() = runBlocking {
        val a = uploader.uploadVerified(ImageStorageUploader.FOLDER_HERBS, fakeWebp(100))
        val b = uploader.uploadVerified(ImageStorageUploader.FOLDER_BLENDS, fakeWebp(100))
        assertTrue(a.path != b.path)
    }

    @Test fun rejectsOversizeEmptyUnknownFormatAndBadFolder_withoutTouchingStorage() {
        fails(ImageUploadException.Stage.VALIDATE) { uploader.uploadVerified(ImageStorageUploader.FOLDER_HERBS, ByteArray(0)) }
        fails(ImageUploadException.Stage.VALIDATE) {
            uploader.uploadVerified(ImageStorageUploader.FOLDER_HERBS, fakeWebp(ImageStorageUploader.MAX_UPLOAD_BYTES + 1))
        }
        fails(ImageUploadException.Stage.VALIDATE) { uploader.uploadVerified(ImageStorageUploader.FOLDER_HERBS, "not an image".toByteArray()) }
        fails(ImageUploadException.Stage.VALIDATE) { uploader.uploadVerified("../etc", fakeWebp()) }
        assertEquals(0, storage.putCalls)
    }

    @Test fun acceptsExactlyTheLargestSizeAllowedByStorageRules() = runBlocking {
        val r = uploader.uploadVerified(ImageStorageUploader.FOLDER_HERBS, fakeWebp(ImageStorageUploader.MAX_UPLOAD_BYTES))
        assertEquals(ImageStorageUploader.MAX_UPLOAD_BYTES, r.sizeBytes)
        assertTrue("rule is size < 1572864", ImageStorageUploader.MAX_UPLOAD_BYTES < 1_572_864)
    }

    @Test fun sizeMismatch_isRetryableVerifyFailure() {
        storage.tamper = { StoredObjectMeta(it.sizeBytes - 1, it.md5Base64, it.contentType) }
        val e = fails(ImageUploadException.Stage.VERIFY) { uploader.uploadVerified(ImageStorageUploader.FOLDER_HERBS, fakeWebp()) }
        assertTrue(e.retryable)
    }

    @Test fun md5Mismatch_failsVerification() {
        storage.tamper = { StoredObjectMeta(it.sizeBytes, "AAAAAAAAAAAAAAAAAAAAAA==", it.contentType) }
        fails(ImageUploadException.Stage.VERIFY) { uploader.uploadVerified(ImageStorageUploader.FOLDER_HERBS, fakeWebp()) }
    }

    @Test fun missingMd5_failsBecauseNothingCanBeProven() {
        storage.tamper = { StoredObjectMeta(it.sizeBytes, null, it.contentType) }
        fails(ImageUploadException.Stage.VERIFY) { uploader.uploadVerified(ImageStorageUploader.FOLDER_HERBS, fakeWebp()) }
    }

    @Test fun wrongContentType_failsVerification() {
        storage.tamper = { StoredObjectMeta(it.sizeBytes, it.md5Base64, "application/octet-stream") }
        fails(ImageUploadException.Stage.VERIFY) { uploader.uploadVerified(ImageStorageUploader.FOLDER_HERBS, fakeWebp()) }
    }

    @Test fun nonHttpsDownloadUrl_isRejected() {
        storage.url = { "http://insecure/$it" }
        fails(ImageUploadException.Stage.URL) { uploader.uploadVerified(ImageStorageUploader.FOLDER_HERBS, fakeWebp()) }
    }

    @Test fun backendFailure_isWrappedWithStageAndRetryFlag() {
        storage.failPutTimes = 1
        val e = fails(ImageUploadException.Stage.UPLOAD) { uploader.uploadVerified(ImageStorageUploader.FOLDER_HERBS, fakeWebp()) }
        assertTrue(e.retryable)
        assertFalse(storage.objects.isNotEmpty())
    }

    @Test fun permanentBackendFailure_isNotRetryable() {
        val permanent = object : ImageStorageBackend {
            override suspend fun putBytes(path: String, bytes: ByteArray, contentType: String) {
                throw StorageBackendException("not authorized", retryable = false)
            }
            override suspend fun metadata(path: String) = throw IllegalStateException()
            override suspend fun downloadUrl(path: String) = throw IllegalStateException()
        }
        try {
            runBlocking { ImageStorageUploader(permanent, JvmBase64Codec).uploadVerified(ImageStorageUploader.FOLDER_HERBS, fakeWebp()) }
            fail("expected exception")
        } catch (e: ImageUploadException) {
            assertFalse(e.retryable)
        }
    }

    @Test fun folderFor_mapsCollections() {
        assertEquals("herb_images", ImageStorageUploader.folderFor("herbs"))
        assertEquals("blend_images", ImageStorageUploader.folderFor("blends"))
        try { ImageStorageUploader.folderFor("users"); fail() } catch (_: IllegalArgumentException) { }
    }
}
