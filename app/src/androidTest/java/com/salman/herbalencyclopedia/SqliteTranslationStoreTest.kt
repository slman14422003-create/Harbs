package com.salman.herbalencyclopedia

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.salman.herbalencyclopedia.data.translate.SqliteTranslationStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Instrumented (needs a device/emulator): SQLite is not available to plain JVM tests. */
@RunWith(AndroidJUnit4::class)
class SqliteTranslationStoreTest {
    private lateinit var store: SqliteTranslationStore
    private val ctx get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Before fun setUp() { ctx.deleteDatabase(SqliteTranslationStore.DB_NAME); store = SqliteTranslationStore(ctx) }
    @After fun tearDown() { store.close(); ctx.deleteDatabase(SqliteTranslationStore.DB_NAME) }

    @Test fun putThenGet_roundTrips_andMissingIsNull() = runBlocking {
        store.put("k", "ar", "en", "hello", "mlkit")
        assertEquals("hello", store.get("k")!!.text)
        assertNull(store.get("nope"))
    }

    @Test fun put_replacesExistingKey() = runBlocking {
        store.put("k", "ar", "en", "a", "e"); store.put("k", "ar", "en", "b", "e")
        assertEquals("b", store.get("k")!!.text); assertEquals(1L, store.count())
    }

    @Test fun concurrentWritersAndReaders_loseNothing() = runBlocking {
        (0 until 200).map { i -> async(Dispatchers.Default) { store.put("k$i", "ar", "en", "v$i", "e"); store.get("k${i / 2}") } }.awaitAll()
        assertEquals(200L, store.count())
        assertEquals("v77", store.get("k77")!!.text)
    }

    @Test fun reopenedDatabase_keepsRows() = runBlocking {
        store.put("k", "ar", "en", "kept", "e"); store.close()
        assertEquals("kept", SqliteTranslationStore(ctx).get("k")!!.text)
    }
}
