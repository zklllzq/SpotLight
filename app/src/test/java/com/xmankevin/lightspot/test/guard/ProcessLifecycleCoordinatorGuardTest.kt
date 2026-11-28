package com.xmankevin.lightspot.test.guard

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 阶段 5e（真目标）：进程生命周期副作用只住 ProcessLifecycleCoordinator。
 * AppContainer 不得 `appScope.launch`，也不得用 `launchIo {` / `launchDefault {` 换个名字继续内联业务；
 * 协调器的每个公开函数都必须有主源集调用方（不许空壳）。
 */
class ProcessLifecycleCoordinatorGuardTest {

    @Test
    fun appContainerHasNoLaunchBusinessBlocks() {
        val app = SourceGuard.readExact("AppContainer.kt")
        assertFalse("AppContainer 不得再 appScope.launch 业务", app.hasCode("appScope.launch"))
        assertFalse("AppContainer 不得用 launchIo { } 内联业务", Regex("""launchIo\s*\{""").containsMatchIn(app))
        assertFalse("AppContainer 不得用 launchDefault { } 内联业务", Regex("""launchDefault\s*\{""").containsMatchIn(app))
        assertFalse("idle 卸载逻辑只能有一份（协调器）", app.hasCode("idle_unload_tick"))
    }

    @Test
    fun coordinatorPublicFunctions_allHaveCallers() {
        val coordinator = SourceGuard.readExact("core/lifecycle/ProcessLifecycleCoordinator.kt")
        assertTrue(coordinator.hasCode("class ProcessLifecycleCoordinator"))
        val declared = Regex("""^\s{4}fun\s+(\w+)\s*\(""", RegexOption.MULTILINE)
            .findAll(coordinator)
            .map { it.groupValues[1] }
            .toSet()
        assertTrue("协调器须承载 idle 卸载", "scheduleIdleUnload" in declared)
        val others = SourceGuard.listMainKotlin()
            .filterNot { it.name == "ProcessLifecycleCoordinator.kt" }
            .joinToString("\n") { it.readCode() }
        val orphans = declared.filterNot { name -> Regex("""\.$name\s*[({]""").containsMatchIn(others) }
        assertTrue("协调器公开函数无调用方（空壳）：$orphans", orphans.isEmpty())
    }
}
