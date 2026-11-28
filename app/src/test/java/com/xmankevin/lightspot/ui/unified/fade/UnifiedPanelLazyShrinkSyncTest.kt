package com.xmankevin.lightspot.ui.unified.fade

import com.xmankevin.lightspot.test.guard.hasCode
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.tween
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.IntOffset
import com.xmankevin.lightspot.test.guard.SourceGuard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 统一面板内容变少时须与变多时同帧开始高度形变：
 * Lazy 测高探针不挂条目动画（否则淡出项撑住 wrap 高度，面板要等淡出播完才收缩）。
 */
class UnifiedPanelLazyShrinkSyncTest {

    private object FillParentMarker : Modifier.Element
    private object AnimatedMarker : Modifier.Element

    private val fakeItemScope = object : LazyItemScope {
        override fun Modifier.fillParentMaxSize(fraction: Float): Modifier = then(FillParentMarker)
        override fun Modifier.fillParentMaxWidth(fraction: Float): Modifier = then(FillParentMarker)
        override fun Modifier.fillParentMaxHeight(fraction: Float): Modifier = then(FillParentMarker)
        override fun Modifier.animateItem(
            fadeInSpec: FiniteAnimationSpec<Float>?,
            placementSpec: FiniteAnimationSpec<IntOffset>?,
            fadeOutSpec: FiniteAnimationSpec<Float>?,
        ): Modifier = then(AnimatedMarker)
    }

    @Test
    fun probeItemScope_dropsAnimateItem_keepsOtherMembers() {
        val probe = lazyItemScopeWithoutItemMotion(fakeItemScope)
        val animated = with(probe) {
            Modifier.animateItem(
                fadeInSpec = tween(300),
                placementSpec = tween(300),
                fadeOutSpec = tween(300),
            )
        }
        assertSame("探针内 animateItem 必须原样返回，不挂淡出/位移", Modifier, animated)
        assertSame(FillParentMarker, with(probe) { Modifier.fillParentMaxWidth() })
        assertSame(AnimatedMarker, with(fakeItemScope) { Modifier.animateItem() })
    }

    @Test
    fun probeListScope_forwardsKeysAndContentTypes() {
        val itemCalls = mutableListOf<Pair<Any?, Any?>>()
        val itemsCalls = mutableListOf<Triple<Int, List<Any>, List<Any?>>>()
        val recorder = object : LazyListScope {
            override fun item(key: Any?, contentType: Any?, content: @Composable LazyItemScope.() -> Unit) {
                itemCalls += key to contentType
            }

            override fun items(
                count: Int,
                key: ((index: Int) -> Any)?,
                contentType: (index: Int) -> Any?,
                itemContent: @Composable LazyItemScope.(index: Int) -> Unit,
            ) {
                itemsCalls += Triple(
                    count,
                    (0 until count).map { key?.invoke(it) ?: it },
                    (0 until count).map { contentType(it) },
                )
            }
        }
        with(recorder.withoutItemMotionForMeasureProbe()) {
            item(key = "header", contentType = "section_label") {}
            itemsIndexed(
                listOf("a", "b"),
                key = { _, v -> "k_$v" },
                contentType = { _, _ -> "card" },
            ) { _, _ -> }
        }
        assertEquals(listOf<Pair<Any?, Any?>>("header" to "section_label"), itemCalls)
        assertEquals(1, itemsCalls.size)
        assertEquals(2, itemsCalls[0].first)
        assertEquals(listOf("k_a", "k_b"), itemsCalls[0].second)
        assertEquals(listOf("card", "card"), itemsCalls[0].third)
    }

    @Test
    fun visibleListHeight_holdsOldViewportOnlyWhileShrinking() {
        assertEquals(400, resolveUnifiedPanelLazyVisibleListHeightPx(viewportPx = 400, shrinkHoldPx = 0))
        assertEquals(800, resolveUnifiedPanelLazyVisibleListHeightPx(viewportPx = 400, shrinkHoldPx = 800))
        assertEquals(900, resolveUnifiedPanelLazyVisibleListHeightPx(viewportPx = 900, shrinkHoldPx = 800))
    }

    @Test
    fun lazyHost_probeWithoutMotion_reportsSteadyViewport_holdsForPanelMorph() {
        val src = SourceGuard.read("ui/unified/fade/HorizontalScrollFade.kt")
        val host = src.substringAfter("private fun UnifiedPanelMeasuredLazyScrollFadeHost(")
            .substringBefore("\n}\n")
        val probe = host.substringAfter("subcompose(\"intrinsic\")").substringBefore(".measure(")
        assertTrue("测高探针须走无条目动画的 DSL", host.hasCode("withoutItemMotionForMeasureProbe()"))
        assertTrue("测高探针须用包装后的 content", probe.hasCode("content = measureProbeContent"))
        assertTrue("向上只报终态视口", host.hasCode("layout(listWidthPx, viewportPx)"))
        assertTrue(
            "收缩保持时长须跟面板高度形变同源",
            host.hasCode("delay(UnifiedContentFadeDurationMs.toLong())"),
        )
        assertTrue(host.hasCode("resolveUnifiedPanelLazyVisibleListHeightPx("))
    }
}
