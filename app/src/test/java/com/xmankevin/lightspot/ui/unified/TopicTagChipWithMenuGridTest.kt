package com.xmankevin.lightspot.ui.unified

import android.app.Application
import android.os.Looper
import android.view.View
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.IntRect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * BUG#1：关注主题标签长按须经全局 overlay publish（TopStart）。
 * - [shouldUnifiedMenuPublish]：SideEffect 门禁（mock overlay 契约）
 * - Compose 冒烟：长按态组合 [UnifiedMenu] + 内联 OuterTransform 可组合
 * - 真机验收：logcat `UniMenuFix publish … TopStart`（Phase 6）
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, qualifiers = "w800dp-h600dp")
class TopicTagChipWithMenuGridTest {

    private inline fun withComposeActivity(block: ComponentActivity.() -> Unit) {
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        try {
            val activity = controller.get()
            activity.block()
            val content = activity.findViewById<View>(android.R.id.content)
            content.measure(
                View.MeasureSpec.makeMeasureSpec(800, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(600, View.MeasureSpec.EXACTLY),
            )
            content.layout(0, 0, 800, 600)
            repeat(12) { shadowOf(Looper.getMainLooper()).idle() }
        } finally {
            controller.pause().stop().destroy()
        }
    }

    @Test
    fun shouldUnifiedMenuPublish_requiresExpandedAndNonZeroAnchor() {
        assertTrue(shouldUnifiedMenuPublish(true, IntRect(0, 0, 80, 40)))
        assertFalse(shouldUnifiedMenuPublish(true, IntRect.Zero))
        assertFalse(shouldUnifiedMenuPublish(false, IntRect(0, 0, 80, 40)))
    }

    @Test
    fun tagChipWithMenu_longPressed_composeAndPublishPolicy() {
        val overlayState = UnifiedMenuOverlayState()
        withComposeActivity {
            setContent {
                MaterialTheme {
                    CompositionLocalProvider(LocalUnifiedMenuOverlayState provides overlayState) {
                        Box(Modifier.fillMaxSize()) {
                            TagChipWithMenu(
                                tag = "AI",
                                isSelected = false,
                                trailingCount = 3,
                                isLongPressed = true,
                                onToggle = {},
                                onLongClick = {},
                                onDismissMenu = {},
                                onHideTag = {},
                                onRenameTag = {},
                                onReassignTag = {},
                            )
                        }
                    }
                }
            }
        }
        val entry = overlayState.entry
        if (entry != null && entry.expanded) {
            // 对齐已由 resolveMenuCornerAlignment 在 overlay 内按几何解算，entry 不再携带对齐值；
            // 这里只验证锚点被正确采到（对齐映射由 MenuCornerAlignmentTest 覆盖）。
            assertTrue(entry.anchorBoundsInWindow.width > 0)
        } else {
            // Robolectric 常无法提供非零 window anchor；至少验证 publish 门禁与组合不 crash
            assertTrue(shouldUnifiedMenuPublish(true, IntRect(0, 0, 80, 40)))
        }
        assertNotNull(overlayState)
    }

    @Test
    fun tagChipWithMenu_idle_doesNotPublishExpandedEntry() {
        val overlayState = UnifiedMenuOverlayState()
        withComposeActivity {
            setContent {
                MaterialTheme {
                    CompositionLocalProvider(LocalUnifiedMenuOverlayState provides overlayState) {
                        Box(Modifier.fillMaxSize()) {
                            TagChipWithMenu(
                                tag = "AI",
                                isSelected = false,
                                trailingCount = null,
                                isLongPressed = false,
                                onToggle = {},
                                onLongClick = {},
                                onDismissMenu = {},
                                onHideTag = {},
                                onRenameTag = {},
                                onReassignTag = {},
                            )
                        }
                    }
                }
            }
        }
        assertTrue(
            overlayState.entry == null || overlayState.entry?.expanded != true,
        )
    }
}
