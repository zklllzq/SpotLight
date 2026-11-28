package com.xmankevin.lightspot.ui.unified

import android.os.Build
import org.junit.Assert.assertEquals
import org.junit.Test

import com.xmankevin.lightspot.ui.unified.glass.resolveUnifiedPanelSheetBottomCornerRadiusDp
import com.xmankevin.lightspot.ui.unified.glass.resolveUnifiedPanelSheetBottomCornersDp
import com.xmankevin.lightspot.ui.unified.glass.unifiedPanelSheetShouldUseSystemBottomCorners
/** BUG#6：Panel 底角跟随系统圆角（API 31+）/ API 30 回退 0dp。 */
class UnifiedPanelShapeTest {

    @Test
    fun bottomCorner_api30_alwaysZero() {
        assertEquals(0f, resolveUnifiedPanelSheetBottomCornerRadiusDp(30, 48, 2f).value, 0f)
        assertEquals(0f, resolveUnifiedPanelSheetBottomCornerRadiusDp(29, 96, 3f).value, 0f)
    }

    @Test
    fun bottomCorner_api31_convertsPxToDp() {
        assertEquals(
            24f,
            resolveUnifiedPanelSheetBottomCornerRadiusDp(Build.VERSION_CODES.S, 48, 2f).value,
            0.001f,
        )
    }

    @Test
    fun bottomCorner_api31_nullOrZeroPx_fallsBackToZero() {
        assertEquals(0f, resolveUnifiedPanelSheetBottomCornerRadiusDp(Build.VERSION_CODES.S, null, 2f).value, 0f)
        assertEquals(0f, resolveUnifiedPanelSheetBottomCornerRadiusDp(Build.VERSION_CODES.S, 0, 2f).value, 0f)
    }

    @Test
    fun bottomCorners_api31_resolvesStartAndEndIndependently() {
        val corners = resolveUnifiedPanelSheetBottomCornersDp(
            apiLevel = Build.VERSION_CODES.S,
            bottomStartRadiusPx = 48,
            bottomEndRadiusPx = 52,
            density = 2f,
        )
        assertEquals(24f, corners.bottomStart.value, 0.001f)
        assertEquals(26f, corners.bottomEnd.value, 0.001f)
    }

    @Test
    fun bottomCorners_narrowPanel_forcesZero() {
        val corners = resolveUnifiedPanelSheetBottomCornersDp(
            apiLevel = Build.VERSION_CODES.S,
            bottomStartRadiusPx = 48,
            bottomEndRadiusPx = 52,
            density = 2f,
            useSystemBottomCorners = false,
        )
        assertEquals(0f, corners.bottomStart.value, 0f)
        assertEquals(0f, corners.bottomEnd.value, 0f)
    }

    @Test
    fun shouldUseSystemBottomCorners_fullWidthWithinTolerance() {
        assertEquals(true, unifiedPanelSheetShouldUseSystemBottomCorners(1080, 1080, 4))
        assertEquals(true, unifiedPanelSheetShouldUseSystemBottomCorners(1078, 1080, 4))
        assertEquals(false, unifiedPanelSheetShouldUseSystemBottomCorners(900, 1080, 4))
        assertEquals(true, unifiedPanelSheetShouldUseSystemBottomCorners(0, 1080, 4))
    }
}
