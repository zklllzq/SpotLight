package com.xmankevin.lightspot.ui.unified

import androidx.compose.ui.unit.dp
import com.xmankevin.lightspot.test.guard.SourceGuard
import com.xmankevin.lightspot.test.guard.hasCode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UnifiedCircleFieldMorphTest {

    @Test
    fun fieldStartsOnTheCircleAndStaysAttachedUntilSettled() {
        assertEquals(0f, unifiedCircleFieldMorphFraction(0f), 0.001f)
        assertEquals(0.4f, unifiedCircleFieldMorphFraction(0.4f), 0.001f)
        assertEquals(1f, unifiedCircleFieldMorphFraction(1.2f), 0.001f)
        assertTrue(unifiedCircleFieldMorphClips(0.5f))
        assertFalse(unifiedCircleFieldMorphClips(1f))
        assertTrue(UnifiedCircleFieldMorphDurationMs > 280)
        val closed = unifiedCircleFieldMorphFrame(0f, 360.dp, 40.dp, 8.dp)
        assertEquals(320f, closed.left.value, 0.5f)
        assertEquals(40f, closed.width.value, 0.5f)
        assertEquals(0f, closed.alpha, 0.001f)
        val open = unifiedCircleFieldMorphFrame(1f, 360.dp, 40.dp, 8.dp)
        assertEquals(0f, open.left.value, 0.5f)
        assertEquals(312f, open.width.value, 0.5f)
        assertEquals(1f, open.alpha, 0.001f)
        val mid = unifiedCircleFieldMorphFrame(0.5f, 360.dp, 40.dp, 8.dp)
        assertTrue("半程右缘仍压在圆钮上", mid.left.value + mid.width.value > 320f)
        assertEquals(1f, mid.alpha, 0.001f)
        val early = unifiedCircleFieldMorphFrame(0.15f, 360.dp, 40.dp, 8.dp)
        assertTrue(early.alpha > 0.05f && early.alpha < 0.95f)
        val morph = SourceGuard.read("ui/unified/UnifiedCircleFieldMorph.kt")
        assertTrue(morph.hasCode("fun RowScope.UnifiedCircleFieldMorph("))
        assertTrue(morph.hasCode("unifiedCircleFieldMorphFrame("))
        assertTrue(morph.hasCode("clipToBounds()"))
        assertTrue(morph.hasCode("graphicsLayer { clip = false }"))
        assertTrue(morph.hasCode("UnifiedCircleFieldMorphDurationMs"))
        assertTrue(morph.hasCode("TopBarHomeSearchRowHeight"))
        assertTrue(morph.hasCode("TopBarFilterChipSpacing"))
    }
}
