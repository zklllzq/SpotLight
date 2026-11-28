package com.xmankevin.lightspot.ui.unified

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.SourceGuard
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

import com.xmankevin.lightspot.ui.unified.chrome.LocalAdaptiveShellChromeState
import com.xmankevin.lightspot.ui.unified.glass.GlassSampleRole
import com.xmankevin.lightspot.ui.unified.glass.GlassSampleSession
import com.xmankevin.lightspot.ui.unified.glass.LocalInsidePageHazeSource
import com.xmankevin.lightspot.ui.unified.glass.LocalOverlayChromeHost
import com.xmankevin.lightspot.ui.unified.glass.LocalPageContentBackdrop
import com.xmankevin.lightspot.ui.unified.glass.LocalTopBarBackdrop
import com.xmankevin.lightspot.ui.unified.glass.resolveGlassSampleBackdrop
/**
 * Task 2.3-2.7 — GlassSampleBridge 桥接层存在性 + 角色覆盖。
 */
class GlassSampleBridgeContractTest {

    @Test
    fun bridgeFileExists() {
        assertTrue("GlassSampleBridge.kt 须存在", SourceGuard.locate("ui/unified/glass/GlassSampleBridge.kt").isFile)
    }

    @Test
    fun bridgeDelegatesToSessionResolve() {
        val text = SourceGuard.read("ui/unified/glass/GlassSampleBridge.kt")
        assertTrue("桥接层须委托 GlassSampleSession.resolveHandles", text.hasCode("GlassSampleSession.resolveHandles"))
    }

    @Test
    fun bridgeReadsCompositionLocals() {
        val text = SourceGuard.read("ui/unified/glass/GlassSampleBridge.kt")
        assertTrue("须读 LocalInsidePageHazeSource", text.hasCode("LocalInsidePageHazeSource"))
        assertTrue("须读 LocalOverlayChromeHost", text.hasCode("LocalOverlayChromeHost"))
        assertTrue("须读 LocalPageContentBackdrop", text.hasCode("LocalPageContentBackdrop"))
        assertTrue("须读 LocalTopBarBackdrop", text.hasCode("LocalTopBarBackdrop"))
        assertTrue("须提供 resolveGlassSampleBackdrop", text.hasCode("fun resolveGlassSampleBackdrop"))
        assertFalse("禁止再提供 resolveGlassSampleHaze", text.hasCode("resolveGlassSampleHaze"))
        assertFalse("禁止再读 HazeState locals", text.hasCode("LocalTopBarHazeState") || text.hasCode("LocalPageContentHazeState"))
    }

    @Test
    fun bridgeReadsShellForFallback() {
        assertTrue(
            "须读 LocalAdaptiveShellChromeState 作 shell 回落",
            SourceGuard.read("ui/unified/glass/GlassSampleBridge.kt").hasCode("LocalAdaptiveShellChromeState"),
        )
    }

    @Test
    fun allRolesCovered() {
        val sessionText = SourceGuard.read("ui/unified/glass/GlassSampleSession.kt")
        GlassSampleRole.entries.forEach { role ->
            assertTrue("GlassSampleRole.$role 须在枚举中", sessionText.contains(role.name))
        }
    }
}
