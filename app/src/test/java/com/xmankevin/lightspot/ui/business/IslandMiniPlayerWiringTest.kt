package com.xmankevin.lightspot.ui.business

import com.xmankevin.lightspot.test.guard.SourceGuard
import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.readCode
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class IslandMiniPlayerWiringTest {
    @Test
    fun beadCapturesItselfAndFullScreenGrowsFromThatCapture() {
        val player = SourceGuard.locate("ui/business/IslandMiniPlayer.kt").readCode()
        assertTrue(player.hasCode("UnifiedMiniPlayerBead("))
        assertTrue(player.hasCode("FluxGrowOriginStore.podcastMiniArmed = true"))
        assertTrue(player.hasCode("anchorKey = PODCAST_MINI_ANCHOR_KEY"))
        assertTrue(player.hasCode("cliId = \"podcast.mini.toggle\""))
        // 进度环的平滑在统一层；业务层只给目标进度，不写动效规格。
        assertTrue(player.hasCode("rememberMiniPlayerRingProgress("))
        assertFalse(player.hasCode("tween(") || player.hasCode("Animatable("))
        val bead = SourceGuard.locate("ui/unified/UnifiedMiniPlayerBead.kt").readCode()
        assertTrue(bead.hasCode("FluxGrowOriginStore.capture"))
        assertTrue(bead.hasCode("FluxGrowOriginStore.noteOpenedAnchor(anchorKey)"))
        assertTrue(bead.hasCode("FrostedBarBackgroundLayer"))
        assertTrue(bead.hasCode("miniReveal"))
        assertTrue(bead.hasCode("Crossfade"))
        assertTrue(bead.hasCode("MiniPlayerTravelMs"))
        assertTrue(bead.hasCode("requiredSize(BeadSize)"))
        assertTrue(bead.hasCode("BottomCapsuleIslandInset"))
        assertFalse(bead.hasCode("UnifiedCircleButton"))
        val layer = SourceGuard.locate("ui/screens/PodcastFullScreenSlideLayer.kt").readCode()
        assertTrue(layer.hasCode("FluxGrowOriginStore.podcastMiniArmed"))
        assertTrue(layer.hasCode("FluxGrowPage("))
        val settings = SourceGuard.locate("ui/screens/SettingsScreen.kt").readCode()
        assertTrue(settings.hasCode("anchorKey = pageKey"))
        val podcast = SourceGuard.locate("ui/business/UnifiedPodcastCard.kt").readCode()
        assertTrue(podcast.hasCode("anchorKey = entry.id"))
    }
}
