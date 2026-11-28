package com.xmankevin.lightspot.data

import com.xmankevin.lightspot.test.guard.DataLayerAppContainerAllowlist
import com.xmankevin.lightspot.test.guard.SourceGuard
import org.junit.Test
import com.xmankevin.lightspot.test.guard.KotlinAst
import org.jetbrains.kotlin.psi.KtDotQualifiedExpression
import org.jetbrains.kotlin.psi.KtFile
import org.jetbrains.kotlin.psi.KtNameReferenceExpression

/**
 * data / util / service 禁止 `AppContainer.`。阶段 0 冻结现网名单，只许从 allowlist 删除。
 * 组 8.x 之后进一步要求：这三层任何 .kt 的**代码**里不得再出现 `AppContainer` 标识符
 * （类型、参数、import 一律不许；`bind*Runtime(container: AppContainer)` 装配函数只能放 `core/graph/`）。
 */
class DataLayerNoAppContainerGuardTest {

    @Test
    fun dataUtilServiceAppContainerCallSites_matchFrozenAllowlist() {
        val actual = dataUtilServiceFiles().filterValues { file ->
            KotlinAst.collect<KtDotQualifiedExpression>(file).any { it.receiverExpression.text == "AppContainer" }
        }.keys
        SourceGuard.allowlistEqualsExact(
            actual,
            DataLayerAppContainerAllowlist,
            "data/util/service 的 AppContainer. 调用点",
        )
    }

    /** 语法树判断：import / 类型引用 / 标识符引用都算；注释与字符串（日志 TAG、历史说明）天然不参与。 */
    @Test
    fun dataUtilServiceSources_neverMentionAppContainerIdentifier() {
        val actual = dataUtilServiceFiles().filterValues { file ->
            KotlinAst.importedFqNames(file).any { it.substringAfterLast('.') == "AppContainer" } ||
                KotlinAst.collect<KtNameReferenceExpression>(file).any { it.getReferencedName() == "AppContainer" }
        }.keys
        SourceGuard.allowlistEqualsExact(
            actual,
            DataLayerAppContainerAllowlist,
            "data/util/service 代码中的 AppContainer 标识符（含 import / 参数类型）",
        )
    }

    private fun dataUtilServiceFiles(): Map<String, KtFile> =
        KotlinAst.mainFiles().filterKeys { rel ->
            rel.startsWith("data/") || rel.startsWith("util/") || rel.startsWith("service/")
        }
}
