package com.xmankevin.lightspot.cli

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.readCode
import com.xmankevin.lightspot.test.guard.SourceGuard
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class CliHitCoverageGuardTest {

    @Test
    fun catalogCommandsResolveToFingerJourneys() {
        val missing = mutableListOf<String>()
        CliCatalog.entries.forEach { entry ->
            if (entry.id in CliHitCoverage.exemptIds) return@forEach
            if (entry.id.startsWith("nav.settings.") && entry.id != "nav.settings.back") return@forEach
            val journey = CliUserPath.resolve(entry.id, CliUserPath.sampleArgs(entry.id))
            if (journey == null || (journey.steps.isEmpty() && journey.arrive == CliArriveKind.NONE)) {
                missing += entry.id
            }
        }
        assertTrue("目录命令未解析成仿真手指路径: $missing", missing.isEmpty())
    }

    @Test
    fun catalogNeedlesAppearAsHitsInMainSource() {
        val source = mainSources()
        val missing = mutableListOf<String>()
        CliCatalog.entries.forEach { entry ->
            if (entry.id in CliHitCoverage.exemptIds) return@forEach
            if (entry.id.startsWith("nav.settings.") && entry.id != "nav.settings.back") return@forEach
            val needles = CliUserPath.coverageNeedles(entry.id)
            if (needles.isEmpty()) {
                missing += "${entry.id}:无针"
                return@forEach
            }
            val hit = needles.any { needle ->
                source.hasCode("cliHit(\"$needle") ||
                    source.hasCode("cliId = \"$needle") ||
                    source.hasCode("cliId: String? = \"$needle") ||
                    source.hasCode("trailingCliId = \"$needle") ||
                    source.hasCode("generateCliId = \"$needle") ||
                    source.hasCode("backCliHitId = \"$needle") ||
                    source.hasCode("backToTopCliId = \"$needle") ||
                    (needle in CliProductSurface.tabRoutes.values && source.hasCode("cliHit(cliId")) ||
                    (needle.endsWith(".") && source.contains(needle))
            }
            if (!hit) missing += "${entry.id}:$needles"
        }
        assertTrue("命令缺少真实命中挂号: $missing", missing.isEmpty())
    }

    @Test
    fun unifiedPrimitivesExposeCliId() {
        val files = listOf(
            "UnifiedButton.kt",
            "UnifiedSlider.kt",
            "UnifiedMenu.kt",
            "UnifiedDialog.kt",
            "UnifiedTag.kt",
            "UnifiedTextField.kt",
            "UnifiedMenuSettingRow.kt",
            "UnifiedSwitch.kt",
            "UnifiedCard.kt",
            "UnifiedTip.kt",
        )
        files.forEach { name ->
            val text = unified(name)
            assertTrue("$name 须有可选 cliId", text.hasCode("cliId: String?"))
        }
    }

    @Test
    fun adaptersDoNotInvokeBoundAsPrimary() {
        val adapters = source("cli/CliGestureAdapters.kt")
        assertTrue("适配器须走 CliUserGesture", adapters.hasCode("CliUserGesture.run"))
        val withoutDocsAndTts = adapters.lineSequence()
            .filterNot { line ->
                val trimmed = line.trimStart()
                trimmed.startsWith("*") || trimmed.startsWith("/*") || trimmed.startsWith("//")
            }
            .filterNot { it.contains("debug.tts") && it.contains("invokeBound") }
            .joinToString("\n")
        assertTrue(
            "适配器禁止把 invokeBound 当 UI 主路径",
            !withoutDocsAndTts.hasCode("invokeBound"),
        )
    }

    @Test
    fun settingsBindingsFileIsGone() {
        val leftover = listOf(
            SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/cli/CliSettingsBindings.kt"),
            SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/cli/CliSettingsBindings.kt"),
        ).filter { it.isFile }
        assertTrue("UI 不得再靠 bind 当接线: $leftover", leftover.isEmpty())
    }

    @Test
    fun runtimeWiresByJourneyNotBind() {
        val runtime = listOf(
            SourceGuard.repoFile("app/src/debug/java/com/xmankevin/lightspot/debug/cli/CliRuntime.kt"),
            SourceGuard.repoFile("app/src/debug/java/com/xmankevin/lightspot/debug/cli/CliRuntime.kt"),
        ).firstOrNull { it.isFile }?.readCode() ?: error("找不到 CliRuntime.kt")
        assertTrue(runtime.hasCode("CliDispatchWire.isWired"))
        assertTrue(runtime.hasCode("waitUntilDispatchReady"))
        assertTrue(runtime.hasCode("isHandshake"))
        assertTrue("握手不得走仿真手指", runtime.hasCode("if (!handshake)"))
        val bindLines = runtime.lineSequence().filter { it.hasCode("isBound") && !it.hasCode("debug.tts") }.toList()
        assertTrue("派发不得再用 isBound 当接线: $bindLines", bindLines.isEmpty())
    }

    @Test
    fun screenInteractiveCallsHaveCliId() {
        val missing = CliSurfaceHitScan.interactiveWithoutCliId()
        assertTrue("Screen/business 可点控件须挂号: $missing", missing.isEmpty())
    }

    @Test
    fun cliIdLiteralsAreCatalogOrPrefix() {
        val orphans = CliSurfaceHitScan.orphanLiterals()
        assertTrue("命中字面量须在目录或前缀族: $orphans", orphans.isEmpty())
    }

    private fun mainSources(): String {
        val roots = listOf(
            SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot"),
            SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot"),
        ).filter { it.isDirectory }
        val debugRoot = SourceGuard.debugJavaRoot()
        return (roots + listOf(debugRoot)).filter { it.isDirectory }.flatMap { root ->
            root.walkTopDown().filter { it.extension == "kt" }.map { it.readCode() }
        }.joinToString("\n")
    }

    private fun unified(name: String): String = source("ui/unified/$name")

    private fun source(rel: String): String = SourceGuard.readFamily(rel)

}
