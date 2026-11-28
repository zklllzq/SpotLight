package com.xmankevin.lightspot.data.prefs

import androidx.test.core.app.ApplicationProvider
import android.content.Context
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.prefs.core.JsonPreferenceStore
import com.xmankevin.lightspot.data.prefs.sql.ListSqlStore
import io.mockk.clearMocks
import io.mockk.coVerify
import io.mockk.spyk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

@RunWith(RobolectricTestRunner::class)
class FeedItemsSqlStoreReadAllTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val legacyDir = File(context.cacheDir, "feed-items-readall-test").apply { mkdirs() }
    private val db = spyk(ListSqlStore(context))
    private val store = newStore()

    /** 同库新实例没有整表缓存，等同冷启动进程里的第一次读。 */
    private fun newStore() = FeedItemsSqlStore(
        db = db,
        legacyFiles = FeedCacheItemsFileStore(legacyDir, JsonPreferenceStore.sharedJson),
        readLegacyPreferencesItems = { emptyList() },
        clearLegacyPreferencesItems = {},
    )

    @After
    fun tearDown() {
        db.close()
        context.deleteDatabase(ListSqlStore.DB_NAME)
        legacyDir.deleteRecursively()
    }

    private fun item(id: String) = FeedItem(
        title = "t$id",
        link = "https://example.com/$id",
        description = "",
        pubDate = "",
        source = "src",
    )

    @Test
    fun concurrentColdReads_shareOneQuery() = runBlocking {
        val list = listOf(item("a"), item("b"), item("c"))
        store.replaceAll(list)
        val cold = newStore().apply { firstSeenByLink() }
        clearMocks(db, answers = false, recordedCalls = true)

        val results = (1..12).map { async(Dispatchers.Default) { cold.readAll() } }.awaitAll()

        results.forEach { assertEquals(list, it) }
        coVerify(exactly = 1) { db.query<List<FeedItem>>(any()) }
    }

    @Test
    fun writeAfterRead_nextReadSeesNewRevision() = runBlocking {
        store.replaceAll(listOf(item("a")))
        assertEquals(listOf(item("a")), store.readAll())

        val next = listOf(item("b"), item("a"))
        store.replaceAll(next)

        assertEquals(next, store.readAll())
    }

    @Test
    fun readAfterOwnWrite_servedFromWrittenList_noRequery() = runBlocking {
        store.replaceAll(listOf(item("a")))
        store.readAll()
        val next = listOf(item("b"), item("a"), item("b"))
        clearMocks(db, answers = false, recordedCalls = true)

        store.replaceAll(next)

        assertEquals(listOf(item("b"), item("a")), store.readAll())
        coVerify(exactly = 0) { db.query<Any>(any()) }
    }

    @Test
    fun observerWokenByCommit_servedFromPendingList_noRequery() = runBlocking {
        store.replaceAll(listOf(item("a")))
        store.readAll()
        val seen = Channel<List<FeedItem>>(Channel.UNLIMITED)
        val collector = launch(Dispatchers.Default) { store.observeAll().collect { seen.send(it) } }
        assertEquals(listOf(item("a")), seen.receive())
        clearMocks(db, answers = false, recordedCalls = true)

        val next = listOf(item("b"), item("a"))
        store.replaceAll(next)

        assertEquals(next, withTimeout(5_000) { seen.receive() })
        collector.cancel()
        coVerify(exactly = 0) { db.query<Any>(any()) }
    }

    @Test
    fun writeAgainstKnownList_persistsChangesOrderAndDeletes() = runBlocking {
        store.replaceAll(listOf(item("a"), item("b"), item("c")))
        store.readAll()
        val edited = item("b").copy(title = "edited")

        store.replaceAll(listOf(item("d"), edited, item("a")))

        assertEquals(listOf(item("d"), edited, item("a")), newStore().readAll())
    }

    @Test
    fun firstWriteWithoutKnownList_stillReplacesStoredRows() = runBlocking {
        store.replaceAll(listOf(item("a"), item("b")))
        val fresh = newStore().apply { firstSeenByLink() }

        fresh.replaceAll(listOf(item("c"), item("a")))

        assertEquals(listOf(item("c"), item("a")), newStore().readAll())
    }

    @Test
    fun readAfterClear_isEmpty_noRequery() = runBlocking {
        store.replaceAll(listOf(item("a"), item("b")))
        clearMocks(db, answers = false, recordedCalls = true)

        store.clear()

        assertEquals(emptyList<FeedItem>(), store.readAll())
        coVerify(exactly = 0) { db.query<Any>(any()) }
    }

    @Test
    fun links_followListOrderWithoutDecodingBodies() = runBlocking {
        val list = listOf(item("c"), item("a"), item("b"))
        store.replaceAll(list)

        assertEquals(list.map { it.link }, store.links())
    }

    @Test
    fun links_reuseCachedSnapshotForSameRevision() = runBlocking {
        store.replaceAll(listOf(item("a"), item("b")))
        store.readAll()
        clearMocks(db, answers = false, recordedCalls = true)

        assertEquals(listOf("https://example.com/a", "https://example.com/b"), store.links())
        coVerify(exactly = 0) { db.query<Any>(any()) }
    }
}
