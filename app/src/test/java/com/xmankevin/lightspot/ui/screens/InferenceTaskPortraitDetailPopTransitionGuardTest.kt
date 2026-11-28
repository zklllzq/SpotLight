package com.xmankevin.lightspot.ui.screens

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.SourceGuard
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 竖屏「推理执行情况」与 HDR / 设置进资讯同一套：子栈 Push + 外层 ChildPaneStackOverlay 播 detailPopExit。
 * 禁止列表内再叠一层私有详情。
 */
class InferenceTaskPortraitDetailPopTransitionGuardTest {

    @Test
    fun portraitDetail_usesSharedChildStackOverlay_notInListLayer() {
        val list = SourceGuard.readExact("ui/screens/InferenceTaskListScreen.kt")
        assertFalse("禁止列表内 showPortraitDetail", list.hasCode("showPortraitDetail"))
        assertFalse("禁止列表内 dismissPortraitInferenceDetail", list.hasCode("dismissPortraitInferenceDetail"))
        assertFalse("禁止列表内 lastNonNullRecord 私有退场层", list.hasCode("lastNonNullRecord"))
        assertFalse("列表不得再挂 InferenceTaskDetailDashboard", list.hasCode("InferenceTaskDetailDashboard"))
        assertFalse("列表不得自播 detailPopExit", list.hasCode("NavTransitions.detailPopExit"))
        assertTrue(
            "列表进详情只订宿主回调",
            list.hasCode("onOpenTaskDetail(taskId)"),
        )

        val overlays = SourceGuard.readExact("LightSpotAppPortraitOverlays.kt")
        val overlayHost = overlays.substringBefore("visible = settingsPortraitChildOverlayActive").takeLast(160)
        val overlayBlock = overlays
            .substringAfter("visible = settingsPortraitChildOverlayActive")
            .substringBefore("visible = podcastPortraitChildOverlayActive")
        assertTrue(
            "竖屏设置子栈退场由外层 FluxGrowPage 收回，收回播完才卸",
            overlayHost.hasCode("FluxGrowPage("),
        )
        assertTrue(
            "竖屏详情须挂 ChildPaneStackOverlay",
            overlayBlock.hasCode("ChildPaneStackOverlay("),
        )

        val host = SourceGuard.readExact("ui/adaptive/PortraitSettingsL2Host.kt")
        assertTrue(
            "竖屏打开详情须 pushInferenceTaskDetail，禁止空回调",
            host.hasCode("settingsChildStack.pushInferenceTaskDetail(taskId)"),
        )
        assertFalse(
            "竖屏不得把 onOpenTaskDetail 写成空 lambda",
            host.hasCode("onOpenTaskDetail = { }") || host.hasCode("onOpenTaskDetail = {}"),
        )

        val pane = SourceGuard.readExact("ui/screens/InferenceTaskDetailPane.kt")
        assertTrue(
            "L3 详情自己消费返回，不得被 Local 让位关掉",
            pane.hasCode("SettingsSubpageSystemBack(onBack = onBack, coveredByUpperLayer = false)"),
        )
    }
}
