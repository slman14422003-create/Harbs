package com.salman.herbalencyclopedia.data.repository

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class PendingFeedback(
    val id: String,
    val targetType: String,
    val targetId: String,
    val targetName: String,
    val message: String,
    val senderName: String?,
    val createdAtMs: Long = 0L
)

class FeedbackQueue(context: Context) {
    private companion object { const val MAX_PENDING = 50 }

    private val prefs = context.applicationContext.getSharedPreferences("pending_feedback", Context.MODE_PRIVATE)

    /**
     * Persists a feedback item before any network attempt so nothing is lost. An identical item that is
     * still pending is returned instead of being added again (no duplicate submissions).
     */
    @Synchronized
    fun add(targetType: String, targetId: String, targetName: String, message: String, senderName: String?): PendingFeedback {
        val list = all().toMutableList()
        list.firstOrNull { it.targetType == targetType && it.targetId == targetId && it.message == message }?.let { return it }
        val item = PendingFeedback(
            UUID.randomUUID().toString(), targetType, targetId, targetName, message, senderName,
            System.currentTimeMillis()
        )
        list.add(item)
        save(list.takeLast(MAX_PENDING))
        return item
    }

    @Synchronized
    fun all(): List<PendingFeedback> {
        val raw = prefs.getString("items", null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            (0 until array.length()).map { i ->
                val o = array.getJSONObject(i)
                PendingFeedback(
                    id = o.getString("id"),
                    targetType = o.optString("type"),
                    targetId = o.optString("tid"),
                    targetName = o.optString("tname"),
                    message = o.optString("msg"),
                    senderName = if (o.isNull("sender")) null else o.optString("sender"),
                    createdAtMs = o.optLong("at", 0L).let { if (it > 0L) it else System.currentTimeMillis() }
                )
            }
        }.getOrDefault(emptyList())
    }

    @Synchronized
    fun remove(id: String) {
        save(all().filter { it.id != id })
    }

    private fun save(list: List<PendingFeedback>) {
        val array = JSONArray()
        list.forEach {
            array.put(
                JSONObject()
                    .put("id", it.id)
                    .put("type", it.targetType)
                    .put("tid", it.targetId)
                    .put("tname", it.targetName)
                    .put("msg", it.message)
                    .put("sender", it.senderName ?: JSONObject.NULL)
                    .put("at", it.createdAtMs)
            )
        }
        // commit() so a queued item survives an immediate process death.
        prefs.edit().putString("items", array.toString()).commit()
    }
}
