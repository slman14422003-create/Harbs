package com.salman.herbalencyclopedia.data.ai

import java.io.File
import java.io.IOException
import java.io.InputStream
import java.security.MessageDigest

/**
 * Installs the bundled read-only SQLite lexicon into app storage with version tracking and self-repair.
 *
 * - **Version tracking**: the bundled asset ships with a `.sha256` file; the installed copy carries a marker
 *   (`version` = that sha256, `bytes` = installed size). The asset is copied only when the marker is missing/different.
 * - **Corruption detection**: on every start the installed file must exist and match the recorded size; the caller's
 *   [validate] (open + probe query) must pass. If anything is off, the file is restored once from the asset.
 * - **Atomic**: copy goes to a temp file, is verified against the asset's sha256 while streaming, then renamed;
 *   the marker is written last, so a crash at any point leaves either the old good install or a detectable bad one.
 * - No Android types here so the logic is unit-testable on the JVM.
 */
class LexiconInstaller(
    private val dir: File,
    private val openAsset: () -> InputStream,
    private val assetVersion: () -> String,
    private val validate: (File) -> Boolean,
    private val fileName: String = "ar_synonyms.db",
    private val legacyFileNames: List<String> = listOf("ar_synonyms_v2.db")
) {
    sealed class Outcome {
        /** [restored] is true when the file was (re)copied from the asset during this call. */
        data class Ready(val file: File, val restored: Boolean, val reason: String?) : Outcome()
        data class Failed(val error: Throwable) : Outcome()
    }

    private val dbFile get() = File(dir, fileName)
    private val tmpFile get() = File(dir, "$fileName.tmp")
    private val markerFile get() = File(dir, "$fileName.version")

    fun install(): Outcome {
        return try {
            dir.mkdirs()
            tmpFile.delete() // leftover of an interrupted copy
            val expected = assetVersion().trim()
            val problem = currentProblem(expected)
            if (problem == null) {
                cleanLegacy()
                return Outcome.Ready(dbFile, restored = false, reason = null)
            }
            restore(expected)
            if (!validate(dbFile)) throw IOException("restored lexicon failed validation")
            cleanLegacy()
            Outcome.Ready(dbFile, restored = true, reason = problem)
        } catch (t: Throwable) {
            // A half-installed file must never look valid on the next launch.
            runCatching { markerFile.delete() }
            runCatching { tmpFile.delete() }
            Outcome.Failed(t)
        }
    }

    /** null when the installed copy is current and healthy, otherwise a short reason. */
    private fun currentProblem(expectedVersion: String): String? {
        if (!dbFile.exists() || dbFile.length() == 0L) return "missing"
        val marker = readMarker() ?: return "no-marker"
        if (marker.first != expectedVersion) return "version-changed"
        if (marker.second != dbFile.length()) return "size-mismatch"
        val ok = try { validate(dbFile) } catch (_: Throwable) { false }
        return if (ok) null else "validation-failed"
    }

    private fun readMarker(): Pair<String, Long>? {
        val lines = try { markerFile.readLines() } catch (_: IOException) { return null }
        if (lines.size < 2) return null
        val bytes = lines[1].trim().toLongOrNull() ?: return null
        return lines[0].trim() to bytes
    }

    private fun restore(expectedVersion: String) {
        runCatching { markerFile.delete() }
        val digest = MessageDigest.getInstance("SHA-256")
        var total = 0L
        openAsset().use { input ->
            tmpFile.outputStream().use { out ->
                val buf = ByteArray(64 * 1024)
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    out.write(buf, 0, n)
                    digest.update(buf, 0, n)
                    total += n
                }
                out.flush()
                out.fd.sync()
            }
        }
        val actual = digest.digest().joinToString("") { "%02x".format(it) }
        if (!actual.equals(expectedVersion, ignoreCase = true)) {
            tmpFile.delete()
            throw IOException("bundled lexicon checksum mismatch (expected $expectedVersion, got $actual)")
        }
        dbFile.delete()
        if (!tmpFile.renameTo(dbFile)) {
            tmpFile.copyTo(dbFile, overwrite = true)
            tmpFile.delete()
        }
        markerFile.writeText("$expectedVersion\n$total\n")
    }

    private fun cleanLegacy() {
        for (name in legacyFileNames) runCatching { File(dir, name).delete() }
    }
}
