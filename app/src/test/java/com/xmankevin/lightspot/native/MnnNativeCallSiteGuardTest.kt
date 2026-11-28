package com.xmankevin.lightspot.native

import com.xmankevin.lightspot.test.guard.MnnNativeCallSiteAllowlist
import com.xmankevin.lightspot.test.guard.SourceGuard
import org.junit.Test

/**
 * `Mnn*Native`（MnnNative / MnnEmbeddingNative / MnnRerankerNative / MnnTtsNative）只许 data/llm 与 native/。
 * 同时覆盖 import 简名调用与 `com.xmankevin.lightspot.native.MnnXxxNative.` 全限定写法。
 */
class MnnNativeCallSiteGuardTest {

    private val mnnNativeCall = Regex("""\bMnn\w*Native\.""")
    private val mnnNativeFqn = Regex("""com\.xmankevin\.lightspot\.native\.Mnn\w*Native\b""")

    @Test
    fun mnnNativeOutsideLlmAndNative_matchFrozenAllowlist() {
        val actual = SourceGuard.relativePaths { rel, text ->
            !rel.startsWith("data/llm/") &&
                !rel.startsWith("native/") &&
                (mnnNativeCall.containsMatchIn(text) || mnnNativeFqn.containsMatchIn(text))
        }
        SourceGuard.allowlistEqualsExact(actual, MnnNativeCallSiteAllowlist, "Mnn*Native 只许 data/llm 与 native/")
    }
}
