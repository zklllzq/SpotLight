package com.xmankevin.lightspot.ui.components

import com.xmankevin.lightspot.ui.business.notInterestedConfirmEnabled
import com.xmankevin.lightspot.data.prefs.NotInterestedReasonType
import org.junit.Assert.assertTrue
import org.junit.Test

class NotInterestedConfirmDialogGuardTest {

    @Test
    fun confirmEnabledWhenNoReasonSelected() {
        // v14810 优化5：全空也可确认（走正文默认整理）
        assertTrue(notInterestedConfirmEnabled(emptySet()))
    }

    @Test
    fun confirmEnabledWhenAnyReasonSelected() {
        assertTrue(notInterestedConfirmEnabled(setOf(NotInterestedReasonType.TOPIC)))
        assertTrue(
            notInterestedConfirmEnabled(
                setOf(
                    NotInterestedReasonType.CONTENT,
                    NotInterestedReasonType.FORMAT,
                ),
            ),
        )
    }
}
