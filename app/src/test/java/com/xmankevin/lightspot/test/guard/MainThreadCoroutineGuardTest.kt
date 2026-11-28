package com.xmankevin.lightspot.test.guard

import org.junit.Test

/**
 * ADR-03 主线程与协程：`runBlocking` 会把调用线程卡到协程结束，落在主线程即 ANR 根因；
 * `GlobalScope` 脱离所有者生命周期，取消传不下去。现网用法冻结为「文件 -> 次数」，只许减。
 * 冷启动首值走启动门闩 / 预热快照，长期协程挂所有者作用域（ProcessLifecycleCoordinator / viewModelScope）。
 */
class MainThreadCoroutineGuardTest {

    @Test
    fun runBlockingAndGlobalScope_onlyShrink() {
        val actual = KotlinAst.mainFiles().mapNotNull { (rel, file) ->
            val runBlocking = KotlinAst.callCount(file, "runBlocking")
            val globalScope = KotlinAst.referenceCount(file, "GlobalScope")
            if (runBlocking + globalScope == 0) null
            else "$rel runBlocking=$runBlocking GlobalScope=$globalScope"
        }.toSet()
        SourceGuard.allowlistEqualsExact(
            actual,
            BlockingCoroutineAllowlist + ColdStartFirstScreenExceptions,
            "runBlocking / GlobalScope 冻结清单（只许删或减次数；新增一律改走启动门闩或所有者作用域）",
        )
    }
}

/** 普通冻结清单已清零（2026-10-20：迁移步骤 inspect 改挂起、视频页 / 图片缓存 / 播客服务改挂起或进程级写入）。 */
private val BlockingCoroutineAllowlist: Set<String> = emptySet()

/**
 * 冷启动首屏铁律下的合理例外（2026-10-20 用户拍板保留）：缓存未预热时须等首屏数据就绪再建首页 VM，
 * 保证第一帧即完整内容；改异步会首帧残缺后再变完整，或须改 MainActivity 冷启动根路径另行立项。
 * 不得以本例外为由新增其它 runBlocking。
 */
private val ColdStartFirstScreenExceptions: Set<String> = setOf(
    "ui/screens/HomeColdStartHeapWarmup.kt runBlocking=1 GlobalScope=0",
    "ui/screens/HomeViewModelFactoryDependencies.kt runBlocking=1 GlobalScope=0",
)
