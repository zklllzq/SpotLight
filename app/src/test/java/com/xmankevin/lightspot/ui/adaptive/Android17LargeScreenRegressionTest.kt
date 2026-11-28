package com.xmankevin.lightspot.ui.adaptive

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.readCode
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** 大屏 sw600 自适应路径守卫（禁止改 chip 冻结边距）。 */
class Android17LargeScreenRegressionTest {

    private fun repoFile(vararg relatives: String): File {
        for (rel in relatives) {
            val f = File(rel)
            if (f.isFile) return f
        }
        error("找不到文件: ${relatives.joinToString()}")
    }

    @Test
    fun candybarPortraitLock_usesSw600Threshold() {
        val candybar = repoFile(
            "app/src/main/java/com/xmankevin/lightspot/ui/adaptive/CandybarPortraitLock.kt",
            "../app/src/main/java/com/xmankevin/lightspot/ui/adaptive/CandybarPortraitLock.kt",
        ).readCode()
        val tokens = repoFile(
            "app/src/main/java/com/xmankevin/lightspot/ui/adaptive/AdaptiveLayoutTokens.kt",
            "../app/src/main/java/com/xmankevin/lightspot/ui/adaptive/AdaptiveLayoutTokens.kt",
        ).readCode()
        assertTrue(
            "CandybarPortraitLock 须引用 sw600 阈值 token",
            candybar.hasCode("AdaptiveLayoutTokens.LargeScreenShortestWidthDp"),
        )
        assertTrue(
            "LargeScreenShortestWidthDp 须为 600（sw600dp）",
            tokens.hasCode("LargeScreenShortestWidthDp: Int = 600"),
        )
    }

    @Test
    fun adaptiveScaffold_present() {
        val src = repoFile(
            "app/src/main/java/com/xmankevin/lightspot/ui/unified/AdaptiveScaffold.kt",
            "../app/src/main/java/com/xmankevin/lightspot/ui/unified/AdaptiveScaffold.kt",
        ).readCode()
        assertTrue(src.hasCode("AdaptiveScaffold"))
    }
}
