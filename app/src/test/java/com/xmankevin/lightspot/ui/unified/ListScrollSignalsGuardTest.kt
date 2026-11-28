package com.xmankevin.lightspot.ui.unified

import com.xmankevin.lightspot.test.guard.KotlinAst
import com.xmankevin.lightspot.test.guard.SourceGuard
import org.jetbrains.kotlin.psi.KtArrayAccessExpression
import org.jetbrains.kotlin.psi.KtBinaryExpression
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 滑动起停 / sidecar 回填不得让资讯列表整批重组：
 * 1. 三个滑动布尔 Local 只经 [ProvideListScrollFlags] 下发，保证与 [LocalListScrollSignals] 同值；
 * 2. 资讯卡、封面、统一卡片不在组合阶段读滑动布尔 Local；
 * 3. 首页不在组合阶段读列表 isScrollInProgress；
 * 4. 资讯卡格式化文案按 link 订阅，不在组合阶段整表下标取值。
 */
class ListScrollSignalsGuardTest {

    @Test
    fun scrollFlagLocals_provideOnlyThroughUnifiedProvider() {
        val offenders = KotlinAst.mainFiles().filter { (_, file) ->
            KotlinAst.collect<KtBinaryExpression>(file).any { expr ->
                expr.operationReference.getReferencedName() == "provides" &&
                    expr.left?.text?.substringAfterLast('.') in ScrollFlagLocals
            }
        }.keys
        SourceGuard.allowlistEqualsExact(offenders, setOf("ui/unified/ScrollQualityState.kt"), "滑动布尔 Local 旁路下发")
    }

    @Test
    fun feedCardAndUnifiedCard_doNotReadScrollFlagsInComposition() {
        listOf(
            "ui/business/feed/FeedCard.kt",
            "ui/business/feed/FeedCardMedia.kt",
            "ui/unified/UnifiedCard.kt",
        ).forEach { rel ->
            val chains = KotlinAst.dotChains(KotlinAst.parseMain(rel))
            ScrollFlagLocals.forEach { local ->
                assertFalse("$rel 组合阶段读 $local", "$local.current" in chains)
            }
            assertTrue("$rel 须经 LocalListScrollSignals 读滑动状态", "LocalListScrollSignals.current" in chains)
        }
    }

    @Test
    fun homeScreen_doesNotReadListScrollStateInComposition() {
        val home = KotlinAst.parseMain("ui/screens/HomeScreen.kt")
        assertTrue(KotlinAst.referenceCount(home, "isScrollInProgress") == 0)
        assertTrue(KotlinAst.callCount(home, "rememberListItemMotionSpecs") == 0)
    }

    @Test
    fun feedDisplayCopy_indexedOnlyInSourceDiagnosticsAndViewModel() {
        val offenders = KotlinAst.mainFiles().filter { (rel, file) ->
            rel.startsWith("ui/") &&
                KotlinAst.collect<KtArrayAccessExpression>(file).any { access ->
                    access.arrayExpression?.text?.substringAfterLast('.') in DisplayCopyMaps
                }
        }.keys
        SourceGuard.allowlistEqualsExact(
            offenders,
            setOf(
                "ui/business/feed/FeedSidecarDisplayCopy.kt",
                "ui/screens/home/HomeFeedScrollDiagnostics.kt",
                "ui/screens/HomeViewModelArticleBind.kt",
            ),
            "资讯卡格式化文案须经 rememberForLink 按 link 订阅",
        )
    }

    private companion object {
        val ScrollFlagLocals = setOf(
            "LocalFastScrolling",
            "LocalListScrollInProgress",
            "LocalProgrammaticScrollInProgress",
        )
        val DisplayCopyMaps = setOf("formattedTitles", "formattedDescSnippets")
    }
}
