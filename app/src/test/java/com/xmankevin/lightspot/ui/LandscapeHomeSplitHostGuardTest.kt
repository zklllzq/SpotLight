package com.xmankevin.lightspot.ui

import com.xmankevin.lightspot.test.guard.hasCode
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 防回归：横屏首页左栏「左列表 + 右文章」须用 [LandscapeSplitHomeListHost]，
 * 不得误用 [LandscapePaneUnderDetailHost]（整树 GPU 冻结 + 吞触摸导致列表卡死）。
 */
class LandscapeHomeSplitHostGuardTest {

    /**
     * HomeScreen 已移入 movableContentOf（声明位置在 parentHost 之前），旧的
     * `substringBefore("HomeScreen(")` 因此失去右边界、一路扫到文件末尾，
     * 撞上「不得包 LandscapePaneUnderDetailHost」这句防御性注释而误判。
     * 改为直接锁定 parentHost 之后的首个 Host 调用——注释里的裸类名不带 `(`，不会参与匹配。
     */
    @Test
    fun landscapeHomeLeftPane_usesSplitHost_notFullFreezeHost() {
        val source = homeTabPagerLayersSource()
        val afterParentHost = source.substringAfter("val parentHost")
        val firstHostCall = Regex("""Landscape\w*Host\(""").find(afterParentHost)?.value
            ?: error("未在 val parentHost 之后找到任何 Landscape*Host( 调用")
        assertEquals(
            "横屏首页左栏须用 LandscapeSplitHomeListHost，不得用 LandscapePaneUnderDetailHost（全屏 overlay 冻结语义）",
            "LandscapeSplitHomeListHost(",
            firstHostCall,
        )
    }

    /**
     * 防回归：横屏资讯右栏长出层的 visible 必须是「有/无文章」布尔量。曾因 target 误用文章 link 字符串，
     * 导致右栏始终空白且无进出动画；换篇时也不得重新长出。
     */
    @Test
    fun landscapeHomeDetailPane_animTargetIsBoolean_matchesShowingTrueGate() {
        val source = homeTabPagerLayersSource()
        val assignment = source.lineSequence()
            .map { it.trim() }
            .firstOrNull { it.startsWith("val articlePaneAnimTarget") }
            ?: error("未找到 articlePaneAnimTarget 赋值")
        assertTrue(
            "articlePaneAnimTarget 应基于 hasArticlePane 布尔量，实际：$assignment",
            assignment.contains("hasArticlePane"),
        )
        assertFalse(
            "articlePaneAnimTarget 不得赋值为文章 link（currentLink），否则与 `showing == true` 判定不一致：$assignment",
            assignment.contains("currentLink"),
        )
        assertTrue(
            "横屏资讯右栏须与播客 / 设置右栏同一个长出层，以 articlePaneAnimTarget 直接门控",
            source.hasCode("FluxGrowPage(") && source.hasCode("visible = articlePaneAnimTarget"),
        )
    }

    @Test
    fun landscapeHomeLeftPane_wiresSplitPaneSelectedArticleLink() {
        val source = homeTabPagerLayersSource()
        // movableContent 单点后横竖屏共用一处调用，横屏侧由 useNavRail 分支给出 link；
        // 收回位移到位（selectionBorderReleased）后不再给 link，描边从那一刻开始淡。
        assertTrue(
            "横屏 HomeScreen 应传入 splitPaneSelectedArticleLink（navRail 且未到位时为选中文章 link）",
            source.hasCode(
                "splitPaneSelectedArticleLink = if (useNavRail && !sessionState.article.selectionBorderReleased) " +
                    "{ selectedArticle?.link } else { null }",
            ),
        )
        val homeScreenSource = homeScreenSource()
        assertTrue(
            "HomeScreen 应声明 splitPaneSelectedArticleLink 参数",
            homeScreenSource.hasCode("splitPaneSelectedArticleLink: String? = null"),
        )
        assertTrue(
            "FeedCard 列表应使用 isSelected 绑定分栏选中 link",
            homeScreenSource.hasCode("isSelected = splitPaneSelectedArticleLink != null"),
        )
    }

    @Test
    fun landscapePodcastLeftPane_wiresFullScreenExpandedEntryId() {
        val source = homeTabPagerLayersSource()
        // movableContent 内该门控变量名为 fullScreenShown（外层 podcastFullScreenShown 的同义局部量）
        assertTrue(
            "横屏 PodcastScreen 应传入 fullScreenExpandedEntryId",
            source.hasCode("fullScreenExpandedEntryId = if (fullScreenShown)"),
        )
        val podcastScreenSource = podcastScreenSource()
        assertTrue(
            "PodcastScreen 应声明 fullScreenExpandedEntryId 参数",
            podcastScreenSource.hasCode("fullScreenExpandedEntryId: String? = null"),
        )
        assertTrue(
            "播客卡片应使用 expandEnabled 禁用已全屏条目的放大按钮",
            podcastScreenSource.hasCode("expandEnabled = fullScreenExpandedEntryId != entry.id"),
        )
    }

    private fun podcastScreenSource(): String =
        com.xmankevin.lightspot.test.guard.SourceGuard.readFamily("ui/screens/PodcastScreen.kt")

    private fun homeScreenSource(): String =
        com.xmankevin.lightspot.test.guard.SourceGuard.readFamily("ui/screens/HomeScreen.kt")

    private fun homeTabPagerLayersSource(): String =
        com.xmankevin.lightspot.test.guard.SourceGuard.readFamily("ui/LightSpotHomeTabPagerLayers.kt")
}
