package com.xmankevin.lightspot.ui.article

import android.app.Application
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.snapshots.Snapshot
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34])
class ArticleImageFailureScopeTest {
    @Test
    fun failedImageIsRetriedAfterLeavingAndReopeningTheSameArticle() {
        val url = "https://example.com/unreachable.gif"
        val main = shadowOf(Looper.getMainLooper())
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        val link = mutableStateOf<String?>("https://example.com/a")
        val tick = mutableIntStateOf(0)
        val seen = mutableListOf<ArticleImageFailureStore>()
        controller.get().setContent {
            tick.intValue
            val failures = rememberArticleImageFailures(link.value)
            CompositionLocalProvider(LocalArticleImageFailures provides failures) {
                LocalArticleImageFailures.current?.let { seen += it }
            }
        }
        fun settle() {
            Snapshot.sendApplyNotifications()
            main.idle()
        }
        settle()
        val firstVisit = seen.last()
        firstVisit.mark(url)

        tick.intValue++
        settle()
        assertSame("同一篇重组不重建，失败图不重复请求", firstVisit, seen.last())
        assertTrue(seen.last().isFailed(url))

        link.value = "https://example.com/b"
        settle()
        link.value = "https://example.com/a"
        settle()
        val reopened = seen.last()
        assertNotSame(firstVisit, reopened)
        assertFalse("退出再进入同一篇，失败图重新请求", reopened.isFailed(url))
        controller.pause().stop().destroy()
    }
}
