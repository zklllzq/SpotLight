package com.xmankevin.lightspot.data.source

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.readCode
import com.xmankevin.lightspot.test.guard.SourceGuard

import coil3.network.NetworkHeaders
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import java.io.File

import com.xmankevin.lightspot.data.article.ARTICLE_BROWSER_USER_AGENT
import com.xmankevin.lightspot.data.network.CoilWafNetworkInterceptor
import com.xmankevin.lightspot.data.network.IMAGE_REQUEST_ACCEPT
import com.xmankevin.lightspot.data.network.WafTokenCookieStore
import com.xmankevin.lightspot.data.network.mergeCoilImageNetworkHeaders
class CoilWafNetworkHeadersTest {

    @Before
    fun setUp() {
        WafTokenCookieStore.clearForTests()
    }

    @After
    fun tearDown() {
        WafTokenCookieStore.clearForTests()
    }

    @Test
    fun fillsBrowserUaAndImageAcceptWhenMissing() {
        val merged = mergeCoilImageNetworkHeaders(
            IMAGE_ON_SAME_HOST,
            NetworkHeaders.EMPTY,
        )
        assertEquals(ARTICLE_BROWSER_USER_AGENT, merged["User-Agent"])
        assertEquals(IMAGE_REQUEST_ACCEPT, merged["Accept"])
        assertEquals("en-US,en;q=0.9", merged["Accept-Language"])
        assertNull(merged["Cookie"])
    }

    @Test
    fun attachesWafTokenForExactImageHost() {
        WafTokenCookieStore.importFromWebView(
            ARTICLE,
            "aws-waf-token=proof",
            nowMs = System.currentTimeMillis(),
        )
        val merged = mergeCoilImageNetworkHeaders(IMAGE_ON_SAME_HOST, NetworkHeaders.EMPTY)
        assertEquals("aws-waf-token=proof", merged["Cookie"])
    }

    @Test
    fun doesNotAttachTokenToOtherHost() {
        WafTokenCookieStore.importFromWebView(
            ARTICLE,
            "aws-waf-token=proof",
            nowMs = System.currentTimeMillis(),
        )
        val merged = mergeCoilImageNetworkHeaders(
            "https://i0.wp.com/cdn/photo.jpg",
            NetworkHeaders.EMPTY,
        )
        assertNull(merged["Cookie"])
    }

    @Test
    fun doesNotOverrideCallerWafCookie() {
        WafTokenCookieStore.importFromWebView(
            ARTICLE,
            "aws-waf-token=stored",
            nowMs = System.currentTimeMillis(),
        )
        val existing = NetworkHeaders.Builder().apply {
            this["Cookie"] = "aws-waf-token=caller"
        }.build()
        val merged = mergeCoilImageNetworkHeaders(IMAGE_ON_SAME_HOST, existing)
        assertEquals("aws-waf-token=caller", merged["Cookie"])
    }

    @Test
    fun sourceLock_imageLoaderRegistersWafInterceptor() {
        val app = SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/LightSpotApp.kt")
            .takeIf { it.isFile }
            ?: SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/LightSpotApp.kt")
        val text = app.readCode()
        assertEquals(true, text.hasCode("CoilWafNetworkInterceptor"))
        assertEquals(true, text.hasCode("add(CoilWafNetworkInterceptor)"))
    }

    private companion object {
        const val ARTICLE = "https://cn.technode.com/post/example/"
        const val IMAGE_ON_SAME_HOST = "https://cn.technode.com/wp-content/uploads/photo.jpg"
    }
}
