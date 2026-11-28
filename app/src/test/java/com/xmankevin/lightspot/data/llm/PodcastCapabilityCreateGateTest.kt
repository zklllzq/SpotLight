package com.xmankevin.lightspot.data.llm

import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

import com.xmankevin.lightspot.data.llm.podcast.PodcastCapabilityCreateGate
class PodcastCapabilityCreateGateTest {

    @Test
    fun disabled_returnsAiPodcastToast() {
        val toast = PodcastCapabilityCreateGate.blockedCreateToast(capabilityDisabled = true)
        assertNotNull(toast)
        val text = toast.orEmpty()
        assertTrue(text.contains("AI 播客"))
        assertTrue(text.contains("AI 能力管理"))
    }

    @Test
    fun enabled_returnsNull() {
        assertNull(PodcastCapabilityCreateGate.blockedCreateToast(capabilityDisabled = false))
    }
}
