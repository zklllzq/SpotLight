package com.xmankevin.lightspot.util

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.readCode
import com.xmankevin.lightspot.test.guard.SourceGuard

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

import com.xmankevin.lightspot.native.ReleaseMinifyIntegrityProbe
class ReleaseMinifyIntegrityProbeTest {

    private fun repoFile(relative: String): File {
        val fromModule = File(relative)
        if (fromModule.isFile) return fromModule
        val fromRoot = SourceGuard.repoFile("app/$relative")
        if (fromRoot.isFile) return fromRoot
        return File("../app/$relative")
    }

    @Test
    fun probeNativeMethodsExistInKotlinAndJni() {
        val mnnKt = repoFile("src/main/java/com/xmankevin/lightspot/native/MnnNative.kt").readCode()
        val embKt = repoFile("src/main/java/com/xmankevin/lightspot/native/MnnEmbeddingNative.kt").readCode()
        val jni = repoFile("src/main/cpp/mnn_jni.cpp").readCode()
        ReleaseMinifyIntegrityProbe.checks
            .filter { it.kind == ReleaseMinifyIntegrityProbe.Kind.NATIVE_METHOD }
            .forEach { check ->
                val method = check.methodName
                assertTrue("${check.id} 缺 methodName", !method.isNullOrBlank())
                val kt = if (check.className.endsWith("MnnEmbeddingNative")) embKt else mnnKt
                assertTrue("${check.id} Kotlin 源码须有 external fun $method", kt.hasCode("external fun $method("))
                val jniSymbol = "Java_${check.className.replace('.', '_')}_$method"
                assertTrue("${check.id} mnn_jni.cpp 须导出 $jniSymbol", jni.contains(jniSymbol))
            }
    }

    @Test
    fun probeAppClassesExistOnClasspath() {
        ReleaseMinifyIntegrityProbe.checks
            .filter { it.className.startsWith("com.xmankevin.lightspot.") }
            .forEach { check ->
                assertTrue(
                    "${check.id} 须能 Class.forName(${check.className})",
                    ReleaseMinifyIntegrityProbe.evaluate(check),
                )
            }
    }

    @Test
    fun probeDoesNotCheckRemovedPointerInputScopeImpl() {
        assertTrue(
            "PointerInputScopeImpl 在当前 Compose 不存在，探针不得再检查",
            ReleaseMinifyIntegrityProbe.checks.none { it.className.contains("PointerInputScopeImpl") },
        )
    }

    @Test
    fun lightSpotAppCallsProbeOnCreate() {
        val app = repoFile("src/main/java/com/xmankevin/lightspot/LightSpotApp.kt").readCode()
        assertTrue("LightSpotApp.onCreate 须调用 ReleaseMinifyIntegrityProbe.run()", app.hasCode("ReleaseMinifyIntegrityProbe.run()"))
    }
}
