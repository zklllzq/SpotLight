package com.xmankevin.lightspot.data.podcast

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.readCode
import com.xmankevin.lightspot.test.guard.SourceGuard

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class PodcastBgmPreviewGateTest {

    @Test
    fun newOwner_alwaysAccepted() {
        assertTrue(PodcastBgmPreviewGate.shouldAccept(null, 0L, "a", 1L))
        assertTrue(PodcastBgmPreviewGate.shouldAccept("a", 9L, "b", 1L))
    }

    @Test
    fun sameOwner_rejectsOlderRevision() {
        assertFalse(PodcastBgmPreviewGate.shouldAccept("a", 5L, "a", 4L))
        assertTrue(PodcastBgmPreviewGate.shouldAccept("a", 5L, "a", 5L))
        assertTrue(PodcastBgmPreviewGate.shouldAccept("a", 5L, "a", 6L))
    }

    @Test
    fun settingCard_doesNotWriteDataStoreWhileDragging() {
        val cwd = SourceGuard.repoFile("app")
        val file = listOf(
            File(cwd, "src/main/java/com/xmankevin/lightspot/ui/business/PodcastBgmVolumeSettingCard.kt"),
            File(cwd, "app/src/main/java/com/xmankevin/lightspot/ui/business/PodcastBgmVolumeSettingCard.kt"),
        ).first { it.isFile }
        val src = file.readCode()
        assertTrue(src.hasCode("previewBgmVolume"))
        assertTrue(src.hasCode("invalidateBgmPreview"))
        assertTrue(src.hasCode("onVolumePercentCommitted"))
        assertFalse(src.hasCode("setBgmVolumePercent"))
        assertFalse(src.hasCode("podcastSettingsDataStore"))
    }
}
