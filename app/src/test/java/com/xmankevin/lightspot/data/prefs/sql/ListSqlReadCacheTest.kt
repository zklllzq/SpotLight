package com.xmankevin.lightspot.data.prefs.sql

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class ListSqlReadCacheTest {

    private val app: Application get() = ApplicationProvider.getApplicationContext()

    @Test
    fun sameRevision_readsOnce_writeRereads() = runBlocking {
        val db = ListSqlStore(app)
        db.edit(listOf("ns")) { it.upsert("ns", "a", "1", ord = 0) }
        var reads = 0
        val cache = db.sharedRead(listOf("ns")) { tx -> reads++; tx.rows("ns").map { it.key } }

        val results = (1..5).map { async { cache.get() } }.awaitAll() + listOf(cache.observe().first())
        assertEquals(1, reads)
        results.forEach { assertSame(results.first(), it) }

        db.edit(listOf("ns")) { it.upsert("ns", "b", "2", ord = 1) }
        assertEquals(listOf("a", "b"), cache.get())
        assertEquals(2, reads)

        db.edit(listOf("other")) { it.upsert("other", "x") }
        cache.get()
        assertEquals(2, reads)
    }

    @Test
    fun orderedKeys_followOrdAndLimit() = runBlocking {
        val db = ListSqlStore(app)
        db.edit(listOf("o")) { tx ->
            tx.upsert("o", "c", ord = 0)
            tx.upsert("o", "a", ord = 2)
            tx.upsert("o", "b", ord = 0)
        }
        db.query { tx ->
            assertEquals(tx.rows("o").map { it.key }, tx.orderedKeys("o"))
            assertEquals(listOf("b", "c", "a"), tx.orderedKeys("o"))
            assertEquals(listOf("b", "c"), tx.orderedKeys("o", limit = 2))
        }
    }

    @Test
    fun rows_batchedMatchesSingleQuery_inQueryAndInEdit() = assertRowsBatchedMatchesSingleQuery()

    @Test
    @Config(sdk = [35])
    fun rows_batchedMatchesSingleQuery_readOnlySnapshot() = assertRowsBatchedMatchesSingleQuery()

    private fun assertRowsBatchedMatchesSingleQuery() = runBlocking {
        val db = ListSqlStore(app)
        db.edit(listOf("big", "other")) { tx ->
            (0 until 700).forEach { tx.upsert("big", "k${700 - it}", "v$it", ts = it.toLong(), ord = (it % 3).toLong() * if (it < 400) 0 else 1) }
            tx.upsert("big", "neg", null, ord = -5)
            tx.upsert("other", "x", "y")
        }
        val expected = db.readableDatabase
            .rawQuery("SELECT k, ord, ts, v FROM entry WHERE ns = ? ORDER BY ord, k", arrayOf("big"))
            .use { c ->
                buildList {
                    while (c.moveToNext()) add(SqlRow(c.getString(0), c.getLong(1), c.getLong(2), if (c.isNull(3)) null else c.getString(3)))
                }
            }
        assertEquals(701, expected.size)
        assertEquals(expected, db.query { it.rows("big") })
        assertEquals(expected, db.edit(emptyList()) { it.rows("big") })
        assertEquals(emptyList<SqlRow>(), db.query { it.rows("missing") })
    }

    @Test
    fun rowsFor_onlyStoredKeysInRowsOrder() = runBlocking {
        val db = ListSqlStore(app)
        db.edit(listOf("r")) { tx ->
            (0 until 600).forEach { tx.upsert("r", "k$it", "v$it", ts = it.toLong(), ord = (600 - it).toLong()) }
        }
        val wanted = (0 until 600 step 2).map { "k$it" } + "missing"
        db.query { tx ->
            val expected = tx.rows("r").filter { it.key in wanted }
            assertEquals(expected, tx.rowsFor("r", wanted))
        }
    }
}
