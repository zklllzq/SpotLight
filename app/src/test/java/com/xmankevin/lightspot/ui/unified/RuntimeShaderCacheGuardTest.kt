package com.xmankevin.lightspot.ui.unified

import com.xmankevin.lightspot.test.guard.SourceGuard
import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.readCode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [UnifiedRuntimeShaderCache] 让同一段 AGSL 全进程共用一个 RuntimeShader。
 * 共用安全的前提：使用点每次绘制前把该 AGSL 声明的全部 uniform 都重新设置，不沿用别处留下的值。
 */
class RuntimeShaderCacheGuardTest {

    private val cacheFile = "ui/unified/UnifiedRuntimeShaderCache.kt"

    @Test
    fun platformRuntimeShader_constructedOnlyInCache() {
        val constructing = SourceGuard.relativePaths { _, code ->
            code.hasCode("import android.graphics.RuntimeShader") &&
                Regex("""(?<![\w.])RuntimeShader\(""").containsMatchIn(code)
        }
        assertEquals(setOf(cacheFile), constructing)
    }

    @Test
    fun cachedAgsl_everyDeclaredUniformIsSetAtUseSites() {
        val mainFiles = SourceGuard.listMainKotlin()
        val raw = mainFiles.associateWith { it.readCode() }
        val cachedSources = raw.values
            .flatMap { Regex("""UnifiedRuntimeShaderCache\.get\((\w+)\)""").findAll(it).map { m -> m.groupValues[1] } }
            .toSet()
        assertTrue("至少应有一处从缓存取着色器", cachedSources.isNotEmpty())
        for (name in cachedSources) {
            val declaring = raw.values.single { Regex("""\bval\s+$name\s*=""").containsMatchIn(it) }
            val start = declaring.indexOf("\"\"\"", Regex("""\bval\s+$name\s*=""").find(declaring)!!.range.last)
            val agsl = declaring.substring(start + 3, declaring.indexOf("\"\"\"", start + 3))
            val declared = Regex("""uniform\s+\w+\s+(\w+)""").findAll(agsl).map { it.groupValues[1] }.toSet()
            assertTrue("$name 未解析出任何 uniform", declared.isNotEmpty())
            val setNames = raw.values
                .filter { Regex("""\b$name\b""").containsMatchIn(it) }
                .flatMap {
                    Regex("""set(?:Float|Int|Color)Uniform\(\s*"(\w+)"""").findAll(it).map { m -> m.groupValues[1] }
                }
                .toSet()
            assertTrue("$name 声明的 uniform 未在使用点全部设置：${declared - setNames}", setNames.containsAll(declared))
        }
    }
}
