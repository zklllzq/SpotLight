package com.xmankevin.lightspot.ui.article

import org.junit.Assert.assertEquals
import org.junit.Test

class MediaRenderDeferFramesTest {

    @Test
    fun nullIndex_returnsZero() {
        assertEquals(0, mediaRenderDeferFrames(null))
    }

    @Test
    fun videoFirstRender_alwaysZeroRegardlessOfIndex() {
        // 视频组件即时渲染：defer 会导致 DeferPlaceholder→实际内容切换，滚动抽搐；统一返回 0
        assertEquals(0, mediaRenderDeferFrames(99))
        assertEquals(0, mediaRenderDeferFrames(0))
        assertEquals(0, mediaRenderDeferFrames(2))
    }
}
