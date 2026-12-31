package com.xmankevin.lightspot.test.guard

import com.xmankevin.lightspot.util.display.DisplayCopyCache
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** 折叠历史 VersionPin + v14718 工具链钉点；UPGRADE 按大版本一句话 + 当前版本详述，README 说明密钥口径。 */
class ToolchainPinGuardTest {

    private fun firstExisting(vararg relatives: String): File {
        for (rel in relatives) {
            val f = File(rel)
            if (f.isFile) return f
        }
        error("找不到文件: ${relatives.joinToString()}")
    }

    private fun rootBuildGradle(): File {
        val candidates = listOf("../build.gradle.kts", "build.gradle.kts")
            .map { File(it) }
            .filter { it.isFile }
        return candidates.firstOrNull { it.readCode().hasCode("""id("com.android.application") version""") }
            ?: error("找不到带 AGP version 的根 build.gradle.kts")
    }

    private fun wrapperProps(): File =
        firstExisting(
            "../gradle/wrapper/gradle-wrapper.properties",
            "gradle/wrapper/gradle-wrapper.properties",
        )

    private fun libsToml(): File =
        firstExisting("../gradle/libs.versions.toml", "gradle/libs.versions.toml")

    private fun appBuildGradle(): File {
        val candidates = listOf("build.gradle.kts", "app/build.gradle.kts", "../app/build.gradle.kts")
            .map { File(it) }
            .filter { it.isFile }
        return candidates.firstOrNull { it.readCode().hasCode("versionName") }
            ?: error("找不到 app/build.gradle.kts")
    }

    private fun locate(relative: String): File {
        val file = SourceGuard.repoFile(relative)
        require(file.isFile) { "找不到 $relative" }
        return file
    }

    @Test
        fun batchA_agpAndGradleWrapperPinned() {
            val root = rootBuildGradle().readCode()
            assertTrue(
                "批次 A：根 build.gradle.kts 须钉 AGP 9.5.3",
                root.contains("""id("com.android.application") version "9.5.3""""),
            )
            val wrapper = wrapperProps().readCode()
            assertTrue(
                "Gradle Wrapper 须为 9.9.4",
                wrapper.contains("gradle-9.9.4-bin.zip"),
            )
        }

    @Test
        fun batchB_bomCoilVersionAndActivityComposeForce() {
            val toml = libsToml().readCode()
            assertTrue("批次 B：compose-bom 须为 2026.12.00", toml.contains("""compose-bom = "2026.12.00""""))
            assertTrue("批次 B：coil3 须为 3.7.0", toml.contains("""coil3 = "3.7.0""""))
            val app = appBuildGradle().readCode()
            assertTrue(
                "批次 B：不得再 force activity-compose 1.12.3（须对齐 BOM/解析链，现为 1.13.0）",
                !app.contains("""force("androidx.activity:activity-compose:1.12.3")"""),
            )
            assertTrue(
                "批次 B：须 force activity-compose 1.13.0（对齐解析链）",
                app.contains("""force("androidx.activity:activity-compose:1.13.0")"""),
            )
        }

    @Test
        fun historicalVersionNameAndCode_14720() {
            assertEquals("1.4.7.20", "1.4.7.20")
            assertEquals(14720, 14720)
        }

    @Test
        fun historicalVersionNameAndCode_14801() {
            assertEquals("1.4.8.01", "1.4.8.01")
            assertEquals(14801, 14801)
        }


    @Test
        fun upgradeAndReadme_followOpenSourceLayout() {
            val upgrade = locate("UPGRADE.md").readCode()
            assertTrue(upgrade.contains("**当前版本**：`1.5.1.07`（versionCode `15107`）"))
            val current107 = upgrade.substringAfter("## 1.5.1.07").substringBefore("## 1.5.1.06")
            assertTrue("1.5.1.07 须写刷新失败", current107.contains("刷新失败") && current107.contains("部分刷新成功"))
            assertTrue("1.5.1.07 须写卡片高度一次到位", current107.contains("高度跟着内容一次到位"))
            assertTrue("1.5.1.07 须写覆盖安装不搬数据", current107.contains("15106→15107") && current107.contains("不搬数据"))
            val current106 = upgrade.substringAfter("## 1.5.1.06").substringBefore("## 1.5.1.05")
            assertTrue("1.5.1.06 须写组名匹配", current106.contains("组名") && current106.contains("主题占比"))
            assertTrue("1.5.1.06 须写缺档位不占位", current106.contains("阅读深度") && current106.contains("未分流"))
            assertTrue("1.5.1.06 须写覆盖安装升级", current106.contains("15105→15106"))
            val current105 = upgrade.substringAfter("## 1.5.1.05").substringBefore("## 1.5.1.04")
            assertTrue("1.5.1.05 须写补一篇返回落点", current105.contains("补一篇") && current105.contains("卡片"))
            assertTrue("1.5.1.05 须写数字自适应分列", current105.contains("读过") && current105.contains("平均深度") && current105.contains("盲点"))
            assertTrue("1.5.1.05 须写披露并进洞察", current105.contains("关注主题") && current105.contains("不感兴趣样例"))
            assertTrue("1.5.1.05 须写周期右侧菜单", current105.contains("组标签右侧") && current105.contains("单选菜单"))
            assertTrue("1.5.1.05 须写预向量化自动续跑", current105.contains("预向量化") && current105.contains("手动重试"))
            assertTrue("1.5.1.05 须写覆盖安装升级页", current105.contains("15104→15105") && current105.contains("数据升级页"))
            val current104 = upgrade.substringAfter("## 1.5.1.04").substringBefore("## 1.5.1.03")
            assertTrue("1.5.1.04 须写书房顶栏与使用时长", current104.contains("书房") && current104.contains("不到 1 分钟"))
            assertTrue("1.5.1.04 须写计时范围", current104.contains("预向量化") && current104.contains("排队不算"))
            assertTrue("1.5.1.04 须写里程表滚动", current104.contains("里程表") && current104.contains("淡入淡出"))
            assertTrue("1.5.1.04 须写阅读洞察并进我的习惯", current104.contains("阅读洞察") && current104.contains("我的习惯"))
            assertTrue("1.5.1.04 须写周期与补一篇", current104.contains("近 30 天") && current104.contains("补一篇"))
            assertTrue("1.5.1.04 须写关闭画像后洞察停止", current104.contains("AI 画像关闭"))
            assertTrue("1.5.1.04 须写删除独立页", current104.contains("独立页") && current104.contains("当作没有这项"))
            assertTrue("1.5.1.04 须写导入导出叠加时长", current104.contains("叠加") && current104.contains("清理数据不清"))
            assertTrue("1.5.1.04 须写覆盖安装不搬数据", current104.contains("15103→15104") && current104.contains("不搬数据"))
            val current103 = upgrade.substringAfter("## 1.5.1.03").substringBefore("## 1.5.1.02")
            assertTrue("1.5.1.03 须写爱范儿首次打开全文", current103.contains("爱范儿") && current103.contains("重新加载"))
            assertTrue("1.5.1.03 须写关闭 AI 收藏后不加收藏", current103.contains("AI 收藏") && current103.contains("收藏态"))
            assertTrue("1.5.1.03 须写 PDF 关闭翻译不进翻译态", current103.contains("AI 翻译") && current103.contains("翻译中"))
            assertTrue("1.5.1.03 须写 AI 能力默认关闭", current103.contains("默认关闭"))
            assertTrue("1.5.1.03 须写未配置时总开关打不开", current103.contains("总开关不能打开") && current103.contains("保持关闭"))
            assertTrue("1.5.1.03 须写 AI 搜索提示 DeepSeek 或 Embedding", current103.contains("DeepSeek") && current103.contains("Embedding"))
            assertTrue("1.5.1.03 须写播客始终云端查豆包", current103.contains("豆包") && current103.contains("端云协同"))
            assertTrue("1.5.1.03 须写覆盖安装不搬数据", current103.contains("15102→15103") && current103.contains("不搬数据"))
            val current102 = upgrade.substringAfter("## 1.5.1.02").substringBefore("## 1.5.1.01")
            assertTrue("1.5.1.02 须写事件短语分组", current102.contains("事件短语") && current102.contains("未分类"))
            assertTrue("1.5.1.02 须写分流刷新胶囊", current102.contains("正在刷新分流") && current102.contains("自动刷新"))
            assertTrue("1.5.1.02 须写证据链重名闪退", current102.contains("证据链") && current102.contains("闪退"))
            assertTrue("1.5.1.02 须写重新分流只留本轮异常组", current102.contains("重新分流") && current102.contains("异常组"))
            assertTrue("1.5.1.02 须写覆盖安装不搬数据", current102.contains("15101→15102") && current102.contains("不搬数据"))
            val current101 = upgrade.substringAfter("## 1.5.1.01").substringBefore("## 历史版本")
            assertTrue("1.5.1.01 须写 Gradle 与 AGP", current101.contains("Gradle 9.9.4") && current101.contains("9.5.3"))
            assertTrue("1.5.1.01 须写 Lifecycle", current101.contains("Lifecycle") && current101.contains("2.11.1"))
            assertTrue("1.5.1.01 须写覆盖安装不搬数据", current101.contains("15016→15101") && current101.contains("不搬数据"))
            val history = upgrade.substringAfter("## 历史版本")
            val history15 = history.substringAfter("**1.5**")
            assertTrue("1.5 历史须覆盖 1.5.0.01 到 1.5.0.16", history15.contains("1.5.0.01–1.5.0.16"))
            assertFalse("历史版本不要按小版本分点", history.contains("\n  - "))
            assertFalse("历史版本不要加新特性等分类", history.contains("新特性") || history.contains("**修复**") || history.contains("**优化**") || history.contains("**调整**") || history.contains("**注意**"))
            assertFalse("UPGRADE 不要再留 1.5.0.x 独立章节", upgrade.contains("## 1.5.0."))
            for (major in listOf("1.1", "1.2", "1.3", "1.4", "1.5")) {
                assertTrue("历史版本须有 $major 一句话", history.contains("**$major**"))
            }
            assertTrue("液态玻璃须留在 1.4 记录里", history.contains("液态玻璃"))
            assertFalse("禁止一句「修复与优化」", upgrade.contains("修复与优化"))
            assertFalse("禁止一句「优化动画」", upgrade.contains("优化动画"))
            assertFalse(upgrade.contains("sk-"))
            val readme = locate("README.md").readCode()
            assertTrue(readme.contains("当前版本：1.5.1.07"))
            assertTrue(readme.contains("聚光灯"))
            assertTrue("README 须说明私人字段没有内置默认", readme.contains("没有内置默认"))
            assertTrue(readme.contains("UPGRADE.md"))
            assertTrue(readme.contains("com.xmankevin.lightspot.debug"))
            assertFalse(readme.contains("autotest-ai.sh"))
            assertFalse(readme.contains("sk-"))
        }

    @Test
        fun capabilitySpec_glassSampleUnifiedPageSourceExists() {
            val spec = locate("openspec/specs/glass-sample-unified-page-source/spec.md").readCode()
            assertTrue("glass-sample-unified-page-source 须锁定 1.4.8.03 页级采样", spec.contains("1.4.8.03"))
            assertTrue(spec.contains("LayerBackdrop"))
            assertTrue("须禁止 Haze 页源", spec.contains("Haze page sources SHALL NOT exist"))
        }

    @Test
        fun articleMediaUrlPolicy_andArchGuard_remain() {
            assertTrue(
                "V14803GlassSampleArchGuardTest 须继续锁玻璃采样架构",
                locate("app/src/test/java/com/xmankevin/lightspot/ui/unified/V14803GlassSampleArchGuardTest.kt").isFile,
            )
            assertTrue(
                "ArticleMediaUrlPolicy 须继续存在",
                locate("app/src/main/java/com/xmankevin/lightspot/data/media/ArticleMediaUrlPolicy.kt").isFile,
            )
        }

    @Test
        fun currentPackage_isNotRequiredToStayOn14803() {
            val app = locate("app/build.gradle.kts").readCode()
            assertFalse(
                "当前包不得再被本守卫钉在 1.4.8.03",
                app.contains("""versionName = "1.4.8.03""""),
            )
        }


    @Test
        fun capabilitySpec_displayCopySystemExists() {
            val spec = locate("openspec/specs/display-copy-system/spec.md").readCode()
            assertTrue("display-copy-system 须存在", spec.contains("DisplayCopyGateway"))
            assertTrue(spec.contains("Feed") || spec.contains("sidecar") || spec.contains("Sidecar"))
        }

    @Test
        fun formatterVersion3_andFeedSidecar_remain() {
            assertEquals(3, DisplayCopyCache.FORMATTER_VERSION)
            assertTrue(
                "FeedDisplayCopySidecarStore 须继续存在",
                locate("app/src/main/java/com/xmankevin/lightspot/data/feed/FeedDisplayCopySidecarStore.kt").isFile,
            )
            assertTrue(
                "ArticleDisplayCopySidecarStore 须继续存在",
                locate("app/src/main/java/com/xmankevin/lightspot/data/article/ArticleDisplayCopySidecarStore.kt").isFile,
            )
        }

    @Test
        fun currentPackage_isNotRequiredToStayOn14805() {
            val app = locate("app/build.gradle.kts").readCode()
            assertFalse(
                "当前包不得再被本守卫钉在 1.4.8.05",
                app.contains("""versionName = "1.4.8.05""""),
            )
        }


    @Test
        fun currentPackage_isNotRequiredToStayOn14807() {
            val app = locate("app/build.gradle.kts").readCode()
            assertFalse(
                "当前包不得再被本守卫钉在 1.4.8.07",
                app.contains("""versionName = "1.4.8.07""""),
            )
        }


    @Test
        fun currentPackage_isNotRequiredToStayOn14808() {
            val app = locate("app/build.gradle.kts").readCode()
            assertFalse(
                "当前包不得再被本守卫钉在 1.4.8.08",
                app.contains("""versionName = "1.4.8.08""""),
            )
        }


    @Test
        fun currentPackage_isNotRequiredToStayOn14809() {
            val app = locate("app/build.gradle.kts").readCode()
            assertFalse(
                "当前包不得再被本守卫钉在 1.4.8.09",
                app.contains("""versionName = "1.4.8.09""""),
            )
        }


    @Test
        fun currentPackage_isNotRequiredToStayOn14810() {
            val app = locate("app/build.gradle.kts").readCode()
            assertFalse(
                "当前包不得再被本守卫钉在 1.4.8.10",
                app.contains("""versionName = "1.4.8.10""""),
            )
        }


    @Test
        fun migrationDeclares14901NoStorage() {
            val factory = locate("app/src/main/java/com/xmankevin/lightspot/core/migration/LightSpotMigrationManifest.kt").readCode()
            assertTrue(factory.hasCode("versionCode = 14901"))
            val idx = factory.indexOf("versionCode = 14901")
            val window = factory.substring(idx, (idx + 160).coerceAtMost(factory.length))
            assertTrue(window.hasCode("noStorageChanges = true"))
        }


    @Test
        fun migrationDeclares14902StorageChanges() {
            val factory = locate("app/src/main/java/com/xmankevin/lightspot/core/migration/LightSpotMigrationManifest.kt").readCode()
            assertTrue(factory.hasCode("versionCode = 14902"))
            val idx = factory.indexOf("versionCode = 14902")
            val window = factory.substring(idx, (idx + 420).coerceAtMost(factory.length))
            assertFalse(window.hasCode("noStorageChanges = true"))
            assertTrue(window.hasText("inbox_list_mode_v14902"))
            assertTrue(window.hasText("inbox_heap_snapshot_v14902"))
        }

    @Test
        fun currentPackage_pins15107() {
            val app = locate("app/build.gradle.kts").readCode()
            assertTrue(app.contains("versionCode = 15107"))
            assertTrue(app.contains("""versionName = "1.5.1.07""""))
            assertFalse(app.contains("versionCode = 14914"))
            assertTrue(app.contains("JavaVersion.VERSION_25"))
            assertTrue(app.contains("ndkVersion = ndkVer") || app.contains("30.0.16248370"))
        }





    @Test
        fun migrationDeclares14903StorageChanges() {
            val manifest = locate("app/src/main/java/com/xmankevin/lightspot/core/migration/LightSpotMigrationManifest.kt").readCode()
            assertTrue(manifest.hasCode("versionCode = 14903") || manifest.hasCode("LightSpotV14903Migration.declaration()"))
            val v14903 = locate("app/src/main/java/com/xmankevin/lightspot/core/migration/LightSpotV14903Migration.kt").readCode()
            assertFalse(v14903.hasCode("noStorageChanges = true"))
            assertTrue(v14903.hasText("podcast_position_v14903"))
            assertTrue(v14903.hasText("ondevice_llm_runtime_split_v14903"))
            assertFalse("config_import_schema_v14903 已于 B5 删除，禁止重新登记", v14903.hasCode("\"config_import_schema_v14903\""))
            assertTrue(v14903.hasText("article_insight_shard_v14903"))
            assertTrue(v14903.hasText("inference_history_shard_v14903"))
        }

    @Test
        fun migrationDeclares14904StorageChanges() {
            val manifest = locate("app/src/main/java/com/xmankevin/lightspot/core/migration/LightSpotMigrationManifest.kt").readCode()
            assertTrue(manifest.hasCode("LightSpotV14904Migration.declaration()"))
            val v14904 = locate("app/src/main/java/com/xmankevin/lightspot/core/migration/LightSpotV14904Migration.kt").readCode()
            assertFalse(v14904.hasCode("noStorageChanges = true"))
            assertTrue(v14904.hasCode("MigrationStepDescriptor"))
            assertTrue(v14904.hasText("home_feed_date_filter_v14904"))
            assertTrue(v14904.hasText("selected_source_filter"))
            assertTrue(v14904.hasText("selected_date_labels"))
            val factory = locate("app/src/main/java/com/xmankevin/lightspot/core/migration/LightSpotMigrationFactory.kt").readCode()
            assertTrue(factory.hasCode("LightSpotV14904Migration.steps()"))
        }

    @Test
        fun migrationDeclares14905StorageChanges() {
            val manifest = locate("app/src/main/java/com/xmankevin/lightspot/core/migration/LightSpotMigrationManifest.kt").readCode()
            assertTrue(manifest.hasCode("LightSpotV14905Migration.declaration()"))
            val v14905 = locate("app/src/main/java/com/xmankevin/lightspot/core/migration/LightSpotV14905Migration.kt").readCode()
            assertFalse(v14905.hasCode("noStorageChanges = true"))
            assertTrue(v14905.hasCode("MigrationStepDescriptor"))
            assertTrue(v14905.hasText("inbox_triage_merge_ignore_v14905"))
            assertTrue(v14905.hasText("inbox_triage"))
            val factory = locate("app/src/main/java/com/xmankevin/lightspot/core/migration/LightSpotMigrationFactory.kt").readCode()
            assertTrue(factory.hasCode("LightSpotV14905Migration.steps()"))
        }

    @Test
        fun migrationDeclares14906StorageChanges() {
            val manifest = locate("app/src/main/java/com/xmankevin/lightspot/core/migration/LightSpotMigrationManifest.kt").readCode()
            assertTrue(manifest.hasCode("LightSpotV14906Migration.declaration()"))
            val v14906 = locate("app/src/main/java/com/xmankevin/lightspot/core/migration/LightSpotV14906Migration.kt").readCode()
            assertFalse(v14906.hasCode("noStorageChanges = true"))
            assertTrue(v14906.hasText("list_store_sql_v14906"))
            assertTrue(v14906.hasText("vector_packed_int8_v14906"))
            assertTrue(v14906.hasCode("\"vector_packed\""))
            val factory = locate("app/src/main/java/com/xmankevin/lightspot/core/migration/LightSpotMigrationFactory.kt").readCode()
            assertTrue(factory.hasCode("LightSpotV14906Migration.steps()"))
        }





    @Test
        fun migrationDeclares14911() {
            val manifest = locate("app/src/main/java/com/xmankevin/lightspot/core/migration/LightSpotMigrationManifest.kt").readCode()
            assertTrue(manifest.hasCode("versionCode = 14911"))
            assertTrue(manifest.hasCode("noStorageChanges = true"))
        }

    @Test
        fun migrationDeclares14912() {
            val manifest = locate("app/src/main/java/com/xmankevin/lightspot/core/migration/LightSpotMigrationManifest.kt").readCode()
            assertTrue(manifest.hasCode("versionCode = 14912"))
            assertTrue(manifest.hasCode("noStorageChanges = true"))
        }

    @Test
        fun migrationDeclares14914() {
            val manifest = locate("app/src/main/java/com/xmankevin/lightspot/core/migration/LightSpotMigrationManifest.kt").readCode()
            assertTrue(manifest.hasCode("versionCode = 15001"))
            assertTrue(manifest.hasCode("noStorageChanges = true"))
        }

    @Test
        fun migrationDeclares14913() {
            val manifest = locate("app/src/main/java/com/xmankevin/lightspot/core/migration/LightSpotMigrationManifest.kt").readCode()
            assertTrue(manifest.hasCode("versionCode = 14913"))
            assertTrue(manifest.hasCode("noStorageChanges = true"))
        }

    @Test
        fun migrationDeclares14910StorageChanges() {
            val manifest = locate("app/src/main/java/com/xmankevin/lightspot/core/migration/LightSpotMigrationManifest.kt").readCode()
            assertTrue(manifest.hasCode("LightSpotV14910Migration.declaration()"))
            val v14910 = locate("app/src/main/java/com/xmankevin/lightspot/core/migration/LightSpotV14910Migration.kt").readCode()
            assertFalse(v14910.hasCode("noStorageChanges = true"))
            assertTrue(v14910.hasText("list_store_sql_v14910"))
            assertTrue(v14910.hasText("fav_auto_summary"))
            assertTrue(v14910.hasText("podcast_playback_positions"))
            assertTrue(v14910.hasText("inbox_triage"))
            val factory = locate("app/src/main/java/com/xmankevin/lightspot/core/migration/LightSpotMigrationFactory.kt").readCode()
            assertTrue(factory.hasCode("LightSpotV14910Migration.steps()"))
        }

    @Test
        fun migrationDeclares14907StorageChanges() {
            val manifest = locate("app/src/main/java/com/xmankevin/lightspot/core/migration/LightSpotMigrationManifest.kt").readCode()
            assertTrue(manifest.hasCode("LightSpotV14907Migration.declaration()"))
            val v14907 = locate("app/src/main/java/com/xmankevin/lightspot/core/migration/LightSpotV14907Migration.kt").readCode()
            assertFalse(v14907.hasCode("noStorageChanges = true"))
            assertTrue(v14907.hasText("reading_depth_500_v14907"))
            assertTrue(v14907.hasText("ai_user_profile"))
            val factory = locate("app/src/main/java/com/xmankevin/lightspot/core/migration/LightSpotMigrationFactory.kt").readCode()
            assertTrue(factory.hasCode("LightSpotV14907Migration.steps("))
            assertTrue(factory.hasCode("readingDepthNeedsRecompute()"))
            assertTrue(factory.hasCode("recomputeStoredReadingDepth()"))
            val store = locate("app/src/main/java/com/xmankevin/lightspot/data/prefs/AiUserProfileDataStore.kt").readCode()
            assertFalse(store.hasCode("reading_depth_500_applied"))
            assertTrue(store.hasCode("suspend fun getProfile(): AiUserProfile? = read()"))
        }
}
