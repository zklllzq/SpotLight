package com.xmankevin.lightspot.cli

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.readCode
import com.xmankevin.lightspot.test.guard.SourceGuard
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 命中框登记只在调试包实现；正式包同名函数必须原样返回，不得每帧登记。 */
class CliHitReleaseNoOpGuardTest {

    private val modifierNames = listOf("cliHit", "cliHitIf", "cliListViewport", "cliChromeOcclusion")

    @Test
    fun mainSourceSetDoesNotDefineHitModifiers() {
        val offenders = SourceGuard.listMainKotlin().filter { file ->
            val text = file.readCode()
            modifierNames.any { name -> Regex("""fun\s+Modifier\.$name\s*\(""").containsMatchIn(text) }
        }.map { it.name }
        assertTrue("src/main 不得定义命中框 modifier: $offenders", offenders.isEmpty())
    }

    @Test
    fun releaseSourceSetIsPassThrough() {
        val release = SourceGuard.repoFile(
            "app/src/release/java/com/xmankevin/lightspot/cli/CliHitModifiers.kt",
        ).readCode()
        modifierNames.forEach { name ->
            assertTrue("正式包须声明 $name", Regex("""fun\s+Modifier\.$name\s*\(""").containsMatchIn(release))
        }
        assertFalse("正式包不得登记命中框", release.hasCode("CliHitTargets"))
        assertFalse("正式包不得 onGloballyPositioned", release.hasCode("onGloballyPositioned"))
        assertFalse("正式包不得 composed", release.hasCode("composed"))
    }

    @Test
    fun debugSourceSetRegistersHits() {
        val debug = SourceGuard.repoFile(
            "app/src/debug/java/com/xmankevin/lightspot/cli/CliHitModifiers.kt",
        ).readCode()
        modifierNames.forEach { name ->
            assertTrue("调试包须实现 $name", Regex("""fun\s+Modifier\.$name\s*\(""").containsMatchIn(debug))
        }
        assertTrue(debug.hasCode("CliHitTargets.put("))
        assertTrue(debug.hasCode("CliHitTargets.putViewport("))
        assertTrue(debug.hasCode("CliHitTargets.putOcclusion("))
    }
}
