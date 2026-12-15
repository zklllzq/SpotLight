package com.xmankevin.lightspot.util

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.readCode
import com.xmankevin.lightspot.test.guard.SourceGuard

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * v14719 计划外库钉点守卫。路径兼容 Gradle CWD=app/ 或 repo root（mem-103）。
 * 按批增量：先断言目标钉点（旧 catalog 为 RED），再改 toml GREEN。
 */
class V14719UnplannedDepPinGuardTest {

    private fun libsToml(): File = SourceGuard.repoFile("gradle/libs.versions.toml").also {
        require(it.isFile) { "找不到 gradle/libs.versions.toml" }
    }

    private fun appBuildGradle(): File = SourceGuard.repoFile("app/build.gradle.kts").also {
        require(it.isFile && it.readCode().hasCode("versionName")) { "找不到 app/build.gradle.kts" }
    }

    @Test
    fun hazeRemovedBackdropRemainFrozen() {
        val toml = libsToml().readCode()
        assertFalse("Haze 已产品移除，catalog 不得再钉 haze", toml.contains("""haze = """))
        val app = appBuildGradle().readCode()
        assertFalse("app 不得再依赖 libs.haze", app.contains("libs.haze"))
        assertTrue("Backdrop 须为 2.0.2", toml.contains("""backdrop = "2.0.2""""))
        assertFalse("不得退回 Backdrop 2.0.1", toml.contains("""backdrop = "2.0.1""""))
        assertFalse("不得退回 Backdrop 2.0.0", toml.contains("""backdrop = "2.0.0""""))
    }

    @Test
    fun batchA_datastoreLifecycleCoreKtxCoroutines() {
        val toml = libsToml().readCode()
        assertTrue(
            "批次 A：datastore-preferences 须为 1.3.0",
            toml.contains("""datastore-preferences = "1.3.0""""),
        )
        assertTrue(
            "批次 A：lifecycle-runtime-ktx 须为 2.11.1",
            toml.contains("""lifecycle-runtime-ktx = "2.11.1""""),
        )
        assertTrue(
            "批次 A：lifecycle-viewmodel-compose 须为 2.11.1",
            toml.contains("""lifecycle-viewmodel-compose = "2.11.1""""),
        )
        assertTrue(
            "批次 A：lifecycle-runtime-compose 须为 2.11.1",
            toml.contains("""lifecycle-runtime-compose = "2.11.1""""),
        )
        assertTrue("批次 A：core-ktx 须为 1.19.1", toml.contains("""core-ktx = "1.19.1""""))
        assertTrue(
            "批次 A：kotlinx-coroutines-android 须为 1.11.0",
            toml.contains("""kotlinx-coroutines-android = "1.11.0""""),
        )
        assertTrue(
            "批次 A：catalog 须有 kotlinx-coroutines-core 1.11.0",
            toml.contains("""kotlinx-coroutines-core = "1.11.0"""") ||
                toml.contains("""coroutines-core = "1.11.0""""),
        )
        assertTrue(
            "批次 A：catalog 须有 kotlinx-coroutines-test 1.11.0",
            toml.contains("""kotlinx-coroutines-test = "1.11.0"""") ||
                toml.contains("""coroutines-test = "1.11.0""""),
        )
        val app = appBuildGradle().readCode()
        assertTrue(
            "批次 A：须保持 activity-compose force 1.13.0",
            app.contains("""force("androidx.activity:activity-compose:1.13.0")"""),
        )
        assertFalse(
            "批次 A：app 不得再硬编码 kotlinx-coroutines-test:1.10.2",
            app.contains("kotlinx-coroutines-test:1.10.2"),
        )
    }

    @Test
    fun batchB_jsoupPinned() {
        val toml = libsToml().readCode()
        assertTrue("批次 B：jsoup 须为 1.24.1", toml.contains("""jsoup = "1.24.1""""))
    }

    @Test
    fun batchC_window151() {
        val toml = libsToml().readCode()
        assertTrue("批次 C：androidx.window 须为 1.5.1", toml.contains("""window = "1.5.1""""))
    }

    @Test
    fun batchD_media3Pinned() {
        val toml = libsToml().readCode()
        assertTrue("批次 D：media3 须为 1.11.1", toml.contains("""media3 = "1.11.1""""))
    }

    @Test
    fun batchE_retrofit3OkhttpPins() {
        val toml = libsToml().readCode()
        assertTrue("批次 E：retrofit 须为 3.0.0", toml.contains("""retrofit = "3.0.0""""))
        assertTrue(
            "批次 E：converter-kotlinx-serialization 须为 3.0.0",
            toml.contains("""converter-kotlinx-serialization = "3.0.0""""),
        )
        assertTrue("批次 E：catalog 须有 okhttp 本体 5.5.1", toml.contains("""okhttp = "5.5.1""""))
        assertTrue(
            "批次 E：logging-interceptor 须为 5.5.1",
            toml.contains("""okhttp-logging-interceptor = "5.5.1""""),
        )
        val app = appBuildGradle().readCode()
        assertTrue(
            "批次 E：须 force okhttp 5.5.1",
            app.contains("""force("com.squareup.okhttp3:okhttp:5.5.1")"""),
        )
        assertTrue(
            "批次 E：须 force okhttp-android 5.5.1",
            app.contains("""force("com.squareup.okhttp3:okhttp-android:5.5.1")"""),
        )
        assertTrue(
            "批次 E：须 force okhttp-jvm 5.5.1",
            app.contains("""force("com.squareup.okhttp3:okhttp-jvm:5.5.1")"""),
        )
    }

    @Test
    fun batchE_okhttpResolvedClasspathMatchesPin() {
        val dump = SourceGuard.repoFile("app/build/reports/v14719-okhttp-releaseRuntimeClasspath.txt")
            .also { require(it.isFile) { "找不到 app/build/reports/v14719-okhttp-releaseRuntimeClasspath.txt" } }
            .readCode()
        val okhttpLines = dump.lines().filter { it.startsWith("com.squareup.okhttp3:") }
        assertTrue("批次 E：解析后 classpath 须含 okhttp 坐标", okhttpLines.isNotEmpty())
        okhttpLines.forEach { line ->
            assertTrue("批次 E：解析后 $line 须为 5.5.1", line.endsWith(":5.5.1"))
            assertFalse("批次 E：不得解析到 okhttp 4.x（$line）", Regex(""":4\.\d""").containsMatchIn(line))
        }
        val names = okhttpLines.map { it.substringAfter("com.squareup.okhttp3:").substringBefore(":") }.toSet()
        assertTrue(
            "批次 E：解析后须有 okhttp 或 okhttp-android/okhttp-jvm",
            names.contains("okhttp") || names.contains("okhttp-android") || names.contains("okhttp-jvm"),
        )
        assertTrue(
            "批次 E：解析后 logging-interceptor 须为 5.5.1",
            dump.contains("com.squareup.okhttp3:logging-interceptor:5.5.1"),
        )
        assertTrue(
            "批次 E：解析后 retrofit 须为 3.0.0",
            dump.contains("com.squareup.retrofit2:retrofit:3.0.0"),
        )
    }

    @Test
    fun batchF_testStackPins() {
        val toml = libsToml().readCode()
        assertTrue("批次 F：androidx.test.ext:junit 须为 1.3.0", toml.contains("""junit = "1.3.0""""))
        assertTrue("批次 F：espresso-core 须为 3.7.0", toml.contains("""espresso-core = "3.7.0""""))
        assertTrue(
            "批次 F：catalog 须钉 androidx.test:core 1.7.0",
            toml.contains("""androidx-test-core = "1.7.0"""") || toml.contains("""test-core = "1.7.0""""),
        )
        assertTrue(
            "批次 F：catalog 须钉 androidx.test:rules 1.7.0",
            toml.contains("""androidx-test-rules = "1.7.0"""") || toml.contains("""test-rules = "1.7.0""""),
        )
        val app = appBuildGradle().readCode()
        assertFalse("批次 F：不得硬编码 androidx.test:core:1.6.1", app.contains("androidx.test:core:1.6.1"))
        assertFalse("批次 F：不得硬编码 androidx.test:rules:1.6.1", app.contains("androidx.test:rules:1.6.1"))
    }

    /** macrobenchmark 模块与 baselineprofile 插件已移除；只剩 profileinstaller 安装手写 baseline-prof.txt。 */
    @Test
    fun batchG_profileinstallerPinnedWithoutMacrobenchmark() {
        val toml = libsToml().readCode()
        assertTrue(
            "批次 G：profileinstaller 须为 1.4.1",
            toml.contains("""profileinstaller = "1.4.1""""),
        )
        assertFalse("macrobenchmark 已移除，catalog 不得再声明 benchmark-macro-junit4", toml.contains("benchmark-macro-junit4"))
        val root = SourceGuard.repoFile("build.gradle.kts").readCode()
        assertFalse("macrobenchmark 已移除，不得再声明 baselineprofile 插件", root.contains("androidx.baselineprofile"))
        val disabledArtProfileTask = appBuildGradle().readLines()
            .filter { it.contains("ArtProfile") && Regex("""enabled\s*=\s*false""").containsMatchIn(it) }
        assertTrue(
            "禁用任一 ArtProfile 任务会让 release APK 不带 assets/dexopt/baseline.prof：$disabledArtProfileTask",
            disabledArtProfileTask.isEmpty(),
        )
    }

    /** 版本钉点已迁至 [ToolchainPinGuardTest]；本类只锁 v14719 依赖批次。 */
}
