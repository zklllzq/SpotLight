package com.xmankevin.lightspot.core.migration

import android.content.Context
import com.xmankevin.lightspot.data.article.pdf.ArticlePdfDocumentStore
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 1.5.0.16 的存储变化：
 * - 收藏一句话摘要（`fav_auto_summary` 行）新增 `fromPdf`，缺省 false。旧摘要只读过 RSS 速览，
 *   按 false 读出正好让 PDF 收藏重新读正文生成，不需要回填。
 * - PDF 原件从系统缓存 `cache/article_pdf` 改存应用私有目录 `files/article_pdf`，与其它资讯数据一样
 *   只由清理流程按收藏与资讯列表删除。旧目录里的原件搬过去，没有旧文件时不需要迁移页。
 *   译本 `<链接哈希>.<id>.translated.pdf` 与页索引 `.pages` 是新文件，按需生成。
 */
object LightSpotV15016Migration {
    const val PDF_EDITION_STEP_ID = "pdf_edition_v15016"

    fun declaration(): MigrationReleaseDeclaration = MigrationReleaseDeclaration(
        versionCode = 15016,
        changes = listOf(
            MigrationStepDescriptor(
                PDF_EDITION_STEP_ID,
                15016,
                affectedStores = listOf("fav_auto_summary", "article_pdf"),
            ),
        ),
    )

    fun steps(context: Context, io: CoroutineDispatcher = Dispatchers.IO): List<MigrationStep> =
        listOf(PdfPrivateDirStep(context.applicationContext, io))

    private class PdfPrivateDirStep(private val context: Context, private val io: CoroutineDispatcher) : MigrationStep {
        override val id = PDF_EDITION_STEP_ID
        override val label = "搬移 PDF 原件到私有目录"

        override suspend fun inspect(context: MigrationStepContext): StepInspection =
            withContext(io) {
                val pending = ArticlePdfDocumentStore.hasLegacyCache(this@PdfPrivateDirStep.context)
                StepInspection(requiresWork = pending, reason = if (pending) "" else "没有旧缓存目录里的 PDF")
            }

        override suspend fun execute(
            context: MigrationStepContext,
            checkpoint: String?,
            reporter: MigrationReporter,
        ): StepExecuteResult {
            context.assertWriterLease(context.runId)
            withContext(io) { ArticlePdfDocumentStore.moveLegacyCache(this@PdfPrivateDirStep.context) }
            reporter.onUnits(1)
            return StepExecuteResult(done = true, completedUnits = 1)
        }

        override suspend fun validate(context: MigrationStepContext): Boolean =
            withContext(io) { !ArticlePdfDocumentStore.hasLegacyCache(this@PdfPrivateDirStep.context) }
    }
}
