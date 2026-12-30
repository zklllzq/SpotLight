package com.xmankevin.lightspot.data.prefs

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.prefs.core.JsonPreferenceStore
import com.xmankevin.lightspot.data.prefs.sql.ListRowJsonEngine
import com.xmankevin.lightspot.data.prefs.sql.ListSqlStore
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

/** 资讯 RSS 正文 HTML 不进列表行：单独存表 + 搜索文字表 + 旧行一次性拆分。 */
@RunWith(RobolectricTestRunner::class)
class FeedItemsSqlStoreHtmlTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val legacyDir = File(context.cacheDir, "feed-items-html-test").apply { mkdirs() }
    private val db = ListSqlStore(context)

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

    private fun item(id: String, description: String = "摘要$id", html: String? = "<p>正文 $id</p>") = FeedItem(
        title = "t$id",
        link = "https://example.com/$id",
        description = description,
        pubDate = "",
        source = "src",
        descriptionHtml = html,
    )

    @Test
    fun listRowsDropHtml_whenDescriptionPresent_keepInlineWhenBlank() = runBlocking {
        val withDesc = item("a")
        val blankDesc = item("b", description = "")
        newStore().replaceAll(listOf(withDesc, blankDesc))

        val listed = newStore().readAll()

        assertEquals(listOf(withDesc.copy(descriptionHtml = null), blankDesc), listed)
    }

    @Test
    fun getAndBatchReads_hydrateHtmlFromSeparateRows() = runBlocking {
        val a = item("a")
        val b = item("b")
        val store = newStore()
        store.replaceAll(listOf(a, b))

        assertEquals(a, newStore().get(a.link))
        assertEquals(a.descriptionHtml, store.descriptionHtml(a.link))
        assertEquals(
            mapOf(a.link to a.descriptionHtml, b.link to b.descriptionHtml),
            store.descriptionHtmlFor(listOf(a.link, b.link, "https://example.com/missing")),
        )
        assertEquals(FeedDescriptionHtmlPolicy.fingerprint(a.descriptionHtml!!), store.descriptionHtmlFingerprints()[a.link])
    }

    @Test
    fun incomingWithoutHtml_keepsStoredHtml_removedLinksDropHtml() = runBlocking {
        val a = item("a")
        val b = item("b")
        val store = newStore()
        store.replaceAll(listOf(a, b))

        store.replaceAll(listOf(a.copy(descriptionHtml = null, title = "改标题")))

        val fresh = newStore()
        assertEquals(a.descriptionHtml, fresh.descriptionHtml(a.link))
        assertNull(fresh.descriptionHtml(b.link))
        assertEquals(emptyMap<String, String>(), fresh.searchTextFor(listOf(b.link)))
    }

    @Test
    fun changedHtml_rewritesHtmlAndSearchText() = runBlocking {
        val a = item("a", html = "<p>旧 正文</p>")
        val store = newStore()
        store.replaceAll(listOf(a))

        store.replaceAll(listOf(a.copy(descriptionHtml = "<div>新<b>正文</b></div>")))

        assertEquals("<div>新<b>正文</b></div>", store.descriptionHtml(a.link))
        assertEquals(" 新 正文 ", store.searchTextFor(listOf(a.link))[a.link])
    }

    @Test
    fun articleLargerThanCursorWindow_readsBackWhole() = runBlocking {
        val hugeHtml = "<p>长文</p>" + "图文😀".repeat(400_000)
        val huge = item("huge", html = hugeHtml)
        val hugeInline = item("inline", description = "", html = hugeHtml)
        val small = item("small")
        newStore().replaceAll(listOf(huge, hugeInline, small))

        val fresh = newStore()
        assertEquals(hugeHtml, fresh.descriptionHtml(huge.link))
        assertEquals(hugeHtml, fresh.descriptionHtmlFor(listOf(huge.link, small.link))[huge.link])
        assertEquals(small.descriptionHtml, fresh.descriptionHtmlFor(listOf(huge.link, small.link))[small.link])
        assertEquals(listOf("huge", "inline", "small"), fresh.readAll().map { it.link.substringAfterLast('/') })
        assertEquals(hugeHtml, fresh.readAll()[1].descriptionHtml)
        assertEquals(hugeHtml, newStore().readPrefix(2)[1].descriptionHtml)
        assertEquals(2, db.query { it.rowsFor("feed_items", listOf(hugeInline.link, small.link)) }.size)
    }

    @Test
    fun searchText_stripsTagsLikeKeywordIndex() {
        assertEquals(" 标题 内容 ", FeedDescriptionHtmlPolicy.searchText("<h1>标题</h1>\n\n<p>内容</p>"))
    }

    @Test
    fun legacyRowsWithInlineHtml_splitOnFirstRead() = runBlocking {
        val a = item("a")
        val blank = item("b", description = "")
        val engine = ListRowJsonEngine("feed_items", FeedItem.serializer())
        db.edit(listOf("feed_items", "feed_items_order")) { tx ->
            tx.setMeta("imported:feed_items", "1")
            listOf(a, blank).forEachIndexed { index, it ->
                tx.upsert("feed_items", it.link, engine.encode(it))
                tx.upsert("feed_items_order", it.link, ord = index.toLong())
            }
        }

        val store = newStore()
        assertEquals(listOf(a.copy(descriptionHtml = null), blank), store.readAll())
        assertEquals(a.descriptionHtml, store.descriptionHtml(a.link))
        assertEquals(blank.descriptionHtml, store.descriptionHtml(blank.link))
        assertEquals(
            FeedDescriptionHtmlPolicy.searchText(a.descriptionHtml!!),
            store.searchTextFor(listOf(a.link))[a.link],
        )
        val slimRow = db.query { it.row("feed_items", a.link) }?.value
        assertEquals(engine.encode(a.copy(descriptionHtml = null)), slimRow)
    }

    @Test
    fun clear_dropsHtmlAndSearchRows() = runBlocking {
        val store = newStore()
        store.replaceAll(listOf(item("a")))

        store.clear()

        assertNull(store.descriptionHtml("https://example.com/a"))
        assertEquals(emptyMap<String, Long>(), store.descriptionHtmlFingerprints())
    }
}
