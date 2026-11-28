package com.xmankevin.lightspot.ui.unified

import com.xmankevin.lightspot.test.guard.SourceGuard
import com.xmankevin.lightspot.test.guard.UnifiedNoDataAllowlist
import org.junit.Test
import com.xmankevin.lightspot.test.guard.KotlinAst
import org.jetbrains.kotlin.psi.KtDotQualifiedExpression
import org.jetbrains.kotlin.psi.KtUserType

/**
 * ui/unified 禁 data.* / ui.business / AppContainer。阶段 0 冻结现网。
 * B4 起同时禁全限定写法 `com.xmankevin.lightspot.data.Xxx()`（绕过 import 的旁路）。
 */
class UnifiedNoDataGuardTest {

    /** 语法树判断：import / 全限定类型与调用 / AppContainer 标识符引用；注释与字符串不参与。 */
    @Test
    fun unifiedImports_matchFrozenAllowlist() {
        val actual = KotlinAst.mainFiles().filter { (rel, file) ->
            rel.startsWith("ui/unified/") && (
                KotlinAst.importedFqNames(file).any { it.startsWith(DATA) || it.startsWith(BUSINESS) } ||
                    (KotlinAst.collect<KtDotQualifiedExpression>(file) + KotlinAst.collect<KtUserType>(file))
                        .any { it.text.filterNot(Char::isWhitespace).startsWith(DATA) } ||
                    KotlinAst.referenceCount(file, "AppContainer") > 0
                )
        }.keys
        SourceGuard.allowlistEqualsExact(actual, UnifiedNoDataAllowlist, "ui/unified 越界 import")
    }

    private companion object {
        const val DATA = "com.xmankevin.lightspot.data."
        const val BUSINESS = "com.xmankevin.lightspot.ui.business"
    }
}
