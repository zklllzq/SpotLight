package com.xmankevin.lightspot.ui.business

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TableInlineImageAspectRatioTest {

    @Test
    fun resolve_tall_portrait_has_aspect_below_one() {
        val ratio = resolveTableInlineImageAspectRatio(900, 1800)
        assertEquals(0.5f, ratio, 0.001f)
    }

    @Test
    fun resolve_wide_landscape_has_aspect_above_one() {
        val ratio = resolveTableInlineImageAspectRatio(1800, 900)
        assertEquals(2f, ratio, 0.001f)
    }

    @Test
    fun clamp_allows_twice_width_height_for_tall() {
        val clamped = clampTableInlineImageAspectRatio(0.5f)
        assertEquals(0.5f, clamped, 0.001f)
        // taller than 2× width → clamp to max height ratio
        val tooTall = clampTableInlineImageAspectRatio(0.25f)
        assertEquals(
            TableInlineImageDisplayWidth.value / TableInlineImageMaxHeight.value,
            tooTall,
            0.001f,
        )
    }

    @Test
    fun clamp_rejects_non_finite() {
        assertEquals(1f, clampTableInlineImageAspectRatio(Float.NaN), 0f)
        assertEquals(1f, clampTableInlineImageAspectRatio(-1f), 0f)
    }

    @Test
    fun max_min_height_constants_match_display_width_policy() {
        assertTrue(TableInlineImageMaxHeight > TableInlineImageDisplayWidth)
        assertTrue(TableInlineImageMinHeight < TableInlineImageDisplayWidth)
    }
}
