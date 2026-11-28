package com.xmankevin.lightspot.data.display

import org.junit.Assert.assertEquals
import org.junit.Test

class HdrLayerControllerTest {

    @Test
    fun isPerLayerHdrSupported_isStableAndDoesNotCrash() {
        // 不依赖 SDK：同一进程内多次查询结果一致，且不崩
        val controller = HdrLayerController()
        assertEquals(controller.isPerLayerHdrSupported(), controller.isPerLayerHdrSupported())
    }
}
