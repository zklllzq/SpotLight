package com.xmankevin.lightspot.test.guard

import org.jetbrains.kotlin.psi.KtCallExpression
import org.junit.Test

/**
 * 守卫读源默认去注释：读源码走 [readCode] / [SourceGuard.read]，锁注释 / KDoc 约定走 [SourceGuard.readRaw]。
 * 直接 `readText()` 只许留在下列文件（测试样本资源、既有注释锁），只许删不许加。
 */
class SourceReadEntryGuardTest {

    @Test
    fun testSources_useReadCodeOrReadRaw_notBareReadText() {
        val root = SourceGuard.repoFile("app/src/test/java")
        val hits = root.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .filter { file ->
                KotlinAst.collect<KtCallExpression>(KotlinAst.parse(file)).any {
                    it.calleeExpression?.text == "readText" && it.valueArguments.isEmpty()
                }
            }
            .map { it.relativeTo(root).path.replace('\\', '/') }
            .toSet()
        SourceGuard.allowlistEqualsExact(hits, BareReadTextAllowlist, "测试直接 readText()（读源用 readCode()，锁注释用 SourceGuard.readRaw）")
    }

    private companion object {
        val BareReadTextAllowlist: Set<String> = setOf(
            "com/xmankevin/lightspot/test/guard/KotlinAst.kt",
            "com/xmankevin/lightspot/test/guard/SourceGuard.kt",
            "com/xmankevin/lightspot/cli/CliArticleMenuInsightGuardTest.kt",
            "com/xmankevin/lightspot/core/migration/LegacyTranslationConversionTest.kt",
            "com/xmankevin/lightspot/data/parser/ArticleContentParserArsFigureTest.kt",
            "com/xmankevin/lightspot/data/parser/ArticleContentParserTableFixturesTest.kt",
            "com/xmankevin/lightspot/data/parser/Ithome1003872TableParseTest.kt",
            "com/xmankevin/lightspot/data/parser/Ithome971375ReferenceLinkTest.kt",
            "com/xmankevin/lightspot/data/parser/Ithome971389TableParseTest.kt",
            "com/xmankevin/lightspot/data/parser/IthomeTableHeaderHeuristicTest.kt",
            "com/xmankevin/lightspot/data/parser/IthomeTableParseReproTest.kt",
            "com/xmankevin/lightspot/data/parser/IthomeTableRegressionTest.kt",
            "com/xmankevin/lightspot/data/source/FeedRssXmlSanitizeTest.kt",
            "com/xmankevin/lightspot/ui/article/ArticleBlocksTranslationSourceTableTest.kt",
            "com/xmankevin/lightspot/ui/article/ArticleFullscreenGalleryHeroAnchorPolicyTest.kt",
            "com/xmankevin/lightspot/ui/business/ArticleTableBlockSectionSplitTest.kt",
            "com/xmankevin/lightspot/ui/business/ArticleTableColumnWidthTest.kt",
            "com/xmankevin/lightspot/ui/unified/CatalogLiquidControlsRegressionTest.kt",
            "com/xmankevin/lightspot/ui/unified/DenseTagCompositionTest.kt",
            "com/xmankevin/lightspot/ui/unified/LiquidGlassBlurBackendAnrRegressionTest.kt",
        )
    }
}
