package com.xmankevin.lightspot.test.guard

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * B1（2026-09-16 用户拍板本轮做）：main / debug 源集每个 Kotlin 文件的 `package` 必须等于目录路径。
 * 目录搬家 = 包搬家；禁止「目录归位、包名留在原地」的形式达标。
 */
class PackageMatchesDirectoryGuardTest {

    private val packageRegex = Regex("""^package\s+([\w.]+)\s*$""", RegexOption.MULTILINE)

    private fun mismatches(javaRoot: File): List<String> {
        if (!javaRoot.isDirectory) return emptyList()
        return javaRoot.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .mapNotNull { file ->
                val declared = packageRegex.find(file.readCode())?.groupValues?.get(1) ?: return@mapNotNull null
                val expected = checkNotNull(file.parentFile) { "${file.path} 没有父目录" }
                    .relativeTo(javaRoot).path.replace(File.separatorChar, '.')
                if (declared != expected) "${file.relativeTo(javaRoot).path}: package $declared ≠ 目录 $expected" else null
            }
            .toList()
    }

    @Test
    fun mainSources_packageEqualsDirectory() {
        val bad = mismatches(SourceGuard.repoFile("app/src/main/java"))
        assertTrue("main 源集包名与目录不一致：\n" + bad.joinToString("\n"), bad.isEmpty())
    }

    @Test
    fun debugSources_packageEqualsDirectory() {
        val bad = mismatches(SourceGuard.repoFile("app/src/debug/java"))
        assertTrue("debug 源集包名与目录不一致：\n" + bad.joinToString("\n"), bad.isEmpty())
    }
}
