package com.xmankevin.lightspot.data.llm

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.SourceGuard
import org.junit.Assert.assertTrue
import org.junit.Test

import com.xmankevin.lightspot.data.llm.favoritesummary.FavoriteSummaryRunner
/** data/llm 根目录只留门面与共享编排入口，能力/引擎/策略进子目录。 */
class LlmPackageRootGuardTest {

    @Test
    fun llmRootKotlinFiles_atMost15() {
        val dir = checkNotNull(SourceGuard.locate("data/llm/LlmTaskRouter.kt").parentFile) { "LlmTaskRouter.kt 没有父目录" }
        val rootFiles = dir.listFiles().orEmpty().filter { it.isFile && it.extension == "kt" }
        assertTrue(
            "data/llm 根目录 ${rootFiles.size} 个 kt，须 ≤15：${rootFiles.map { it.name }.sorted()}",
            rootFiles.size <= 15,
        )
    }

    @Test
    fun favoriteSummaryRunner_mustNotUseWithLlmReceiver() {
        val src = SourceGuard.read("data/llm/favoritesummary/FavoriteSummaryRunner.kt")
        assertTrue(
            "FavoriteSummaryRunner 禁止 with(llm) 借 Router internal helper，应显式 llm.路由/引擎原语",
            !src.hasCode("with(llm)"),
        )
    }
}
