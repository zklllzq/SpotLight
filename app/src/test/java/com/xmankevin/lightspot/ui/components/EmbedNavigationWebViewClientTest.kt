package com.xmankevin.lightspot.ui.components

import com.xmankevin.lightspot.ui.business.WebVideoNavigationMode
import com.xmankevin.lightspot.ui.business.hostMatchesAllowedEmbedHost
import com.xmankevin.lightspot.ui.business.shouldBlockWebVideoMainFrameNavigation
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EmbedNavigationWebViewClientTest {

    @Test
    fun iframeShell_blocksBilibiliVideoPage() {
        val mode = WebVideoNavigationMode.IframeShell
        assertTrue(
            shouldBlockWebVideoMainFrameNavigation(
                mode,
                "https://www.bilibili.com/video/BV1GJ411x7h7"
            )
        )
    }

    @Test
    fun iframeShell_allowsAboutBlank() {
        assertFalse(
            shouldBlockWebVideoMainFrameNavigation(
                WebVideoNavigationMode.IframeShell,
                "about:blank"
            )
        )
    }

    @Test
    fun directEmbed_allowsSameHost() {
        val mode = WebVideoNavigationMode.DirectEmbedHost("www.youtube-nocookie.com")
        assertFalse(
            shouldBlockWebVideoMainFrameNavigation(
                mode,
                "https://www.youtube-nocookie.com/embed/abc?autoplay=1"
            )
        )
    }

    @Test
    fun directEmbed_allowsSameRegisteredDomain_butBlocksForeignRoot() {
        val mode = WebVideoNavigationMode.DirectEmbedHost("player.bilibili.com")
        // 同注册域 bilibili.com：www 主站与 player 子域同根，允许（不 block）
        assertFalse(
            shouldBlockWebVideoMainFrameNavigation(
                mode,
                "https://www.bilibili.com/video/BV1xx"
            )
        )
        // 同 host：player 域内，允许
        assertFalse(
            shouldBlockWebVideoMainFrameNavigation(
                mode,
                "https://player.bilibili.com/player.html?bvid=BV1xx"
            )
        )
        // 跨注册域：example.com 与 bilibili.com 不同根，block
        assertTrue(
            shouldBlockWebVideoMainFrameNavigation(
                mode,
                "https://example.com/foo"
            )
        )
    }

    @Test
    fun hostMatchesAllowedEmbedHost_subdomain() {
        assertTrue(hostMatchesAllowedEmbedHost("bilibili.com", "player.bilibili.com"))
        assertTrue(hostMatchesAllowedEmbedHost("youtube-nocookie.com", "www.youtube-nocookie.com"))
        assertFalse(hostMatchesAllowedEmbedHost("bilibili.com", "example.com"))
    }
}
