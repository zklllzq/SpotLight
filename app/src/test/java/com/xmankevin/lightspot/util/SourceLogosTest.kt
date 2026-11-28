package com.xmankevin.lightspot.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

import com.xmankevin.lightspot.util.source.SourceLogos
class SourceLogosTest {

    @Test
    fun `36kr 英文大小写别名应命中 36氪 logo`() {
        val logo = SourceLogos.getSourceLogoUrl("36Kr")
        assertNotNull(logo)
        assertEquals("https://36kr.com/favicon.ico", logo)
    }

    @Test
    fun `来源名含空格时应仍可命中 logo`() {
        val logo = SourceLogos.getSourceLogoUrl(" 36kr ")
        assertNotNull(logo)
        assertEquals("https://36kr.com/favicon.ico", logo)
    }
}
