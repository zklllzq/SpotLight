package com.xmankevin.lightspot.ui.screens

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.readCode
import com.xmankevin.lightspot.test.guard.SourceGuard

import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v14810 QA bug6：不感兴趣列表不得展示 link-only 占位项（1970 年/URL 片段标题），
 * 并应后台回填真实元数据。
 */
class NotInterestedPlaceholderGuardTest {

    private fun readSrc(path: String): String = (
        SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/$path").takeIf { it.isFile }
            ?: SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/$path")
        ).readCode()

    @Test
    fun `list filters placeholder items`() {
        val src = readSrc("ui/screens/NotInterestedScreen.kt")
        assertTrue(
            "列表须过滤 link-only 占位项（isPlaceholderFeedItem）",
            src.hasCode("isPlaceholderFeedItem"),
        )
    }

    @Test
    fun `viewmodel rehydrates placeholder snapshots`() {
        val src = readSrc("ui/screens/NotInterestedViewModel.kt")
        assertTrue(
            "VM 须提供占位快照回填（rehydratePlaceholderSnapshots）",
            src.hasCode("rehydratePlaceholderSnapshots"),
        )
    }
}
