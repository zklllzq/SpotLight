package com.xmankevin.lightspot.cli

import com.xmankevin.lightspot.test.guard.readCode
import com.xmankevin.lightspot.test.guard.SourceGuard

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class AutotestRemovedGuardTest {

    @Test
    fun productionSourcesHaveNoAutotestPackageOrHooks() {
        val roots = listOf("app/src/main", "app/src/debug", "src/main", "src/debug")
            .map(::File)
            .filter { it.isDirectory }
        assertTrue("找不到源码根", roots.isNotEmpty())
        val hits = mutableListOf<String>()
        roots.forEach { root ->
            root.walkTopDown()
                .filter { it.isFile && it.extension in setOf("kt", "xml") }
                .forEach { file ->
                    val text = file.readCode()
                    val rel = file.path
                    if (rel.contains("/autotest/")) {
                        hits += "package-path:$rel"
                        return@forEach
                    }
                    listOf(
                        "package com.xmankevin.lightspot.autotest",
                        "AutoTestRunner",
                        "AutotestSession",
                        "AutotestConfigurator",
                        "setAutotestSuppress",
                        "run_autotest",
                        "DEBUG_AUTOTEST",
                    ).forEach { needle ->
                        if (text.contains(needle)) hits += "$rel:$needle"
                    }
                }
        }
        assertTrue("旧自动化剧本仍在: $hits", hits.isEmpty())
    }

    @Test
    fun scriptsAutotestAiRemoved() {
        val names = listOf(
            "scripts/autotest-ai.sh",
            "scripts/run-podcast-autotest-until-pass.sh",
            "scripts/run-podcast-ondevice-autotest.sh",
            "scripts/run_tts_autotest_and_analyze.sh",
            ".cursor/rules/autotest.mdc",
        )
        names.forEach { rel ->
            val f = listOf(SourceGuard.repoFile(rel)).firstOrNull { it.isFile }
            assertTrue("$rel 必须删除", f == null)
        }
    }
}
