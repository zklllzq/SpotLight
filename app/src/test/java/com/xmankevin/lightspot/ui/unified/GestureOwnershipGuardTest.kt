package com.xmankevin.lightspot.ui.unified

import com.xmankevin.lightspot.test.guard.KotlinAst
import com.xmankevin.lightspot.test.guard.PageLayerGuardScan
import com.xmankevin.lightspot.test.guard.SourceGuard
import org.jetbrains.kotlin.psi.KtNamedFunction
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * ADR-33：页面层指针输入冻结；手势组件业务状态只读传入；系统 BackHandler 只留统一返回组件。
 */
class GestureOwnershipGuardTest {

    @Test
    fun pageLayerPointerInputStayFrozen() {
        val live = PageLayerGuardScan.pageFiles().mapNotNull { (rel, file) ->
            val n = PageLayerGuardScan.countCalls(
                file,
                setOf(
                    "pointerInput",
                    "detectDragGestures",
                    "detectTapGestures",
                    "detectHorizontalDragGestures",
                    "detectVerticalDragGestures",
                    "detectTransformGestures",
                    "draggable",
                    "swipeable",
                ),
            )
            if (n == 0) null else rel to n
        }.toMap()
        val mismatches = PageLayerGuardScan.freezeMismatches(live, FrozenPointerInput)
        assertTrue("页面层指针输入冻结被打破：\n${mismatches.joinToString("\n")}\n现场计数：$live", mismatches.isEmpty())
    }

    @Test
    fun gestureComponentsTakeReadonlyBusinessState() {
        val swipe = KotlinAst.parseMain("ui/business/feed/SwipeActionCard.kt")
        val swipeFn = KotlinAst.collect<KtNamedFunction>(swipe).first { it.name == "SwipeActionCard" }
        val mutableParams = swipeFn.valueParameters.filter { param ->
            val type = param.typeReference?.text.orEmpty()
            type.contains("MutableState") || type.contains("MutableIntState")
        }
        assertTrue("SwipeActionCard 不得接收可写业务状态：$mutableParams", mutableParams.isEmpty())
    }

    @Test
    fun systemBackHandlerOnlyInUnifiedBackComponents() {
        val offenders = KotlinAst.mainFiles().mapNotNull { (rel, tree) ->
            val n = KotlinAst.callCount(tree, "BackHandler")
            if (n == 0) null else rel to n
        }.toMap()
        val allowed = setOf(
            "ui/unified/UnifiedBackHandler.kt",
            "ui/unified/ImeBackGuard.kt",
            "ui/unified/FluxBackGesture.kt",
            "ui/screens/RssSettingsScreen.kt",
            "ui/screens/InferenceTaskListScreen.kt",
            "ui/article/video/VideoBlockInlineDirectStream.kt",
        )
        val extra = offenders.keys - allowed
        assertTrue("系统 BackHandler 出现在未登记文件：$extra 现场：$offenders", extra.isEmpty())
        assertTrue(SourceGuard.locate("ui/unified/UnifiedBackHandler.kt").isFile)
    }

    private companion object {
        val FrozenPointerInput = mapOf(
            "ui/LightSpotHomeTabPagerLayers.kt" to 3,
            "ui/LightSpotPodcastTabLayer.kt" to 1,
            "ui/components/UnifiedPanel.kt" to 2,
            "ui/components/UnifiedPanelDragSheet.kt" to 1,
            "ui/ResizablePaneDividerOverlay.kt" to 1,
            "ui/article/ArticleBodySelection.kt" to 1,
            "ui/article/ArticleInlineImageFlow.kt" to 2,
            "ui/article/LivePhotoPlayingPagerSwipe.kt" to 1,
            "ui/article/LongImageFullscreenPage.kt" to 1,
            "ui/article/NativeArticleImageBlock.kt" to 2,
            "ui/business/display/DisplayRichText.kt" to 2,
            "ui/business/feed/SwipeActionCard.kt" to 2,
            "ui/screens/PodcastFullScreenSubtitles.kt" to 1,
            "ui/screens/PodcastScreenSwipeDeleteCard.kt" to 2,
            "ui/screens/RssSettingsScreen.kt" to 1,
            "ui/screens/debug/LiveVerificationScreen.kt" to 2,
            "ui/screens/startup/ColdStartBrandSplash.kt" to 1,
        )
    }
}
