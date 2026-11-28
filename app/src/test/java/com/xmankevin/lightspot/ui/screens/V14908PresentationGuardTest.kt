package com.xmankevin.lightspot.ui.screens

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.readCode
import com.xmankevin.lightspot.test.guard.SourceGuard
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class V14908PresentationGuardTest {
    @Test
    fun podcastFullscreenReusesExistingSample() {
        val src = SourceGuard.readFamily("ui/screens/PodcastFullScreen.kt")
        assertTrue(src.hasCode("PodcastFullscreenColorField"))
        assertTrue(src.hasCode("preferTopBarBackdrop = true"))
        assertTrue(src.hasCode("fadeVerticalEdgesToBackground"))
        assertFalse(src.hasCode("rememberLayerBackdrop"))
        assertFalse(src.hasCode("listOf(surfaceColor, Color.Transparent)"))
        assertTrue(src.hasCode("ForceLightSpotDarkContent"))
        assertTrue(src.hasCode("padding(top = topBarHeight)"))
        assertTrue(src.hasCode("backplateAlpha = 0f"))
        assertTrue(src.hasCode("LocalSampleExistingTopBarBackdrop provides true"))
        val subtitle = src.substringAfter("LazyColumn(").substringBefore("itemsIndexed(")
        assertTrue(subtitle.hasCode("start = 24.dp"))
        assertFalse(subtitle.hasCode("padding(horizontal = 24.dp)"))
        assertFalse(src.hasCode("backgroundColor = MaterialTheme.colorScheme.surface"))
        assertFalse(src.hasCode("rememberLayerBackdrop"))
        val field = SourceGuard.readFamily("ui/screens/PodcastFullscreenColorField.kt")
        assertTrue(field.hasCode("paletteFromCoverPixels"))
        assertTrue(field.hasCode("SingletonImageLoader"))
        assertTrue(field.hasCode("drawSandField"))
        assertTrue(field.hasCode("animateColorAsState"))
        assertFalse(field.hasCode("Brush.linearGradient"))
        assertFalse(field.hasCode("drawImage"))
        assertFalse(field.hasCode(".blur("))
        // 色场往外多画一圈只给采样；屏上由页外壳统一裁掉。
        assertFalse(src.hasCode("isEmbeddedInDoublePane) Modifier.clipToBounds()"))
        assertTrue(src.contains(".fillMaxSize()\n            .clipToBounds(),"))
        assertTrue(field.hasCode("PodcastSandSampleOverscan = FrostedChromeBlurRadius * 2"))
        assertTrue(field.hasCode("translate(-over, -over)"))
        assertFalse(field.hasCode("clipToBounds()"))
        assertFalse(field.hasCode("clip = false"))
        val slide = SourceGuard.readFamily("ui/screens/PodcastFullScreenSlideLayer.kt")
        assertTrue(slide.hasCode("shouldFullScreenSkipDrivePlayer(playbackState.currentPodcastId, shown.id)"))
        // 不驱动播放器时写回壳层展开条目，不在本层另记（旋转换宿主会丢）。
        assertTrue(slide.hasCode("showEntry(prev)"))
        assertTrue(slide.hasCode("showEntry(next)"))
        assertFalse(slide.hasCode("skippedTo"))
        val chrome = SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/LightSpotAppChrome.kt").readCode()
        assertTrue(chrome.hasCode("val showExpandedPodcastEntry: (PodcastEntry) -> Unit"))
        val activity = SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/MainActivity.kt").readCode()
        assertTrue(activity.hasCode("LocalPodcastFullScreenShowEntry provides lightSpotAppChrome.showExpandedPodcastEntry"))
    }

    @Test
    fun edgeFillLivesOnlyInsideGlassBitmap() {
        val scaffold = SourceGuard.readFamily("ui/unified/AdaptiveScaffold.kt")
        val topBar = SourceGuard.readFamily("ui/unified/glass/TopBarFrostedBackdrop.kt")
        val glass = SourceGuard.readFamily("ui/unified/glass/LiquidGlassBackdrop.kt")
        // 贴边垫色只在 Kyant 效果位图里画（随玻璃形状裁切），不再在屏上画出布局的垫条。
        assertTrue(glass.hasCode("TileMode.Mirror"))
        assertTrue(glass.hasCode("onDrawBackdrop = { drawBackdrop ->"))
        assertTrue(glass.hasCode("drawGlassEdgeSampleFill"))
        assertTrue(glass.hasCode("backdropSamplingIdentity() is LayerBackdrop"))
        assertFalse(scaffold.hasCode("GlassRecordingEdgePad"))
        assertFalse(topBar.hasCode("GlassRecordingEdgePad"))
        assertFalse(SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/ui/unified/glass/GlassRecordingEdgePad.kt").exists())
        assertTrue(topBar.hasCode(".background(glassSampleEdgeColor())"))
        assertFalse(scaffold.hasCode("frostedDrawExtendHorizontal"))
    }
}
