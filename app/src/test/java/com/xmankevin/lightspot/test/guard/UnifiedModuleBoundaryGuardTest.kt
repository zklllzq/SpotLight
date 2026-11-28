package com.xmankevin.lightspot.test.guard

import org.jetbrains.kotlin.psi.KtDotQualifiedExpression
import org.jetbrains.kotlin.psi.KtUserType
import org.junit.Test

/**
 * ADR-01：`ui/unified/` 是将来抽成 `:core:designsystem` 的第一块。抽模块前先冻结它对 app 其它包的外向依赖，
 * 只许删、不许加；清单清零后才具备搬成独立 Gradle 模块的前提（届时由模块依赖方向接管本守卫）。
 * 按 PSI 识别 import、全限定类型与全限定调用，注释与字符串不参与。
 */
class UnifiedModuleBoundaryGuardTest {

    @Test
    fun unifiedOutboundDependencies_onlyShrink() {
        val actual = outboundDependencies()
        SourceGuard.allowlistEqualsExact(
            actual,
            UnifiedOutboundAllowlist,
            "ui/unified 外向依赖（只许删；删完同步本清单）。格式「文件 -> 被依赖类」",
        )
    }

    private fun outboundDependencies(): Set<String> {
        val fqn = Regex("""^com\.xmankevin\.lightspot\.((?:[a-z_][a-z0-9_]*\.)*[A-Z]\w*)""")
        return KotlinAst.mainFiles()
            .filterKeys { it.startsWith("ui/unified/") }
            .flatMap { (rel, file) ->
                val imported = KotlinAst.importedFqNames(file)
                val qualified = (KotlinAst.collect<KtDotQualifiedExpression>(file) + KotlinAst.collect<KtUserType>(file))
                    .map { it.text.filterNot(Char::isWhitespace) }
                (imported + qualified)
                    .mapNotNull { fqn.find(it)?.groupValues?.get(1) }
                    .filterNot { it.startsWith("ui.unified.") || it.removePrefix("util.display.") in DisplayCoreFiles || it in designSystemPrepSymbols }
                    .map { "$rel -> $it" }
            }
            .toSet()
    }

    /** `:core:designsystem` 预备层（theme + adaptive 纯布局文件）只许依赖 unified / 预备层自身 / display 核心。 */
    @Test
    fun designSystemPrep_hasNoBusinessDependency() {
        val offenders = DesignSystemPrepFiles.flatMap { rel ->
            val file = KotlinAst.parseMain(rel)
            val refs = KotlinAst.importedFqNames(file) +
                (KotlinAst.collect<KtDotQualifiedExpression>(file) + KotlinAst.collect<KtUserType>(file))
                    .map { it.text.filterNot(Char::isWhitespace) }
            refs.mapNotNull { Regex("""^com\.xmankevin\.lightspot\.((?:[a-z_][a-z0-9_]*\.)*[A-Z]\w*)""").find(it)?.groupValues?.get(1) }
                .filterNot { it.startsWith("ui.unified.") || it in designSystemPrepSymbols || it.removePrefix("util.display.") in DisplayCoreFiles }
                .map { "$rel -> $it" }
        }.toSet()
        SourceGuard.allowlistEqualsExact(offenders, emptySet(), "designsystem 预备层依赖了业务层")
    }

    /** 预备层文件里声明的顶层符号，形如 `ui.adaptive.LocalPaneActive`。 */
    private val designSystemPrepSymbols: Set<String> by lazy {
        DesignSystemPrepFiles.flatMap { rel ->
            val pkg = rel.substringBeforeLast('/').replace('/', '.')
            KotlinAst.parseMain(rel).declarations.mapNotNull { it.name }.map { "$pkg.$it" }
        }.toSet()
    }

    /** `:core:display` 预备层：纯文本格式化核心不得依赖 data / ui（含全限定引用），保证可单独抽模块。 */
    @Test
    fun displayCore_hasNoDataOrUiDependency() {
        val offenders = DisplayCoreFiles.flatMap { name ->
            val file = KotlinAst.parseMain("util/display/$name.kt")
            val refs = KotlinAst.importedFqNames(file) +
                (KotlinAst.collect<KtDotQualifiedExpression>(file) + KotlinAst.collect<KtUserType>(file))
                    .map { it.text.filterNot(Char::isWhitespace) }
            refs.filter { it.startsWith("com.xmankevin.lightspot.data.") || it.startsWith("com.xmankevin.lightspot.ui.") }
                .map { "$name -> $it" }
        }.distinct()
        SourceGuard.allowlistEqualsExact(offenders.toSet(), emptySet(), "display 核心依赖了 data / ui")
    }

    /** unified 只许用 display 核心；文章层扩展（DisplayCopyGatewayArticles 等）不得进 unified。 */
    @Test
    fun unified_usesOnlyDisplayCore() {
        val offenders = KotlinAst.mainFiles()
            .filterKeys { it.startsWith("ui/unified/") }
            .flatMap { (rel, file) ->
                KotlinAst.importedFqNames(file)
                    .filter { it.startsWith("com.xmankevin.lightspot.util.display.") }
                    .filterNot { it.removePrefix("com.xmankevin.lightspot.util.display.") in DisplayCoreFiles }
                    .map { "$rel -> $it" }
            }.toSet()
        SourceGuard.allowlistEqualsExact(offenders, emptySet(), "unified 依赖了 display 核心以外的文章层接口")
    }
}

/** `:core:designsystem` 预备层：theme 全部 + adaptive 中不依赖业务的布局文件。 */
private val DesignSystemPrepFiles = listOf(
    "ui/theme/LightSpotTheme.kt",
    "ui/theme/Spacing.kt",
    "ui/theme/UiWidthDensityScale.kt",
    "ui/adaptive/AdaptiveLayoutTokens.kt",
    "ui/adaptive/AdaptivePaneDividerLayout.kt",
    "ui/adaptive/ListUnderNavigationRail.kt",
    "ui/adaptive/PaneCompositionLocals.kt",
    "core/motion/ArticleTransitionTiming.kt",
    "core/motion/FluxFrameMotionPolicy.kt",
    "core/motion/ReturnFlightPlan.kt",
    "core/motion/UiProtectionWindowPolicy.kt",
)

/** `:core:display` 预备层文件（无 data / ui 依赖），unified 可依赖。 */
private val DisplayCoreFiles = setOf(
    "DisplayTextKind",
    "DisplayCopyGateway",
    "DisplayCopyFormatter",
    "DisplayCopyCache",
    "DisplayCopyProtectedTokens",
    "DisplayCopyHighlight",
)

private val UnifiedOutboundAllowlist: Set<String> = emptySet()
