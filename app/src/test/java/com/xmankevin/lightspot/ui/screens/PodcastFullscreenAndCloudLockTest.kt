package com.xmankevin.lightspot.ui.screens

import com.xmankevin.lightspot.test.guard.hasText
import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.SourceGuard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import com.xmankevin.lightspot.test.guard.KotlinAst

class PodcastFullscreenAndCloudLockTest {
    @Test
    fun subtitlesReuseListMotionAndLowerOnlyNonCurrentBlur() {
        val page = SourceGuard.read("ui/screens/PodcastFullScreen.kt")
        assertTrue(page.hasCode("CardListSoftEnterFadeMs"))
        assertTrue(page.hasCode("DampingRatioMediumBouncy"))
        assertTrue(page.hasCode("StiffnessLow"))
        assertTrue(page.hasCode("ListItemFadeInSpec"))
        assertTrue(page.hasCode("ListItemFadeOutSpec"))
        assertTrue(page.hasCode("targetValue = if (isCurrent) 0.dp else 0.6.dp"))
        assertTrue(page.hasCode("PodcastFullscreenSubtitleText("))
        assertTrue(page.hasCode("targetValue = if (isCurrent) 0.dp else 0.6.dp"))
    }

    @Test
    fun flowPausesWithPlaybackAndUnplayedTrackIsWhiteOnlyOnFullscreen() {
        val field = SourceGuard.read("ui/screens/PodcastFullscreenColorField.kt")
        assertTrue(field.hasCode("playing: Boolean = true"))
        assertTrue(field.hasCode("if (!playing) return@LaunchedEffect"))
        val page = SourceGuard.read("ui/screens/PodcastFullScreen.kt")
        assertTrue(page.hasCode("PodcastFullscreenColorField(entry, playing = playbackState.isPlaying)"))
        val controls = SourceGuard.read("ui/screens/PodcastFullScreenPlaybackControls.kt")
        assertTrue(controls.hasCode("inactiveTrackColor = Color.White.copy(alpha = 0.45f)"))
        val slider = SourceGuard.read("ui/unified/UnifiedSlider.kt")
        assertTrue(slider.hasCode("inactiveTrackColor: Color? = null"))
        assertTrue(slider.hasCode("inactiveTrackColor ?: MaterialTheme.colorScheme.onSurface.copy(alpha = 0.25f)"))
    }

    @Test
    fun topBarDoesNotDragToCollapse() {
        val layer = SourceGuard.read("ui/screens/PodcastFullScreenSlideLayer.kt")
        val page = SourceGuard.read("ui/screens/PodcastFullScreen.kt")
        val surface = SourceGuard.read("cli/CliProductSurface.kt")
        assertFalse(layer.hasCode("podcastTopBarDragToCollapse"))
        assertFalse(page.hasCode("podcastTopBarDragToCollapse"))
        assertFalse(surface.hasCode("podcast.player.drag_collapse"))
        assertTrue(page.hasCode("backCliHitId = \"podcast.player.collapse\""))
    }

    @Test
    fun alwaysCloudPodcastMenuIsDoubaoAndDoesNotCallAnotherTextModel() {
        val screen = SourceGuard.read("ui/screens/AiCapabilitySettingsScreen.kt")
        assertTrue(screen.hasCode("item.id == \"podcast\" && item.currentChoice == ModelChoice.CLOUD_ONLY"))
        val alwaysCloud = screen.substringAfter("item.currentChoice == ModelChoice.CLOUD_ONLY")
            .substringBefore("} else {")
        assertTrue(alwaysCloud.hasText("豆包播客大模型"))
        assertTrue(alwaysCloud.hasCode("selected = true"))
        assertFalse(alwaysCloud.hasCode("DeepSeekModel"))
        assertTrue(screen.hasCode("DeepSeekModel.DISPLAY_V4_PRO"))
        assertTrue(screen.hasCode("DeepSeekModel.DISPLAY_V4_FLASH"))
        val label = SourceGuard.read("ui/screens/LlmSettingsViewModel.kt")
        assertTrue(label.hasCode("state.capabilityChoices[AiCapability.PODCAST.key] == ModelChoice.CLOUD_ONLY"))
        assertFalse(label.hasCode("if (id == \"podcast\") return \"豆包播客大模型\""))
        val runner = SourceGuard.read("data/llm/podcast/PodcastRunner.kt")
        val cloud = KotlinAst.function(KotlinAst.parseMain("data/llm/podcast/PodcastRunner.kt"), "runCloudPodcastGeneration")
        assertTrue(KotlinAst.callCount(cloud, "invokeCloudLlmForCapability") == 0)
        assertTrue(KotlinAst.callCount(cloud, "generateCloudSingleNarrateScript") == 0)
        assertTrue(KotlinAst.dotChains(cloud).any { it.startsWith("VolcEngineTtsApi.synthesizePodcast(") })
        assertTrue(runner.lineSequence().count() <= 1018)
    }

    @Test
    fun finishedPreVectorizationDropsTheNotificationWithoutRemovingTheOverlayRule() {
        val coordinator = SourceGuard.read("data/llm/prevec/PreVecKeepAliveCoordinator.kt")
        val dismiss = coordinator.let { KotlinAst.functionTail(it, "dismissSharedInferenceNotificationWhenInteractive") }
        assertFalse(dismiss.hasCode("RUNNING_FULL"))
        assertTrue(dismiss.hasCode("hasActiveBackgroundPreVectorizationWork()"))
        assertTrue(dismiss.hasCode("InferenceService.stopWhenIdle"))
        assertTrue(coordinator.hasCode("fun shouldHoldKeepAliveOverlayNow()"))
        assertTrue(coordinator.hasCode("shouldHoldKeepAliveOverlay("))
        assertTrue(coordinator.hasText("后台预向量化中"))
        val attach = SourceGuard.read("service/InferenceForegroundAttach.kt")
        assertTrue(attach.hasCode("else -> null"))
        assertEquals(0, attach.replace("不再补「推理任务进行中」占位", "").let { cleaned ->
            Regex("推理任务进行中").findAll(cleaned).count()
        })
    }
}
