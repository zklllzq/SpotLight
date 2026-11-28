package com.xmankevin.lightspot.data.prefs

import kotlinx.serialization.builtins.ListSerializer

import com.xmankevin.lightspot.data.json.LightSpotJsonEngine
import com.xmankevin.lightspot.data.model.FeedItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

/** 旧资讯列表文件只作导入源：主文件 → .bak → 遗留 .tmp → 各进程 .tmp（大的优先），导入后整组删除。 */
@RunWith(RobolectricTestRunner::class)
class FeedCacheItemsFileStorePrefixTest {

    private val json = LightSpotJsonEngine.shared

    private fun items(vararg links: String) =
        json.encodeToString(ListSerializer(FeedItem.serializer()), links.map { FeedItem(it, it, "d", "", "s") })

    private fun withDir(block: (File, FeedCacheItemsFileStore) -> Unit) {
        val dir = File.createTempFile("feedlegacy", "dir").apply {
            delete()
            mkdirs()
        }
        try {
            block(dir, FeedCacheItemsFileStore(dir, json))
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun readsMainFirst_thenBackup_thenLargestProcessTmp() = withDir { dir, store ->
        File(dir, "feed_cache_items_v2.json.bak").writeText(items("bak"))
        File(dir, "feed_cache_items_v2.json").writeText(items("main"))
        assertEquals(listOf("main"), store.readBestLegacyItems().map { it.link })

        File(dir, "feed_cache_items_v2.json").writeText("{broken")
        assertEquals(listOf("bak"), store.readBestLegacyItems().map { it.link })

        File(dir, "feed_cache_items_v2.json.bak").delete()
        File(dir, "feed_cache_items_v2.json.1.1.tmp").writeText(items("small"))
        File(dir, "feed_cache_items_v2.json.2.2.tmp").writeText(items("big-1", "big-2"))
        assertEquals(listOf("big-1", "big-2"), store.readBestLegacyItems().map { it.link })
    }

    @Test
    fun deleteAll_removesMainBackupAndTmps_keepsOtherFiles() = withDir { dir, store ->
        listOf(
            "feed_cache_items_v2.json",
            "feed_cache_items_v2.json.bak",
            "feed_cache_items_v2.json.tmp",
            "feed_cache_items_v2.json.9.9.tmp",
        ).forEach { File(dir, it).writeText(items("x")) }
        File(dir, "unrelated.json").writeText("{}")
        store.deleteAll()
        assertEquals(listOf("unrelated.json"), dir.list()!!.toList())
        assertTrue(store.readBestLegacyItems().isEmpty())
    }
}
