package com.xmankevin.lightspot.ui

import com.xmankevin.lightspot.test.guard.readCode
import com.xmankevin.lightspot.test.guard.SourceGuard

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 门禁：UI 层禁止直写 [com.xmankevin.lightspot.data.prefs.ImageCacheDataStore]，
 * 须经 [com.xmankevin.lightspot.data.image.ImageCacheRepository]。
 */
class ImageCacheUiWritePathTest {

    private val forbiddenPatterns = listOf(
        "imageCacheDataStore.set(",
        "imageCacheDataStore.setAll(",
        "imageCacheDataStore.appendBatch(",
    )

    @Test
    fun uiSources_doNotWriteImageCacheDataStoreDirectly() {
        val uiRoot = locateUiSourceRoot()
        val violations = mutableListOf<String>()
        uiRoot.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .forEach { file ->
                val relative = file.relativeTo(checkNotNull(uiRoot.parentFile) { "ui 目录没有父目录" }).path
                val text = file.readCode()
                forbiddenPatterns.forEach { pattern ->
                    if (text.contains(pattern)) {
                        violations.add("$relative → $pattern")
                    }
                }
            }
        assertTrue(
            "UI 层禁止直写 ImageCacheDataStore，请改用 imageCacheRepository：\n${violations.joinToString("\n")}",
            violations.isEmpty(),
        )
    }

    private fun locateUiSourceRoot(): File {
        val cwd = SourceGuard.repoFile("app")
        val relative = "src/main/java/com/xmankevin/lightspot/ui"
        val candidates = listOf(
            File(cwd, relative),
            File(cwd, "app/$relative"),
        )
        return candidates.firstOrNull { it.isDirectory }
            ?: error("找不到 ui 源码目录，已尝试：${candidates.joinToString { it.absolutePath }}")
    }
}
