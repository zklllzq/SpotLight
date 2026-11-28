package com.xmankevin.lightspot.data.llm

import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

import com.xmankevin.lightspot.data.llm.policy.OnDeviceFailureMessages
class OnDeviceFailureMessageTest {

    @Test
    fun `empty output message is distinct from load failed`() {
        assertNotEquals(
            OnDeviceFailureMessages.forEmptyOutput(),
            OnDeviceFailureMessages.forLoadFailed(),
        )
        assertTrue(OnDeviceFailureMessages.forEmptyOutput().contains("无内容"))
    }

    @Test
    fun `embed encode message is distinct from load and empty output`() {
        assertNotEquals(
            OnDeviceFailureMessages.forEmbedEncodeFailed(),
            OnDeviceFailureMessages.forLoadFailed(),
        )
        assertNotEquals(
            OnDeviceFailureMessages.forEmbedEncodeFailed(),
            OnDeviceFailureMessages.forEmptyOutput(),
        )
        assertTrue(OnDeviceFailureMessages.forEmbedEncodeFailed().contains("编码"))
    }
}
