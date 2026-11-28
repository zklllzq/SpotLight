package com.xmankevin.lightspot.test.guard

import org.junit.Assert.assertTrue
import org.junit.Test

/** ViewModel 不得 import 其它 *ViewModel。阶段 0 冻结：现网为零。 */
class VmDependencyDirectionGuardTest {

    @Test
    fun viewModelsMustNotImportOtherViewModels() {
        val hits = KotlinAst.mainFiles().filter { (rel, file) ->
            val self = rel.substringAfterLast("/").removeSuffix(".kt")
            rel.endsWith("ViewModel.kt") && KotlinAst.importedFqNames(file).any {
                it.startsWith("com.xmankevin.lightspot.") && it.substringAfterLast('.').let { n -> n.endsWith("ViewModel") && n != self }
            }
        }.keys
        SourceGuard.allowlistEqualsExact(hits, emptySet(), "ViewModel 交叉 import")
    }
}
