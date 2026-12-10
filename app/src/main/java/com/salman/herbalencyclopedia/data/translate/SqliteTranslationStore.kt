package com.salman.herbalencyclopedia.data.translate

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Incremental machine-translation cache on framework SQLite: one row per text, written individually
 * (no full-file rewrite). WAL mode lets readers run while a writer commits; SQLiteOpenHelper serialises writers,
 * and every statement is atomic, so concurrent translate() calls cannot corrupt or lose each other's rows.
 */
class SqliteTranslationStore(context: Context) :
    SQLiteOpenHelper(context.applicationContext, DB_NAME, null, DB_VERSION), TranslationStore {

    init { setWriteAheadLoggingEnabled(true) }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE translations(" +
                "cache_key TEXT PRIMARY KEY NOT NULL, source_lang TEXT NOT NULL, target_lang TEXT NOT NULL, " +
                "translated TEXT NOT NULL, engine TEXT NOT NULL, created_at INTEGER NOT NULL)"
        )
        db.execSQL("CREATE INDEX idx_translations_created ON translations(created_at)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // Cache only: safe to rebuild.
        db.execSQL("DROP TABLE IF EXISTS translations")
        onCreate(db)
    }

    override suspend fun get(key: String): StoredTranslation? = withContext(Dispatchers.IO) {
        readableDatabase.query(
            "translations", arrayOf("translated", "engine"), "cache_key = ?", arrayOf(key), null, null, null
        ).use { c -> if (c.moveToFirst()) StoredTranslation(c.getString(0), c.getString(1)) else null }
    }

    override suspend fun put(key: String, sourceLang: String, targetLang: String, text: String, engine: String) {
        withContext(Dispatchers.IO) {
            val values = ContentValues().apply {
                put("cache_key", key); put("source_lang", sourceLang); put("target_lang", targetLang)
                put("translated", text); put("engine", engine); put("created_at", System.currentTimeMillis())
            }
            val db = writableDatabase
            db.insertWithOnConflict("translations", null, values, SQLiteDatabase.CONFLICT_REPLACE)
            trimTo(db, MAX_ROWS)
        }
    }

    suspend fun count(): Long = withContext(Dispatchers.IO) {
        readableDatabase.rawQuery("SELECT COUNT(*) FROM translations", null).use { c -> if (c.moveToFirst()) c.getLong(0) else 0L }
    }

    private fun trimTo(db: SQLiteDatabase, max: Int) {
        db.execSQL(
            "DELETE FROM translations WHERE cache_key IN (SELECT cache_key FROM translations " +
                "ORDER BY created_at ASC LIMIT MAX((SELECT COUNT(*) FROM translations) - ?, 0))",
            arrayOf<Any>(max)
        )
    }

    companion object {
        const val DB_NAME = "translations.db"
        const val DB_VERSION = 1
        const val MAX_ROWS = 20_000
    }
}
