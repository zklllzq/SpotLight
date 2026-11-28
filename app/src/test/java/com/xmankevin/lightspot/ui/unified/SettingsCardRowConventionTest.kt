package com.xmankevin.lightspot.ui.unified

import com.xmankevin.lightspot.test.guard.hasText
import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.readCode
import com.xmankevin.lightspot.test.guard.KotlinAst
import com.xmankevin.lightspot.test.guard.SourceGuard

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

import com.xmankevin.lightspot.ui.unified.glass.LocalPageContentBackdrop
import com.xmankevin.lightspot.ui.unified.glass.SolutionCMaterialBackdrop
import com.xmankevin.lightspot.ui.unified.glass.catalogLiquidToggleThumb
import com.xmankevin.lightspot.ui.unified.glass.rememberCatalogScaledBackdrop
import com.xmankevin.lightspot.ui.unified.glass.resolveLiquidGlassBackdrop
/**
 * 设置页卡内「左文案 + 右控件」必须走 [UnifiedCardRow]，禁止私有 SpaceBetween。
 */
class SettingsCardRowConventionTest {

    @Test
    fun buttonRows_forbidPrivateSpaceBetween() {
        buttonLockedSources().forEach { file ->
            val text = file.readCode()
            assertFalse(
                "${file.name} 禁止 Arrangement.SpaceBetween（按钮/当前值须走 UnifiedCardRow）",
                text.hasCode("Arrangement.SpaceBetween"),
            )
        }
    }

    @Test
    fun unifiedSwitch_implementationMustStayLiquidToggle() {
        val text = locateMain("ui/unified/UnifiedSwitch.kt").readCode()
        assertTrue(text.hasCode("fun UnifiedSwitch("))
        assertTrue(text.hasCode("LiquidToggleSwitch("))
        assertTrue(text.hasCode("catalogLiquidToggleThumb"))
        assertTrue(text.hasCode("catalogLiquidToggleThumb(thumbBackdrop"))
        assertTrue(text.hasCode("rememberCatalogScaledBackdrop"))
        assertTrue(text.hasCode("rememberCombinedBackdrop"))
        assertTrue(text.hasCode("SolutionCMaterialBackdrop"))
        assertTrue(text.hasCode("LocalCardPanelBackground"))
        assertFalse(text.hasCode("LocalPageContentBackdrop"))
        assertFalse(text.hasCode("resolveLiquidGlassBackdrop"))
        assertTrue(text.hasCode("UnifiedSwitchSlotWidth = 64.dp"))
        assertTrue(text.hasCode("UnifiedSwitchSlotHeight = 32.dp"))
    }

    @Test
    fun menuSettingRow_mustUseUnifiedCardRow() {
        val text = locateMain(
            "ui/unified/UnifiedMenuSettingRow.kt",
        ).readCode()
        assertTrue(text.hasCode("UnifiedCardRow("))
        assertFalse(text.hasCode("Arrangement.SpaceBetween"))
    }

    @Test
    fun llmSettingsEmbeddingBackend_usesMenuSettingRowNotCapsule() {
        val text = locateMain("ui/screens/LlmSettingsScreen.kt").readCode()
        val block = text.substringAfter("if (showBackendRows)")
            .substringBefore("modelSettingGroupPosition(\"prevec_foreground\")")
        assertTrue("向量化后端须走 UnifiedMenuSettingRow", block.hasCode("UnifiedMenuSettingRow("))
        assertTrue(block.hasCode("label = \"向量化后端\""))
        assertTrue(block.hasCode("selectedText = EmbeddingBackendMode.label"))
        assertFalse("向量化后端禁止再用胶囊触发菜单", block.hasCode("UnifiedCapsuleButton("))
        assertFalse(block.hasCode("Icons.Default.Memory"))
    }

    @Test
    fun configImportExport_cardHasTitleAndDescriptionAboveButtons() {
        val text = locateMain("ui/screens/ConfigImportExportScreen.kt").readCode()
        val cardBlock = text.substringAfter("UnifiedCard(onClick = {}, groupPosition = UnifiedCardGroupPosition.Single)")
            .substringBefore("if (showProgressDialog)")
        assertTrue("导入导出卡须有标题", cardBlock.hasText("配置导入导出"))
        assertTrue("导入导出卡须有副标题", cardBlock.hasText("导出当前个人设置为文件"))
        assertTrue("导入导出两钮须走标题下方 FlowRow", cardBlock.hasCode("FlowRow("))
        assertTrue(cardBlock.hasText("导出配置"))
        assertTrue(cardBlock.hasText("导入配置"))
        assertFalse(
            "禁止把导入导出两钮塞进 UnifiedCardRow 右侧",
            cardBlock.hasCode("UnifiedCardRow("),
        )
    }

    @Test
    fun moreSettingsAnomalyTip_buttonsStayBelowLikeMainSlotCard() {
        val text = locateDebug("ui/screens/DebugSettingsScreen.kt").readCode()
        val cardBlock = text.substringAfter("item(key = \"debug_anomaly_card\")")
            .substringBefore("\n            item(")
        assertTrue(cardBlock.hasText("AI 分流分组调试"))
        assertTrue(
            "四个调试钮须走文案下方 FlowRow",
            cardBlock.hasCode("FlowRow("),
        )
        assertFalse(
            "禁止把调试钮塞进 UnifiedCardRow 右侧",
            cardBlock.hasCode("UnifiedCardRow("),
        )
        assertTrue(cardBlock.hasCode("AutoMirrored.Filled.TrendingUp"))
        assertTrue(cardBlock.hasCode("SwapHoriz"))
        assertTrue(cardBlock.hasCode("AutoMirrored.Filled.FactCheck"))
        assertTrue(cardBlock.hasCode("Icons.Default.Delete"))
        assertTrue(cardBlock.hasText("结论反转"))
        assertTrue(cardBlock.hasText("辟谣"))
        assertTrue(cardBlock.hasText("debug.heap.SURGE"))
        assertTrue(cardBlock.hasText("debug.heap.REVERSAL"))
        assertTrue(cardBlock.hasText("debug.heap.DEBUNK"))
        assertFalse("可跳转禁止再用 BugReport", cardBlock.hasCode("BugReport"))
        assertFalse("增强中禁止再用 Sync", cardBlock.hasCode("Icons.Default.Sync"))
        assertTrue(cardBlock.hasText("注入和正式列表相同的异常组"))
        assertTrue(cardBlock.hasText("注入只在本次进程有效"))
        assertTrue(cardBlock.hasText("debug.heap."))
        assertFalse(cardBlock.hasText("分流卡"))
    }

    @Test
    fun debugInboxAnomaly_toastsImmediatelyNotViaHomeScreenChannel() {
        val vm = locateDebug("ui/screens/DebugInboxAnomalyScenario.kt").readCode()
        val fn = vm.let { KotlinAst.functionTail(it, "debugInjectInboxAnomalyScenarioImpl") }
        assertTrue(fn.hasCode("showDisplayToast(deps.process.appContext"))
        assertFalse(
            "调试注入不得再写首页 toast 通道，否则设置 TAB 要点回资讯才弹",
            fn.hasCode("it.copy(") && fn.hasCode("toastMessage"),
        )
        assertFalse(fn.hasText("请回首页资讯查看"))
        assertFalse(fn.hasCode("saveHomeDisplaySnapshot"))
        assertTrue(fn.hasCode("debugInjectedAlerts"))
    }

    @Test
    fun moreSettingsForceLandscape_usesUnifiedSwitch() {
        val text = locateMain("ui/screens/MoreSettingsScreen.kt").readCode()
        // v14810 优化7：横屏卡从调试区移入「界面显示」组，锚点跟结构走
        val cardBlock = text.substringAfter("item(key = \"force_candybar_landscape_card\")")
            .substringBefore("\n            if (")
        assertTrue(cardBlock.hasText("直板机横屏分栏"))
        assertTrue(cardBlock.hasCode("UnifiedSwitch("))
        assertTrue(cardBlock.hasCode("Arrangement.SpaceBetween"))
        assertFalse(cardBlock.hasCode("UnifiedCapsuleButton("))
        assertFalse(cardBlock.hasText("强制横屏"))
    }

    @Test
    fun moreSettingsSingleActionDebugCards_useCardRow() {
        val text = locateDebug("ui/screens/DebugSettingsScreen.kt").readCode()
        listOf(
            "debug_opencl_chunk_warmup_card" to "OpenCL 分块冷编译",
            "debug_save_recent_log_card" to "保存近期日志",
        ).forEach { (key, title) ->
            val cardBlock = text.substringAfter("item(key = \"$key\")").substringBefore("\n            item(")
            assertTrue("找不到调试卡 $key", cardBlock.contains(title))
            assertTrue(
                "「$title」单枚动作钮须走 UnifiedCardRow",
                cardBlock.hasCode("UnifiedCardRow("),
            )
            assertTrue(
                "「$title」胶囊须在 UnifiedCardRow 的 trailing 里",
                cardBlock.hasCode("trailing = {") &&
                    cardBlock.hasCode("UnifiedCapsuleButton("),
            )
        }
    }

    @Test
    fun moreSettingsDebugUpgradePreview_usesFakeUiWithoutEngine() {
        val screenText = locateDebug("ui/screens/DebugSettingsScreen.kt").readCode()
        // 假数据已按所有权拆到 DatabaseUpgradeDebugPreview.kt；「不得跑引擎」须同时锁两文件
        val fixturesText = locateDebug("ui/screens/DatabaseUpgradeDebugPreview.kt").readCode()
        val text = screenText + "\n" + fixturesText
        val cardBlock = screenText.substringAfter("item(key = \"debug_upgrade_ui_preview_card\")")
            .substringBefore("item(key = \"debug_anomaly_card\")")
        assertTrue(cardBlock.hasText("升级页预览"))
        assertTrue(cardBlock.hasText("只看升级页的样子，不写入数据库。"))
        assertTrue(cardBlock.hasText("点下面的按钮，看进行中或失败的样子。"))
        assertTrue(
            "升级页预览五钮须与分流异常 tip 一样走文案下方 FlowRow",
            cardBlock.hasCode("FlowRow("),
        )
        assertFalse(
            "禁止把预览五钮塞进 UnifiedCardRow 右侧",
            cardBlock.hasCode("UnifiedCardRow("),
        )
        assertFalse(
            "禁止再用菜单收起五态",
            cardBlock.hasCode("UnifiedMenu("),
        )
        assertTrue(cardBlock.hasText("进行中"))
        assertTrue(cardBlock.hasText("失败待重试"))
        assertTrue(cardBlock.hasText("似乎卡住"))
        assertTrue(cardBlock.hasText("无法继续"))
        assertTrue(cardBlock.hasText("空间不足"))
        assertFalse(
            "升级页预览只在调试源集里",
            SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/ui/screens/DatabaseUpgradeDebugPreview.kt").exists(),
        )
        assertTrue(screenText.hasCode("DatabaseUpgradeScreen("))
        assertTrue(cardBlock.hasCode("DatabaseUpgradeDebugPreview.inProgress"))
        assertTrue(cardBlock.hasCode("DatabaseUpgradeDebugPreview.failedRetry"))
        assertTrue(cardBlock.hasCode("DatabaseUpgradeDebugPreview.failedStall"))
        assertTrue(cardBlock.hasCode("DatabaseUpgradeDebugPreview.failedPermanent"))
        assertTrue(cardBlock.hasCode("DatabaseUpgradeDebugPreview.failedInsufficientSpace"))
        assertFalse(
            "预览不得跑迁移引擎",
            text.hasCode("migrationEngine.run(") ||
                text.hasCode("VersionAwareMigrationEngine") ||
                text.hasCode("runAfterConfigImport"),
        )
        val fixtures = fixturesText.substringAfter("internal object DatabaseUpgradeDebugPreview")
        assertTrue(fixtures.hasCode("failed = false"))
        assertTrue(fixtures.hasCode("failed = true"))
        assertTrue(fixtures.hasCode("canRetry = true"))
        assertTrue(fixtures.hasCode("canRetry = false"))
        assertTrue(fixtures.hasCode("ColdStartMigrationFailurePolicy.userMessage"))
        assertTrue(fixtures.hasCode("MigrationFailureKind.RECOVERABLE"))
        assertTrue(fixtures.hasCode("MigrationFailureKind.STALL"))
        assertTrue(fixtures.hasCode("MigrationFailureKind.PERMANENT"))
        assertTrue(fixtures.hasCode("MigrationFailureKind.INSUFFICIENT_SPACE"))
    }

    @Test
    fun ruleFile_locksCardRowConvention() {
        val rule = locateRule("settings-card-row.mdc").readCode()
        assertTrue(rule.contains("UnifiedCardRow"))
        assertTrue(rule.contains("禁止改 UnifiedSwitch"))
        assertTrue(rule.contains("SettingsCardRowConventionTest"))
        assertTrue(rule.contains("alwaysApply: true"))
    }

    private fun buttonLockedSources(): List<File> {
        val names = listOf(
            "ui/screens/SettingsScreen.kt",
            "ui/screens/RssSettingsScreen.kt",
            "ui/screens/CloudLlmSettingsScreen.kt",
            "ui/screens/DataCleanupScreen.kt",
            "ui/screens/PermissionCheckScreen.kt",
            "ui/screens/ConfigImportExportScreen.kt",
            "ui/screens/MyAiProfileScreen.kt",
            "ui/business/TrackCrossfadeDurationSettingCard.kt",
            "ui/business/PodcastBgmVolumeSettingCard.kt",
            "ui/unified/UnifiedMenuSettingRow.kt",
        )
        return names.map { locateMain(it) }
    }

    private fun locateDebug(relative: String): File =
        SourceGuard.repoFile("app/src/debug/java/com/xmankevin/lightspot/$relative")

    private fun locateMain(relative: String): File {
        val candidates = listOf(
            SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/$relative"),
            SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/$relative"),
            File("../app/src/main/java/com/xmankevin/lightspot/$relative"),
        )
        return candidates.firstOrNull { it.isFile } ?: error("找不到 $relative")
    }

    private fun locateRule(name: String): File {
        val candidates = listOf(
            File(".cursor/rules/$name"),
            File("../.cursor/rules/$name"),
        )
        return candidates.firstOrNull { it.isFile } ?: error("找不到规则 $name")
    }
}
