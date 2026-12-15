package com.xmankevin.lightspot.ui.article

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import java.time.Duration

@RunWith(RobolectricTestRunner::class)
class ArticleListChromePortalScrollTest {

    @Test
    fun portalChrome_appearsLate_thenFollowsAnchorOnScroll() {
        val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        val state = LazyListState()
        val store = ArticleListChromeStore()
        var failed by mutableStateOf(false)
        var anchorTop: Float? = null
        var drawnTop: Float? = null
        activity.setContent {
            CompositionLocalProvider(LocalArticleListChromeStore provides store) {
                Box(Modifier.fillMaxSize()) {
                    LazyColumn(state = state, modifier = Modifier.fillMaxSize()) {
                        item { Box(Modifier.fillMaxWidth().height(100.dp)) }
                        item {
                            Column(Modifier.animateItem().fillMaxWidth().graphicsLayer()) {
                                Box(Modifier.fillMaxWidth().height(200.dp))
                                if (failed) {
                                    Box(Modifier.onGloballyPositioned { anchorTop = it.boundsInRoot().top }) {
                                        ArticleListChromePortal(Modifier.size(40.dp)) {
                                            Box(
                                                Modifier.fillMaxSize()
                                                    .onGloballyPositioned { drawnTop = it.boundsInRoot().top },
                                            )
                                        }
                                    }
                                } else {
                                    Box(Modifier.fillMaxWidth().height(400.dp))
                                }
                                Box(Modifier.fillMaxWidth().height(3000.dp))
                            }
                        }
                    }
                    ArticleListChromeHost()
                }
            }
        }
        val idle = { settle(activity) }
        idle()
        failed = true
        idle(); idle()
        assertEquals(300f, anchorTop)
        assertEquals(anchorTop, drawnTop)
        runBlocking { state.scrollBy(150f) }
        idle(); idle()
        assertEquals(150f, anchorTop)
        assertEquals(anchorTop, drawnTop)
        runBlocking { state.scrollBy(150f) }
        idle(); idle()
        assertEquals(0f, anchorTop)
        assertEquals(anchorTop, drawnTop)
    }

    /** 封面滑出顶边：圆钮跟着出去，不卡在 0，也不被压扁。 */
    @Test
    fun portalChrome_leavingTopEdge_keepsFollowingAndFullSize() {
        val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        val state = LazyListState()
        val store = ArticleListChromeStore()
        var anchorTop: Float? = null
        var drawnTop: Float? = null
        var drawnHeight: Int? = null
        activity.setContent {
            CompositionLocalProvider(LocalArticleListChromeStore provides store) {
                Box(Modifier.fillMaxSize()) {
                    LazyColumn(state = state, modifier = Modifier.fillMaxSize()) {
                        item {
                            Column(Modifier.fillMaxWidth()) {
                                Box(Modifier.fillMaxWidth().height(300.dp))
                                Box(Modifier.onGloballyPositioned { anchorTop = it.positionInRoot().y }) {
                                    ArticleListChromePortal(Modifier.size(40.dp)) {
                                        Box(
                                            Modifier.fillMaxSize().onGloballyPositioned {
                                                drawnTop = it.positionInRoot().y
                                                drawnHeight = it.size.height
                                            },
                                        )
                                    }
                                }
                                Box(Modifier.fillMaxWidth().height(3000.dp))
                            }
                        }
                    }
                    ArticleListChromeHost()
                }
            }
        }
        val idle = { settle(activity) }
        idle(); idle()
        val fullHeight = drawnHeight
        val startTop = checkNotNull(anchorTop) { "封面圆钮锚点未定位" }
        runBlocking { state.scrollBy(startTop + 20f) }
        idle(); idle()
        assertEquals(-20f, anchorTop)
        assertEquals(anchorTop, drawnTop)
        assertEquals(fullHeight, drawnHeight)
    }

    private fun settle(activity: ComponentActivity) {
        Snapshot.sendApplyNotifications()
        val looper = shadowOf(Looper.getMainLooper())
        looper.idleFor(Duration.ofMillis(50))
        val v = activity.window.decorView
        v.requestLayout()
        looper.idleFor(Duration.ofMillis(50))
        val bitmap = Bitmap.createBitmap(1080, 2400, Bitmap.Config.ARGB_8888)
        try {
            v.draw(Canvas(bitmap))
        } finally {
            bitmap.recycle()
        }
        looper.idleFor(Duration.ofMillis(50))
    }
}
