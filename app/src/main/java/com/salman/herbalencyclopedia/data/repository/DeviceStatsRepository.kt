package com.salman.herbalencyclopedia.data.repository

import com.google.firebase.Timestamp
import com.google.firebase.firestore.AggregateSource
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.Source
import kotlinx.coroutines.tasks.await
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

class DeviceStatsRepository(
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance()
) {
    private class PublicDevice(val firstSeen: Date?, val lastSeen: Date?)

    private var cache: List<PublicDevice>? = null
    private var cacheAt = 0L

    private fun collection() = db.collection("devices")

    suspend fun pingDevice(deviceId: String, edition: String = "public", versionName: String = "", versionCode: Int = 0, first: Boolean = false) {
        val data: HashMap<String, Any> = hashMapOf(
            "last_seen" to FieldValue.serverTimestamp(),
            "edition" to edition,
            "app_version" to versionName.take(50),
            "version_code" to versionCode
        )
        val ref = collection().document(deviceId)
        // first_seen may only be written when the document is created (enforced by firestore.rules).
        db.runTransaction { tx ->
            val exists = tx.get(ref).exists()
            if (!exists) {
                data["first_seen"] = FieldValue.serverTimestamp()
                tx.set(ref, data)
            } else {
                tx.update(ref, data)
            }
            null
        }.await()
    }

    private suspend fun publicDevices(force: Boolean = false): List<PublicDevice> {
        val cached = cache
        if (!force && cached != null && System.currentTimeMillis() - cacheAt < 20_000L) return cached
        val snapshot = collection().limit(20000).get(Source.SERVER).await()
        val list = snapshot.documents
            .filter { it.getString("edition") != "full" }
            .map { doc ->
                PublicDevice(
                    (doc.get("first_seen") as? Timestamp)?.toDate(),
                    (doc.get("last_seen") as? Timestamp)?.toDate()
                )
            }
        cache = list
        cacheAt = System.currentTimeMillis()
        return list
    }

    suspend fun totalDeviceCount(): Long = try {
        publicDevices(force = true).size.toLong()
    } catch (e: Exception) {
        collection().count().get(AggregateSource.SERVER).await().count
    }

    suspend fun activeDeviceCount(sinceDays: Int = 7): Long {
        val cutoff = Timestamp(Date(System.currentTimeMillis() - TimeUnit.DAYS.toMillis(sinceDays.toLong())))
        return try {
            publicDevices().count { d ->
                val seen = d.lastSeen ?: d.firstSeen
                seen != null && !seen.before(cutoff.toDate())
            }.toLong()
        } catch (e: Exception) {
            collection().whereGreaterThanOrEqualTo("last_seen", cutoff)
                .count().get(AggregateSource.SERVER).await().count
        }
    }

    suspend fun dailyNewDeviceCounts(days: Int = 14): List<Pair<String, Int>> {
        val formatter = java.text.SimpleDateFormat("yyyy-MM-dd", Locale.US)

        fun startOfDay(cal: Calendar) = (cal.clone() as Calendar).apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }

        val today = startOfDay(Calendar.getInstance())
        val cutoffCal = (today.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -(days - 1)) }

        val counts = LinkedHashMap<String, Int>()
        val cursor = cutoffCal.clone() as Calendar
        while (!cursor.after(today)) {
            counts[formatter.format(cursor.time)] = 0
            cursor.add(Calendar.DAY_OF_YEAR, 1)
        }
        val firstSeenDates: List<Date> = try {
            publicDevices().mapNotNull { it.firstSeen }
        } catch (e: Exception) {
            collection()
                .whereGreaterThanOrEqualTo("first_seen", Timestamp(cutoffCal.time))
                .get(Source.SERVER).await()
                .documents.mapNotNull { (it.get("first_seen") as? Timestamp)?.toDate() }
        }
        firstSeenDates.forEach { first ->
            if (first.before(cutoffCal.time)) return@forEach
            val key = formatter.format(first)
            if (counts.containsKey(key)) counts[key] = (counts[key] ?: 0) + 1
        }
        return counts.toList()
    }
}
