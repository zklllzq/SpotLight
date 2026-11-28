package com.xmankevin.lightspot.data.prefs

import org.junit.Assert.assertEquals
import org.junit.Test

/** 持久化字符串与枚举互转，与 [ArticleAutoCacheSettingsDataStore] 写入的 name 一致。 */
class ArticleAutoCacheModeStorageTest {

    @Test
    fun `fromStorage 解析三档枚举名`() {
        assertEquals(ArticleAutoCacheMode.OFF, ArticleAutoCacheMode.fromStorage("OFF"))
        assertEquals(ArticleAutoCacheMode.WLAN_ONLY, ArticleAutoCacheMode.fromStorage("WLAN_ONLY"))
        assertEquals(ArticleAutoCacheMode.ALWAYS, ArticleAutoCacheMode.fromStorage("ALWAYS"))
    }

    @Test
    fun `fromStorage 非法或空回退 OFF`() {
        assertEquals(ArticleAutoCacheMode.OFF, ArticleAutoCacheMode.fromStorage(null))
        assertEquals(ArticleAutoCacheMode.OFF, ArticleAutoCacheMode.fromStorage(""))
        assertEquals(ArticleAutoCacheMode.OFF, ArticleAutoCacheMode.fromStorage("wlan_only"))
        assertEquals(ArticleAutoCacheMode.OFF, ArticleAutoCacheMode.fromStorage("unknown"))
    }
}
