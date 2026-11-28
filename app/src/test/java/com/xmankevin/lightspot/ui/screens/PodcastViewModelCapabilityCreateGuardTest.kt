package com.xmankevin.lightspot.ui.screens

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.readCode
import com.xmankevin.lightspot.test.guard.KotlinAst
import com.xmankevin.lightspot.test.guard.SourceGuard

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * AI 播客设为「不运行」时不得先落盘卡片再失败；须先门禁并走 Toast。
 */
class PodcastViewModelCapabilityCreateGuardTest {

    @Test
    fun addPodcastMethodsGateCapabilityBeforeSave() {
        val source = sourceFile("src/main/java/com/xmankevin/lightspot/ui/screens/PodcastViewModel.kt")
        listOf("addArticlePodcast", "addDailyPodcast", "addTopicPodcast").forEach { fn ->
            val body = KotlinAst.functionTail(source, fn)
            val gateIdx = body.indexOf("toastIfPodcastCapabilityDisabled()")
            val saveIdx = body.indexOf("playback.saveEntry(")
            assertTrue("$fn 须在 save 前检查能力关闭", gateIdx >= 0)
            assertTrue("$fn 须在 save 前 return，禁止先建卡", saveIdx > gateIdx)
        }
    }

    @Test
    fun mainActivityShowsPodcastCapabilityToast() {
        val main = sourceFile("src/main/java/com/xmankevin/lightspot/MainActivity.kt")
        assertTrue(
            "播客 Toast 须挂在 Activity，文章页建卡也能弹",
            main.hasCode("PodcastCapabilityToastEffect"),
        )
        assertTrue(main.hasCode("podcastViewModel.consumeToast()"))
    }

    private fun sourceFile(relative: String): String {
        val cwd = SourceGuard.repoFile("app")
        val candidates = listOf(File(cwd, relative), File(cwd, "app/$relative"))
        return candidates.firstOrNull { it.isFile }?.readCode()
            ?: error("找不到 $relative")
    }
}
