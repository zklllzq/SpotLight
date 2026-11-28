package com.xmankevin.lightspot.test.guard

import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 3A（结构约束）：每个依赖宿主 —— `*Dependencies` / `*Runtime` / `*Stores` / `*Host` / `*Flags` / `*Support` / `*Surface`
 * 以及首页六协作者 —— 构造字段 ≤15；嵌套的袋子自身也要 ≤15；禁止再用 `val x get() = bag.x` 把袋子里的字段铺回外层。
 * 调用方直接走 `deps.feed.xxx` / `runtime.stores.xxx` / `runtime.flags.xxx`。
 */
class DependenciesSizeGuardTest {

    private val hostNameRegex = Regex(
        """^(?:internal\s+|public\s+)?(?:data\s+)?class\s+(\w+(?:Dependencies|Runtime|Stores|Host|Flags|Support|Surface)|HomeColdStartSnapshot)\s*\(""",
        RegexOption.MULTILINE,
    )

    private data class Host(val file: String, val name: String, val fieldCount: Int)

    private fun collectHosts(): List<Host> {
        val root = SourceGuard.mainJavaRoot()
        val out = mutableListOf<Host>()
        for (file in SourceGuard.listMainKotlin()) {
            val text = file.readCode()
            for (m in hostNameRegex.findAll(text)) {
                val ctor = text.substring(m.range.last + 1).substringBefore("\n)")
                val count = Regex("""^\s+(?:private\s+|internal\s+)?va[lr]\s+\w+\s*:""", RegexOption.MULTILINE).findAll(ctor).count()
                if (count == 0) continue
                out += Host(file.relativeTo(root).path.replace('\\', '/'), m.groupValues[1], count)
            }
        }
        return out
    }

    @Test
    fun everyDependencyHost_atMost15RealFields_includingNestedBags() {
        val hosts = collectHosts()
        assertTrue("未扫到任何依赖宿主，正则失效", hosts.size >= 20)
        val over = hosts.filter { it.fieldCount > 15 }
        assertTrue(
            "依赖宿主构造字段 >15（拆成真实协作者，不许嵌套藏字段）：\n" +
                over.joinToString("\n") { "${it.file} ${it.name}=${it.fieldCount}" },
            over.isEmpty(),
        )
        val home = hosts.first { it.name == "HomeViewModelDependencies" }
        assertTrue("HomeViewModelDependencies 字段 ${home.fieldCount}", home.fieldCount <= HomeViewModelDependenciesFieldCeiling)
    }

    @Test
    fun noForwardingGetters_thatFlattenNestedBags() {
        val offenders = mutableListOf<String>()
        val root = SourceGuard.mainJavaRoot()
        for (file in SourceGuard.listMainKotlin()) {
            val text = file.readCode()
            if (!hostNameRegex.containsMatchIn(text)) continue
            val hits = Regex("""^\s+val\s+(\w+)(?::[^\n=]*)?\s*(?:\n\s+)?get\(\)\s*=\s*(feed|llm|insight|library|process|coldStart|stores|flags|deps)\.\1\b""", RegexOption.MULTILINE)
                .findAll(text).map { it.groupValues[1] }.toList()
            if (hits.isNotEmpty()) offenders += "${file.relativeTo(root).path}: ${hits.joinToString()}"
        }
        assertTrue("禁止用 getter 把袋子字段铺回宿主：\n" + offenders.joinToString("\n"), offenders.isEmpty())
    }

    @Test
    fun legacyNestedBags_areGone() {
        val src = SourceGuard.readExact("ui/screens/HomeViewModelNestedDeps.kt")
        val deps = SourceGuard.readExact("ui/screens/HomeViewModelDependencies.kt")
        listOf(
            "HomeFeedStoreDeps", "HomeLlmRuntimeDeps", "HomeArticleStoreDeps", "HomeFavoriteStoreDeps",
            "HomeTriageStoreDeps", "HomeInsightStoreDeps", "HomeNotInterestedStoreDeps", "HomeProfileStoreDeps",
            "HomeUiRuntimeDeps", "HomeAppRuntimeDeps", "HomeColdStartDeps", "HomeGateDeps",
        ).forEach { name ->
            assertTrue("$name 不得再作为嵌套袋存在", !src.hasCode("data class $name") && !deps.hasCode("data class $name"))
        }
        assertTrue("HomePageSupport 总袋须拆成 Library + Process", !deps.hasCode("HomePageSupport"))
        val preVec = SourceGuard.readExact("data/llm/prevec/PreVecDependencies.kt")
        assertTrue("禁止再出现 PreVecDependencies 总袋", !preVec.hasCode("class PreVecDependencies"))
        listOf("PreVecStoreBundle", "PreVecLlmBundle", "PreVecRuntimeBundle", "PreVecFlagBundle", "PreVecUiBundle")
            .forEach { assertTrue("$it 不得再作为嵌套袋存在", !preVec.contains(it)) }
    }
}
