package com.xmankevin.lightspot.data

import com.xmankevin.lightspot.test.guard.DataNoUiImportAllowlist
import com.xmankevin.lightspot.test.guard.SourceGuard
import org.junit.Test
import com.xmankevin.lightspot.test.guard.KotlinAst

/** data/ 禁 compose / ui.* import。阶段 0 冻结现网，只许从 allowlist 删除。 */
class DataNoUiImportGuardTest {

    @Test
    fun dataLayerComposeOrUiImports_matchFrozenAllowlist() {
        val actual = KotlinAst.mainFiles().filter { (rel, file) ->
            rel.startsWith("data/") && KotlinAst.importedFqNames(file).any {
                it.startsWith("androidx.compose.") || it.startsWith("com.xmankevin.lightspot.ui.")
            }
        }.keys
        SourceGuard.allowlistEqualsExact(actual, DataNoUiImportAllowlist, "data/ compose 或 ui import")
    }
}
