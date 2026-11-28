package com.xmankevin.lightspot.util

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.readCode
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Android 17 targetSdk 37 平台兼容源码守卫。 */
class Android17PlatformCompatRegressionTest {

    private fun repoFile(vararg relatives: String): File {
        for (rel in relatives) {
            val f = File(rel)
            if (f.isFile) return f
        }
        error("找不到文件: ${relatives.joinToString()}")
    }

    @Test
    fun manifest_declaresNpuFeatureAndNetworkSecurityConfig() {
        val manifest = repoFile(
            "app/src/main/AndroidManifest.xml",
            "../app/src/main/AndroidManifest.xml",
        ).readCode()
        assertTrue(manifest.contains("android.hardware.feature.neural_processing_unit"))
        assertTrue(manifest.contains("android:networkSecurityConfig=\"@xml/network_security_config\""))
        assertTrue(manifest.contains("android:usesCleartextTraffic=\"false\""))
        assertTrue(
            "arm64 堆标记走 async：无 MTE 硬件时系统忽略，不把标签指令编进 so",
            manifest.contains("android:memtagMode=\"async\""),
        )
    }

    @Test
    fun networkSecurityConfig_existsAndDisallowsCleartext() {
        val xml = repoFile(
            "app/src/main/res/xml/network_security_config.xml",
            "../app/src/main/res/xml/network_security_config.xml",
        ).readCode()
        assertTrue(xml.contains("cleartextTrafficPermitted=\"false\""))
    }

    @Test
    fun embeddedVideoBackgroundPause_singlePolicyEntry() {
        val policy = repoFile(
            "app/src/main/java/com/xmankevin/lightspot/util/video/AppEmbeddedVideoBackgroundPause.kt",
            "../app/src/main/java/com/xmankevin/lightspot/util/video/AppEmbeddedVideoBackgroundPause.kt",
        ).readCode()
        val app = repoFile(
            "app/src/main/java/com/xmankevin/lightspot/LightSpotApp.kt",
            "../app/src/main/java/com/xmankevin/lightspot/LightSpotApp.kt",
        ).readCode()
        val main = repoFile(
            "app/src/main/java/com/xmankevin/lightspot/MainActivity.kt",
            "../app/src/main/java/com/xmankevin/lightspot/MainActivity.kt",
        ).readCode()
        val coordinator = repoFile(
            "app/src/main/java/com/xmankevin/lightspot/util/video/ActiveVideoPlayerCoordinator.kt",
            "../app/src/main/java/com/xmankevin/lightspot/util/video/ActiveVideoPlayerCoordinator.kt",
        ).readCode()
        assertTrue(policy.hasCode("fun install"))
        assertTrue(policy.hasCode("onUserLeaveHostActivity"))
        assertTrue(policy.hasCode("pauseEmbeddedVideoOnAppBackground"))
        assertTrue(app.hasCode("AppEmbeddedVideoBackgroundPause.install"))
        assertFalse(app.hasCode("ActiveVideoPlayerCoordinator.pauseEmbeddedVideoOnAppBackground"))
        assertTrue(main.hasCode("AppEmbeddedVideoBackgroundPause.onUserLeaveHostActivity"))
        assertFalse(main.hasCode("ActiveVideoPlayerCoordinator.pauseEmbeddedVideoOnAppBackground"))
        assertTrue(coordinator.hasCode("fun pauseEmbeddedVideoOnAppBackground"))
    }
}
