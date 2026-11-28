package com.xmankevin.lightspot.test.guard

import org.junit.Assert.assertTrue
import org.junit.Test

/** Activity setContent 入口冻结（main + debug 源集）。阶段 3 收口为 LightSpotShellRoot 唯一 Provide。 */
class CompositionLocalProvisionGuardTest {

    @Test
    fun activitySetContent_matchFrozenAllowlist() {
        val actual = SourceGuard.relativePathsAcrossSourceSets { _, text ->
            text.hasCode("import androidx.activity.compose.setContent")
        }
        SourceGuard.allowlistEqualsExact(actual, CompositionLocalSetContentAllowlist, "setContent 入口")
    }

    @Test
    fun setContentMustWrapLightSpotShellRoot() {
        for (rel in CompositionLocalSetContentAllowlist) {
            val text = SourceGuard.readSourceSetEntry(rel)
            SourceGuard.requireContains(text, "LightSpotShellRoot(", rel)
        }
    }

    @Test
    fun debugSourceSet_isScanned() {
        assertTrue(
            "debug 源集须被守卫扫到（HdrVerificationActivity）",
            SourceGuard.listDebugKotlin().any { it.name == "HdrVerificationActivity.kt" },
        )
        assertTrue(
            CompositionLocalSetContentAllowlist.contains(
                "${SourceGuard.DEBUG_SOURCE_SET_PREFIX}ui/screens/debug/HdrVerificationActivity.kt",
            ),
        )
    }
}
