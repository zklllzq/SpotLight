package com.xmankevin.lightspot.ui.screens

import com.xmankevin.lightspot.test.guard.hasText
import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.readCode
import com.xmankevin.lightspot.test.guard.KotlinAst
import com.xmankevin.lightspot.test.guard.SourceGuard

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v14810 优化（架构 2 / 任务 9.3）：清理数据页「不感兴趣数据」卡片——
 * 独立清理 NI 向量库 + 快照 + pending 标记；不动主向量库与 NI 标记本身。
 */
class DataCleanupNotInterestedCardTest {

    private fun readSrc(path: String): String = (
        SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/$path").takeIf { it.isFile }
            ?: SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/$path")
        ).readCode()

    @Test
    fun `snapshot store has clearAll`() {
        val src = readSrc("data/prefs/NotInterestedFeedItemSnapshotStore.kt")
        assertTrue("快照仓库须提供 clearAll", src.hasCode("fun clearAll"))
    }

    @Test
    fun `clear not interested data covers vectors snapshots and pending flag`() {
        val src = readSrc("ui/screens/DataCleanupViewModel.kt")
        val fn = src.let { KotlinAst.functionTail(it, "clearNotInterestedVectorStore") }
        assertTrue("须清 NI 向量库", fn.hasCode("NotInterestedVectorRepository.clearAllVectors"))
        assertTrue("须清 NI 快照", fn.hasCode("notInterestedFeedItemSnapshotStore") && fn.hasCode("clearAll"))
        assertTrue("须清 pending 标记", fn.hasCode("notInterestedVectorPendingDataStore"))
        assertFalse("不得动主向量库", fn.hasCode("vectorStore.clear()"))
    }

    @Test
    fun `card copy says 不感兴趣数据`() {
        val src = readSrc("ui/screens/DataCleanupScreen.kt")
        assertTrue(src.hasText("清理不感兴趣数据"))
    }
}
