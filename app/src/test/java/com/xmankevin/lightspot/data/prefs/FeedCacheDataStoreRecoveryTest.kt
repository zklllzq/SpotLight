package com.xmankevin.lightspot.data.prefs

import kotlinx.serialization.builtins.ListSerializer

import androidx.test.core.app.ApplicationProvider
import com.xmankevin.lightspot.data.json.LightSpotJsonEngine
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.prefs.sql.ListSqlStore
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** 资讯列表行存储：拒写空表、旧 JSON 文件（含 .bak 恢复）一次性导入、firstSeen 保留、顺序与前缀读。 */
@RunWith(RobolectricTestRunner::class)
class FeedCacheDataStoreRecoveryTest {

    private lateinit var ctx: android.content.Context
    private lateinit var filesDir: File

    @Before
    fun setUp() {
        ctx = ApplicationProvider.getApplicationContext()
        filesDir = ctx.filesDir
        listOf(
            "feed_cache_items_v2.json",
            "feed_cache_items_v2.json.bak",
            "feed_cache_items_v2.json.tmp",
        ).forEach { name -> File(filesDir, name).delete() }
    }

    private fun newStore() = FeedCacheDataStore(ctx, ListSqlStore(ctx))

    private fun item(link: String): FeedItem = FeedItem(
        title = "title-$link",
        link = link,
        description = "desc",
        pubDate = "Thu, 10 Jun 2026 12:00:00 +0000",
        source = "src",
    )

    @Test
    fun `saveItems refuses empty overwrite of a non-empty list`() = runBlocking {
        val store = newStore()
        assertEquals(2, store.saveItems(listOf(item("a"), item("b"))).size)
        assertEquals(2, store.saveItems(emptyList()).size)
        assertEquals(listOf("a", "b"), newStore().getCachedItems().map { it.link })
    }

    @Test
    fun `legacy json file is imported once, falling back to bak when main is corrupt`() = runBlocking {
        val json = LightSpotJsonEngine.shared
        File(filesDir, "feed_cache_items_v2.json").writeText("{not-json")
        File(filesDir, "feed_cache_items_v2.json.bak")
            .writeText(json.encodeToString(ListSerializer(FeedItem.serializer()), listOf(item("x"), item("y"))))

        assertEquals(listOf("x", "y"), newStore().getCachedItems().map { it.link })
        assertFalse("导入提交后旧主文件删除", File(filesDir, "feed_cache_items_v2.json").exists())
        assertFalse("导入提交后旧备份删除", File(filesDir, "feed_cache_items_v2.json.bak").exists())
        assertEquals("新进程从库里读", listOf("x", "y"), newStore().getCachedItems().map { it.link })
    }

    @Test
    fun `unreadable legacy files with no usable copy are dropped, empty list results`() = runBlocking {
        File(filesDir, "feed_cache_items_v2.json").writeText("{not-json")
        assertTrue(newStore().getCachedItems().isEmpty())
        assertFalse(File(filesDir, "feed_cache_items_v2.json").exists())
    }

    @Test
    fun firstSeenKept_orderFollowsLatestSave_prefixAndSingleLookup() = runBlocking {
        val store = newStore()
        val first = store.saveItems(listOf(item("a"), item("b")))
        val firstSeenA = first.single { it.link == "a" }.firstSeenAt
        assertTrue(firstSeenA > 0L)
        Thread.sleep(5)
        val second = store.saveItems(listOf(item("c"), item("b"), item("a")))
        assertEquals(listOf("c", "b", "a"), second.map { it.link })
        assertEquals("已有条目保留首次出现时间", firstSeenA, second.single { it.link == "a" }.firstSeenAt)
        assertTrue(second.single { it.link == "c" }.firstSeenAt >= firstSeenA)

        val reader = newStore()
        assertEquals(listOf("c", "b", "a"), reader.getCachedItems().map { it.link })
        assertEquals(listOf("c", "b"), reader.peekCachedItemsPrefix(2).map { it.link })
        assertEquals("title-b", reader.getFeedItemForLink("b")?.title)
        assertEquals(listOf("c", "b", "a"), store.cachedItemsFlow().first().map { it.link })

        store.saveItems(listOf(item("b")))
        assertEquals("被移出列表的条目删掉", listOf("b"), newStore().getCachedItems().map { it.link })
        assertEquals(null, newStore().getFeedItemForLink("a"))
    }

    @Test
    fun forceClear_emptiesList() = runBlocking {
        val store = newStore()
        store.saveItems(listOf(item("a")))
        store.forceClearAllNewsItems()
        assertTrue(newStore().getCachedItems().isEmpty())
    }

    @Test
    fun saveItems_emptySidecarPersistLinks_doesNotRewriteDisplayCopy() = runBlocking {
        val store = newStore()
        val feedItem = item("sidecar-skip")
        store.saveItems(listOf(feedItem))
        val sidecar = store.feedDisplayCopySidecarStore()
        val firstSavedAt = sidecar.get(feedItem.link)!!.savedAt
        Thread.sleep(15)
        store.saveItems(listOf(feedItem), sidecarPersistLinks = emptySet())
        assertEquals(firstSavedAt, sidecar.get(feedItem.link)!!.savedAt)
    }
}
