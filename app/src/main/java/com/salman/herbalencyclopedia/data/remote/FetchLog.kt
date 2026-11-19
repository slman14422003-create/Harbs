package com.salman.herbalencyclopedia.data.remote

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object FetchLog {

    enum class Source { GITHUB, FIREBASE, COMPARE }

    data class Entry(
        val time: Long,
        val source: Source,
        val ok: Boolean,
        val title: String,
        val detail: String
    )

    private const val PREFS = "fetch_log"
    private const val KEY = "entries"
    private const val MAX_ENTRIES = 120
    private const val MAX_DETAIL = 900

    private val lock = Any()
    private var loaded = false
    private val _entries = MutableStateFlow<List<Entry>>(emptyList())
    val entries: StateFlow<List<Entry>> = _entries.asStateFlow()

    fun load(context: Context) {
        synchronized(lock) { ensureLoaded(context.applicationContext) }
    }

    fun add(context: Context, source: Source, ok: Boolean, title: String, detail: String) {
        val app = context.applicationContext
        synchronized(lock) {
            ensureLoaded(app)
            val entry = Entry(System.currentTimeMillis(), source, ok, title, detail.take(MAX_DETAIL))
            val next = (listOf(entry) + _entries.value).take(MAX_ENTRIES)
            _entries.value = next
            persist(app, next)
        }
    }

    fun clear(context: Context) {
        val app = context.applicationContext
        synchronized(lock) {
            ensureLoaded(app)
            _entries.value = emptyList()
            app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(KEY).apply()
        }
    }

    fun asText(): String {
        val formatter = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
        return _entries.value.joinToString("\n\n") { e ->
            val mark = if (e.ok) "OK" else "FAIL"
            "[${formatter.format(Date(e.time))}] [${e.source.name}] [$mark] ${e.title}\n${e.detail}"
        }
    }

    private fun ensureLoaded(app: Context) {
        if (loaded) return
        loaded = true
        val raw = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null) ?: return
        val parsed = try {
            val array = JSONArray(raw)
            (0 until array.length()).mapNotNull { index ->
                val o = array.optJSONObject(index) ?: return@mapNotNull null
                val source = try {
                    Source.valueOf(o.optString("s"))
                } catch (_: IllegalArgumentException) {
                    Source.GITHUB
                }
                Entry(
                    time = o.optLong("t"),
                    source = source,
                    ok = o.optBoolean("ok"),
                    title = o.optString("title"),
                    detail = o.optString("detail")
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
        _entries.value = parsed
    }

    private fun persist(app: Context, list: List<Entry>) {
        val array = JSONArray()
        list.forEach { e ->
            array.put(
                JSONObject()
                    .put("t", e.time)
                    .put("s", e.source.name)
                    .put("ok", e.ok)
                    .put("title", e.title)
                    .put("detail", e.detail)
            )
        }
        app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, array.toString()).apply()
    }
}
