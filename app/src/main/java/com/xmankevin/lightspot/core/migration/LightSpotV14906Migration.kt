package com.xmankevin.lightspot.core.migration

/**
 * 1.4.9.06 有存储变化：
 * - 列表型数据（收藏 / 已读 / 不感兴趣及其快照 / 已向量化 / 稍后读 / 搜索历史 / 播客 / RSS 源 / 关注 / 中断任务 /
 *   主题分类集合 / 推理历史）从 DataStore 整表键改为 `lightspot_lists.db` 一行一条
 *   （[com.xmankevin.lightspot.data.prefs.sql.ListSqlStore]）。
 * - 向量打包快照由 float 改为 int8 + 每行 scale（[com.xmankevin.lightspot.data.llm.aisearch.PackedVectorSnapshot.FORMAT] = 2）。
 *
 * 覆盖安装 14905→14906：各店首次访问时经 [com.xmankevin.lightspot.data.prefs.sql.LegacyListImportCoordinator]
 * 把旧 DataStore 导入 SQLite，导入与完成标记同一事务提交，提交后才清旧键；旧格式快照加载时判定 format 不符，
 * 从 vec_rows 重建。两者都不需要迁移页阻塞执行，卸包清数据才回到上一版。
 */
object LightSpotV14906Migration {
    const val LIST_STORE_SQL_STEP_ID = "list_store_sql_v14906"
    const val PACKED_INT8_STEP_ID = "vector_packed_int8_v14906"

    fun declaration(): MigrationReleaseDeclaration = MigrationReleaseDeclaration(
        versionCode = 14906,
        changes = listOf(
            MigrationStepDescriptor(
                LIST_STORE_SQL_STEP_ID,
                14906,
                affectedStores = listOf(
                    "favorites",
                    "read_links",
                    "not_interested",
                    "vectorized_links",
                    "read_later",
                    "search_history",
                    "podcast",
                    "rss_sources",
                    "watchlist",
                    "interrupted_tasks",
                    "topic_classification",
                    "inference_history",
                ),
            ),
            MigrationStepDescriptor(
                PACKED_INT8_STEP_ID,
                14906,
                affectedStores = listOf("vector_packed"),
            ),
        ),
    )

    fun steps(): List<MigrationStep> = listOf(
        inspectionOnlyMigrationStep(
            id = LIST_STORE_SQL_STEP_ID,
            label = "列表数据改为行存储",
            reason = "各店首次访问时导入旧 DataStore，导入与完成标记同一事务提交后才清旧键",
        ),
        inspectionOnlyMigrationStep(
            id = PACKED_INT8_STEP_ID,
            label = "向量快照改为 int8",
            reason = "旧格式快照加载时 format 不符，从 vec_rows 重建",
        ),
    )
}
