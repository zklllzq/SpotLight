package com.xmankevin.lightspot.data.prefs

import com.xmankevin.lightspot.test.guard.readCode
import com.xmankevin.lightspot.data.json.LightSpotJsonEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(application = android.app.Application::class)
class KeyedJsonShardStoreTest {

    @get:Rule
    val tmp = TemporaryFolder()

    @kotlinx.serialization.Serializable
    data class Rec(val id: String, val n: Int)

    private fun store(dir: File = tmp.newFolder("shards")) =
        KeyedJsonShardStore(dir, LightSpotJsonEngine.shared, Rec.serializer()) to dir

    @Test
    fun put_writesAtomically_noTmpLeftBehind() {
        val (s, dir) = store()
        s.put("a", Rec("a", 1))
        val files = dir.listFiles { f -> f.isFile }.orEmpty().map { it.name }
        assertEquals(1, files.size)
        assertTrue(files.single().endsWith(".json"))
        assertFalse(files.single().endsWith(".tmp"))
        assertEquals(Rec("a", 1), s.get("a"))
    }

    @Test
    fun syncTo_onlyRewritesChangedAndDeletesExtra() {
        val (s, dir) = store()
        s.put("a", Rec("a", 1))
        s.put("b", Rec("b", 1))
        s.put("c", Rec("c", 1))
        val untouched = dir.listFiles { f -> f.isFile }.orEmpty()
            .associate { it.name to it.lastModified() }
        Thread.sleep(20)
        dir.listFiles { f -> f.isFile }.orEmpty().forEach { it.setLastModified(1_000L) }

        s.syncTo(mapOf("a" to Rec("a", 1), "b" to Rec("b", 2)))

        val after = dir.listFiles { f -> f.isFile }.orEmpty().associate { it.name to it.lastModified() }
        assertEquals(2, after.size)
        assertEquals(mapOf("a" to Rec("a", 1), "b" to Rec("b", 2)), s.getAll())
        val unchangedFile = untouched.keys.first { name ->
            after[name] == 1_000L
        }
        assertTrue("未变化的 a 分片不得重写", unchangedFile in after)
        assertEquals(1, after.values.count { it != 1_000L })
        assertNull(s.get("c"))
    }

    @Test
    fun corruptShard_isQuarantinedNotReparsedEveryTime() {
        val (s, dir) = store()
        s.put("a", Rec("a", 1))
        File(dir, "deadbeef.json").writeText("{not json")

        val all = s.getAll()

        assertEquals(mapOf("a" to Rec("a", 1)), all)
        assertFalse(File(dir, "deadbeef.json").exists())
        val corrupt = File(dir, KeyedJsonShardStore.CORRUPT_DIR).listFiles().orEmpty().map { it.name }
        assertEquals(listOf("deadbeef.json"), corrupt)
        assertEquals(1, dir.listFiles { f -> f.isFile }.orEmpty().size)
    }

    @Test
    fun quarantineRaw_persistsUnreadableTableForForensics() {
        val (s, dir) = store()
        val file = s.quarantineRaw("records", "{not-json")
        assertTrue(file != null && file.isFile)
        assertEquals("{not-json", file!!.readCode())
        assertTrue(file.parentFile?.name == KeyedJsonShardStore.CORRUPT_DIR)
        assertTrue(s.isEmpty())
        assertEquals(1, s.corruptFilesForTest().size)
        assertTrue(dir.isDirectory)
    }

    @Test
    fun clear_removesShardsAndStrayTmp() {
        val (s, dir) = store()
        s.put("a", Rec("a", 1))
        File(dir, "stray.json.tmp").writeText("x")
        s.clear()
        assertTrue(s.isEmpty())
        assertFalse(File(dir, "stray.json.tmp").exists())
    }
}
