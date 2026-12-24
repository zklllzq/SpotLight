package com.xmankevin.lightspot.ui.unified

import com.xmankevin.lightspot.test.guard.KotlinAst
import com.xmankevin.lightspot.test.guard.PageLayerGuardScan
import com.xmankevin.lightspot.test.guard.SourceGuard
import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.readCode
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * ADR-31：页面层动效规格冻结；转场时长只在 core/motion 写数值；常驻动画清单与代码一致。
 */
class MotionSpecSingleSourceGuardTest {

    @Test
    fun pageLayerMotionSpecsStayFrozen() {
        val live = PageLayerGuardScan.pageFiles().mapNotNull { (rel, file) ->
            val n = PageLayerGuardScan.countCalls(file, setOf("tween", "spring", "keyframes", "snap"))
            if (n == 0) null else rel to n
        }.toMap()
        val mismatches = PageLayerGuardScan.freezeMismatches(live, FrozenMotionSpecs)
        assertTrue("页面层动效规格冻结被打破：\n${mismatches.joinToString("\n")}\n现场计数：$live", mismatches.isEmpty())
    }

    @Test
    fun transitionDurationsLiveOnlyInCoreMotion() {
        val timing = SourceGuard.locate("core/motion/ArticleTransitionTiming.kt").readCode()
        assertTrue(timing.hasCode("DETAIL_OPEN_DURATION_MS = 500"))
        val nav = SourceGuard.locate("ui/navigation/NavTransitions.kt").readCode()
        assertTrue("NavTransitions 必须转引 ArticleTransitionTiming", nav.hasCode("ArticleTransitionTiming.DETAIL_TRANSITION_DURATION_MS"))
        assertTrue(
            "NavTransitions 不得另写转场时长数值",
            !Regex("""DETAIL_TRANSITION_DURATION_MS\s*=\s*\d+""").containsMatchIn(nav),
        )
    }

    @Test
    fun residentAnimationsMatchRegistry() {
        val live = KotlinAst.mainFiles().mapNotNull { (rel, tree) ->
            val n = KotlinAst.callCount(tree, "rememberInfiniteTransition")
            if (n == 0) null else rel
        }.toSet()
        assertTrue(
            "常驻动画清单与代码不一致。现场：$live 登记：$ResidentAnimationFiles",
            live == ResidentAnimationFiles,
        )
        assertTrue(SourceGuard.repoRoot().isDirectory)
    }

    private companion object {
        val FrozenMotionSpecs = mapOf(
            "ui/adaptive/AdaptivePaneTransitions.kt" to 6,
            "ui/adaptive/AdaptivePaneWidthStore.kt" to 2,
            "ui/article/ArticleBlockListMetaMotion.kt" to 6,
            "ui/article/ArticleImageBlockChrome.kt" to 1,
            "ui/article/NativeArticleImageBlock.kt" to 1,
            "ui/article/NativeArticleRenderer.kt" to 1,
            "ui/article/video/VideoBlockInlineDirectStream.kt" to 1,
            "ui/business/ArticlePdfViewerHost.kt" to 1,
            "ui/business/ImageLoadingPlaceholder.kt" to 1,
            "ui/business/SummaryCard.kt" to 2,
            "ui/business/UnifiedPodcastCard.kt" to 1,
            "ui/business/VideoPlayerView.kt" to 1,
            "ui/business/display/DisplayRichText.kt" to 1,
            "ui/business/feed/FeedCard.kt" to 2,
            "ui/business/feed/FeedCardMedia.kt" to 3,
            "ui/business/feed/SwipeActionCard.kt" to 1,
            "ui/components/UnifiedPanel.kt" to 1,
            "ui/components/UnifiedPanelDragSheet.kt" to 1,
            "ui/screens/ArticleFullscreenGalleryHero.kt" to 1,
            "ui/screens/ArticleScreenState.kt" to 2,
            "ui/screens/HomeScreen.kt" to 1,
            "ui/screens/HomeScreenTopBarExtras.kt" to 2,
            "ui/screens/InferenceTaskDetailExecutionLog.kt" to 3,
            "ui/screens/InferenceTaskDetailPane.kt" to 2,
            "ui/screens/InferenceTaskListCards.kt" to 3,
            "ui/screens/InferenceTaskListScreen.kt" to 6,
            "ui/screens/NotInterestedScreen.kt" to 8,
            "ui/screens/PodcastFullScreen.kt" to 7,
            "ui/screens/PodcastFullScreenSlideLayer.kt" to 4,
            "ui/screens/PodcastFullscreenColorField.kt" to 5,
            "ui/screens/PodcastScreenSwipeDeleteCard.kt" to 1,
            "ui/screens/ReadLaterScreen.kt" to 2,
            "ui/screens/startup/ColdStartBrandSplash.kt" to 1,
            "ui/screens/startup/DatabaseUpgradeHandoffOverlay.kt" to 2,
        )

        val ResidentAnimationFiles = setOf(
            "ui/business/ImageLoadingPlaceholder.kt",
            "ui/business/UnifiedPodcastCard.kt",
            "ui/unified/FluxColumnLamp.kt",
            "ui/unified/PullRefreshCapsuleMotion.kt",
            "ui/unified/UnifiedAuroraHabitCard.kt",
        )
    }
}
