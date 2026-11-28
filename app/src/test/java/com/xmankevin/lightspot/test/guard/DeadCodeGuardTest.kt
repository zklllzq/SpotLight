package com.xmankevin.lightspot.test.guard

import org.junit.Assert.assertFalse
import org.junit.Test

/**
 * 阶段 6：清单内占位文件与 stub 多余 JNI 符号不得再出现。
 */
class DeadCodeGuardTest {

    @Test
    fun inventoriedDeadCodeFiles_mustNotReappear() {
        val root = SourceGuard.mainJavaRoot()
        for (rel in DeadCodeFileInventory) {
            val repo = SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/$rel")
            val underRoot = root.resolve(rel)
            assertFalse("死代码不得再出现 $rel", repo.isFile || underRoot.isFile)
        }
    }

    @Test
    fun inventoriedStubExtraJniSymbols_mustNotReappear() {
        val stub = SourceGuard.repoFile("app/src/main/cpp/mnn_jni_stub.cpp").readCode()
        for (sym in DeadCodeJniExtraSymbols) {
            assertFalse("JNI 多余符号 $sym 不得再出现在 stub", stub.contains(sym))
        }
    }
}
