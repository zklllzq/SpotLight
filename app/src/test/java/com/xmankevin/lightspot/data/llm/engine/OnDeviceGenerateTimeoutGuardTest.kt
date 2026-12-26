package com.xmankevin.lightspot.data.llm.engine

import com.xmankevin.lightspot.test.guard.KotlinAst
import com.xmankevin.lightspot.test.guard.SourceGuard
import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.readCode
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OnDeviceGenerateTimeoutGuardTest {

    @Test
    fun generateWithTimeout_usesTimeoutGate_notJobCompleted() {
        val source = SourceGuard.repoFile(
            "app/src/main/java/com/xmankevin/lightspot/data/llm/engine/LlmOnDeviceGenerate.kt",
        ).readCode()
        val body = KotlinAst.functionTail(source, "generateWithTimeout")
        assertTrue(body.hasCode("OnDeviceGenerateTimeoutGate"))
        assertTrue(body.hasCode("finishAndWasTimedOut"))
        assertFalse(
            "取消计时器后 isCompleted 也会为 true，不得再拿它当超时",
            body.hasCode("timerJob.isCompleted") || body.hasCode("isCompleted"),
        )
        val gate = SourceGuard.repoFile(
            "app/src/main/java/com/xmankevin/lightspot/data/llm/engine/OnDeviceGenerateTimeoutGate.kt",
        ).readCode()
        assertTrue(gate.hasCode("timedOut.set(true)"))
        assertTrue(gate.hasCode("return timedOut.get()"))
        assertFalse(gate.hasCode("isCompleted"))
    }
}
