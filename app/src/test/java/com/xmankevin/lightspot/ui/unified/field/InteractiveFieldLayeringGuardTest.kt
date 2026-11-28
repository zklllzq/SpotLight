package com.xmankevin.lightspot.ui.unified.field

import com.xmankevin.lightspot.test.guard.SourceGuard

import java.io.File

import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * `ui/unified/field/` 分层守卫：unified 层为纯视觉，**禁止** `data.*` import（code-standards UI 三层 taxonomy）。
 *
 * 源码路径含 `../app/...` 回退：Gradle 单测 CWD 常为 `app/`（mem-103）。
 */
class InteractiveFieldLayeringGuardTest {

    private fun fieldSourceDir(): File {
        val candidates = listOf(
            SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/ui/unified/field"),
            File("../app/src/main/java/com/xmankevin/lightspot/ui/unified/field"),
            SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/ui/unified/field"),
        )
        return candidates.firstOrNull { it.isDirectory }
            ?: error("未找到 field 源码目录，候选：${candidates.joinToString { it.path }}")
    }

    @Test
    fun fieldPackageHasNoDataLayerImports() {
        val sources = fieldSourceDir().listFiles { f -> f.name.endsWith(".kt") }?.toList().orEmpty()
        assertTrue("field 包应至少有源码文件", sources.isNotEmpty())

        val offenders = sources.flatMap { file ->
            file.readLines()
                .filter { it.trimStart().startsWith("import com.xmankevin.lightspot.data") }
                .map { "${file.name}: ${it.trim()}" }
        }

        assertTrue("unified/field 禁止 data.* import，实际：$offenders", offenders.isEmpty())
    }
}
