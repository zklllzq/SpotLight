package com.xmankevin.lightspot.native

import com.xmankevin.lightspot.test.guard.SourceGuard
import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.readCode
import org.junit.Assert.assertTrue
import org.junit.Test

class HexagonAttentionModeGuardTest {

    @Test
    fun hexagonUsesFlashAttentionWithoutKvQuantAndCpuKeepsTq4() {
        val src = SourceGuard.repoFile("app/src/main/cpp/mnn_jni.cpp").readCode()
        assertTrue(
            src.hasCode("""if (backendType == "opencl" || backendType == "hexagon") return 8;"""),
        )
        assertTrue(src.hasCode("return isLargeScaleModel(info) ? 14 : 8;"))
    }
}
