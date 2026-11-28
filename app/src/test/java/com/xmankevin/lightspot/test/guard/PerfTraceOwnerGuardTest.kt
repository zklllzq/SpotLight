package com.xmankevin.lightspot.test.guard

import org.jetbrains.kotlin.psi.KtCallExpression
import org.jetbrains.kotlin.psi.KtDotQualifiedExpression
import org.jetbrains.kotlin.psi.KtStringTemplateExpression
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * ADR-05 埋点：系统 Trace 只经 [com.xmankevin.lightspot.util.perf.PerfTrace]（`LS.` 前缀），
 * 段名为无插值字面量「领域.操作[.阶段]」（Perfetto 可聚合、不炸基数）。
 * 所有者（`*Coordinator` / `*Engine` / `*Runner`）关键路径须埋点；尚未埋点的冻结，只许删。
 */
class PerfTraceOwnerGuardTest {

    @Test
    fun systemTrace_onlyThroughPerfTrace() {
        val offenders = KotlinAst.mainFiles()
            .filterKeys { it != PerfTraceFile }
            .filterValues { file ->
                KotlinAst.importedFqNames(file).any { it == "android.os.Trace" || it.startsWith("androidx.tracing.") } ||
                    KotlinAst.collect<KtDotQualifiedExpression>(file).any {
                        val t = it.text.filterNot(Char::isWhitespace)
                        t.startsWith("android.os.Trace.") || t.startsWith("androidx.tracing.")
                    }
            }
            .keys.sorted()
        assertTrue("系统 Trace 须经 PerfTrace：$offenders", offenders.isEmpty())
    }

    @Test
    fun perfTraceSectionNames_areLiteralDomainOp() {
        val nameShape = Regex("""^[A-Z][A-Za-z0-9]*(\.[A-Za-z0-9]+)+$""")
        val offenders = KotlinAst.mainFiles().flatMap { (rel, file) ->
            KotlinAst.collect<KtDotQualifiedExpression>(file)
                .filter { it.receiverExpression.text.substringAfterLast('.') == "PerfTrace" }
                .mapNotNull { it.selectorExpression as? KtCallExpression }
                .filter { it.calleeExpression?.text in SectionOpeners }
                .mapNotNull { call ->
                    val arg = call.valueArguments.firstOrNull()?.getArgumentExpression()
                    val literal = arg as? KtStringTemplateExpression
                    val ok = literal != null && !literal.hasInterpolation() &&
                        nameShape.matches(literal.text.removeSurrounding("\""))
                    if (ok) null else "$rel: ${call.text.take(80)}"
                }
        }
        assertTrue("PerfTrace 段名须为无插值字面量「领域.操作」：$offenders", offenders.isEmpty())
    }

    @Test
    fun ownersWithoutTrace_onlyShrink() {
        val actual = KotlinAst.mainFiles()
            .filterKeys { rel -> OwnerSuffixes.any { rel.endsWith("$it.kt") } }
            .filterValues { file -> KotlinAst.referenceCount(file, "PerfTrace") == 0 }
            .keys
        SourceGuard.allowlistEqualsExact(
            actual,
            OwnersWithoutTraceAllowlist,
            "尚未埋点的所有者（只许删；新 Coordinator/Engine/Runner 必须在关键路径用 PerfTrace）",
        )
    }

    private companion object {
        const val PerfTraceFile = "util/perf/PerfTrace.kt"
        val SectionOpeners = setOf("section", "begin", "asyncBegin", "asyncSection")
        val OwnerSuffixes = listOf("Coordinator", "Engine", "Runner")
    }
}

/**
 * 埋点豁免（2026-10-20 已按「入口 + 阶段」给其余所有者埋点）。以下不埋，在其调用方埋：
 * - 热路径：JSON 流式 / 逐字段 / 逐行 / 逐正文块编解码、列表读前的导入检查（真机冒烟单次数分钟上万次）、封面解析（组合期每卡调用）；
 * - unified 层：HdrGlowOverlayCoordinator（每帧调用，且 ui/unified 不得依赖 util.perf，见 ADR-01）；
 * - 非所有者：OnDeviceLlmEngine 为接口（实现 MnnLlmEngine 已埋）、InboxTriageHeapCoordinator 仅数据类 + 纯函数（命名遗留）。
 * 只许删；新增豁免须用户书面拍板。
 */
private val OwnersWithoutTraceAllowlist: Set<String> = setOf(
    "data/insight/triage/InboxTriageHeapCoordinator.kt",
    "data/json/LightSpotJsonEngine.kt",
    "data/json/stream/JsonStreamReadEngine.kt",
    "data/json/stream/JsonStreamWriteEngine.kt",
    "data/llm/OnDeviceLlmEngine.kt",
    "data/model/ArticleBlockJsonEngine.kt",
    "data/model/SpanSegmentJsonEngine.kt",
    "data/prefs/sql/LegacyListImportCoordinator.kt",
    "data/prefs/sql/ListRowJsonEngine.kt",
    "ui/unified/hdr/HdrGlowOverlayCoordinator.kt",
    "util/image/FeedCoverLoadCoordinator.kt",
)
