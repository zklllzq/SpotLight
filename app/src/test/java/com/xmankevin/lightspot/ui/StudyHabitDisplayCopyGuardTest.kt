package com.xmankevin.lightspot.ui

import com.xmankevin.lightspot.test.guard.KotlinAst
import com.xmankevin.lightspot.test.guard.SourceGuard
import com.xmankevin.lightspot.util.display.DisplayCopyFormatter
import com.xmankevin.lightspot.util.display.DisplayTextKind
import org.jetbrains.kotlin.psi.KtCallExpression
import org.jetbrains.kotlin.psi.KtStringTemplateExpression
import org.junit.Assert.assertTrue
import org.junit.Test

/** 本版新增界面的写死文案必须已经是统一文本排版后的样子；展示仍走 DisplayText / 统一组件。 */
class StudyHabitDisplayCopyGuardTest {

    @Test
    fun newHabitUi_hardcodedCopyAlreadyFollowsDisplayRules() {
        val offenders = mutableListOf<String>()
        NewHabitUiFiles.forEach { rel ->
            val file = SourceGuard.locate(rel)
            val tree = KotlinAst.parse(file)
            if (rel != "ui/unified/UnifiedTopBar.kt") {
                val rawText = KotlinAst.collect<KtCallExpression>(tree).any { call ->
                    call.calleeExpression?.text == "Text"
                }
                if (rawText) {
                    offenders += "$rel 出现未走 DisplayText 的 Text"
                }
            }
            KotlinAst.collect<KtStringTemplateExpression>(tree)
                .filter { !it.hasInterpolation() }
                .map { it.entries.joinToString("") { entry -> entry.text } }
                .filter { text -> text.any { ch -> ch in '\u4e00'..'\u9fff' } }
                .forEach { text ->
                    val kinds = if (text.endsWith("。") || text.endsWith(".")) {
                        listOf(DisplayTextKind.Body, DisplayTextKind.Description)
                    } else {
                        listOf(
                            DisplayTextKind.Body,
                            DisplayTextKind.Title,
                            DisplayTextKind.Description,
                            DisplayTextKind.Tag,
                            DisplayTextKind.Button,
                            DisplayTextKind.Subtitle,
                        )
                    }
                    kinds.forEach { kind ->
                        val formatted = DisplayCopyFormatter.formatForDisplayUncached(text, kind)
                        if (formatted != text) {
                            offenders += "$rel [$kind] 「$text」→「$formatted」"
                        }
                    }
                }
        }
        assertTrue("新增界面写死文案未按统一文本排版：\n${offenders.joinToString("\n")}", offenders.isEmpty())
    }

    private companion object {
        val NewHabitUiFiles = listOf(
            "ui/screens/MyAiProfileScreen.kt",
            "ui/screens/MyAiProfileHeroCard.kt",
            "ui/screens/MyAiProfileInsightItems.kt",
            "ui/screens/MyAiProfileReadingMoreScreen.kt",
            "ui/screens/SettingsScreen.kt",
            "ui/unified/UnifiedAuroraHabitCard.kt",
            "ui/unified/UnifiedHabitSummaryCard.kt",
            "ui/unified/UnifiedInsightSignalCard.kt",
            "ui/unified/UnifiedInsightDisclosureCard.kt",
            "ui/unified/UnifiedInsightTopicBar.kt",
            "ui/unified/UnifiedOdometerDurationText.kt",
            "ui/unified/UnifiedTopBar.kt",
        )
    }
}
