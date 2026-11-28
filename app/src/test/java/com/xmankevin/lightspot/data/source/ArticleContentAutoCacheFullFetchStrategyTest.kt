package com.xmankevin.lightspot.data.article.autocache

import org.junit.Assert.assertEquals
import org.junit.Test

class ArticleContentAutoCacheFullFetchStrategyTest {

    @Test
    fun `已登记WAF且无token只入队不打OkHttp`() {
        assertEquals(
            ArticleContentAutoCache.FullFetchStrategy.SkipEnqueueUnlock,
            ArticleContentAutoCache.resolveFullFetchStrategy(
                requiresBrowserResolution = true,
                hasReusableWafToken = false,
            ),
        )
    }

    @Test
    fun `有token优先Engine_OkHttp预热`() {
        assertEquals(
            ArticleContentAutoCache.FullFetchStrategy.EngineOkHttp,
            ArticleContentAutoCache.resolveFullFetchStrategy(
                requiresBrowserResolution = true,
                hasReusableWafToken = true,
            ),
        )
        assertEquals(
            ArticleContentAutoCache.FullFetchStrategy.EngineOkHttp,
            ArticleContentAutoCache.resolveFullFetchStrategy(
                requiresBrowserResolution = false,
                hasReusableWafToken = true,
            ),
        )
    }

    @Test
    fun `未知host走Scraper探测`() {
        assertEquals(
            ArticleContentAutoCache.FullFetchStrategy.ScraperProbe,
            ArticleContentAutoCache.resolveFullFetchStrategy(
                requiresBrowserResolution = false,
                hasReusableWafToken = false,
            ),
        )
    }
}
