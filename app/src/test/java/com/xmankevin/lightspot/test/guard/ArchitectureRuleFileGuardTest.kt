package com.xmankevin.lightspot.test.guard

import org.junit.Assert.assertTrue
import org.junit.Test

/** 阶段 0 规则与架构快照文档必须存在（15A）。 */
class ArchitectureRuleFileGuardTest {

    @Test
    fun stage0RuleAndSnapshotExist() {
        assertTrue(
            SourceGuard.repoFile(".cursor/rules/no-appcontainer-outside-graph.mdc").isFile,
        )
        val rule = SourceGuard.repoFile(".cursor/rules/no-appcontainer-outside-graph.mdc").readCode()
        assertTrue(rule.contains("AppContainer"))
        assertTrue(rule.contains("allowlist"))
        assertTrue(SourceGuard.repoFile("docs/architecture/constraints.md").isFile)
    }

    @Test
    fun stage1NavigationOwnerRuleExists() {
        val ruleFile = SourceGuard.repoFile(".cursor/rules/navigation-single-owner.mdc")
        assertTrue(ruleFile.isFile)
        val rule = ruleFile.readCode()
        assertTrue(rule.contains("AppShellNavigationViewModel"))
        assertTrue(rule.contains("rememberSaveable"))
        assertTrue(rule.contains("SavedStateHandle"))
    }
}
