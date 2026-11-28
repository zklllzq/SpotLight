package com.xmankevin.lightspot.util

import com.xmankevin.lightspot.test.guard.readCode
import com.xmankevin.lightspot.test.guard.SourceGuard

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Release 古典 v3 签名守卫（不做 v3.2 PQC）。 */
class VerifyReleaseApkSigningTest {

    private fun appBuildGradle(): File {
        val candidates = listOf(
            SourceGuard.repoFile("app/build.gradle.kts"),
            File("../app/build.gradle.kts"),
        )
        return candidates.firstOrNull { it.isFile } ?: error("找不到 app/build.gradle.kts")
    }

    @Test
    fun releaseSigning_enablesClassicalV3Only() {
        val app = appBuildGradle().readCode()
        assertTrue(app.contains("enableV3Signing = true"))
        assertTrue(!app.contains("v3.2") && !app.contains("ML-DSA") && !app.contains("postQuantum"))
    }
}
