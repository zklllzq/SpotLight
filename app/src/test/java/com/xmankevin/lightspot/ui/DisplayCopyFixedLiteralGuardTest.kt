package com.xmankevin.lightspot.ui

import com.xmankevin.lightspot.test.guard.hasText
import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.SourceGuard
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 固定 UI 字面量按 DCS 写死：东亚省略号用 ⋯，抽检三层。锚点跟现网结构走。 */
class DisplayCopyFixedLiteralGuardTest {

    @Test
    fun eastAsianEllipsisLiterals_areMidline() {
        val home = SourceGuard.readFamily("ui/screens/HomeScreen.kt")
        assertTrue(home.hasCode("\"搜索中⋯\""))
        assertTrue(home.hasCode("\"AI 语义搜索中⋯\""))
        assertTrue(home.hasCode("\"搜索资讯⋯\""))
        assertFalse(
            "首页分流进度已搬走，不得再出现三点或错误省略号冒充分流中",
            home.hasCode("\"分流中...\"") || home.hasCode("\"分流中…\""),
        )
        val triage = SourceGuard.readFamily("data/llm/inboxtriage/InboxTriageRunner.kt")
        assertTrue(triage.hasCode("\"分流中 \$done/\$totalBatches\""))
        assertTrue(triage.hasText("分流中 \${bIdx + 1}/\$totalBatches"))
        assertFalse("分流进度不得用 ASCII ...", triage.hasText("分流中..."))
        assertFalse("分流进度不得用 U+2026 …", triage.hasText("分流中…"))
        assertTrue(SourceGuard.readFamily("ui/business/SummaryCard.kt").hasCode("\"生成中⋯\""))
        assertTrue(SourceGuard.readFamily("ui/screens/RssSettingsScreen.kt").hasCode("\"获取中⋯\""))
        assertTrue(SourceGuard.readFamily("ui/unified/UnifiedTextField.kt").hasCode("\"搜索⋯\""))
        assertTrue(
            SourceGuard.readSourceSetEntry("debug:ui/screens/DebugSettingsScreen.kt").hasCode("\"编译中⋯\""),
        )
        assertTrue(SourceGuard.readFamily("ui/business/panel/HiddenTagsPanelContent.kt").hasCode("\"加载中⋯\""))
        assertTrue(SourceGuard.readFamily("ui/screens/startup/DatabaseUpgradeScreen.kt").hasCode("MigrationRunningUserMessage"))
        val progress = SourceGuard.readFamily("core/migration/MigrationProgress.kt")
        assertTrue(progress.hasText("请稍等，正在为您升级数据⋯"))
        val policy = SourceGuard.readFamily("data/cleanup/FeedCacheCleanupPolicy.kt")
        assertTrue(policy.hasText("正在清理本机资讯和阅读记录⋯"))
        assertTrue(policy.hasText("将清空本机资讯和阅读记录（收藏、已读、分流、习惯），不可恢复。订阅源会保留。"))
    }
}
