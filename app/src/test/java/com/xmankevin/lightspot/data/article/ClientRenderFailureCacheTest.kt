package com.xmankevin.lightspot.data.article

import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class ClientRenderFailureCacheTest {

    private val link = "https://example.com/a"

    @Before
    fun setUp() = ClientRenderFailureCache.clearAllForTests()

    @After
    fun tearDown() = ClientRenderFailureCache.clearAllForTests()

    @Test
    fun recordedLink_coolsDownUntilWindowEnds() {
        ClientRenderFailureCache.record(link, nowMs = 1_000L)
        assertTrue(ClientRenderFailureCache.isCoolingDown(link, nowMs = 1_000L + ClientRenderFailureCache.CooldownMs - 1))
        assertFalse(ClientRenderFailureCache.isCoolingDown(link, nowMs = 1_000L + ClientRenderFailureCache.CooldownMs))
    }

    @Test
    fun cooldownIsPerLink_notPerHost() {
        ClientRenderFailureCache.record(link, nowMs = 1_000L)
        assertFalse(ClientRenderFailureCache.isCoolingDown("https://example.com/b", nowMs = 1_001L))
    }

    @Test
    fun clear_liftsCooldown() {
        ClientRenderFailureCache.record(link, nowMs = 1_000L)
        ClientRenderFailureCache.clear(link)
        assertFalse(ClientRenderFailureCache.isCoolingDown(link, nowMs = 1_001L))
    }

    @Test
    fun unknownLink_isNotCoolingDown() {
        assertFalse(ClientRenderFailureCache.isCoolingDown(link, nowMs = 1L))
    }
}
