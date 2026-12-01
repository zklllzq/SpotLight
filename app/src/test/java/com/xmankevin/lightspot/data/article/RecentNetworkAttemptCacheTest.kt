package com.xmankevin.lightspot.data.article

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RecentNetworkAttemptCacheTest {

    private var now = 1_000L
    private val recent = RecentNetworkAttemptCache<String>(windowMs = 5_000L, nowMs = { now })

    @Test
    fun withinWindow_reusesSameLinkOnly() {
        recent.put("https://a.example/1", "ready")
        now += 72
        assertEquals("ready", recent.get("https://a.example/1"))
        assertNull(recent.get("https://a.example/2"))
    }

    @Test
    fun pastWindow_expires() {
        recent.put("https://a.example/1", "ready")
        now += 5_001
        assertNull(recent.get("https://a.example/1"))
    }

    @Test
    fun put_prunesExpiredEntriesOfOtherLinks() {
        recent.put("https://a.example/old", "old")
        now += 6_000
        recent.put("https://a.example/new", "new")
        now -= 6_000
        assertNull("过期项在写入时已清掉，不会因时钟回看复活", recent.get("https://a.example/old"))
    }
}
