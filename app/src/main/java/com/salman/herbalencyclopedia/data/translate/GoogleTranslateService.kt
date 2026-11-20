package com.salman.herbalencyclopedia.data.translate

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

object GoogleTranslateService {

    private const val ENDPOINT = "https://translate.googleapis.com/translate_a/single"
    private const val USER_AGENT =
        "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36"
    private const val MAX_CHUNK = 1200
    private const val ATTEMPTS = 3

    suspend fun translate(text: String, targetLang: String, sourceLang: String = "ar"): String? =
        withContext(Dispatchers.IO) {
            if (text.isBlank()) return@withContext text
            val builder = StringBuilder()
            for (chunk in splitText(text)) {
                val core = chunk.trim()
                if (core.isEmpty()) {
                    builder.append(chunk)
                    continue
                }
                val lead = chunk.takeWhile { it.isWhitespace() }
                val trail = chunk.takeLastWhile { it.isWhitespace() }
                val translated = requestWithRetry(core, targetLang, sourceLang) ?: return@withContext null
                builder.append(lead).append(translated.trim()).append(trail)
            }
            builder.toString()
        }

    private fun splitText(text: String): List<String> {
        if (text.length <= MAX_CHUNK) return listOf(text)
        val pieces = text.split(Regex("(?<=[.!?\u061F\u061B\n])"))
        val chunks = ArrayList<String>()
        val current = StringBuilder()
        for (piece in pieces) {
            if (piece.length > MAX_CHUNK) {
                if (current.isNotEmpty()) {
                    chunks.add(current.toString())
                    current.clear()
                }
                piece.chunked(MAX_CHUNK).forEach { chunks.add(it) }
                continue
            }
            if (current.length + piece.length > MAX_CHUNK) {
                chunks.add(current.toString())
                current.clear()
            }
            current.append(piece)
        }
        if (current.isNotEmpty()) chunks.add(current.toString())
        return chunks
    }

    private suspend fun requestWithRetry(text: String, targetLang: String, sourceLang: String): String? {
        repeat(ATTEMPTS) { attempt ->
            val result = runCatching { request(text, targetLang, sourceLang) }.getOrNull()
            if (!result.isNullOrBlank()) return result
            delay(350L * (attempt + 1))
        }
        return null
    }

    private fun request(text: String, targetLang: String, sourceLang: String): String? {
        val url = "$ENDPOINT?client=gtx&sl=$sourceLang&tl=$targetLang&dt=t"
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = 10_000
            readTimeout = 15_000
            setRequestProperty("Content-Type", "application/x-www-form-urlencoded;charset=UTF-8")
            setRequestProperty("User-Agent", USER_AGENT)
        }
        return try {
            connection.outputStream.use { it.write(("q=" + URLEncoder.encode(text, "UTF-8")).toByteArray(Charsets.UTF_8)) }
            if (connection.responseCode in 200..299) {
                connection.inputStream.bufferedReader().use { it.readText() }.let(::parseTranslatedText)
            } else {
                null
            }
        } finally {
            connection.disconnect()
        }
    }

    private fun parseTranslatedText(json: String): String {
        val sentences = JSONArray(json).getJSONArray(0)
        val builder = StringBuilder()
        for (i in 0 until sentences.length()) {
            val part = sentences.optJSONArray(i) ?: continue
            builder.append(part.optString(0, ""))
        }
        return builder.toString()
    }
}
