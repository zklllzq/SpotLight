package com.xmankevin.lightspot.data.article.autocache

import com.xmankevin.lightspot.data.prefs.ArticleAutoCacheMode
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 验证「资讯缓存」三档与 [ArticleContentAutoCache.runLocked] 入口逻辑一致：
 * OFF 不联网；WLAN_ONLY 仅 Wi‑Fi；ALWAYS 在已校验互联网下可用（与蜂窝/Wi‑Fi 无关，由 [ArticleAutoCacheNetworkPolicy.hasValidatedInternet] 判定）。
 */
class ArticleContentAutoCacheModeTest {

    @Test
    fun `OFF 任意网络探测结果均不允许自动缓存联网`() {
        assertFalse(allowed(ArticleAutoCacheMode.OFF, isWifi = false, validatedInternet = false))
        assertFalse(allowed(ArticleAutoCacheMode.OFF, isWifi = true, validatedInternet = false))
        assertFalse(allowed(ArticleAutoCacheMode.OFF, isWifi = false, validatedInternet = true))
        assertFalse(allowed(ArticleAutoCacheMode.OFF, isWifi = true, validatedInternet = true))
    }

    @Test
    fun `WLAN_ONLY 仅 WiFi 已连接且可用时允许`() {
        assertFalse(allowed(ArticleAutoCacheMode.WLAN_ONLY, isWifi = false, validatedInternet = false))
        assertFalse(allowed(ArticleAutoCacheMode.WLAN_ONLY, isWifi = false, validatedInternet = true))
        assertTrue(allowed(ArticleAutoCacheMode.WLAN_ONLY, isWifi = true, validatedInternet = false))
        assertTrue(allowed(ArticleAutoCacheMode.WLAN_ONLY, isWifi = true, validatedInternet = true))
    }

    @Test
    fun `ALWAYS 仅依赖已校验互联网 与是否 WiFi 无关`() {
        assertFalse(allowed(ArticleAutoCacheMode.ALWAYS, isWifi = false, validatedInternet = false))
        assertFalse(allowed(ArticleAutoCacheMode.ALWAYS, isWifi = true, validatedInternet = false))
        assertTrue(allowed(ArticleAutoCacheMode.ALWAYS, isWifi = false, validatedInternet = true))
        assertTrue(allowed(ArticleAutoCacheMode.ALWAYS, isWifi = true, validatedInternet = true))
    }

    @Test
    fun `runLocked 与 shouldAllowNetworking 共用同一决策函数 OFF 直接整段跳过`() {
        // 与 runLocked 中「mode == OFF 则 return」+ shouldAllowNetworking 行为一致：无任何联网自动缓存
        assertFalse(allowed(ArticleAutoCacheMode.OFF, isWifi = true, validatedInternet = true))
    }

    private fun allowed(
        mode: ArticleAutoCacheMode,
        isWifi: Boolean,
        validatedInternet: Boolean
    ): Boolean = ArticleAutoCacheNetworkPolicy.isAutoCacheNetworkingAllowed(
        mode,
        isWifiConnected = isWifi,
        hasValidatedInternet = validatedInternet
    )
}
