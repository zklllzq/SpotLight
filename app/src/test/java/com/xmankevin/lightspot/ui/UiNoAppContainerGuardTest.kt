package com.xmankevin.lightspot.ui

import com.xmankevin.lightspot.test.guard.SourceGuard
import com.xmankevin.lightspot.test.guard.UiAppContainerAllowlist
import org.junit.Test
import com.xmankevin.lightspot.test.guard.KotlinAst
import org.jetbrains.kotlin.psi.KtDotQualifiedExpression

/**
 * ui/ 非 ViewModel / Dependencies 禁止 `AppContainer.`。
 * 豁免：setUiPerformanceProtected / appResumedFlow / llmTaskRouter.ensureEmbeddingLoaded；
 * 面板数据订阅已进 PanelCoordinatorViewModel（装配点 PanelCoordinatorDependencies.fromAppContainer），不再整文件放行。
 * 阶段 0 冻结现网名单，只许从 allowlist 删除。
 */
class UiNoAppContainerGuardTest {

    @Test
    fun uiNonViewModelAppContainerCallSites_matchFrozenAllowlist() {
        val root = SourceGuard.mainJavaRoot()
        val actual = SourceGuard.listMainKotlin()
            .map { it to it.relativeTo(root).path.replace('\\', '/') }
            .filter { (_, rel) -> rel.startsWith("ui/") }
            .filter { (_, rel) ->
                !rel.endsWith("ViewModel.kt") &&
                    !rel.endsWith("Dependencies.kt")
            }
            .filter { (file, _) -> hasNonExemptAppContainerCall(file) }
            .map { it.second }
            .toSet()
        SourceGuard.allowlistEqualsExact(
            actual,
            UiAppContainerAllowlist,
            "ui 非 ViewModel 的 AppContainer. 调用点",
        )
    }

    /** 语法树判断：只看真实的 `AppContainer.xxx` 点调用链（注释 / 字符串不算），整条链以豁免前缀开头即放行。 */
    private fun hasNonExemptAppContainerCall(file: java.io.File): Boolean =
        KotlinAst.collect<KtDotQualifiedExpression>(KotlinAst.parse(file))
            .filter { it.receiverExpression.text == "AppContainer" }
            .map { call ->
                var top: KtDotQualifiedExpression = call
                while (true) {
                    val parent = top.parent as? KtDotQualifiedExpression ?: break
                    if (parent.receiverExpression !== top) break
                    top = parent
                }
                top.text.filterNot(Char::isWhitespace)
            }
            .any { chain -> EXEMPT_CALLS.none { chain.startsWith(it) } }

    companion object {
        private val EXEMPT_CALLS = listOf(
            "AppContainer.setUiPerformanceProtected",
            "AppContainer.appResumedFlow",
            "AppContainer.llmTaskRouter.ensureEmbeddingLoaded",
        )
    }
}
