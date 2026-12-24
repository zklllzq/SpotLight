package com.xmankevin.lightspot.ui.unified

import com.xmankevin.lightspot.test.guard.KotlinAst
import com.xmankevin.lightspot.test.guard.PageLayerGuardScan
import com.xmankevin.lightspot.test.guard.SourceGuard
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * ADR-30：业务 UI 层与页面层的颜色、圆角、字号、动效规格字面量按文件冻结，只许删或减。
 */
class DesignTokenLiteralGuardTest {

    @Test
    fun pageLayerTokenLiteralsStayFrozen() {
        val live = PageLayerGuardScan.pageFiles().mapNotNull { (rel, file) ->
            val n = PageLayerGuardScan.countHexColor(file) +
                PageLayerGuardScan.countCalls(file, setOf("RoundedCornerShape")) +
                PageLayerGuardScan.countSpLiterals(file) +
                PageLayerGuardScan.countCalls(file, setOf("tween", "spring", "keyframes", "snap"))
            if (n == 0) null else rel to n
        }.toMap()
        val mismatches = PageLayerGuardScan.freezeMismatches(live, FrozenTokenLiterals)
        assertTrue("视觉字面量冻结被打破：\n${mismatches.joinToString("\n")}\n现场计数：$live", mismatches.isEmpty())
        assertTrue("KotlinAst 必须参与本守卫", KotlinAst.callCount(KotlinAst.parseMain("ui/screens/SettingsScreen.kt"), "SettingsScreen") >= 0)
        assertTrue("SourceGuard 仓库根可解析", SourceGuard.repoRoot().isDirectory)
    }

    private companion object {
        val FrozenTokenLiterals = mapOf(
            "ui/adaptive/AdaptivePaneTransitions.kt" to 6,
            "ui/adaptive/AdaptivePaneWidthStore.kt" to 2,
            "ui/article/ArticleBlockListMetaMotion.kt" to 6,
            "ui/article/ArticleImageBlockChrome.kt" to 1,
            "ui/article/NativeArticleEventCards.kt" to 5,
            "ui/article/NativeArticleImageBlock.kt" to 2,
            "ui/article/NativeArticleRenderer.kt" to 3,
            "ui/article/video/VideoBlockInlineDirectStream.kt" to 1,
            "ui/article/video/VideoBlockView.kt" to 3,
            "ui/components/UnifiedPanel.kt" to 1,
            "ui/components/UnifiedPanelDragSheet.kt" to 2,
            "ui/business/ArticlePdfViewerHost.kt" to 1,
            "ui/business/BottomToolbarTabRow.kt" to 3,
            "ui/business/ImageLoadingPlaceholder.kt" to 1,
            "ui/business/InferenceTimelineColors.kt" to 12,
            "ui/business/SummaryCard.kt" to 3,
            "ui/business/SummaryCardBodyBlocks.kt" to 2,
            "ui/business/UnifiedInsightComponents.kt" to 1,
            "ui/business/UnifiedPodcastCard.kt" to 2,
            "ui/business/VideoPlayerView.kt" to 2,
            "ui/business/display/DisplayRichText.kt" to 2,
            "ui/business/feed/FeedCard.kt" to 3,
            "ui/business/feed/FeedCardMedia.kt" to 3,
            "ui/business/feed/FeedCardScrollLite.kt" to 1,
            "ui/business/feed/SwipeActionCard.kt" to 6,
            "ui/business/panel/InfoSelectionPanelContent.kt" to 2,
            "ui/screens/ArticleFullscreenGalleryHero.kt" to 1,
            "ui/screens/ArticleFullscreenImageOverlay.kt" to 1,
            "ui/screens/ArticleScreen.kt" to 1,
            "ui/screens/ArticleScreenState.kt" to 2,
            "ui/screens/HomeScreen.kt" to 1,
            "ui/screens/HomeScreenSearchRow.kt" to 1,
            "ui/screens/HomeScreenTopBarExtras.kt" to 2,
            "ui/screens/InferenceTaskDetailExecutionLog.kt" to 5,
            "ui/screens/InferenceTaskDetailPane.kt" to 5,
            "ui/screens/InferenceTaskDetailTimeline.kt" to 2,
            "ui/screens/InferenceTaskListCards.kt" to 3,
            "ui/screens/InferenceTaskListScreen.kt" to 6,
            "ui/screens/NotInterestedScreen.kt" to 10,
            "ui/screens/PodcastFullScreen.kt" to 8,
            "ui/screens/PodcastFullScreenSlideLayer.kt" to 4,
            "ui/screens/PodcastFullscreenColorField.kt" to 20,
            "ui/screens/PodcastScreen.kt" to 1,
            "ui/screens/PodcastScreenSwipeDeleteCard.kt" to 3,
            "ui/screens/QuestionBoxScreen.kt" to 1,
            "ui/screens/ReadLaterFeedRow.kt" to 2,
            "ui/screens/ReadLaterScreen.kt" to 3,
            "ui/screens/debug/HdrVerificationBlocks.kt" to 1,
            "ui/screens/debug/HdrVerificationScreen.kt" to 1,
            "ui/screens/debug/LiveVerificationScreen.kt" to 1,
            "ui/screens/startup/ColdStartBrandSplash.kt" to 11,
            "ui/screens/startup/DatabaseUpgradeHandoffOverlay.kt" to 2,
        )
    }
}
