package com.xmankevin.lightspot.test.guard

import org.junit.Test

/** 冷启动期间 AppContainer lateinit 构造集合不得变大（12A）。 */
class ColdStartConstructionGuardTest {

    @Test
    fun appContainerLateinitFields_matchFrozenAllowlist() {
        val src = SourceGuard.read("AppContainer.kt")
        val actual = Regex("lateinit var (\\w+)").findAll(src).map { it.groupValues[1] }.toSet()
        SourceGuard.allowlistEqualsExact(actual, ColdStartLateinitAllowlist, "AppContainer lateinit")
    }
}
