package com.xmankevin.lightspot.data.llm.prevec

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.SourceGuard
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class PreVecScreenOffKeepAwakeTest {

    @Test
    fun screenOffPoke_isEightSeconds_andDoesNotCancelBatch() {
        val src = readMain("data/llm/prevec/PreVecScreenOffKeepAwake.kt")
        assertTrue(src.hasCode("POKE_INTERVAL_MS = 8_000L"))
        assertTrue(src.hasCode("PreVectorizationWakeLock.refresh"))
        assertTrue(src.hasCode("nudgeKeepAliveOverlay"))
        assertTrue(!src.hasCode("cancelActiveBatch"))
        assertTrue(!src.hasCode("stopEncode"))
    }

    @Test
    fun wakeLockRefresh_acquiresNewLockBeforeReleasingOld() {
        val src = readMain("data/llm/prevec/PreVectorizationWakeLock.kt")
        assertTrue(src.hasCode("fun refresh"))
        val refreshIdx = src.indexOf("fun refresh")
        val refreshBody = src.substring(refreshIdx)
        val acquireIdx = refreshBody.indexOf("acquire(MAX_HOLD_MS)")
        val releaseIdx = refreshBody.indexOf("prev.release()")
        assertTrue(acquireIdx >= 0)
        assertTrue(releaseIdx > acquireIdx)
    }

    @Test
    fun watchdogStall_usesRefreshNotReleaseThenAcquire() {
        val src = readMain("data/llm/prevec/PreVecScheduler.kt")
        assertTrue(src.hasCode("PreVectorizationWakeLock.refresh"))
        val fn = src.substring(src.indexOf("fun releaseAndReacquirePreVecWakeLock"))
        val body = fn.substring(0, fn.indexOf("internal fun shouldYieldPreVectorizationBatch"))
        assertTrue(!body.hasCode("PreVectorizationWakeLock.release()"))
    }

    private fun readMain(relative: String): String = SourceGuard.read(relative)

}
