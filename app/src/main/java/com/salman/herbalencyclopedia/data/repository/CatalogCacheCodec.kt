package com.salman.herbalencyclopedia.data.repository

import com.google.gson.stream.JsonReader
import com.google.gson.stream.JsonToken
import com.google.gson.stream.JsonWriter
import com.salman.herbalencyclopedia.data.model.Blend
import com.salman.herbalencyclopedia.data.model.Category
import com.salman.herbalencyclopedia.data.model.Herb
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStreamReader
import java.io.OutputStreamWriter

data class CatalogSnapshot(
    val herbs: List<Herb>,
    val categories: List<Category>,
    val blends: List<Blend>,
    val lastSyncAt: Long,
    val maxHerbUpdatedAt: Long = 0L
)

sealed class CatalogCacheRead {
    data class Ok(val snapshot: CatalogSnapshot) : CatalogCacheRead()
    object Missing : CatalogCacheRead()
    data class Corrupt(val reason: String, val cause: Throwable? = null) : CatalogCacheRead()
}

sealed class HerbPageScan {
    data class Done(val herbCount: Int) : HerbPageScan()
    object Missing : HerbPageScan()
    data class Corrupt(val reason: String) : HerbPageScan()
}

class CatalogCacheCorruptException(message: String, cause: Throwable? = null) : IOException(message, cause)

object CatalogCacheCodec {
    const val FORMAT_VERSION = 2
    const val MAX_FILE_BYTES = 64L * 1024 * 1024
    const val MAX_RECORDS_PER_SECTION = 50_000
    const val MAX_STRING_CHARS = 1_000_000
    const val MAX_BLEND_HERBS = 5_000
    const val DEFAULT_PAGE_SIZE = 200

    fun write(target: File, snapshot: CatalogSnapshot) {
        val parent = target.absoluteFile.parentFile ?: throw IOException("no parent directory for ${target.path}")
        if (!parent.exists() && !parent.mkdirs()) throw IOException("cannot create ${parent.path}")
        val temp = File(parent, target.name + ".tmp")
        try {
            FileOutputStream(temp).use { out ->
                val writer = JsonWriter(OutputStreamWriter(out.buffered(64 * 1024), Charsets.UTF_8))
                writer.setLenient(false)
                writeSnapshot(writer, snapshot)
                writer.flush()
                out.fd.sync()
            }
            if (temp.length() > MAX_FILE_BYTES) {
                throw IOException("catalog cache would exceed $MAX_FILE_BYTES bytes (${temp.length()})")
            }
            if (!temp.renameTo(target)) {
                temp.copyTo(target, overwrite = true)
                temp.delete()
            }
        } catch (t: Throwable) {
            temp.delete()
            throw t
        }
    }

    fun read(file: File): CatalogCacheRead {
        if (!file.exists()) return CatalogCacheRead.Missing
        val length = file.length()
        if (length == 0L) return CatalogCacheRead.Corrupt("empty file")
        if (length > MAX_FILE_BYTES) return CatalogCacheRead.Corrupt("file too large: $length bytes")
        return try {
            CatalogCacheRead.Ok(open(file) { readSnapshot(it) })
        } catch (e: CatalogCacheCorruptException) {
            CatalogCacheRead.Corrupt(e.message ?: "corrupt", e)
        } catch (e: com.google.gson.stream.MalformedJsonException) {
            CatalogCacheRead.Corrupt("malformed json: ${e.message}", e)
        } catch (e: com.google.gson.JsonParseException) {
            CatalogCacheRead.Corrupt("malformed json: ${e.message}", e)
        } catch (e: java.io.EOFException) {
            CatalogCacheRead.Corrupt("truncated file", e)
        } catch (e: IllegalStateException) {
            CatalogCacheRead.Corrupt("unexpected json structure: ${e.message}", e)
        } catch (e: NumberFormatException) {
            CatalogCacheRead.Corrupt("bad number: ${e.message}", e)
        }
    }

    fun forEachHerbPage(file: File, pageSize: Int = DEFAULT_PAGE_SIZE, onPage: (List<Herb>) -> Unit): HerbPageScan {
        require(pageSize in 1..MAX_RECORDS_PER_SECTION) { "pageSize out of range: $pageSize" }
        if (!file.exists()) return HerbPageScan.Missing
        if (file.length() == 0L || file.length() > MAX_FILE_BYTES) return HerbPageScan.Corrupt("bad file size ${file.length()}")
        return try {
            val count = open(file) { reader ->
                val meta = Meta()
                reader.beginObject()
                var herbsSeen = false
                var buffer = ArrayList<Herb>(pageSize)
                var total = 0
                while (reader.hasNext()) {
                    val key = reader.nextName()
                    if (key == "herbs") {
                        herbsSeen = true
                        reader.beginArray()
                        while (reader.hasNext()) {
                            if (++total > MAX_RECORDS_PER_SECTION) throw CatalogCacheCorruptException("too many herbs")
                            buffer.add(readHerb(reader))
                            if (buffer.size == pageSize) {
                                onPage(buffer)
                                buffer = ArrayList(pageSize)
                            }
                        }
                        reader.endArray()
                    } else if (!readMetaKey(reader, key, meta)) {
                        reader.skipValue()
                    }
                }
                reader.endObject()
                requireEnd(reader)
                if (!herbsSeen) throw CatalogCacheCorruptException("missing herbs")
                meta.herbCount?.let { if (it != total) throw CatalogCacheCorruptException("herb_count $it != $total") }
                if (buffer.isNotEmpty()) onPage(buffer)
                total
            }
            HerbPageScan.Done(count)
        } catch (e: CatalogCacheCorruptException) {
            HerbPageScan.Corrupt(e.message ?: "corrupt")
        } catch (e: com.google.gson.stream.MalformedJsonException) {
            HerbPageScan.Corrupt("malformed json: ${e.message}")
        } catch (e: java.io.EOFException) {
            HerbPageScan.Corrupt("truncated file")
        } catch (e: IllegalStateException) {
            HerbPageScan.Corrupt("unexpected json structure: ${e.message}")
        }
    }

    private class Meta {
        var lastSyncAt: Long = 0L
        var maxUpdatedAt: Long = 0L
        var herbCount: Int? = null
        var categoryCount: Int? = null
        var blendCount: Int? = null
    }

    private fun <T> open(file: File, block: (JsonReader) -> T): T =
        JsonReader(InputStreamReader(FileInputStream(file).buffered(64 * 1024), Charsets.UTF_8)).use { reader ->
            reader.isLenient = false
            block(reader)
        }

    private fun writeSnapshot(w: JsonWriter, s: CatalogSnapshot) {
        w.beginObject()
        w.name("format").value(FORMAT_VERSION.toLong())
        w.name("last_sync_at").value(s.lastSyncAt)
        w.name("max_updated_at").value(s.maxHerbUpdatedAt)
        w.name("herb_count").value(s.herbs.size.toLong())
        w.name("category_count").value(s.categories.size.toLong())
        w.name("blend_count").value(s.blends.size.toLong())
        w.name("herbs").beginArray()
        s.herbs.forEach { writeHerb(w, it) }
        w.endArray()
        w.name("categories").beginArray()
        s.categories.forEach { writeCategory(w, it) }
        w.endArray()
        w.name("blends").beginArray()
        s.blends.forEach { writeBlend(w, it) }
        w.endArray()
        w.endObject()
    }

    private fun writeHerb(w: JsonWriter, h: Herb) {
        w.beginObject()
        w.name("id").value(h.id)
        w.name("name").value(h.name)
        h.categoryId?.let { w.name("category_id").value(it) }
        w.name("benefits").value(h.benefits)
        w.name("warnings").value(h.warnings)
        w.name("harms").value(h.harms)
        w.name("usage").value(h.usage)
        w.name("notes").value(h.notes)
        h.imageUrl?.let { w.name("image_url").value(it) }
        w.name("scientific_name").value(h.scientificName)
        if (h.seasons.isNotEmpty()) {
            w.name("seasons").beginArray()
            h.seasons.forEach { w.value(it) }
            w.endArray()
        }
        w.endObject()
    }

    private fun writeCategory(w: JsonWriter, c: Category) {
        w.beginObject()
        w.name("id").value(c.id)
        w.name("name").value(c.name)
        c.icon?.let { w.name("icon").value(it) }
        w.endObject()
    }

    private fun writeBlend(w: JsonWriter, b: Blend) {
        w.beginObject()
        w.name("id").value(b.id)
        w.name("name").value(b.name)
        w.name("herb_ids").beginArray()
        b.herbIds.forEach { w.value(it) }
        w.endArray()
        w.name("benefits").value(b.benefits)
        w.name("usage").value(b.usage)
        w.name("warnings").value(b.warnings)
        w.name("notes").value(b.notes)
        b.imageUrl?.let { w.name("image_url").value(it) }
        w.endObject()
    }

    private fun readSnapshot(r: JsonReader): CatalogSnapshot {
        val meta = Meta()
        var herbs: List<Herb>? = null
        var categories: List<Category>? = null
        var blends: List<Blend>? = null
        r.beginObject()
        while (r.hasNext()) {
            when (val key = r.nextName()) {
                "herbs" -> herbs = readArray(r, ::readHerb)
                "categories" -> categories = readArray(r, ::readCategory)
                "blends" -> blends = readArray(r, ::readBlend)
                else -> if (!readMetaKey(r, key, meta)) r.skipValue()
            }
        }
        r.endObject()
        requireEnd(r)
        if (herbs == null || categories == null || blends == null) {
            throw CatalogCacheCorruptException("missing section")
        }
        meta.herbCount?.let { if (it != herbs.size) throw CatalogCacheCorruptException("herb_count $it != ${herbs.size}") }
        meta.categoryCount?.let { if (it != categories.size) throw CatalogCacheCorruptException("category_count $it != ${categories.size}") }
        meta.blendCount?.let { if (it != blends.size) throw CatalogCacheCorruptException("blend_count $it != ${blends.size}") }
        return CatalogSnapshot(herbs, categories, blends, meta.lastSyncAt, meta.maxUpdatedAt)
    }

    private fun readMetaKey(r: JsonReader, key: String, meta: Meta): Boolean {
        when (key) {
            "last_sync_at" -> meta.lastSyncAt = readLong(r)
            "max_updated_at" -> meta.maxUpdatedAt = readLong(r)
            "herb_count" -> meta.herbCount = readCount(r)
            "category_count" -> meta.categoryCount = readCount(r)
            "blend_count" -> meta.blendCount = readCount(r)
            "format" -> {
                val v = readLong(r)
                if (v > FORMAT_VERSION) throw CatalogCacheCorruptException("unsupported format $v")
            }
            else -> return false
        }
        return true
    }

    private fun requireEnd(r: JsonReader) {
        if (r.peek() != JsonToken.END_DOCUMENT) throw CatalogCacheCorruptException("trailing data")
    }

    private fun <T> readArray(r: JsonReader, item: (JsonReader) -> T): List<T> {
        r.beginArray()
        val out = ArrayList<T>()
        while (r.hasNext()) {
            if (out.size >= MAX_RECORDS_PER_SECTION) throw CatalogCacheCorruptException("too many records")
            out.add(item(r))
        }
        r.endArray()
        return out
    }

    private fun readLong(r: JsonReader): Long = when (r.peek()) {
        JsonToken.NULL -> { r.nextNull(); 0L }
        JsonToken.NUMBER, JsonToken.STRING -> r.nextLong()
        else -> throw CatalogCacheCorruptException("expected number")
    }

    private fun readCount(r: JsonReader): Int {
        val v = readLong(r)
        if (v < 0 || v > MAX_RECORDS_PER_SECTION) throw CatalogCacheCorruptException("bad count $v")
        return v.toInt()
    }

    private fun readString(r: JsonReader): String = when (r.peek()) {
        JsonToken.NULL -> { r.nextNull(); "" }
        JsonToken.STRING, JsonToken.NUMBER, JsonToken.BOOLEAN -> {
            val s = if (r.peek() == JsonToken.BOOLEAN) r.nextBoolean().toString() else r.nextString()
            if (s.length > MAX_STRING_CHARS) throw CatalogCacheCorruptException("string too long: ${s.length}")
            s
        }
        else -> throw CatalogCacheCorruptException("expected string")
    }

    private fun readHerb(r: JsonReader): Herb {
        var id = ""; var name = ""; var cat = ""; var benefits = ""; var warnings = ""
        var harms = ""; var usage = ""; var notes = ""; var image = ""; var sci = ""
        var seasons: List<String> = emptyList()
        r.beginObject()
        while (r.hasNext()) {
            when (r.nextName()) {
                "id" -> id = readString(r)
                "name" -> name = readString(r)
                "category_id" -> cat = readString(r)
                "benefits" -> benefits = readString(r)
                "warnings" -> warnings = readString(r)
                "harms" -> harms = readString(r)
                "usage" -> usage = readString(r)
                "notes" -> notes = readString(r)
                "image_url" -> image = readString(r)
                "scientific_name" -> sci = readString(r)
                "seasons" -> {
                    if (r.peek() == JsonToken.NULL) {
                        r.nextNull()
                    } else {
                        r.beginArray()
                        val list = ArrayList<String>()
                        while (r.hasNext()) {
                            if (list.size >= 8) throw CatalogCacheCorruptException("too many seasons")
                            list.add(readString(r))
                        }
                        r.endArray()
                        seasons = list
                    }
                }
                else -> r.skipValue()
            }
        }
        r.endObject()
        return Herb(
            id = id, name = name, categoryId = cat.ifBlank { null }, benefits = benefits,
            warnings = warnings, harms = harms, usage = usage, notes = notes,
            imageUrl = image.ifBlank { null }, scientificName = sci, seasons = seasons
        )
    }

    private fun readCategory(r: JsonReader): Category {
        var id = ""; var name = ""; var icon = ""
        r.beginObject()
        while (r.hasNext()) {
            when (r.nextName()) {
                "id" -> id = readString(r)
                "name" -> name = readString(r)
                "icon" -> icon = readString(r)
                else -> r.skipValue()
            }
        }
        r.endObject()
        return Category(id = id, name = name, icon = icon.ifBlank { null })
    }

    private fun readBlend(r: JsonReader): Blend {
        var id = ""; var name = ""; var benefits = ""; var usage = ""
        var warnings = ""; var notes = ""; var image = ""
        var herbIds: List<String> = emptyList()
        r.beginObject()
        while (r.hasNext()) {
            when (r.nextName()) {
                "id" -> id = readString(r)
                "name" -> name = readString(r)
                "herb_ids" -> {
                    if (r.peek() == JsonToken.NULL) {
                        r.nextNull()
                    } else {
                        r.beginArray()
                        val ids = ArrayList<String>()
                        while (r.hasNext()) {
                            if (ids.size >= MAX_BLEND_HERBS) throw CatalogCacheCorruptException("too many herb ids in blend")
                            ids.add(readString(r))
                        }
                        r.endArray()
                        herbIds = ids
                    }
                }
                "benefits" -> benefits = readString(r)
                "usage" -> usage = readString(r)
                "warnings" -> warnings = readString(r)
                "notes" -> notes = readString(r)
                "image_url" -> image = readString(r)
                else -> r.skipValue()
            }
        }
        r.endObject()
        return Blend(
            id = id, name = name, herbIds = herbIds, benefits = benefits, usage = usage,
            warnings = warnings, notes = notes, imageUrl = image.ifBlank { null }
        )
    }
}
