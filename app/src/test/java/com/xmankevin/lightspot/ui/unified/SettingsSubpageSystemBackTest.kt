package com.xmankevin.lightspot.ui.unified

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.SourceGuard
import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 设置 L2 系统返回：页内注册 + 防抖不跨层，与文章 L3 对齐。
 */
class SettingsSubpageSystemBackTest {

    @Test
    fun debounce_sameInstanceBlocksBurst_allowsAfterThreshold() {
        assertFalse(shouldAcceptBackAfterDebounce(nowMs = 400L, lastAcceptedAtMs = 100L, thresholdMs = 400L))
        assertTrue(shouldAcceptBackAfterDebounce(nowMs = 500L, lastAcceptedAtMs = 100L, thresholdMs = 400L))
    }

    @Test
    fun debounce_freshInstanceAcceptsImmediately() {
        assertTrue(shouldAcceptBackAfterDebounce(nowMs = 1_000L, lastAcceptedAtMs = 0L, thresholdMs = 400L))
    }

    @Test
    fun unifiedBackHandler_debounceIsPerInstance_notProcessGlobal() {
        val source = readProjectFile("src/main/java/com/xmankevin/lightspot/ui/unified/UnifiedBackHandler.kt")
        assertFalse(
            "禁止进程级 lastBackTriggerTime，否则 L3 返回后 L2 侧滑会被 400ms 全局防抖误吞",
            source.hasCode("lastBackTriggerTime"),
        )
        assertTrue(
            "须按组合实例 remember 上次接受时间",
            source.hasCode("remember { mutableLongStateOf(0L) }"),
        )
        assertTrue(
            source.hasCode("fun shouldAcceptBackAfterDebounce"),
        )
    }

    @Test
    fun settingsSubpageScaffolds_registerSystemBackInShell() {
        val source = readProjectFile("src/main/java/com/xmankevin/lightspot/ui/unified/SettingsSubpageScaffold.kt")
        assertTrue("未选中栏目不得接管系统返回", source.hasCode("val paneActive = LocalPaneActive.current"))
        assertTrue(
            "SettingsSubpageScaffold 须在壳内注册 SettingsSubpageSystemBack（竖/横屏 L2 共用）",
            source.hasCode("SettingsSubpageSystemBack(onBack = onBack, enabled = paneActive, coveredByUpperLayer = systemBackCoveredByUpperLayer"),
        )
        assertTrue(
            "SettingsSubpageLazyScaffold 须在壳内注册 SettingsSubpageSystemBack",
            source.hasCode("SettingsSubpageSystemBack(onBack = onBack, enabled = paneActive, coveredByUpperLayer = systemBackCoveredByUpperLayer"),
        )
    }

    @Test
    fun mainActivity_providesL2SystemBackCoveredLocal() {
        val source = readProjectFile("src/main/java/com/xmankevin/lightspot/MainActivity.kt")
        assertTrue(
            "MainActivity 须注入 LocalSettingsL2SystemBackCovered；chrome 内层须同帧 overlayVis，禁止只靠滞后 SideEffect",
            source.hasCode("LocalSettingsL2SystemBackCovered provides settingsChildOverlayActiveState") &&
                source.hasCode("LocalSettingsL2SystemBackCovered provides") &&
                source.hasCode("overlayVis.settingsChildOverlayActive"),
        )
        assertFalse(
            "已改为页内 BackHandler，不得再挂 portraitEdgeBackGesture 触摸补丁",
            source.hasCode("portraitEdgeBackGesture"),
        )
    }

    @Test
    fun l2ScreensWithoutScaffold_registerSettingsSubpageSystemBack() {
        val topic = readProjectFile("src/main/java/com/xmankevin/lightspot/ui/screens/TopicClassificationScreen.kt")
        val readLater = readProjectFile("src/main/java/com/xmankevin/lightspot/ui/screens/ReadLaterScreen.kt")
        val inferenceList = readProjectFile("src/main/java/com/xmankevin/lightspot/ui/screens/InferenceTaskListScreen.kt")
        val inferenceDetail = readProjectFile("src/main/java/com/xmankevin/lightspot/ui/screens/InferenceTaskDetailPane.kt")
        val inference = inferenceList + "\n" + inferenceDetail
        assertTrue(topic.hasCode("SettingsSubpageSystemBack(onBack = onBack)"))
        assertTrue(readLater.hasCode("SettingsSubpageSystemBack(onBack = onBack)"))
        assertTrue(
            "推理列表须在编辑 BackHandler 之前注册 L2 系统返回，以便上层优先",
            inferenceList.hasCode("SettingsSubpageSystemBack(onBack = onBack, enabled = isPaneActive, coveredByUpperLayer = coveredByUpperLayer") &&
                inferenceList.indexOf("SettingsSubpageSystemBack(") <
                inferenceList.indexOf("BackHandler(enabled = isEditMode)"),
        )
        assertTrue(
            "推理 L3 详情须自己消费返回且 coveredByUpperLayer=false",
            inference.hasCode("SettingsSubpageSystemBack(onBack = onBack, coveredByUpperLayer = false)"),
        )
        val settingsL2 = readProjectFile("src/main/java/com/xmankevin/lightspot/ui/adaptive/SettingsL2Content.kt")
        assertTrue(
            "列表 covered 须同帧读子栈，避免切 TAB 回来后 L2 抢返回留下一层详情",
            settingsL2.hasCode("coveredByUpperLayer = settingsChildStack.overlayRouteOrNull() != null"),
        )
    }

    @Test
    fun landscapeSettingsL2_keepsPagerFallbackHandler() {
        val source = readProjectFile("src/main/java/com/xmankevin/lightspot/ui/LightSpotHomeTabPagerLayers.kt")
        assertTrue(
            "横屏仍保留右栏 L2 外层 fallback（页内 handler 更晚、优先）",
            source.hasCode("openSubPage != \"ai_search_result\"") &&
                source.hasCode("setOpenSubPage(null)"),
        )
    }

    private fun readProjectFile(relative: String): String {
        val rel = relative
            .removePrefix("app/src/main/java/com/xmankevin/lightspot/")
            .removePrefix("src/main/java/com/xmankevin/lightspot/")
        return SourceGuard.read(rel)
    }
}
