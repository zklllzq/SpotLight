package com.xmankevin.lightspot.test.guard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SourceGuardTest {

    @Test
    fun locateAndRead_roundTripSourceGuardItself() {
        val text = SourceGuard.read("core/architecture/LightSpotArchitecture.kt")
        SourceGuard.requireContains(text, "object LightSpotArchitecture")
        assertTrue(SourceGuard.locate("core/architecture/LightSpotArchitecture.kt").isFile)
    }

    @Test
    fun read_isExact_andReadFamilyIsExplicit() {
        assertTrue(SourceGuard.locate("ui/unified/glass/UnifiedGlassSurface.kt").path.replace('\\', '/').contains("/glass/"))
        assertTrue(SourceGuard.locate("ui/unified/fade/HorizontalScrollFade.kt").path.replace('\\', '/').contains("/fade/"))
        assertTrue(SourceGuard.locate("ui/unified/chrome/UnifiedChromeProfile.kt").path.replace('\\', '/').contains("/chrome/"))
        // unified 子包族：一级路径按唯一文件名解析到 glass/ fade/ chrome/
        assertTrue(SourceGuard.locate("ui/unified/UnifiedGlassSurface.kt").path.replace('\\', '/').contains("/glass/"))
        // read() 只读本文件：ArticleOverflowMenuItems 不在 ArticleScreen.kt，exact 不得误绿
        val articleExact = SourceGuard.read("ui/screens/ArticleScreen.kt")
        assertTrue(!articleExact.hasCode("fun ArticleOverflowMenuItems"))
        assertTrue(SourceGuard.readFamily("ui/screens/ArticleScreen.kt").hasCode("fun ArticleOverflowMenuItems"))
        val activityExact = SourceGuard.read("MainActivity.kt")
        assertTrue(!activityExact.hasCode("UnifiedMenuOverlayLayer("))
        assertTrue(SourceGuard.readFamily("MainActivity.kt").hasCode("UnifiedMenuOverlayLayer("))
        // 过期路径必须报错，不许全树兜底救活
        val stale = runCatching { SourceGuard.locate("util/DateUtils.kt") }
        assertTrue(stale.isFailure && stale.exceptionOrNull()?.message?.contains("守卫路径过期") == true)
    }

    @Test
    fun allowlistEqualsExact_onlyPassesWhenSetsMatch() {
        SourceGuard.allowlistEqualsExact(setOf("a"), setOf("a"), "same")
        val extra = runCatching {
            SourceGuard.allowlistEqualsExact(setOf("a", "b"), setOf("a"), "extra")
        }
        assertTrue(extra.exceptionOrNull()?.message?.contains("多出") == true)
        val missing = runCatching {
            SourceGuard.allowlistEqualsExact(setOf("a"), setOf("a", "b"), "missing")
        }
        assertTrue(missing.exceptionOrNull()?.message?.contains("少了") == true)
    }

    @Test
    fun lineBudget_passesUnderCapAndFailsOver() {
        SourceGuard.lineBudget("core/architecture/LightSpotArchitecture.kt", 50)
        val over = runCatching {
            SourceGuard.lineBudget("core/architecture/LightSpotArchitecture.kt", 1)
        }
        assertTrue(over.isFailure)
    }

    @Test
    fun forbidImportAndCall_rejectNeedles() {
        SourceGuard.forbidImport("package x\n", "androidx.compose.material3.Text")
        SourceGuard.forbidCall("fun ok() {}", "AppContainer.")
        val imp = runCatching {
            SourceGuard.forbidImport("import androidx.compose.material3.Text\n", "androidx.compose.material3.Text")
        }
        assertTrue(imp.isFailure)
        val call = runCatching { SourceGuard.forbidCall("AppContainer.feedRepository", "AppContainer.") }
        assertTrue(call.isFailure)
    }

    @Test
    fun readAll_returnsSameCount() {
        val all = SourceGuard.readAll(
            "core/architecture/LightSpotArchitecture.kt",
            "core/architecture/LightSpotArchitecture.kt",
        )
        assertEquals(2, all.size)
        assertEquals(all[0], all[1])
    }
}
