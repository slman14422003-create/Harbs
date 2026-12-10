package com.salman.herbalencyclopedia.data.translate

import kotlinx.coroutines.CancellationException
import java.security.MessageDigest

/**
 * Where a displayed English text came from.
 * - [REVIEWED]: a stored translation approved by a person; the only provenance that may be shown as verified.
 * - [MACHINE]: on-device machine translation; must be labelled, never presented as verified.
 * - [ORIGINAL]: no translation available (or not needed): the untouched source text.
 */
enum class Provenance { REVIEWED, MACHINE, ORIGINAL }

data class TranslatedText(val original: String, val text: String, val provenance: Provenance) {
    val isMachine: Boolean get() = provenance == Provenance.MACHINE
    val isVerified: Boolean get() = provenance == Provenance.REVIEWED
}

enum class TextKind { UI_LABEL, NAME, MEDICAL_BODY, MEDICAL_WARNING }

enum class NoticeLevel { NONE, MACHINE, MACHINE_MEDICAL_WARNING }

object TranslationLabels {
    /** What the UI must show next to [provenance] text of [kind]. */
    fun noticeFor(provenance: Provenance, kind: TextKind): NoticeLevel = when {
        provenance != Provenance.MACHINE -> NoticeLevel.NONE
        kind == TextKind.MEDICAL_WARNING -> NoticeLevel.MACHINE_MEDICAL_WARNING
        kind == TextKind.UI_LABEL -> NoticeLevel.NONE   // short UI chrome words; medical content is what must be flagged
        else -> NoticeLevel.MACHINE
    }
}

/** Human-reviewed translations (bundled or administered), looked up by exact Arabic source text. */
interface ReviewedTranslationSource {
    suspend fun find(original: String, sourceLang: String, targetLang: String): String?
}

/** Returns null when the engine is unavailable (model not downloaded, offline first use, unsupported language...). */
interface MachineTranslator {
    suspend fun translate(text: String, sourceLang: String, targetLang: String): String?
}

class StoredTranslation(val text: String, val engine: String)

/** Persistent cache of *machine* translations only (reviewed ones are served from their own source). */
interface TranslationStore {
    suspend fun get(key: String): StoredTranslation?
    suspend fun put(key: String, sourceLang: String, targetLang: String, text: String, engine: String)
}

object TranslationKeys {
    fun cacheKey(original: String, sourceLang: String, targetLang: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(original.toByteArray(Charsets.UTF_8))
        return "$sourceLang-$targetLang:" + digest.joinToString("") { "%02x".format(it) }
    }
}

/**
 * The single place that decides which text the user sees:
 *   1. stored reviewed translation  -> [Provenance.REVIEWED]
 *   2. cached or fresh on-device machine translation -> [Provenance.MACHINE]
 *   3. otherwise the original text -> [Provenance.ORIGINAL]
 * No network translation service is involved; the original is always returned in [TranslatedText.original].
 */
class TranslationResolver(
    private val reviewed: ReviewedTranslationSource,
    private val machine: MachineTranslator,
    private val store: TranslationStore,
    private val engineName: String = "mlkit-on-device"
) {
    suspend fun resolve(original: String, sourceLang: String = "ar", targetLang: String = "en"): TranslatedText {
        if (original.isBlank() || sourceLang == targetLang || !containsSourceScript(original, sourceLang)) {
            return TranslatedText(original, original, Provenance.ORIGINAL)
        }

        val reviewedText = reviewed.find(original, sourceLang, targetLang)
        if (!reviewedText.isNullOrBlank()) return TranslatedText(original, reviewedText, Provenance.REVIEWED)

        val key = TranslationKeys.cacheKey(original, sourceLang, targetLang)
        store.get(key)?.let { if (it.text.isNotBlank()) return TranslatedText(original, it.text, Provenance.MACHINE) }

        val translated = try {
            machine.translate(original, sourceLang, targetLang)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
        if (translated.isNullOrBlank() || translated.trim() == original.trim()) {
            return TranslatedText(original, original, Provenance.ORIGINAL)
        }
        store.put(key, sourceLang, targetLang, translated, engineName)
        return TranslatedText(original, translated, Provenance.MACHINE)
    }

    companion object {
        fun containsSourceScript(text: String, sourceLang: String): Boolean =
            if (sourceLang == "ar") text.any { it in '\u0600'..'\u06FF' }
            else text.any { it in 'A'..'Z' || it in 'a'..'z' }
    }
}

/** Splits long text at sentence ends, translates each chunk, and keeps the surrounding whitespace. */
class ChunkedMachineTranslator(
    private val delegate: MachineTranslator,
    private val maxChunk: Int = 1200
) : MachineTranslator {

    override suspend fun translate(text: String, sourceLang: String, targetLang: String): String? {
        val out = StringBuilder()
        for (chunk in split(text, maxChunk)) {
            val core = chunk.trim()
            if (core.isEmpty()) {
                out.append(chunk)
                continue
            }
            val lead = chunk.takeWhile { it.isWhitespace() }
            val trail = chunk.takeLastWhile { it.isWhitespace() }
            val translated = delegate.translate(core, sourceLang, targetLang) ?: return null
            out.append(lead).append(translated.trim()).append(trail)
        }
        return out.toString()
    }

    companion object {
        fun split(text: String, maxChunk: Int): List<String> {
            require(maxChunk > 0)
            if (text.length <= maxChunk) return listOf(text)
            val pieces = text.split(Regex("(?<=[.!?\u061F\u061B\n])"))
            val chunks = ArrayList<String>()
            val current = StringBuilder()
            for (piece in pieces) {
                if (piece.length > maxChunk) {
                    if (current.isNotEmpty()) {
                        chunks.add(current.toString())
                        current.clear()
                    }
                    piece.chunked(maxChunk).forEach { chunks.add(it) }
                    continue
                }
                if (current.length + piece.length > maxChunk) {
                    chunks.add(current.toString())
                    current.clear()
                }
                current.append(piece)
            }
            if (current.isNotEmpty()) chunks.add(current.toString())
            return chunks
        }
    }
}
