package com.xmankevin.lightspot.data.prefs

import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey

/**
 * `on_device_llm` DataStore 内 6 个一次性迁移旗标（键名冻结，不得改）。
 *
 * **为何不迁到 [com.xmankevin.lightspot.core.migration.MigrationRegistry]**：
 * - `MigrationRegistry` 是版本差异账本（step id / introducedIn / plan），不持有 per-store 幂等标记；
 *   这 6 个旗标是 `on_device_llm` 自己的「该键集是否已改形」标记，与安装版本无关（导入旧配置也会重新需要）。
 * - [OnDeviceLlmDataStore] 的每个 getter 都先 `ensureMigrated()`（首次访问懒迁移）：冷启动 Feed 宿主、
 *   播客服务早恢复等路径会在迁移引擎跑完之前读端侧配置，读侧必须能自己判断「键是否已改形」，
 *   若把判断挪到引擎侧，这些早读会拿到旧形态键值。
 * - 引擎侧已经通过 `ondevice_llm_store_v14807` / `ondevice_llm_runtime_split_v14903` 消费
 *   [OnDeviceLlmDataStore.needsEngineOwnedMigrations]（即 [allDone] 取反 + runtime 残留），
 *   所以「引擎承载」已经成立；本对象只把旗标定义与「全部完成」判定收成一处。
 */
internal object OnDeviceLlmMigrationFlags {
    /** 旧单模型键 → [ModelSlot.SUMMARY] 槽位键。 */
    val SLOT_MIGRATION_DONE: Preferences.Key<Boolean> = booleanPreferencesKey("slot_migration_done")

    /** 1.4.3.05：三档 + Main Lite 键名 + variant + 去 lookahead/draft_lite 等一次性迁移。 */
    val TIER_SLOT_MIGRATION_V14305_DONE: Preferences.Key<Boolean> = booleanPreferencesKey("tier_slot_migration_v14305_done")

    /** 1.4.6.17：四档 (0–3) → 五档 (0–4)；旧 2=GPU(OpenCL)→3，旧 3=CPU→4。 */
    val TIER_MIGRATION_V14617_DONE: Preferences.Key<Boolean> = booleanPreferencesKey("tier_migration_v14617_done")

    /** 1.4.6.18：去 Vulkan 档。 */
    val TIER_MIGRATION_V14618_NO_VULKAN_DONE: Preferences.Key<Boolean> = booleanPreferencesKey("tier_migration_v14618_no_vulkan_done")

    /** 1.4.7.16：NPU Main Lite 下架。 */
    val V14716_NPU_MAINLITE_REMOVED: Preferences.Key<Boolean> = booleanPreferencesKey("v14716_npu_mainlite_removed")

    /** 1.4.7.17：驻留默认关 + 存量 true→false 一次性迁移；顺带清 NPU garbage/tuning 键。 */
    val V14717_CPU_RESIDENCY_MIGRATED: Preferences.Key<Boolean> = booleanPreferencesKey("v14717_cpu_residency_migrated")

    val all: List<Preferences.Key<Boolean>> = listOf(
        SLOT_MIGRATION_DONE,
        TIER_SLOT_MIGRATION_V14305_DONE,
        TIER_MIGRATION_V14617_DONE,
        TIER_MIGRATION_V14618_NO_VULKAN_DONE,
        V14716_NPU_MAINLITE_REMOVED,
        V14717_CPU_RESIDENCY_MIGRATED,
    )

    /** 6 个旗标是否全部已置 true。 */
    fun allDone(prefs: Preferences): Boolean = all.all { prefs[it] == true }
}
