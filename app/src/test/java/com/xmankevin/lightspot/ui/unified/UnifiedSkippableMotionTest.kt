package com.xmankevin.lightspot.ui.unified

import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.tween
import com.xmankevin.lightspot.test.guard.KotlinAst
import com.xmankevin.lightspot.test.guard.SourceGuard
import com.xmankevin.lightspot.test.guard.hasCode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class UnifiedSkippableMotionTest {

    private fun durationMs(skip: Boolean, onSkipRead: () -> Unit = {}): Long {
        val spec = skippableMotionSpec<Float>(
            skip = { onSkipRead(); skip },
            motion = tween(durationMillis = 280),
        )
        val vectorized = spec.vectorize(Float.VectorConverter)
        return vectorized.getDurationNanos(
            AnimationVector1D(0f),
            AnimationVector1D(1f),
            AnimationVector1D(0f),
        ) / 1_000_000
    }

    @Test
    fun skippableMotionSpec_decidesAtAnimationStart() {
        assertEquals(280L, durationMs(skip = false))
        assertEquals(0L, durationMs(skip = true))
    }

    @Test
    fun skippableMotionSpec_readsSkipOnlyWhenVectorized() {
        var reads = 0
        val spec = skippableMotionSpec<Float>(skip = { reads++; false }, motion = tween(280))
        assertEquals(0, reads)
        spec.vectorize(Float.VectorConverter)
        assertEquals(1, reads)
    }

    @Test
    fun contentSizeStep_settledCardDoesNotReadScrollState() {
        var reads = 0
        val step = resolveContentSizeStep(targetChanged = false, running = false) { reads++; true }
        assertEquals(ContentSizeStep.Settled, step)
        assertEquals(0, reads)
    }

    @Test
    fun contentSizeStep_heightChangeDuringScrollSnaps() {
        assertEquals(ContentSizeStep.Snap, resolveContentSizeStep(targetChanged = true, running = false) { true })
    }

    @Test
    fun contentSizeStep_heightChangeWhileIdleAnimates() {
        assertEquals(ContentSizeStep.Animate, resolveContentSizeStep(targetChanged = true, running = false) { false })
        assertEquals(ContentSizeStep.Animate, resolveContentSizeStep(targetChanged = true, running = true) { false })
    }

    @Test
    fun contentSizeStep_fastScrollStartingMidMorphSnapsToFinal() {
        assertEquals(ContentSizeStep.Snap, resolveContentSizeStep(targetChanged = false, running = true) { true })
    }

    @Test
    fun contentSizeStep_runningMorphWithoutSkipFollows() {
        assertEquals(ContentSizeStep.Follow, resolveContentSizeStep(targetChanged = false, running = true) { false })
    }

    @Test
    fun contentSizeStep_pendingMorphDoesNotSettleToTarget() {
        assertEquals(
            ContentSizeStep.Animate,
            resolveContentSizeStep(
                targetChanged = false,
                running = false,
                atTarget = false,
            ) { false },
        )
    }

    @Test
    fun engine_usesSharedStepAndElementIdentityFollowsSkipCallback() {
        val tree = KotlinAst.parseMain("ui/unified/UnifiedSkippableMotion.kt")
        assertEquals(1, KotlinAst.callCount(tree, "resolveContentSizeStep"))
        assertFalse(
            "节点相等判断漏掉 skipMotion，换列表后会一直用旧的滑动信号",
            SourceGuard.read("ui/unified/UnifiedSkippableMotion.kt").hasCode("override fun equals"),
        )
    }

    @Test
    fun contentSizeStep_interruptedMorphRestartsWhenIdle() {
        assertEquals(
            ContentSizeStep.Animate,
            resolveContentSizeStep(
                targetChanged = true,
                running = false,
                atTarget = false,
            ) { false },
        )
    }
}
