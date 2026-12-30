package com.xmankevin.lightspot.data.llm.prevec
import android.content.Context
import com.xmankevin.lightspot.data.llm.prevec.PreVecGraph

/**
 * v14810 优化1：RSS 源名历史清理。
 * 早期版本把 RSS 订阅名（FeedItem.source）当作「不感兴趣主体」写进向量文本与画像主题。
 * 本清理在升级后首次画像流程执行一次：剔除画像 notInterestedThemes 中精确匹配 RSS 订阅名的项；
 * 用户手动输入恰好等于 RSS 源名的（出现在 NI 备注中）保留（用户输入优先）。
 * 同时标记不感兴趣向量待整理（后续 consolidation 用新 builder 重建文本）。
 */
object NotInterestedRssSourceCleanup {
    private val stores get() = PreVecGraph.requireStores()
    private val runtime get() = PreVecGraph.requireRuntime()
    private val notifier get() = PreVecGraph.requireNotifier()

    private const val PREFS = "not_interested_vector_pending"
    private const val KEY_DONE = "rss_source_purge_v14810_done"

    /**
     * 剔除 [themes] 中精确匹配 RSS 订阅名且未出现在 [manualInputs] 的项。
     */
    fun purgeProfileThemes(
        themes: List<String>,
        rssSourceNames: Set<String>,
        manualInputs: Set<String>,
    ): List<String> {
        val rss = rssSourceNames.map { it.trim() }.filter { it.isNotBlank() }.toSet()
        val manual = manualInputs.map { it.trim() }.filter { it.isNotBlank() }.toSet()
        return themes.filter { theme ->
            val t = theme.trim()
            t !in rss || t in manual
        }
    }

    /** 幂等：已执行过直接返回 false；执行清理并置完成标记后返回 true。 */
    suspend fun runOnceIfNeeded(context: Context): Boolean {
        val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (prefs.getBoolean(KEY_DONE, false)) return false
        runCatching {
            val rssNames = stores.rssSourceDataStore.getSources().map { it.name }.toSet()
            if (rssNames.isEmpty()) {
                prefs.edit().putBoolean(KEY_DONE, true).apply()
                return false
            }
            val niEntries = stores.notInterestedDataStore.getAllEntries()
            val manualInputs = niEntries.values.map { it.note }.toSet()
            val profile = stores.aiUserProfileDataStore.getProfile()
            if (profile != null) {
                val purged = purgeProfileThemes(profile.notInterestedThemes, rssNames, manualInputs)
                if (purged != profile.notInterestedThemes) {
                    stores.aiUserProfileDataStore.updateProfile { current ->
                        (current ?: profile).copy(notInterestedThemes = purged)
                    }
                }
            }
            // 标记待整理并立即唤醒：后台 consolidation 用新 builder（不含 RSS 源名）重建向量文本
            if (niEntries.isNotEmpty()) {
                stores.notInterestedVectorPendingDataStore.setPendingConsolidation(true)
                // 本函数仅在画像流程（进程装配完成后）调用，预向量化调度器已初始化
                runCatching { PreVecGraph.requireScheduler().wakeNotInterestedConsolidation() }
            }
        }
        prefs.edit().putBoolean(KEY_DONE, true).apply()
        return true
    }
}
