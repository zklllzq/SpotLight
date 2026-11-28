package com.xmankevin.lightspot.data.llm

import org.junit.Assert.assertEquals
import org.junit.Test

import com.xmankevin.lightspot.data.llm.inference.InferenceDurationFormat
class InferenceDurationFormatTest {

    @Test
    fun formatMsLabel_underOneSecond_keepsMsSuffix() {
        assertEquals("999ms", InferenceDurationFormat.formatMsLabel(999))
    }

    @Test
    fun formatMsLabel_atLeastOneSecond_usesTwoDecimalSeconds() {
        assertEquals("1.00s", InferenceDurationFormat.formatMsLabel(1000))
        assertEquals("1.23s", InferenceDurationFormat.formatMsLabel(1234))
        assertEquals("1.24s", InferenceDurationFormat.formatMsLabel(1235))
    }
}
