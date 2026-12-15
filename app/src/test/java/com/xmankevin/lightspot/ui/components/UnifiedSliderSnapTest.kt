package com.xmankevin.lightspot.ui.components

import com.xmankevin.lightspot.ui.unified.applyMagneticSnapToSliderSteps
import com.xmankevin.lightspot.ui.unified.isSliderValueOnStep
import com.xmankevin.lightspot.ui.unified.liquidSliderRejectsStaleExternal
import com.xmankevin.lightspot.ui.unified.liquidSliderShouldAnimateExternalJump
import com.xmankevin.lightspot.ui.unified.liquidSliderShouldFollowExternalValue
import com.xmankevin.lightspot.ui.unified.liquidSliderValueFromFingerX
import com.xmankevin.lightspot.ui.unified.sliderValueStepIndex
import com.xmankevin.lightspot.ui.unified.snapSliderValueToNearestStep
import com.xmankevin.lightspot.ui.unified.unifiedSliderTickCenterX
import com.xmankevin.lightspot.ui.unified.unifiedSliderTickFractions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UnifiedSliderSnapTest {

    private val oneToTwelve = 1f..12f
    private val stepCount = 11

    @Test
    fun magneticSnap_pullsNearIntegerStep() {
        assertEquals(3f, applyMagneticSnapToSliderSteps(2.94f, oneToTwelve, stepCount), 0.001f)
        assertEquals(2.7f, applyMagneticSnapToSliderSteps(2.7f, oneToTwelve, stepCount), 0.001f)
        assertEquals(2.85f, applyMagneticSnapToSliderSteps(2.85f, oneToTwelve, stepCount), 0.001f)
    }

    @Test
    fun releaseSnap_snapsToNearestStep() {
        assertEquals(4f, snapSliderValueToNearestStep(3.6f, oneToTwelve, stepCount), 0.001f)
        assertEquals(12f, snapSliderValueToNearestStep(11.7f, oneToTwelve, stepCount), 0.001f)
        assertEquals(1f, snapSliderValueToNearestStep(1.2f, oneToTwelve, stepCount), 0.001f)
    }

    @Test
    fun continuousRange_skipsSnapWhenStepCountZero() {
        assertEquals(0.37f, applyMagneticSnapToSliderSteps(0.37f, 0f..1f, stepCount = 0), 0.001f)
    }

    @Test
    fun tickFractions_alignWithSnapSteps() {
        val fractions = unifiedSliderTickFractions(11)
        assertEquals(12, fractions.size)
        assertEquals(0f, fractions[0], 0.001f)
        assertEquals(1f / 11f, fractions[1], 0.001f)
        assertEquals(1f, fractions[11], 0.001f)
    }

    @Test
    fun tickCenterX_alignsWithTrackRelativeThumbCenter() {
        val trackWidth = 300f
        assertEquals(0f, unifiedSliderTickCenterX(trackWidth, 0f), 0.001f)
        assertEquals(150f, unifiedSliderTickCenterX(trackWidth, 0.5f), 0.001f)
        assertEquals(300f, unifiedSliderTickCenterX(trackWidth, 1f), 0.001f)
    }

    @Test
    fun stepIndex_andOnStepDetection() {
        val range = 1f..12f
        val steps = 11
        assertEquals(2, sliderValueStepIndex(3f, range, steps))
        assertTrue(isSliderValueOnStep(3f, range, steps))
        assertFalse(isSliderValueOnStep(3.4f, range, steps))
        assertEquals(3, sliderValueStepIndex(snapSliderValueToNearestStep(3.6f, range, steps), range, steps))
    }

    @Test
    fun liquidSliderValueFromFingerX_mapsLtrRtlAndEmptyWidth() {
        val range = 0f..100f
        assertEquals(0f, liquidSliderValueFromFingerX(0f, 200f, range, isLtr = true), 0.001f)
        assertEquals(50f, liquidSliderValueFromFingerX(100f, 200f, range, isLtr = true), 0.001f)
        assertEquals(100f, liquidSliderValueFromFingerX(200f, 200f, range, isLtr = true), 0.001f)
        assertEquals(100f, liquidSliderValueFromFingerX(0f, 200f, range, isLtr = false), 0.001f)
        assertEquals(50f, liquidSliderValueFromFingerX(100f, 200f, range, isLtr = false), 0.001f)
        assertEquals(0f, liquidSliderValueFromFingerX(200f, 200f, range, isLtr = false), 0.001f)
        assertEquals(0f, liquidSliderValueFromFingerX(50f, 0f, range, isLtr = true), 0.001f)
        assertEquals(0f, liquidSliderValueFromFingerX(-10f, 200f, range, isLtr = true), 0.001f)
        assertEquals(100f, liquidSliderValueFromFingerX(999f, 200f, range, isLtr = true), 0.001f)
    }

    @Test
    fun externalPlaybackValue_followsWhenNotDragging() {
        assertTrue(liquidSliderShouldFollowExternalValue(dragging = false, displayed = 0f, incoming = 0.4f))
        assertFalse(liquidSliderShouldFollowExternalValue(dragging = true, displayed = 0f, incoming = 0.4f))
        assertFalse(liquidSliderShouldFollowExternalValue(dragging = false, displayed = 0.4f, incoming = 0.4f))
        assertTrue(liquidSliderShouldAnimateExternalJump(displayed = 0f, incoming = 0.4f))
        assertFalse(liquidSliderShouldAnimateExternalJump(displayed = 0.4f, incoming = 0.401f))
    }

    @Test
    fun staleExternal_afterCommit_isIgnoredUntilPlaybackLeavesIt() {
        assertTrue(liquidSliderRejectsStaleExternal(baseline = 0.45f, displayed = 0f, incoming = 0.45f, eps = 0.02f))
        assertFalse(liquidSliderRejectsStaleExternal(baseline = 0.45f, displayed = 0f, incoming = 0f, eps = 0.02f))
        assertFalse(liquidSliderRejectsStaleExternal(baseline = Float.NaN, displayed = 0f, incoming = 0.45f, eps = 0.02f))
    }
}
