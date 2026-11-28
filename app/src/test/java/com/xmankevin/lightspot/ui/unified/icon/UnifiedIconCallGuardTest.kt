package com.xmankevin.lightspot.ui.unified.icon

import com.xmankevin.lightspot.test.guard.KotlinAst
import com.xmankevin.lightspot.test.guard.SourceGuard
import org.junit.Assert.assertTrue
import org.junit.Test

class UnifiedIconCallGuardTest {
    @Test
    fun screensAndBusinessDoNotCallMaterialIcon() {
        val roots = listOf(
            "app/src/main/java/com/xmankevin/lightspot/ui/screens",
            "app/src/main/java/com/xmankevin/lightspot/ui/business",
        )
        val offenders = ArrayList<String>()
        for (root in roots) {
            val dir = SourceGuard.repoFile(root)
            dir.walkTopDown().filter { it.isFile && it.extension == "kt" }.forEach { file ->
                val parsed = KotlinAst.parse(file)
                if (KotlinAst.callCount(parsed, "Icon") > 0) {
                    offenders.add(file.name + ":Icon")
                }
                val materialIcon = KotlinAst.importedFqNames(parsed).any {
                    it == "androidx.compose.material3.Icon"
                }
                if (materialIcon) offenders.add(file.name + ":import")
            }
        }
        assertTrue(offenders.joinToString(), offenders.isEmpty())
    }
}
