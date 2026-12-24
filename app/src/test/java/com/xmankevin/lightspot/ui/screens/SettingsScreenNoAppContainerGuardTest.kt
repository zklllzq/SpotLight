package com.xmankevin.lightspot.ui.screens

import com.xmankevin.lightspot.test.guard.readCode
import com.xmankevin.lightspot.test.guard.SourceGuard

import org.junit.Assert.assertFalse
import org.junit.Test
import java.io.File

/**
 * 「Screen 禁直读 AppContainer」守卫：设置子页 + 稍后读 / 主题分类 / 推理任务列表 /
 * 不感兴趣 / 关注对象 / 问题盒子 / 研究简报 / 阅读洞察 / 播客主列表。
 *
 * `@Composable fun *Screen` 函数体（及同文件其后私有函数）禁止直接读写
 * `AppContainer.*DataStore` / `*Repository` / `*Coordinator`；页面数据必须经本页 ViewModel。
 *
 * 豁免（进程门控/导航壳层，非页面数据订阅）：
 * `AppContainer.setUiPerformanceProtected` / `AppContainer.appResumedFlow` /
 * `AppContainer.llmTaskRouter.ensureEmbeddingLoaded`。
 *
 * 依据：`.cursor/rules/screen-no-appcontainer.mdc`。
 */
class SettingsScreenNoAppContainerGuardTest {

    private val settingsScreens = listOf(
        "ui/screens/RssSettingsScreen.kt" to "fun RssSettingsScreen(",
        "ui/screens/MoreSettingsScreen.kt" to "fun MoreSettingsScreen(",
        "debug:ui/screens/DebugSettingsScreen.kt" to "fun DebugSettingsScreen(",
        "ui/screens/CloudLlmSettingsScreen.kt" to "fun CloudLlmSettingsScreen(",
        "ui/screens/ConfigImportExportScreen.kt" to "fun ConfigImportExportScreen(",
        "ui/screens/DataCleanupScreen.kt" to "fun DataCleanupScreen(",
        "ui/screens/AiCapabilitySettingsScreen.kt" to "fun AiCapabilitySettingsScreen(",
        "ui/screens/MyAiProfileScreen.kt" to "fun MyAiProfileScreen(",
        "ui/screens/MyAiProfileReadingMoreScreen.kt" to "fun MyAiProfileReadingMoreScreen(",
        "ui/screens/SettingsScreen.kt" to "fun SettingsScreen(",
    )

    private val listScreens = listOf(
        "ui/screens/ReadLaterScreen.kt" to "fun ReadLaterScreen(",
        "ui/screens/TopicClassificationScreen.kt" to "fun TopicClassificationScreen(",
        "ui/screens/InferenceTaskListScreen.kt" to "fun InferenceTaskListScreen(",
        "ui/screens/NotInterestedScreen.kt" to "fun NotInterestedScreen(",
        "ui/screens/WatchlistScreen.kt" to "fun WatchlistScreen(",
        "ui/screens/QuestionBoxScreen.kt" to "fun QuestionBoxScreen(",
        "ui/screens/BriefBuilderScreen.kt" to "fun BriefBuilderScreen(",
        "ui/screens/PodcastScreen.kt" to "fun PodcastScreen(",
    )

    @Test
    fun listScreens_doNotDirectlyTouchAppContainerDataLayer() {
        val violations = mutableListOf<String>()
        for ((path, signature) in listScreens) {
            val src = if (path.startsWith("debug:")) {
                File(SourceGuard.debugJavaRoot(), path.removePrefix("debug:")).readCode()
            } else {
                locate("app/src/main/java/com/xmankevin/lightspot/$path").readCode()
            }
            val body = functionBody(src, signature)
            val hits = Regex("""AppContainer\.\w+""")
                .findAll(body)
                .map { it.value }
                .filter { it !in EXEMPTIONS }
                .toList()
            if (hits.isNotEmpty()) {
                violations += "$path: " + hits.distinct().joinToString(", ")
            }
        }
        assertFalse(
            "列表 Screen 不得直读 AppContainer 数据层（豁免：" + EXEMPTIONS.joinToString(", ") + "）：\n" +
                violations.joinToString("\n"),
            violations.isNotEmpty(),
        )
    }

    @Test
    fun settingsScreens_doNotDirectlyTouchAppContainerDataLayer() {
        val violations = mutableListOf<String>()
        for ((path, signature) in settingsScreens) {
            val src = if (path.startsWith("debug:")) {
                File(SourceGuard.debugJavaRoot(), path.removePrefix("debug:")).readCode()
            } else {
                locate("app/src/main/java/com/xmankevin/lightspot/$path").readCode()
            }
            val body = functionBody(src, signature)
            val hits = Regex("""AppContainer\.\w+""")
                .findAll(body)
                .map { it.value }
                .filter { it !in EXEMPTIONS }
                .toList()
            if (hits.isNotEmpty()) {
                violations += "$path: " + hits.distinct().joinToString(", ")
            }
        }
        assertFalse(
            "设置 Screen 不得直读 AppContainer 数据层（豁免：" + EXEMPTIONS.joinToString(", ") + "）：\n" +
                violations.joinToString("\n"),
            violations.isNotEmpty(),
        )
    }

    private fun functionBody(src: String, signature: String): String {
        val start = src.indexOf(signature)
        require(start >= 0) { "找不到 $signature" }
        return src.substring(start)
    }

    private fun locate(relative: String): File {
        if (relative.startsWith("debug:")) {
            return File(SourceGuard.debugJavaRoot(), relative.removePrefix("debug:"))
        }
        val candidates = listOf(
            File(relative),
            File("../$relative"),
            SourceGuard.repoFile("app/$relative"),
        )
        return candidates.firstOrNull { it.isFile } ?: error("找不到 $relative")
    }

    companion object {
        private val EXEMPTIONS = setOf(
            "AppContainer.setUiPerformanceProtected",
            "AppContainer.appResumedFlow",
            "AppContainer.llmTaskRouter",
        )
    }
}
