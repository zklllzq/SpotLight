package com.xmankevin.lightspot.ui.article

import com.xmankevin.lightspot.data.article.ReadLinksUiUpdateGate
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReadLinksUiUpdateGateTest {

    @Test
    fun `转场保护窗内应挂起 readLinks 列表刷新`() {
        assertTrue(ReadLinksUiUpdateGate.shouldDeferReadLinksUpdate(uiPerformanceProtected = true))
    }

    @Test
    fun `转场结束后应允许 readLinks 列表刷新`() {
        assertFalse(ReadLinksUiUpdateGate.shouldDeferReadLinksUpdate(uiPerformanceProtected = false))
    }
}
