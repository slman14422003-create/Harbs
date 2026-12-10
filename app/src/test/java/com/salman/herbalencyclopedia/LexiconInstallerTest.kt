package com.salman.herbalencyclopedia

import com.salman.herbalencyclopedia.data.ai.LexiconInstaller
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.io.IOException
import java.security.MessageDigest

class LexiconInstallerTest {
    private lateinit var dir: File
    private var assetBytes = ByteArray(0)
    private var opens = 0
    private var failOpen = false

    private fun sha(b: ByteArray) = MessageDigest.getInstance("SHA-256").digest(b).joinToString("") { "%02x".format(it) }
    private fun newAsset(seed: Int, size: Int = 200_000) { assetBytes = ByteArray(size) { ((it * 31 + seed) % 251).toByte() } }

    private fun installer(validate: (File) -> Boolean = { f -> f.length() > 0 }) = LexiconInstaller(
        dir = dir,
        openAsset = { opens++; if (failOpen) throw IOException("no space") else assetBytes.inputStream() },
        assetVersion = { sha(assetBytes) },
        validate = validate
    )

    @Before fun setUp() { dir = java.nio.file.Files.createTempDirectory("lex").toFile(); newAsset(1); opens = 0; failOpen = false }
    @After fun tearDown() { dir.deleteRecursively() }

    @Test fun freshInstallCopiesOnceAndMatchesAsset() {
        val r = installer().install() as LexiconInstaller.Outcome.Ready
        assertTrue(r.restored); assertEquals("missing", r.reason)
        assertArrayEquals(assetBytes, r.file.readBytes())
        assertEquals(1, opens)
    }

    @Test fun unchangedVersionDoesNotCopyAgain() {
        installer().install()
        val r = installer().install() as LexiconInstaller.Outcome.Ready
        assertFalse(r.restored)
        assertEquals(1, opens)
    }

    @Test fun versionChangeRecopies() {
        installer().install()
        newAsset(2)
        val r = installer().install() as LexiconInstaller.Outcome.Ready
        assertTrue(r.restored); assertEquals("version-changed", r.reason)
        assertArrayEquals(assetBytes, r.file.readBytes())
        assertEquals(2, opens)
    }

    @Test fun truncatedFileIsDetectedAndRestored() {
        val f = (installer().install() as LexiconInstaller.Outcome.Ready).file
        f.writeBytes(f.readBytes().copyOf(1000))
        val r = installer().install() as LexiconInstaller.Outcome.Ready
        assertTrue(r.restored); assertEquals("size-mismatch", r.reason)
        assertArrayEquals(assetBytes, r.file.readBytes())
    }

    @Test fun sameSizeCorruptionCaughtByValidation() {
        val f = (installer().install() as LexiconInstaller.Outcome.Ready).file
        val bytes = f.readBytes(); bytes[10] = (bytes[10] + 1).toByte(); f.writeBytes(bytes)
        val bad = bytes.copyOf()
        val r = installer { it.readBytes().contentEquals(assetBytes) }.install() as LexiconInstaller.Outcome.Ready
        assertTrue(r.restored); assertEquals("validation-failed", r.reason)
        assertArrayEquals(assetBytes, r.file.readBytes())
        assertFalse(bad.contentEquals(r.file.readBytes()))
    }

    @Test fun missingMarkerTriggersRestore() {
        val f = (installer().install() as LexiconInstaller.Outcome.Ready).file
        File(dir, "ar_synonyms.db.version").delete()
        val r = installer().install() as LexiconInstaller.Outcome.Ready
        assertTrue(r.restored); assertEquals("no-marker", r.reason)
        assertTrue(f.exists())
    }

    @Test fun interruptedCopyLeftoverIsIgnoredAndCleaned() {
        File(dir, "ar_synonyms.db.tmp").writeBytes(byteArrayOf(1, 2, 3))
        val r = installer().install() as LexiconInstaller.Outcome.Ready
        assertFalse(File(dir, "ar_synonyms.db.tmp").exists())
        assertArrayEquals(assetBytes, r.file.readBytes())
    }

    @Test fun checksumMismatchOfBundledAssetFailsAndLeavesNothingValid() {
        val inst = LexiconInstaller(dir, { assetBytes.inputStream() }, { "0".repeat(64) }, { true })
        val r = inst.install()
        assertTrue(r is LexiconInstaller.Outcome.Failed)
        assertFalse(File(dir, "ar_synonyms.db").exists())
        assertFalse(File(dir, "ar_synonyms.db.tmp").exists())
        assertFalse(File(dir, "ar_synonyms.db.version").exists())
    }

    @Test fun copyFailureReportedAndNextLaunchRetries() {
        failOpen = true
        assertTrue(installer().install() is LexiconInstaller.Outcome.Failed)
        assertFalse(File(dir, "ar_synonyms.db.version").exists())
        failOpen = false
        val r = installer().install() as LexiconInstaller.Outcome.Ready
        assertTrue(r.restored)
    }

    @Test fun failedRestoreDoesNotKeepOldCorruptMarker() {
        val f = (installer().install() as LexiconInstaller.Outcome.Ready).file
        f.writeBytes(ByteArray(5))
        failOpen = true
        assertTrue(installer().install() is LexiconInstaller.Outcome.Failed)
        failOpen = false
        assertTrue((installer().install() as LexiconInstaller.Outcome.Ready).restored)
    }

    @Test fun legacyV2FileIsDeletedAfterSuccess() {
        val legacy = File(dir, "ar_synonyms_v2.db").apply { writeBytes(ByteArray(10)) }
        installer().install()
        assertFalse(legacy.exists())
    }

    @Test fun validationFailureAfterRestoreIsAFailureNotSilentSuccess() {
        val r = installer { false }.install()
        assertTrue(r is LexiconInstaller.Outcome.Failed)
        assertFalse(File(dir, "ar_synonyms.db.version").exists())
    }

    @Test fun bundledAssetMatchesItsShippedChecksum() {
        val base = File("src/main/assets/lexicon").takeIf { it.exists() } ?: File("app/src/main/assets/lexicon")
        val db = File(base, "ar_synonyms.db"); val shaFile = File(base, "ar_synonyms.db.sha256")
        assertTrue("asset missing at ${base.absolutePath}", db.exists() && shaFile.exists())
        val md = MessageDigest.getInstance("SHA-256")
        db.inputStream().use { i -> val b = ByteArray(65536); while (true) { val n = i.read(b); if (n < 0) break; md.update(b, 0, n) } }
        assertEquals(shaFile.readText().trim(), md.digest().joinToString("") { "%02x".format(it) })
    }
}
