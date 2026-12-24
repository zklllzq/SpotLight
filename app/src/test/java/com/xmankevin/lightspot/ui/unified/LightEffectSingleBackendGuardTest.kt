package com.xmankevin.lightspot.ui.unified

import com.xmankevin.lightspot.test.guard.KotlinAst
import com.xmankevin.lightspot.test.guard.SourceGuard
import com.xmankevin.lightspot.test.guard.hasCode
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * ADR-34：着色器只在纯视觉层构造；页面层不自写帧循环绘制；常驻光效清单与代码一致。
 */
class LightEffectSingleBackendGuardTest {

    @Test
    fun runtimeShaderOnlyInUnified() {
        val offenders = KotlinAst.mainFiles().mapNotNull { (rel, tree) ->
            val n = KotlinAst.callCount(tree, "RuntimeShader")
            if (n == 0 || rel.startsWith("ui/unified/")) null else rel to n
        }
        assertTrue("着色器构造出现在 ui/unified 之外：$offenders", offenders.isEmpty())
        assertTrue(SourceGuard.locate("ui/unified/UnifiedRuntimeShaderCache.kt").isFile)
    }

    @Test
    fun pageLayerDoesNotOwnResidentDrawLoops() {
        val live = KotlinAst.mainFiles().mapNotNull { (rel, tree) ->
            if (!rel.startsWith("ui/") || rel.startsWith("ui/unified/")) return@mapNotNull null
            val n = KotlinAst.callCount(tree, "rememberInfiniteTransition")
            if (n == 0) null else rel to n
        }.toMap()
        val allowed = setOf(
            "ui/business/ImageLoadingPlaceholder.kt",
            "ui/business/UnifiedPodcastCard.kt",
        )
        val extra = live.keys - allowed
        assertTrue("页面层新增常驻动画：$extra 现场：$live", extra.isEmpty())
    }

    @Test
    fun residentLightEffectsMatchRegistry() {
        val live = setOf(
            "ui/unified/hdr/HdrGlowOverlayCoordinator.kt",
            "ui/unified/FluxColumnLamp.kt",
            "ui/unified/UnifiedAuroraHabitCard.kt",
        )
        live.forEach { rel ->
            assertTrue("常驻光效登记文件缺失：$rel", SourceGuard.locate(rel).isFile)
        }
        val glowUsers = KotlinAst.mainFiles().count { (_, tree) ->
            KotlinAst.referenceCount(tree, "HdrGlowOverlayCoordinator") > 0
        }
        assertTrue("统一光晕协调器必须仍被引用", glowUsers > 0)
    }

    /** §16.3 空闲纪律：极光只在可见时跑，且相位不在组合阶段读。 */
    @Test
    fun auroraStopsWhenHidden() {
        val backdrop = KotlinAst.functionTail(
            SourceGuard.readExact("ui/unified/UnifiedAuroraHabitCard.kt"),
            "UnifiedAuroraBackdrop",
        )
        assertTrue(backdrop.hasCode("animate && LocalPaneActive.current && !LocalSettingsChildOverlayActive.current"))
        assertTrue(backdrop.hasCode("if (running) rememberAuroraPhase(heldPhase.floatValue) else heldPhase"))
        assertTrue(backdrop.hasCode("drawAuroraBlobs(phase.value, blobAlpha)"))
        val settings = SourceGuard.readExact("ui/screens/SettingsScreen.kt")
        assertTrue(settings.hasCode("animateAurora = studyShown"))
    }
}
