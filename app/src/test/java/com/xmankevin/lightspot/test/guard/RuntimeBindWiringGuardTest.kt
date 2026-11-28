package com.xmankevin.lightspot.test.guard

import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 每个 `bind*Runtime(container: AppContainer)` 装配函数都必须在 AppContainer.init 里被调用，
 * 否则对应 `XxxGraph.require()` 在运行期直接崩（2026-09-16 14902→14903 升级冷启动：ForegroundWorkResumeGraph 尚未装配）。
 * 装配函数只能放 `core/graph/`；data / util / service 不得再出现 `fun bind*(container: AppContainer)`。
 */
class RuntimeBindWiringGuardTest {

    private val binderDeclaration =
        Regex("""^(?:internal\s+)?fun\s+(bind\w+)\s*\(\s*container:\s*AppContainer""", RegexOption.MULTILINE)

    private fun coreGraphKotlin() = SourceGuard.listMainKotlin()
        .filter { it.path.replace('\\', '/').contains("/core/graph/") }

    @Test
    fun everyRuntimeBind_isInvokedFromAppContainer() {
        val app = SourceGuard.readExact("AppContainer.kt")
        val manifest = SourceGuard.readExact("core/graph/ProcessGraphBindings.kt")
        for (phase in listOf("bindEarlyProcessGraphs", "bindSchedulerProcessGraphs", "bindLateProcessGraphs")) {
            assertTrue("AppContainer.init 须调用 $phase(this)", Regex("""\b$phase\s*\(\s*this\s*\)""").containsMatchIn(app))
        }
        val binders = coreGraphKotlin()
            .flatMap { f -> binderDeclaration.findAll(f.readCode()).map { it.groupValues[1] }.toList() }
            .distinct()
        assertTrue("未扫到 bind 装配函数，正则失效", binders.size >= 10)
        val unwired = binders.filterNot {
            Regex("""\b$it\s*\(\s*this\s*\)""").containsMatchIn(app) ||
                Regex("""\b$it\s*\(\s*container\s*\)""").containsMatchIn(manifest)
        }
        assertTrue("装配函数未在 AppContainer / ProcessGraphBindings 调用（运行期 Graph.require 会崩）：$unwired", unwired.isEmpty())
        val scattered = Regex("""\bbind\w+Runtime\s*\(\s*this\s*\)""").findAll(app)
            .map { it.value }.filterNot { it.contains("Runtime(this)") && app.hasCode("runtime = com.xmankevin.lightspot") && Regex("""runtime = [\w.]*${it.substringBefore("(")}""").containsMatchIn(app) }
            .toList()
        assertTrue("副作用型 bind*Runtime(this) 只许写在 ProcessGraphBindings 清单，禁止散写回 AppContainer.init：$scattered", scattered.isEmpty())
    }

    @Test
    fun binders_liveOnlyInCoreGraph() {
        val root = SourceGuard.mainJavaRoot()
        val outside = SourceGuard.listMainKotlin()
            .map { it to it.relativeTo(root).path.replace('\\', '/') }
            .filter { (_, rel) -> rel.startsWith("data/") || rel.startsWith("util/") || rel.startsWith("service/") }
            .filter { (file, _) -> binderDeclaration.containsMatchIn(file.readCode()) }
            .map { it.second }
        assertTrue("data/util/service 不得声明 bind*(container: AppContainer)，装配函数只能放 core/graph/：$outside", outside.isEmpty())
    }

    @Test
    fun everyGraphRequire_hasABinder() {
        val graphs = SourceGuard.listMainKotlin()
            .flatMap { f ->
                Regex("""internal object (\w+Graph)\s*\{""").findAll(f.readCode()).map { it.groupValues[1] }.toList()
            }
            .distinct()
        val all = SourceGuard.listMainKotlin().joinToString("\n") { it.readCode() }
        val unbound = graphs.filterNot { g -> Regex("""$g\.(runtime|stores|notifier|scheduler)\s*=""").containsMatchIn(all) }
        assertTrue("Graph 无任何赋值点：$unbound", unbound.isEmpty())
    }
}
