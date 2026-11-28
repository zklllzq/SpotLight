package com.xmankevin.lightspot.ui

import com.xmankevin.lightspot.test.guard.hasCode
import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 防回归：横屏播客 Tab 左栏（列表+顶栏）须 live compose，不得包 [LandscapePaneUnderDetailHost]。
 * 该 Host 语义是「子级全屏盖住本 pane」；播客分栏子级在右栏，冻左栏会导致父级概率性空白。
 */
class LandscapePodcastLeftPaneGuardTest {

    @Test
    fun landscapePodcastLeftPane_doesNotUseFullFreezeHost() {
        val source = tabPagerLayersSource()
        val start = source.lastIndexOf("Box(", source.indexOf(".then(podcastParentMod)"))
        // 右栏外壳是分割线光晕宿主；以它的调用形态为左栏块终点。
        val end = source.lastIndexOf("ParentChildDividerGlowHost(", source.indexOf(".then(podcastChildMod)"))
        assertTrue("未找到横屏播客左栏锚点", start >= 0 && end > start)
        val podcastLandscapeBlock = source.substring(start, end)
        // PodcastScreen 已移入 movableContentOf（跨横竖屏保留实例），左栏改为直接调用 podcastContent()，
        // 语义不变：左栏仍是 live compose 承载列表+顶栏，未被任何冻结 Host 包裹。
        assertTrue(
            "横屏播客左栏应直接承载播客列表内容（movableContent 的 podcastContent()）",
            podcastLandscapeBlock.hasCode("podcastContent()"),
        )
        assertTrue(
            "podcastContent 须由 PodcastScreen 承载",
            source.substringAfter("val podcastContent = remember").hasCode("PodcastScreen("),
        )
        assertFalse(
            "横屏播客左栏不得调用 LandscapePaneUnderDetailHost",
            podcastLandscapeBlock.hasCode("LandscapePaneUnderDetailHost("),
        )
    }

    private fun tabPagerLayersSource(): String =
        com.xmankevin.lightspot.test.guard.SourceGuard.readFamily("ui/LightSpotHomeTabPagerLayers.kt")
}
