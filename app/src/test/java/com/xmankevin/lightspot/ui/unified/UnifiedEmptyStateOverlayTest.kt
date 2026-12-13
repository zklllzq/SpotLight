package com.xmankevin.lightspot.ui.unified

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import java.time.Duration
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowChoreographer

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
// 独立沙箱：Compose 缓存的帧调度器不能跨用例复用 Robolectric 重置前的 Choreographer。
@Config(application = Application::class, sdk = [34])
class UnifiedEmptyStateOverlayTest {
    @Test
    fun loadingMovesTerminalPagesStayStillAndFadeRevealsSameReader() {
        val main = shadowOf(Looper.getMainLooper())
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        // 常驻动画不能让 Robolectric 自动追到空闲；按测试时钟推进 VSync。
        ShadowChoreographer.setPaused(true)
        ShadowChoreographer.setFrameDelay(Duration.ofMillis(16))
        val page = mutableStateOf<UnifiedEmptyPage?>(UnifiedEmptyPage(UnifiedEmptyIllustration.Loading, "加载"))
        var mounts = 0
        var disposals = 0
        try {
            val activity = controller.get()
            activity.setContent {
                Box(Modifier.fillMaxSize()) {
                    DisposableEffect(Unit) {
                        mounts++
                        onDispose { disposals++ }
                    }
                    Box(Modifier.fillMaxSize().background(Color.Magenta))
                    UnifiedEmptyStateOverlay(page.value, Modifier.fillMaxSize())
                }
            }
            val view = activity.findViewById<android.view.View>(android.R.id.content)
            fun frame(ms: Long): Bitmap {
                Snapshot.sendApplyNotifications()
                // 暂停模式每次时钟跳变最多派发一次 VSync，必须逐帧推进。
                repeat((ms / 16).toInt()) { main.idleFor(16, TimeUnit.MILLISECONDS) }
                return Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888).also {
                    view.draw(Canvas(it))
                }
            }
            fun assertFadeToReader() {
                val covered = frame(16).getPixel(4, 4)
                page.value = null
                val pixels = List(UnifiedContentFadeDurationMs / 16 + 2) { frame(16).getPixel(4, 4) }
                assertNotEquals(covered, Color.Magenta.toArgb())
                assertTrue("应有多个过渡帧：$pixels", pixels.distinct().size > 3)
                assertEquals(Color.Magenta.toArgb(), frame(500).getPixel(4, 4))
                assertEquals(1, mounts)
                assertEquals(0, disposals)
            }
            val loading = frame(500)
            assertTrue("加载插画应有变化", !loading.sameAs(frame(240)))
            assertFadeToReader()
            for (kind in listOf(UnifiedEmptyIllustration.Empty, UnifiedEmptyIllustration.Failed)) {
                page.value = UnifiedEmptyPage(kind, "结束")
                assertTrue("$kind 终态插画应静止", frame(600).sameAs(frame(240)))
            }
            assertFadeToReader()
        } finally {
            controller.pause().stop().destroy()
            ShadowChoreographer.setPaused(false)
        }
    }
}
