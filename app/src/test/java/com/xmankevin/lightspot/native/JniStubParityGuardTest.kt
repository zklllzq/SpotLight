package com.xmankevin.lightspot.native

import com.xmankevin.lightspot.test.guard.readCode
import com.xmankevin.lightspot.test.guard.JniStubExtraInStub
import com.xmankevin.lightspot.test.guard.JniStubMissingInStub
import com.xmankevin.lightspot.test.guard.SourceGuard
import org.junit.Test

/** mnn_jni_stub 与 MnnNative.external 符号差集冻结；阶段 6 收口到一致。 */
class JniStubParityGuardTest {

    @Test
    fun stubVsKotlinExternal_matchFrozenDelta() {
        val stub = SourceGuard.repoFile("app/src/main/cpp/mnn_jni_stub.cpp").readCode()
        val kt = SourceGuard.read("native/MnnNative.kt")
        val stubSyms = Regex("Java_com_xmankevin_lightspot_native_MnnNative_(\\w+)")
            .findAll(stub).map { it.groupValues[1] }.toSet()
        val ktSyms = Regex("external fun (\\w+)\\s*\\(")
            .findAll(kt).map { it.groupValues[1] }.toSet()
        SourceGuard.allowlistEqualsExact(ktSyms - stubSyms, JniStubMissingInStub, "stub 缺失")
        SourceGuard.allowlistEqualsExact(stubSyms - ktSyms, JniStubExtraInStub, "stub 多余")
    }
}
