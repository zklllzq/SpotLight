package com.xmankevin.lightspot.test.guard

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** 打印本 change 新增守卫清单；新守卫源码必须引用 [SourceGuard]。 */
class GuardInventoryTest {

    @Test
    fun newGuardsMustUseSourceGuard() {
        val testRoot = File(SourceGuard.repoRoot(), "app/src/test/java/com/xmankevin/lightspot")
        val required = listOf(
            "test/guard/SourceGuard.kt",
            "test/guard/SourceGuardTest.kt",
            "test/guard/FileSizeBudgetGuardTest.kt",
            "test/guard/DeadCodeGuardTest.kt",
            "test/guard/NamingConventionGuardTest.kt",
            "test/guard/ColdStartConstructionGuardTest.kt",
            "test/guard/DependenciesSizeGuardTest.kt",
            "test/guard/VmDependencyDirectionGuardTest.kt",
            "test/guard/CompositionLocalProvisionGuardTest.kt",
            "test/guard/LogTagInventoryGuardTest.kt",
            "test/guard/NavigationSingleOwnerGuardTest.kt",
            "test/guard/SettingsL2SingleTreeGuardTest.kt",
            "test/guard/ComponentsPanelShellGuardTest.kt",
            "test/guard/NpuRemovedGuardTest.kt",
            "test/guard/ArchitectureRuleFileGuardTest.kt",
            "test/guard/ProcessLifecycleCoordinatorGuardTest.kt",
            "test/guard/UiLlmTaskRouterImportGuardTest.kt",
            "test/guard/TypeTokenHandwriteGuardTest.kt",
            "test/guard/JsonPreferenceStoreInheritGuardTest.kt",
            "test/guard/OnDeviceLlmRuntimeSplitGuardTest.kt",
            "test/guard/ArticleInsightShardGuardTest.kt",
            "test/guard/ListStoreSqlGuardTest.kt",
            "test/guard/ToolchainPinGuardTest.kt",
            "test/guard/InMemoryMainSourceGuardTest.kt",
            "test/guard/ConcurrentCollectionSnapshotGuardTest.kt",
            "data/DataLayerNoAppContainerGuardTest.kt",
            "data/DataNoUiImportGuardTest.kt",
            "ui/UiNoAppContainerGuardTest.kt",
            "ui/DisplayCopyGatewayGuardTest.kt",
            "ui/unified/UnifiedNoDataGuardTest.kt",
            "ui/unified/UnifiedGlassFadeChromeGuardTest.kt",
            "test/guard/LogAndSessionGuardTest.kt",
            "native/MnnNativeCallSiteGuardTest.kt",
            "native/JniStubParityGuardTest.kt",
            "data/llm/CloudTaskQueueGuardTest.kt",
            "data/llm/LlmPackageRootGuardTest.kt",
            "data/llm/prevec/NativeInferenceContentionCallSiteGuardTest.kt",
            "data/llm/OnDeviceTranslateRetryPolicyGuardTest.kt",
            "ui/components/UnifiedPanelHandleGestureGuardTest.kt",
            "ui/article/ArticleImageRenderPathGuardTest.kt",
            "test/guard/ArchitectureDocGuardTest.kt",
            "test/guard/BaselineStartupRuleGuardTest.kt",
            "test/guard/UnifiedModuleBoundaryGuardTest.kt",
            "test/guard/MainThreadCoroutineGuardTest.kt",
            "test/guard/ViewModelStateContractGuardTest.kt",
            "test/guard/PerfTraceOwnerGuardTest.kt",
            "data/llm/RunnerContractGuardTest.kt",
            "test/guard/CancellationPropagationGuardTest.kt",
            "test/guard/HashHexHandwriteGuardTest.kt",
        )
        for (rel in required) {
            val f = File(testRoot, rel)
            assertTrue("缺少 $rel", f.isFile)
            if (rel.endsWith("SourceGuard.kt")) continue
            assertTrue(
                "$rel 必须引用 SourceGuard",
                f.readCode().hasCode("com.xmankevin.lightspot.test.guard.SourceGuard") ||
                    f.readCode().hasCode("SourceGuard.") ||
                    f.readCode().hasCode("KotlinAst."),
            )
        }
    }

    /** 所有 *Guard*Test 读源码 / 读仓库文件必须经 [SourceGuard]；纯行为守卫（不读文件）登记在 [BehaviorOnlyGuardTests]。 */
    @Test
    fun everyGuardTest_readsSourceThroughSourceGuard() {
        val testRoot = File(SourceGuard.repoRoot(), "app/src/test/java/com/xmankevin/lightspot")
        val guardTests = testRoot.walkTopDown()
            .filter { it.isFile && it.name.endsWith("Test.kt") && it.name.contains("Guard") }
            .toList()
        val offenders = guardTests.filter { f ->
            val rel = f.relativeTo(testRoot).path.replace('\\', '/')
            val text = f.readCode()
            val readsFiles = Regex("""\bFile\(|readText\(|System\.getProperty\("user\.dir"\)""").containsMatchIn(text)
            val usesSourceGuard = text.hasCode("SourceGuard.") || text.hasCode("KotlinAst.")
            rel !in BehaviorOnlyGuardTests && !usesSourceGuard && (readsFiles || !text.hasCode("import com.xmankevin.lightspot."))
        }.map { it.relativeTo(testRoot).path }
        assertTrue("以下 *Guard*Test 手写读源码 / 未经 SourceGuard：$offenders", offenders.isEmpty())
        val handRolled = testRoot.walkTopDown()
            .filter { it.isFile && it.extension == "kt" && it.name != "SourceGuard.kt" }
            .filter { Regex("""\bFile\("(?:app/)?src/main""").containsMatchIn(it.readCode()) }
            .map { it.relativeTo(testRoot).path }
            .toList()
        assertTrue("测试禁止再手写 File(\"app/src/main…\")，须走 SourceGuard.repoFile / read：$handRolled", handRolled.isEmpty())
    }

    private companion object {
        /** 不读任何文件、只跑行为断言的 *Guard*Test（名字里的 Guard 指被测对象，如 ContentOutputGuard）。 */
        val BehaviorOnlyGuardTests = setOf(
            "ui/unified/ImeBackGuardTest.kt",
            "ui/components/NotInterestedConfirmDialogGuardTest.kt",
            "util/TranslationOutputGuardTest.kt",
            "util/PodcastScriptCompletenessGuardTest.kt",
            "util/ContentOutputGuardTest.kt",
            "data/insight/TopicClassificationRunGuardTest.kt",
        )
    }
}
