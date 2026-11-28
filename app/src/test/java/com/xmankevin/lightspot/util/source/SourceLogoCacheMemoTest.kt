package com.xmankevin.lightspot.util.source

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.xmankevin.lightspot.test.guard.SourceGuard
import com.xmankevin.lightspot.test.guard.hasCode
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** 来源 logo：组合阶段每源只查一次盘，之后由后台 ensureCached / 删除缓存维护。 */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class SourceLogoCacheMemoTest {

    private val app: Application get() = ApplicationProvider.getApplicationContext()

    private fun writeLogo(rssUrl: String) =
        SourceLogoCache.logoFile(app, "", rssUrl).apply {
            parentFile?.mkdirs()
            writeBytes(byteArrayOf(1, 2, 3))
        }

    @Test
    fun cachedFile_returnedAsPath_andLaterLookupsDoNotTouchDisk() {
        val rss = "https://memo-a.example.com/feed"
        val file = writeLogo(rss)
        assertEquals(file.absolutePath, SourceLogoCache.getLogoModel(app, "A", rss))

        file.delete()
        assertEquals("首次之后不再查盘", file.absolutePath, SourceLogoCache.getLogoModel(app, "A", rss))
    }

    @Test
    fun ensureCached_refreshesMemoFromDisk() = runBlocking {
        val rss = "https://memo-b.example.com/feed"
        assertEquals("https://memo-b.example.com/favicon.ico", SourceLogoCache.getLogoModel(app, "B", rss))

        val file = writeLogo(rss)
        SourceLogoCache.ensureCached(app, "B", rss)
        assertEquals(file.absolutePath, SourceLogoCache.getLogoModel(app, "B", rss))
    }

    @Test
    fun removeCacheForRssUrl_dropsMemoAndFile() {
        val rss = "https://memo-c.example.com/feed"
        val file = writeLogo(rss)
        assertEquals(file.absolutePath, SourceLogoCache.getLogoModel(app, "C", rss))

        SourceLogoCache.removeCacheForRssUrl(app, " HTTPS://memo-c.example.com/feed ")
        assertFalse(file.exists())
        assertEquals("https://memo-c.example.com/favicon.ico", SourceLogoCache.getLogoModel(app, "C", rss))
    }

    @Test
    fun clearAllRssLogoCache_dropsRssMemos() {
        val rss = "https://memo-d.example.com/feed"
        writeLogo(rss)
        SourceLogoCache.getLogoModel(app, "D", rss)

        SourceLogoCache.clearAllRssLogoCache(app)
        assertEquals("https://memo-d.example.com/favicon.ico", SourceLogoCache.getLogoModel(app, "D", rss))
    }

    @Test
    fun feedCardCover_noDiskCheckInComposition() {
        val media = SourceGuard.read("ui/business/feed/FeedCardMedia.kt")
        assertFalse(media.hasCode(".exists()"))
    }
}
