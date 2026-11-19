package com.salman.herbalencyclopedia.data.remote

import android.content.Context
import com.salman.herbalencyclopedia.data.model.Blend
import com.salman.herbalencyclopedia.data.model.Category
import com.salman.herbalencyclopedia.data.model.Herb
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

object CatalogCdn {
    const val OWNER = "slx23m14422003-gif"
    const val REPO = "Harbs"
    const val BRANCH = "main"
    const val FILE = "harbs-backup.json"

    private const val MAX_BYTES = 30 * 1024 * 1024

    private val urls = listOf(
        "https://raw.githubusercontent.com/$OWNER/$REPO/$BRANCH/$FILE",
        "https://cdn.jsdelivr.net/gh/$OWNER/$REPO@$BRANCH/$FILE"
    )

    class CatalogData(
        val categories: List<Category>,
        val herbs: List<Herb>,
        val blends: List<Blend>
    )

    sealed interface Result {
        class Updated(val data: CatalogData) : Result
        data object NotModified : Result
        data object Failed : Result
    }

    suspend fun fetch(context: Context, hasLocalData: Boolean): Result = withContext(Dispatchers.IO) {
        val prefs = context.applicationContext.getSharedPreferences("catalog_cdn", Context.MODE_PRIVATE)
        for (url in urls) {
            val etagKey = "etag:" + url
            val sentEtag = if (hasLocalData) prefs.getString(etagKey, null) else null
            val outcome = runCatching { request(url, sentEtag) }.getOrNull() ?: continue
            when {
                outcome.code == 304 && hasLocalData -> return@withContext Result.NotModified
                outcome.code == 200 && outcome.body != null -> {
                    val data = runCatching { parse(outcome.body) }.getOrNull() ?: continue
                    if (outcome.etag != null) prefs.edit().putString(etagKey, outcome.etag).apply()
                    return@withContext Result.Updated(data)
                }
            }
        }
        Result.Failed
    }

    private class Response(val code: Int, val etag: String?, val body: String?)

    private fun request(url: String, etag: String?): Response {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 8_000
            readTimeout = 20_000
            instanceFollowRedirects = true
            setRequestProperty("Accept", "application/json")
            if (etag != null) setRequestProperty("If-None-Match", etag)
        }
        try {
            val code = connection.responseCode
            if (code == 304) return Response(304, null, null)
            if (code != 200) return Response(code, null, null)
            val length = connection.contentLengthLong
            if (length > MAX_BYTES) return Response(code, null, null)
            val body = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            if (body.length > MAX_BYTES) return Response(code, null, null)
            return Response(code, connection.getHeaderField("ETag"), body)
        } finally {
            connection.disconnect()
        }
    }

    private fun parse(json: String): CatalogData {
        val root = JSONObject(json)
        val categories = root.optJSONArray("categories").objects().mapNotNull { o ->
            val id = o.optString("id")
            if (id.isBlank()) null else Category(id = id, name = o.optString("name"), icon = o.optString("icon").ifBlank { null })
        }
        val herbs = root.optJSONArray("herbs").objects().mapNotNull { o ->
            val id = o.optString("id")
            val name = o.optString("name")
            if (id.isBlank() || name.isBlank()) null else Herb(
                id = id,
                name = name,
                categoryId = o.optString("categoryId").ifBlank { null },
                benefits = o.optString("benefits"),
                warnings = o.optString("warnings"),
                harms = o.optString("harms"),
                usage = o.optString("usage"),
                notes = o.optString("notes"),
                imageUrl = o.optString("imageUrl").ifBlank { null },
                scientificName = o.optString("scientificName")
            )
        }
        val blends = root.optJSONArray("blends").objects().mapNotNull { o ->
            val id = o.optString("id")
            if (id.isBlank()) null else {
                val ids = o.optJSONArray("herbIds")
                val herbIds = if (ids == null) emptyList() else (0 until ids.length()).map { ids.optString(it) }
                Blend(
                    id = id,
                    name = o.optString("name"),
                    herbIds = herbIds,
                    benefits = o.optString("benefits"),
                    usage = o.optString("usage"),
                    warnings = o.optString("warnings"),
                    notes = o.optString("notes"),
                    imageUrl = o.optString("imageUrl").ifBlank { null }
                )
            }
        }
        if (herbs.isEmpty()) error("empty catalog")
        return CatalogData(categories, herbs, blends)
    }

    private fun JSONArray?.objects(): List<JSONObject> {
        if (this == null) return emptyList()
        return (0 until length()).mapNotNull { optJSONObject(it) }
    }
}
