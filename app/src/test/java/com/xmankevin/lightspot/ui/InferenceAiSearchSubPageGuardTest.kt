package com.xmankevin.lightspot.ui

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.readCode
import com.xmankevin.lightspot.test.guard.SourceGuard

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Test

/**
 * 防回归：从推理任务历史进入 AI 搜索结果（openSubPage=ai_search_result）时，
 * 不得因首页 isSearchMode=false 被 LaunchedEffect 立即打回 inference_tasks（闪一下就没）。
 */
class InferenceAiSearchSubPageGuardTest {

    @Test
    fun searchModeLaunchedEffect_doesNotForceInferenceTasksOnAiSearchResult() {
        val source = homeTabPagerLayersSource()
        val effectBlock = source.substringAfter("LaunchedEffect(homeSearchStateForAi.isSearchMode, homeNewsL2)")
            .substringBefore("LaunchedEffect(")
        assertFalse(
            "isSearchMode LaunchedEffect 不得在 ai_search_result 时 setOpenSubPage(inference_tasks)",
            effectBlock.hasCode("setOpenSubPage(\"inference_tasks\")") ||
                effectBlock.hasCode("openSubPage == \"ai_search_result\""),
        )
    }

    @Test
    fun landscapeInferenceUsesInnerPushPopForAiSearch() {
        val source = homeTabPagerLayersSource()
        // 设置 L2 内容已抽到 ui/adaptive/SettingsL2Content.kt；子页折叠仍在 pager 层
        val settingsL2 = settingsL2Source()
        assert(settingsL2.hasCode("FluxGrowPage(") && settingsL2.hasCode("visible = inSearchResult")) {
            "设置子级推理→AI 搜索应叠层：列表留在底下，搜索结果从按钮长出、收回按钮"
        }
        assert(source.hasCode("highlightedSubPage")) {
            "外层 subPage 应折叠 ai_search_result 为 inference_tasks，避免 Replace 淡入淡出"
        }
    }

    private fun settingsL2Source(): String {
        val cwd = SourceGuard.repoFile("app")
        val relative = "src/main/java/com/xmankevin/lightspot/ui/adaptive/SettingsL2Content.kt"
        val candidates = listOf(File(cwd, relative), File(cwd, "app/$relative"))
        return candidates.firstOrNull { it.isFile }?.readCode()
            ?: error("找不到 SettingsL2Content.kt")
    }

    private fun homeTabPagerLayersSource(): String {
        val cwd = SourceGuard.repoFile("app")
        val relative = "src/main/java/com/xmankevin/lightspot/ui/LightSpotHomeTabPagerLayers.kt"
        val candidates = listOf(
            File(cwd, relative),
            File(cwd, "app/$relative"),
        )
        return candidates.firstOrNull { it.isFile }?.readCode()
            ?: error("找不到 LightSpotHomeTabPagerLayers.kt")
    }
}
