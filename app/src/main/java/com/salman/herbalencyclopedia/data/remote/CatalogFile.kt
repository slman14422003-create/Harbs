package com.salman.herbalencyclopedia.data.remote

import android.content.Context
import android.net.Uri
import com.salman.herbalencyclopedia.data.model.Blend
import com.salman.herbalencyclopedia.data.model.Category
import com.salman.herbalencyclopedia.data.model.Herb
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

object CatalogFile {
    const val MAX_BYTES = 30 * 1024 * 1024

    class CatalogData(
        val categories: List<Category>,
        val herbs: List<Herb>,
        val blends: List<Blend>
    )

    class Inspection(
        val ok: Boolean,
        val reason: String = "",
        val herbs: Int = 0,
        val categories: Int = 0,
        val blends: Int = 0,
        val skippedHerbs: Int = 0,
        val orphanHerbs: Int = 0
    )

    suspend fun read(context: Context, uri: Uri): String? = withContext(Dispatchers.IO) {
        runCatching {
            context.applicationContext.contentResolver.openInputStream(uri)?.use { input ->
                val out = java.io.ByteArrayOutputStream()
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    out.write(buffer, 0, n)
                    if (out.size() > MAX_BYTES) return@runCatching null
                }
                String(out.toByteArray(), Charsets.UTF_8)
            }
        }.getOrNull()
    }

    fun inspect(body: String): Inspection {
        val text = body.trim().removePrefix("\uFEFF").trim()
        if (text.isEmpty()) return Inspection(false, "الملف فارغ")
        if (text.startsWith("<")) return Inspection(false, "الملف صفحة HTML وليس JSON")
        if (text.startsWith("version https://git-lfs")) return Inspection(false, "الملف مؤشر Git LFS وليس الملف الفعلي")
        val root = try {
            JSONObject(text)
        } catch (e: JSONException) {
            return Inspection(false, "محتوى الملف ليس JSON صالحاً")
        }
        val rawHerbs = (root.opt("herbs") as? JSONArray)?.length() ?: 0
        if (rawHerbs == 0) return Inspection(false, "مصفوفة herbs غير موجودة أو فارغة")
        val data = try {
            parse(text)
        } catch (e: Exception) {
            return Inspection(false, "الملف لا يحتوي أعشاباً صالحة (id و name مطلوبان)")
        }
        val categoryIds = data.categories.map { it.id }.toSet()
        return Inspection(
            ok = true,
            herbs = data.herbs.size,
            categories = data.categories.size,
            blends = data.blends.size,
            skippedHerbs = rawHerbs - data.herbs.size,
            orphanHerbs = data.herbs.count { it.categoryId != null && it.categoryId !in categoryIds }
        )
    }

    fun parse(json: String): CatalogData {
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
