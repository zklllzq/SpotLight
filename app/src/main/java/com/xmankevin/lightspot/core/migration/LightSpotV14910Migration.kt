package com.xmankevin.lightspot.core.migration

/**
 * 1.4.9.10 有存储变化：
 * 剩下八份「整张表塞进一个 DataStore 键」的数据改为 `lightspot_lists.db` 一行一条
 * （[com.xmankevin.lightspot.data.prefs.sql.ListSqlStore]）：文章原文/译文记忆、列表标题原文/译文记忆、
 * 问题盒子、主题洞察、研究简报、阅读洞察、收藏一句话摘要、播客播放进度。
 * AI 首页分流整份 Preferences（已分流 link、分流标签、分组、三组展示、合并规则与标量）同库拆行，跨表写入同一事务。
 * 资讯列表 `feed_cache_items_v2.json`（含 `.bak` / `.tmp` 恢复候选与更早的 Preferences 大键）改为正文一行一条 + 顺序一行一条。
 *
 * 覆盖安装 14909→14910：与 1.4.9.06 同一机制，各店首次访问时经
 * [com.xmankevin.lightspot.data.prefs.sql.LegacyListImportCoordinator] 导入旧键，
 * 导入与完成标记同一事务提交，提交后才清旧键；不需要迁移页阻塞执行。
 */
object LightSpotV14910Migration {
    const val LIST_STORE_SQL_STEP_ID = "list_store_sql_v14910"

    fun declaration(): MigrationReleaseDeclaration = MigrationReleaseDeclaration(
        versionCode = 14910,
        changes = listOf(
            MigrationStepDescriptor(
                LIST_STORE_SQL_STEP_ID,
                14910,
                affectedStores = listOf(
                    "show_original",
                    "show_original_title_in_list",
                    "question_box",
                    "topic_insight",
                    "brief_builder",
                    "reading_insights",
                    "fav_auto_summary",
                    "podcast_playback_positions",
                    "inbox_triage",
                    "feed_cache",
                ),
            ),
        ),
    )

    fun steps(): List<MigrationStep> = listOf(
        inspectionOnlyMigrationStep(
            id = LIST_STORE_SQL_STEP_ID,
            label = "AI 结果与阅读记忆改为行存储",
            reason = "各店首次访问时导入旧 DataStore，导入与完成标记同一事务提交后才清旧键",
        ),
    )
}
