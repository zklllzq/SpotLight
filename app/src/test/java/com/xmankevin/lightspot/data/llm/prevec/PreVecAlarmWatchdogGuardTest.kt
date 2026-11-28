package com.xmankevin.lightspot.data.llm.prevec

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.SourceGuard
import org.junit.Assert.assertTrue
import org.junit.Test

class PreVecAlarmWatchdogTest {

    @Test
    fun preVecScheduler_integratesAlarmWatchdog() {
        val src = SourceGuard.readFamily("data/llm/prevec/PreVecScheduler.kt")
        assertTrue(src.hasCode("PreVecAlarmWatchdog.scheduleWatchdog"))
        assertTrue(src.hasCode("PreVecAlarmWatchdog.cancelWatchdog"))
    }

    @Test
    fun preVecAlarmWatchdog_splitsApi37Executor_vsHandlerReflection() {
        val src = SourceGuard.readFamily("data/llm/prevec/PreVecAlarmWatchdog.kt")
        assertTrue(src.hasCode("EXECUTOR_ALARM_API_LEVEL"))
        assertTrue(src.hasCode("setExactAlarmWithHandler"))
        assertTrue(src.hasCode("mainExecutor"))
    }
}
