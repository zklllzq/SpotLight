package com.xmankevin.lightspot.data.prefs

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.xmankevin.lightspot.data.insight.store.ArticleInsight
import com.xmankevin.lightspot.test.guard.SourceGuard
import com.xmankevin.lightspot.test.guard.hasCode
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.CoroutineContext

/** 速览快照：所有订阅方共用一份，分片只在后台调度器上读一次；写入增量更新。 */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class ArticleInsightSnapshotTest {

    private val app: Application get() = ApplicationProvider.getApplicationContext()

    private val ioDispatches = AtomicInteger()
    private val countingIo = object : CoroutineDispatcher() {
        override fun dispatch(context: CoroutineContext, block: Runnable) {
            ioDispatches.incrementAndGet()
            Dispatchers.IO.dispatch(context, block)
        }
    }

    private fun insight(link: String, conclusion: String = "") =
        ArticleInsight(link = link, quickConclusion = conclusion)

    @Test
    fun firstLoadRunsOnInjectedDispatcher_laterSubscribersReuseSnapshot() = runBlocking {
        val seed = ArticleInsightDataStore(app)
        seed.upsert(insight("https://a"))
        seed.upsert(insight("https://b"))

        val store = ArticleInsightDataStore(app, countingIo)
        assertEquals(setOf("https://a", "https://b"), store.allEntriesFlow.first().keys)
        val afterLoad = ioDispatches.get()
        assertTrue("首次加载须在注入的后台调度器上读分片", afterLoad > 0)

        // 把磁盘分片删掉：之后还读得到，才说明订阅方用的是内存快照，没有再读盘。
        assertTrue(File(app.filesDir, "app_ai_data/article_insight_shards").deleteRecursively())
        repeat(20) { assertEquals("https://a", store.observe("https://a").first()?.link) }
        assertEquals("已加载后订阅不得再读分片", setOf("https://a", "https://b"), store.allEntriesFlow.first().keys)
        assertEquals(setOf("https://a", "https://b"), store.getAll().keys)
    }

    @Test
    fun upsert_updatesSnapshotIncrementally_andPersists() = runBlocking {
        val store = ArticleInsightDataStore(app, countingIo)
        store.upsert(insight("https://a", "旧"))
        store.allEntriesFlow.first()

        store.upsert(insight("https://a", "新"))
        store.upsert(insight("https://c", "c"))
        store.remove("https://c")
        assertEquals("新", store.allEntriesFlow.first().getValue("https://a").quickConclusion)
        assertEquals(setOf("https://a"), store.getAll().keys)

        val reopened = ArticleInsightDataStore(app)
        assertEquals("新", reopened.get("https://a")?.quickConclusion)
        assertEquals(setOf("https://a"), reopened.getAll().keys)
    }

    @Test
    fun observe_emitsOnlyWhenOwnEntryChanges() = runBlocking {
        val store = ArticleInsightDataStore(app, countingIo)
        store.upsert(insight("https://a", "1"))
        val seen = mutableListOf<String?>()
        val job = launch { store.observe("https://a").collect { seen += it?.quickConclusion } }
        withTimeout(5_000) { while (seen.isEmpty()) yield() }
        repeat(5) { store.upsert(insight("https://other$it")) }
        store.upsert(insight("https://a", "2"))
        withTimeout(5_000) { while (seen.size < 2) yield() }
        repeat(10) { yield() }
        job.cancel()
        assertEquals(listOf("1", "2"), seen)
    }

    @Test
    fun clearAll_emptiesSnapshotForSubscribers() = runBlocking {
        val store = ArticleInsightDataStore(app, countingIo)
        store.upsert(insight("https://a"))
        store.allEntriesFlow.first()
        store.clearAll()
        assertTrue(store.allEntriesFlow.first().isEmpty())
        assertTrue(ArticleInsightDataStore(app).getAll().isEmpty())
    }

    @Test
    fun clearAll_duringFirstLoad_doesNotBringEntriesBack() = runBlocking {
        repeat(30) {
            ArticleInsightDataStore(app).upsert(insight("https://a"))
            val store = ArticleInsightDataStore(app, countingIo)
            val load = launch(Dispatchers.IO) { store.getAll() }
            store.clearAll()
            load.join()
            assertTrue("清空后不得留着旧速览", store.getAll().isEmpty())
        }
    }

    @Test
    fun source_shardsReadOnlyInsideIoDispatcher() {
        val code = SourceGuard.read("data/prefs/ArticleInsightDataStore.kt")
        assertEquals(1, Regex("""shards\.getAll\(\)""").findAll(code).count())
        assertTrue(code.hasCode("withContext(ioDispatcher) { shards.getAll() }"))
        assertTrue(code.hasCode("revision.map { snapshotOrLoad() }.flowOn(ioDispatcher)"))
        assertTrue(code.hasCode("snapshotCache?.let { return it }"))
    }
}
