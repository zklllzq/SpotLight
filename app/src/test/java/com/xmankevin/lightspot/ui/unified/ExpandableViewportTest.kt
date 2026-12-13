package com.xmankevin.lightspot.ui.unified

import android.app.Application
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.unit.dp
import java.time.Duration
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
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
@Config(application = Application::class)
class ExpandableViewportTest {
    @Test
    fun fixedPageReportsEachAnimatedHeightToIndicatorAndFeed() {
        ShadowChoreographer.setFrameDelay(Duration.ofMillis(16))
        val expanded = mutableStateOf(false)
        val instant = mutableStateOf(false)
        val main = shadowOf(Looper.getMainLooper())
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        val measured = mutableListOf<Int>()
        val indicatorPositions = mutableListOf<Int>()
        var frame = 0
        var dots = 0
        var feed = 0
        try {
            controller.get().setContent {
                Column {
                    UnifiedHorizontalPager(
                        state = rememberPagerState { 3 },
                        heightFollowsCurrentPage = true,
                        beyondViewportPageCount = 0,
                    ) {
                        UnifiedExpandableViewport(
                            expanded = expanded.value,
                            collapsedHeight = 100.dp,
                            contentPadding = 8.dp,
                            instantCollapse = instant.value,
                            modifier = Modifier.fillMaxWidth().onSizeChanged {
                                frame = it.height
                                if (measured.lastOrNull() != frame) measured.add(frame)
                            },
                            preview = { Spacer(Modifier.height(60.dp)) },
                            body = { Spacer(Modifier.height(240.dp)) },
                            action = { Spacer(Modifier.height(44.dp)) },
                        )
                    }
                    // 用两个定高标记观测分页符、首条资讯所在的布局位置，不让内容本身影响测量。
                    Spacer(Modifier.fillMaxWidth().height(12.dp).onGloballyPositioned {
                        dots = it.positionInParent().y.toInt()
                        if (indicatorPositions.lastOrNull() != dots) indicatorPositions.add(dots)
                    })
                    Spacer(Modifier.fillMaxWidth().height(24.dp).onGloballyPositioned {
                        feed = it.positionInParent().y.toInt()
                    })
                }
            }
            main.idleFor(1, TimeUnit.SECONDS)
            val closed = frame
            assertTrue(closed > 0 && dots == closed && feed > dots)
            val gap = feed - dots
            fun move(open: Boolean): List<Int> {
                // 重组可按原高重新测量，位置未变则不会派发定位回调。两条轨迹从同一已知起点比较。
                measured.clear()
                measured.add(frame)
                indicatorPositions.clear()
                indicatorPositions.add(dots)
                expanded.value = open
                Snapshot.sendApplyNotifications()
                repeat(64) {
                    main.idleFor(16, TimeUnit.MILLISECONDS)
                    assertEquals("分页符与当前页高度不一致", frame, dots)
                    assertEquals("下方项与分页符发生相对漂移", gap, feed - dots)
                }
                assertEquals("分页符必须按相同顺序跟随所有中间高度", measured, indicatorPositions)
                return measured.toList()
            }
            val opening = move(true)
            val full = frame
            assertTrue("展开应有中间帧：$opening", opening.any { it in (closed + 1) until full })
            val closing = move(false)
            assertTrue("收起应有中间帧：$closing", closing.any { it in (closed + 1) until full })
            assertEquals(closed, dots)
            move(true)
            instant.value = true
            assertEquals(listOf(full, closed), move(false))
        } finally {
            controller.pause().stop().destroy()
        }
    }

    @Test
    fun previewHandoffUsesHeightEvenIfDirectionChangesOrSpringOvershoots() {
        for (expanded in listOf(true, false)) {
            assertEquals(1f, expandableBodyReveal(800, 100, 780, expanded))
            assertEquals(1f, expandableBodyReveal(500, 100, 780, expanded))
            assertEquals(0.5f, expandableBodyReveal(150, 100, 780, expanded))
            assertEquals(0.5f, expandableBodyReveal(110, 100, 120, expanded))
            assertEquals(0f, expandableBodyReveal(98, 100, 780, expanded))
        }
        assertEquals(0f, expandableBodyReveal(100, 100, 100, false))
        assertEquals(1f, expandableBodyReveal(100, 100, 100, true))
    }
}
