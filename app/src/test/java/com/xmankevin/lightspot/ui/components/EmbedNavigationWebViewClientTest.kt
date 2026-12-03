package com.xmankevin.lightspot.ui.components

import com.xmankevin.lightspot.ui.business.WebVideoNavigationMode
import com.xmankevin.lightspot.ui.business.hostMatchesAllowedEmbedHost
import com.xmankevin.lightspot.ui.business.shouldBlockWebVideoMainFrameNavigation
import com.xmankevin.lightspot.ui.business.webVideoLoginFinished
import com.xmankevin.lightspot.ui.business.youtubeWebViewHasLoginSession
import com.xmankevin.lightspot.util.video.YoutubeEmbedPolicy
import com.xmankevin.lightspot.ui.business.webVideoLoginContinueTarget
import com.xmankevin.lightspot.ui.business.webVideoLoginPlaybackUrl
import com.xmankevin.lightspot.ui.business.webVideoLoginReplacementUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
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
    fun loginPopup_rewritesYoutubeHomeToThisVideo() {
        val video = YoutubeEmbedPolicy.embedPageUrl("9pgdE5s-JX4")
        assertEquals(video, webVideoLoginPlaybackUrl("https://youtu.be/9pgdE5s-JX4?t=550"))
        assertEquals(video, webVideoLoginPlaybackUrl("https://www.youtube.com/watch?v=9pgdE5s-JX4"))
        assertEquals(
            video,
            webVideoLoginContinueTarget("https://youtu.be/9pgdE5s-JX4?t=550", null),
        )
        assertEquals(
            video,
            webVideoLoginContinueTarget("https://youtu.be/9pgdE5s-JX4?t=550", "https://www.youtube.com/"),
        )
        assertEquals(video, webVideoLoginReplacementUrl("https://m.youtube.com/?noapp=1", video))
        assertEquals(video, webVideoLoginReplacementUrl("https://m.youtube.com/?pli=1", video))
        assertEquals(video, webVideoLoginReplacementUrl("https://m.youtube.com/", video))
        assertEquals(
            video,
            webVideoLoginReplacementUrl("https://m.youtube.com/watch?v=9pgdE5s-JX4", video),
        )
        assertNull(webVideoLoginReplacementUrl("https://m.youtube.com/?noapp=1", "https://www.youtube.com/"))
        assertTrue(youtubeWebViewHasLoginSession("LOGIN_INFO=abc; SAPISID=def"))
        assertFalse(youtubeWebViewHasLoginSession("VISITOR_INFO1_LIVE=xyz"))
    }

    @Test
    fun loginPopup_keepsEmbedUrlAndSkipsBlank() {
        val video = YoutubeEmbedPolicy.embedPageUrl("9pgdE5s-JX4")
        assertNull(
            webVideoLoginReplacementUrl(
                "https://www.youtube.com/embed/9pgdE5s-JX4",
                video,
            ),
        )
        assertNull(webVideoLoginReplacementUrl("about:blank", "https://www.youtube.com/"))
    }

    @Test
    fun loginPopup_usesIntentBrowserFallback() {
        val next = webVideoLoginReplacementUrl(
            "intent://scan/#Intent;scheme=youtube;S.browser_fallback_url=https%3A%2F%2Fm.youtube.com%2F%3Fnoapp%3D1;end",
            "https://youtu.be/9pgdE5s-JX4",
        )
        assertEquals(YoutubeEmbedPolicy.embedPageUrl("9pgdE5s-JX4"), next)
    }

    @Test
    fun loginPopup_finishedOnlyOnRealYoutubeDestination() {
        assertTrue(webVideoLoginFinished("https://youtu.be/9pgdE5s-JX4?t=550"))
        assertTrue(webVideoLoginFinished("https://www.youtube.com/watch?v=9pgdE5s-JX4"))
        assertTrue(webVideoLoginFinished("https://www.youtube.com/embed/9pgdE5s-JX4"))
        assertTrue(webVideoLoginFinished("https://www.youtube.com/shorts/abc"))
        assertFalse(webVideoLoginFinished("https://m.youtube.com/?noapp=1"))
        assertFalse(webVideoLoginFinished("https://m.youtube.com/"))
        assertFalse(webVideoLoginFinished("https://accounts.google.com/ServiceLogin?service=youtube"))
        assertFalse(webVideoLoginFinished("about:blank"))
    }

    @Test
    fun hostMatchesAllowedEmbedHost_subdomain() {
        assertTrue(hostMatchesAllowedEmbedHost("bilibili.com", "player.bilibili.com"))
        assertTrue(hostMatchesAllowedEmbedHost("youtube-nocookie.com", "www.youtube-nocookie.com"))
        assertFalse(hostMatchesAllowedEmbedHost("bilibili.com", "example.com"))
    }
}
