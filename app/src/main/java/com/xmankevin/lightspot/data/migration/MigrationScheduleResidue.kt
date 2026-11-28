package com.xmankevin.lightspot.data.migration

import android.content.Context

/** 旧 WorkManager 调度残键清理；三个 *Worker 已删。 */
object MigrationScheduleResidue {
    private const val PREFS = "lightspot_migration"

    fun clearArticleContent(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .remove("article_block_migration_last_link")
            .apply()
    }

    fun clearEventCards(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .remove("event_card_native_migration_last_link")
            .apply()
    }

    fun clearSvgImages(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .remove("svg_image_block_migration_last_link")
            .apply()
    }
}
