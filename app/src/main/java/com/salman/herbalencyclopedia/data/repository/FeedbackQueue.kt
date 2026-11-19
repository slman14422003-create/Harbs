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
    val senderName: String?
)

class FeedbackQueue(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("pending_feedback", Context.MODE_PRIVATE)

    @Synchronized
    fun add(targetType: String, targetId: String, targetName: String, message: String, senderName: String?) {
        val list = all().toMutableList()
        list.add(PendingFeedback(UUID.randomUUID().toString(), targetType, targetId, targetName, message, senderName))
        save(list.takeLast(20))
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
                    senderName = if (o.isNull("sender")) null else o.optString("sender")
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
            )
        }
        prefs.edit().putString("items", array.toString()).apply()
    }
}
