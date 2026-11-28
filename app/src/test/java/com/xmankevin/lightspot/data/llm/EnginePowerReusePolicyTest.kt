package com.xmankevin.lightspot.data.llm

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

import com.xmankevin.lightspot.data.llm.engine.EnginePowerReusePolicy
class EnginePowerReusePolicyTest {

    @Test
    fun `high and normal are equivalent for reuse`() {
        assertTrue(EnginePowerReusePolicy.isEquivalentForLoadedReuse("high", "normal"))
        assertTrue(EnginePowerReusePolicy.isEquivalentForLoadedReuse("normal", "high"))
    }

    @Test
    fun `low is not equivalent to high or normal`() {
        assertFalse(EnginePowerReusePolicy.isEquivalentForLoadedReuse("low", "high"))
        assertFalse(EnginePowerReusePolicy.isEquivalentForLoadedReuse("high", "low"))
    }

    @Test
    fun `same mode is equivalent`() {
        assertTrue(EnginePowerReusePolicy.isEquivalentForLoadedReuse("high", "high"))
    }
}
