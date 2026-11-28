package com.xmankevin.lightspot.data.prefs

import android.content.Context
import com.xmankevin.lightspot.data.llm.orchestration.ForegroundCapabilityLifecycle
import com.xmankevin.lightspot.data.llm.orchestration.ProcessHooksGraph
import com.xmankevin.lightspot.data.llm.residency.ResidencyRetryUnloadPolicy
import com.xmankevin.lightspot.data.remote.DeepSeekModel
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
internal val Context.onDeviceLlmDataStore: DataStore<Preferences> by preferencesDataStore(name = "on_device_llm")

/**
 * 端侧大模型配置存储（主模型 + Embedding）。
 * 每个 [ModelSlot] 拥有独立的模型路径、名称、大小、部署状态；[SUMMARY] 可部署 Main Lite；[ModelSlot.TTS] 已废弃。
 * 旧版单模型数据在首次访问时自动迁移到 [ModelSlot.SUMMARY] 槽位。
 *
 * **迁移旗标读侧为何留在本类而不迁 `core/migration`**：6 个一次性旗标（见 [OnDeviceLlmMigrationFlags]）
 * 由每个 getter 的 `ensureMigrated()` 懒触发——冷启动 Feed 宿主 / 播客服务早恢复会在迁移引擎跑完前读端侧配置，
 * 读侧必须自己判断键是否已改形；引擎侧只经 [needsEngineOwnedMigrations] / [applyEngineOwnedMigrations]
 * 消费同一判定（`ondevice_llm_store_v14807` / `ondevice_llm_runtime_split_v14903`），不另存一份旗标。
 */
class OnDeviceLlmDataStore(internal val context: Context) {

    internal val runtimeState = OnDeviceLlmRuntimeStateStore(context)

    companion object {
        /** 单测/多线程下 DataStore 迁移与 clear/seed 串行，避免并行 edit 竞态。 */
        internal val migrationMutex = Mutex()

        // ── 旧版单模型键（用于迁移，新代码不直接使用） ──
        internal val LEGACY_MODEL_PATH = stringPreferencesKey("model_path")
        internal val LEGACY_MODEL_NAME = stringPreferencesKey("model_name")
        internal val LEGACY_MODEL_TYPE = stringPreferencesKey("model_type")
        internal val LEGACY_MODEL_SIZE = stringPreferencesKey("model_size")
        internal val LEGACY_IS_DEPLOYED = stringPreferencesKey("is_deployed")
        internal val LEGACY_DEPLOYED_AT = stringPreferencesKey("deployed_at")
        internal val LEGACY_CONFIG_JSON = stringPreferencesKey("config_json")
        internal val LEGACY_DEPLOY_PROGRESS = intPreferencesKey("deploy_progress")
        internal val LEGACY_DEPLOY_ERROR = stringPreferencesKey("deploy_error")
        internal val LEGACY_DEPLOY_STAGE_MESSAGE = stringPreferencesKey("deploy_stage_message")
        // 6 个一次性迁移旗标（slot / tier v14305 / v14617 / v14618 / v14716 / v14717）集中在 [OnDeviceLlmMigrationFlags]。
        /** TTS 槽位目录与偏好已按「仅系统 TTS」策略清理（幂等） */
        internal val TTS_MODEL_SLOT_STRIPPED_V1 = booleanPreferencesKey("tts_model_slot_stripped_v1")

        // ── 全局设置键（不按槽位） ──
        internal val WEB_SEARCH_ENABLED = booleanPreferencesKey("web_search_enabled")
        /** 已弃用：原用户可关闭的 QNN/MTK NPU 开关键，升级后一次性删除 */
        internal val LEGACY_USE_QNN_NPU = booleanPreferencesKey("use_qnn_npu")
        internal val LEGACY_USE_MTK_NPU = booleanPreferencesKey("use_mtk_npu")
        internal val NPU_USER_TOGGLE_PREFS_STRIPPED = booleanPreferencesKey("npu_user_toggle_prefs_stripped_v1")
        /** 已弃用：N-gram Lookahead，1.4.3.05 起移除 */
        internal val USE_LOOKAHEAD = booleanPreferencesKey("use_lookahead")
        /** 已废弃：全局强制端侧档；升级后一次性删除 */
        internal val DEBUG_FORCED_LEVEL = intPreferencesKey("debug_forced_level")
        /** 已废弃：与 DEBUG_FORCED_LEVEL 一并删除 */
        internal val CUSTOM_LEVEL_ORDER = stringPreferencesKey("custom_level_order")
        internal val LEGACY_DEBUG_FORCED_PREFS_STRIPPED = booleanPreferencesKey("legacy_debug_forced_prefs_stripped_v1")
        /** Debug 构建下「启用 AI 搜索」开关：关闭后首页搜索不请求 AI 语义排序、不展示 AI 分区，用于评估对普通搜索的影响 */
        internal val DEBUG_AI_SEMANTIC_SEARCH_ENABLED = booleanPreferencesKey("debug_ai_semantic_search_enabled")
        /** 已弃用：旧 NPU 调优开关键，仅供 1.4.7.17 / 1.4.9.07 迁移删除。 */
        internal val DEBUG_NPU_TUNING_ENABLED = booleanPreferencesKey("debug_npu_tuning_enabled")
        /** 已弃用：旧 NPU 首次调优开关键，仅供 1.4.7.17 / 1.4.9.07 迁移删除。 */
        internal val NPU_FIRST_LOAD_TUNING_ALLOWED = booleanPreferencesKey("npu_first_load_tuning_allowed")
        /** 向量化后端模式：auto / opencl / cpu（旧存 npu 读时归一为 cpu）。 */
        internal val EMBEDDING_BACKEND_MODE = stringPreferencesKey("embedding_backend_mode")
        /**
         * 「前台继续预向量化」开关（默认关）：开启后应用前台可见（系统已解锁进入）时，
         * 预向量化以 CONCESSION 低占用档（1 线程、排除超大核、nice 19）继续，而非暂停。
         */
        internal val PREVEC_FOREGROUND_ALLOWED = booleanPreferencesKey("prevec_foreground_allowed")
        /** OP_ENCODER_NUMBER tuning 缓存：格式 "slot_backend:value,slot_backend:value"（如 summary_mnn_vulkan:10） */
        internal val ENCODER_TUNING_CACHE = stringPreferencesKey("encoder_tuning_cache")
        /** 各槽位上次加载成功的后端（用于下次 load 时选用对应 encoder 缓存） */
        internal fun lastBackendForSlot(slot: ModelSlot) = stringPreferencesKey("last_backend_${slot.prefix}")
        internal val MODEL_CHOICE_MULTI_SUMMARY = stringPreferencesKey("model_choice_multi_summary")
        internal val MODEL_CHOICE_FAVORITE_SUMMARY = stringPreferencesKey("model_choice_favorite_summary")
        internal val MODEL_CHOICE_TRANSLATION = stringPreferencesKey("model_choice_translation")
        internal val MODEL_CHOICE_TOPIC_CLASSIFY = stringPreferencesKey("model_choice_topic_classify")
        internal val MODEL_CHOICE_SEMANTIC_SEARCH = stringPreferencesKey("model_choice_semantic_search")
        internal val AI_SEARCH_ON_DEVICE_VARIANT = stringPreferencesKey("ai_search_on_device_variant")
        internal val MODEL_CHOICE_PODCAST = stringPreferencesKey("model_choice_podcast")
        internal val MODEL_CHOICE_PODCAST_TTS = stringPreferencesKey("model_choice_podcast_tts")
        internal fun capabilityModelChoiceKey(capability: AiCapability) = stringPreferencesKey("model_choice_capability_${capability.key}")
        internal fun capabilityLastModelChoiceKey(capability: AiCapability) = stringPreferencesKey("model_choice_capability_last_${capability.key}")
        /** 旧版「稍后阅读整理」独立能力键，已与 AI 分流合并；迁移后移除 */
        internal val LEGACY_CAPABILITY_READ_LATER_ORGANIZE =
            stringPreferencesKey("model_choice_capability_home_read_later_organize")
        internal val LEGACY_FORCED_LEVEL_READ_LATER_ORGANIZE =
            intPreferencesKey("forced_level_capability_home_read_later_organize")
        internal val LEGACY_VARIANT_READ_LATER_ORGANIZE =
            stringPreferencesKey("on_device_llm_variant_capability_home_read_later_organize")
        internal val LEGACY_READ_LATER_ORGANIZE_MIGRATED =
            booleanPreferencesKey("legacy_read_later_organize_migrated_v1")
        /** 已并入 AI 速览的 legacy 能力键（model choice / forced level） */
        internal val LEGACY_CAPABILITY_ARTICLE_RELEVANCE_NOW =
            stringPreferencesKey("model_choice_capability_article_relevance_now")
        internal val LEGACY_FORCED_LEVEL_ARTICLE_RELEVANCE_NOW =
            intPreferencesKey("forced_level_capability_article_relevance_now")
        internal val LEGACY_CAPABILITY_ARTICLE_CHANGE_DELTA =
            stringPreferencesKey("model_choice_capability_article_change_delta")
        internal val LEGACY_FORCED_LEVEL_ARTICLE_CHANGE_DELTA =
            intPreferencesKey("forced_level_capability_article_change_delta")
        internal val LEGACY_ARTICLE_INSIGHT_CAPS_MIGRATED =
            booleanPreferencesKey("legacy_article_insight_caps_migrated_v1")
        /** 旧版「AI 异常变化提醒」独立能力键，已与 AI 分流合并为同一次推理；首次启动静默移除 */
        internal val LEGACY_CAPABILITY_HOME_ANOMALY_ALERT =
            stringPreferencesKey("model_choice_capability_home_anomaly_alert")
        /** 垃圾输出自动清除 mmap 缓存：检测到连续相同 token 等异常输出时自动清除并重载，默认开启 */
        internal val AUTO_CLEAR_MMAP_ON_GARBAGE = booleanPreferencesKey("auto_clear_mmap_on_garbage")
        internal val BOCHA_REMAINING = stringPreferencesKey("bocha_remaining")
        internal val SERPER_REMAINING = stringPreferencesKey("serper_remaining")
        /** 自动化测试进行中：configure 时置 true，run 结束时或应用启动时恢复并置 false（仅 Debug 使用） */
        internal val LEGACY_SAVED_FORCED = intPreferencesKey("autotest_saved_forced_level")

        // ── 已弃用：旧 NPU 垃圾计数键，仅供 1.4.7.17 / 1.4.9.07 迁移删除 ──
        internal val NPU_GARBAGE_COUNT_PERSISTENT = intPreferencesKey("npu_garbage_count_persistent")
        internal val NPU_GARBAGE_LAST_TIMESTAMP = stringPreferencesKey("npu_garbage_last_timestamp")
        internal val NPU_GARBAGE_MNN_VERSION = stringPreferencesKey("npu_garbage_mnn_version")

        /** 设备级 OpenCL 探测结果（与模型槽无关） */
        internal val DEVICE_OPENCL_SUPPORTED = booleanPreferencesKey("device_opencl_supported")
        internal val DEVICE_OPENCL_PROBE_RAW = stringPreferencesKey("device_opencl_probe_raw")
        internal val DEVICE_HEXAGON_SUPPORTED = booleanPreferencesKey("device_hexagon_supported")
        internal val DEVICE_HEXAGON_PROBE_RAW = stringPreferencesKey("device_hexagon_probe_raw")
        internal val DEVICE_HEXAGON_FINGERPRINT = stringPreferencesKey("device_hexagon_fingerprint")

        // ── 槽位级 Key 工厂 ──
        internal fun slotPath(slot: ModelSlot) = stringPreferencesKey("${slot.prefix}_path")
        internal fun slotName(slot: ModelSlot) = stringPreferencesKey("${slot.prefix}_name")
        internal fun slotSize(slot: ModelSlot) = stringPreferencesKey("${slot.prefix}_size")
        internal fun slotDeployed(slot: ModelSlot) = stringPreferencesKey("${slot.prefix}_deployed")
        internal fun slotDeployedAt(slot: ModelSlot) = stringPreferencesKey("${slot.prefix}_deployed_at")
        internal fun slotDeployProgress(slot: ModelSlot) = intPreferencesKey("${slot.prefix}_deploy_progress")
        internal fun slotDeployError(slot: ModelSlot) = stringPreferencesKey("${slot.prefix}_deploy_error")
        internal fun slotDeployStageMessage(slot: ModelSlot) = stringPreferencesKey("${slot.prefix}_deploy_stage_message")
        // Main Lite 第二套主模型权重（与 Main 二选一，非投机）：仅 SUMMARY
        internal fun slotMainLitePath(slot: ModelSlot) = stringPreferencesKey("${slot.prefix}_main_lite_path")
        internal fun slotMainLiteName(slot: ModelSlot) = stringPreferencesKey("${slot.prefix}_main_lite_name")
        internal fun slotMainLiteDeployed(slot: ModelSlot) = stringPreferencesKey("${slot.prefix}_main_lite_deployed")
        internal fun slotMainLiteDeployProgress(slot: ModelSlot) = intPreferencesKey("${slot.prefix}_main_lite_deploy_progress")
        internal fun slotMainLiteDeployStageMessage(slot: ModelSlot) = stringPreferencesKey("${slot.prefix}_main_lite_deploy_stage_message")
        internal fun variantCapabilityKey(cap: AiCapability) = stringPreferencesKey("on_device_llm_variant_capability_${cap.key}")
        internal fun variantGroupKey(groupId: String) = stringPreferencesKey("on_device_llm_variant_group_$groupId")
        // 播客：云侧火山 TTS 音色占位；端侧朗读为系统 TTS（见 PodcastSettingsDataStore）
        internal val PODCAST_SINGLE_VOICE = stringPreferencesKey("podcast_single_voice") // "female" 或 "male"
        internal val PODCAST_DUAL_HOST_VOICE = stringPreferencesKey("podcast_dual_host_voice") // "female" 或 "male"
        internal val PODCAST_DUAL_GUEST_VOICE = stringPreferencesKey("podcast_dual_guest_voice") // "female" 或 "male"
        internal val TTS_SPEED_RATIO = stringPreferencesKey("tts_speed_ratio") // 0.5–2.0 存为 "1.0"
        internal val TTS_SAMPLE_RATE = intPreferencesKey("tts_sample_rate")

        /** 每能力端侧档位：0=自动，1–5=首选档，失败后由路由再试 L5 CPU */
        internal fun forcedLevelCapabilityKey(capability: AiCapability) = intPreferencesKey("forced_level_capability_${capability.key}")

        internal fun cloudModelCapabilityKey(capability: AiCapability) =
            stringPreferencesKey("cloud_model_capability_${capability.key}")
        /**
         * 1.4.4.01：空闲且温度/内存允许时后台预加载 Main 与 Embedding 并尽量保持 mmap/offload 常驻，降低端侧任务冷启动。
         * 1.4.7.17 起默认关闭，且仅对 CPU 后端生效（见 OnDeviceModelResidencyController）。
         */
        internal val MODEL_RESIDENCY_ENABLED = booleanPreferencesKey("model_residency_enabled")
    }

    /** 移除已弃用的旧 NPU 用户开关偏好（NPU 已拆除）。 */
    internal suspend fun stripLegacyNpuUserTogglePrefsIfNeeded() {
        val prefs = context.onDeviceLlmDataStore.data.first()
        if (prefs[NPU_USER_TOGGLE_PREFS_STRIPPED] == true) return
        context.onDeviceLlmDataStore.edit { p ->
            p.remove(LEGACY_USE_QNN_NPU)
            p.remove(LEGACY_USE_MTK_NPU)
            p[NPU_USER_TOGGLE_PREFS_STRIPPED] = true
        }
    }


    suspend fun applyEngineOwnedMigrations() {
        migrationMutex.withLock {
            ensureMigratedUnlocked()
            splitRuntimeIfNeededUnlocked()
        }
    }

    suspend fun needsEngineOwnedMigrations(): Boolean {
        val prefs = context.onDeviceLlmDataStore.data.first()
        return !OnDeviceLlmMigrationFlags.allDone(prefs) ||
            runtimeState.leftoverRuntimeKeysIn(prefs).isNotEmpty()
    }

    suspend fun needsRuntimeSplit(): Boolean {
        val prefs = context.onDeviceLlmDataStore.data.first()
        return runtimeState.leftoverRuntimeKeysIn(prefs).isNotEmpty()
    }

    internal suspend fun splitRuntimeIfNeededUnlocked() {
        val prefs = context.onDeviceLlmDataStore.data.first()
        val leftovers = runtimeState.leftoverRuntimeKeysIn(prefs)
        if (leftovers.isEmpty()) return
        runtimeState.importRuntimeKeysFrom(prefs)
        context.onDeviceLlmDataStore.edit { dest ->
            leftovers.forEach { dest.remove(it) }
        }
    }

    internal suspend fun ensureMigrated() {
        applyEngineOwnedMigrations()
    }

    internal suspend fun ensureMigratedUnlocked() {
        stripLegacyNpuUserTogglePrefsIfNeeded()
        stripLegacyAnomalyAlertCapabilityKeyIfNeeded()
        stripLegacyDebugForcedPrefsIfNeeded()
        stripTtsModelSlotIfNeeded()
        migrateLegacyReadLaterOrganizeChoiceAndVariantIfNeeded()
        applyTierSlotMigrationV14305()
        applyTierMigrationV14617()
        applyRemoveVulkanTierMigrationV14618()
        applyNpuAndMainLiteRemovalV14716()
        applyCpuResidencyDefaultsV14717()
        migrateLegacyReadLaterOrganizeForcedLevelIfNeeded()
        migrateLegacyArticleInsightCapabilitiesIntoQuickReadIfNeeded()
        val prefs = context.onDeviceLlmDataStore.data.first()
        if (prefs[OnDeviceLlmMigrationFlags.SLOT_MIGRATION_DONE] == true) return
        val legacyPath = prefs[LEGACY_MODEL_PATH] ?: return run {
            context.onDeviceLlmDataStore.edit { it[OnDeviceLlmMigrationFlags.SLOT_MIGRATION_DONE] = true }
        }
        context.onDeviceLlmDataStore.edit { p ->
            p[slotPath(ModelSlot.SUMMARY)] = legacyPath
            prefs[LEGACY_MODEL_NAME]?.let { p[slotName(ModelSlot.SUMMARY)] = it }
            prefs[LEGACY_MODEL_SIZE]?.let { p[slotSize(ModelSlot.SUMMARY)] = it }
            prefs[LEGACY_IS_DEPLOYED]?.let { p[slotDeployed(ModelSlot.SUMMARY)] = it }
            prefs[LEGACY_DEPLOYED_AT]?.let { p[slotDeployedAt(ModelSlot.SUMMARY)] = it }
            // 清理旧键
            p.remove(LEGACY_MODEL_PATH)
            p.remove(LEGACY_MODEL_NAME)
            p.remove(LEGACY_MODEL_TYPE)
            p.remove(LEGACY_MODEL_SIZE)
            p.remove(LEGACY_IS_DEPLOYED)
            p.remove(LEGACY_DEPLOYED_AT)
            p.remove(LEGACY_CONFIG_JSON)
            p.remove(LEGACY_DEPLOY_PROGRESS)
            p.remove(LEGACY_DEPLOY_ERROR)
            p.remove(LEGACY_DEPLOY_STAGE_MESSAGE)
            p[OnDeviceLlmMigrationFlags.SLOT_MIGRATION_DONE] = true
        }
    }

    suspend fun getModelPath(slot: ModelSlot = ModelSlot.SUMMARY): String? {
        ensureMigrated()
        return context.onDeviceLlmDataStore.data.map { it[slotPath(slot)] }.first()
    }

    suspend fun setModelPath(slot: ModelSlot, path: String?) {
        context.onDeviceLlmDataStore.edit { p ->
            if (path == null) p.remove(slotPath(slot)) else p[slotPath(slot)] = path
        }
    }

    suspend fun getModelName(slot: ModelSlot = ModelSlot.SUMMARY): String? {
        ensureMigrated()
        return context.onDeviceLlmDataStore.data.map { it[slotName(slot)] }.first()
    }

    suspend fun setModelName(slot: ModelSlot, name: String?) {
        context.onDeviceLlmDataStore.edit { p ->
            if (name == null) p.remove(slotName(slot)) else p[slotName(slot)] = name
        }
    }

    /** 槽位展示名（设置页导入后写入），供摘要卡「由 xxx 端侧生成」等 UI 订阅 */
    fun modelDisplayNameFlow(slot: ModelSlot = ModelSlot.SUMMARY): Flow<String?> =
        context.onDeviceLlmDataStore.data.map { prefs ->
            prefs[slotName(slot)]?.trim()?.takeIf { it.isNotEmpty() }
        }

    suspend fun getModelSize(slot: ModelSlot = ModelSlot.SUMMARY): Long? {
        ensureMigrated()
        return context.onDeviceLlmDataStore.data.map { it[slotSize(slot)] }.first()?.toLongOrNull()
    }

    suspend fun setModelSize(slot: ModelSlot, size: Long?) {
        context.onDeviceLlmDataStore.edit { p ->
            if (size == null) p.remove(slotSize(slot)) else p[slotSize(slot)] = size.toString()
        }
    }

    suspend fun isDeployed(slot: ModelSlot = ModelSlot.SUMMARY): Boolean {
        ensureMigrated()
        return context.onDeviceLlmDataStore.data.map { it[slotDeployed(slot)] }.first() == "true"
    }

    suspend fun setDeployed(slot: ModelSlot, deployed: Boolean) {
        context.onDeviceLlmDataStore.edit { p ->
            p[slotDeployed(slot)] = if (deployed) "true" else "false"
        }
    }

    suspend fun getDeployedAt(slot: ModelSlot = ModelSlot.SUMMARY): Long? {
        ensureMigrated()
        return context.onDeviceLlmDataStore.data.map { it[slotDeployedAt(slot)] }.first()?.toLongOrNull()
    }

    suspend fun setDeployedAt(slot: ModelSlot, timestamp: Long?) {
        context.onDeviceLlmDataStore.edit { p ->
            if (timestamp == null) p.remove(slotDeployedAt(slot)) else p[slotDeployedAt(slot)] = timestamp.toString()
        }
    }

    suspend fun getMainLitePath(slot: ModelSlot): String? {
        if (slot == ModelSlot.EMBED) return null
        ensureMigrated()
        return context.onDeviceLlmDataStore.data.map { it[slotMainLitePath(slot)] }.first()
    }
    suspend fun setMainLitePath(slot: ModelSlot, path: String?) {
        if (slot == ModelSlot.EMBED) return
        context.onDeviceLlmDataStore.edit { p ->
            if (path == null) p.remove(slotMainLitePath(slot)) else p[slotMainLitePath(slot)] = path
        }
    }
    suspend fun getMainLiteName(slot: ModelSlot): String? {
        if (slot == ModelSlot.EMBED) return null
        ensureMigrated()
        return context.onDeviceLlmDataStore.data.map { it[slotMainLiteName(slot)] }.first()
    }
    suspend fun setMainLiteName(slot: ModelSlot, name: String?) {
        if (slot == ModelSlot.EMBED) return
        context.onDeviceLlmDataStore.edit { p ->
            if (name == null) p.remove(slotMainLiteName(slot)) else p[slotMainLiteName(slot)] = name
        }
    }
    suspend fun isMainLiteDeployed(slot: ModelSlot): Boolean {
        if (slot == ModelSlot.EMBED) return false
        ensureMigrated()
        return context.onDeviceLlmDataStore.data.map { it[slotMainLiteDeployed(slot)] }.first() == "true"
    }
    suspend fun setMainLiteDeployed(slot: ModelSlot, deployed: Boolean) {
        if (slot == ModelSlot.EMBED) return
        context.onDeviceLlmDataStore.edit { p ->
            p[slotMainLiteDeployed(slot)] = if (deployed) "true" else "false"
        }
    }

    fun deployProgressForMainLite(slot: ModelSlot = ModelSlot.SUMMARY): Flow<Int> =
        runtimeState.deployProgressForMainLite(slot)
    fun deployStageMessageForMainLite(slot: ModelSlot = ModelSlot.SUMMARY): Flow<String?> =
        runtimeState.deployStageMessageForMainLite(slot)
    suspend fun setDeployProgressForMainLite(progress: Int, slot: ModelSlot = ModelSlot.SUMMARY) {
        runtimeState.setDeployProgressForMainLite(slot, progress)
    }
    suspend fun setDeployStageMessageForMainLite(message: String?, slot: ModelSlot = ModelSlot.SUMMARY) {
        runtimeState.setDeployStageMessageForMainLite(slot, message)
    }

    /** 每能力或合并组在端侧选 Main 与 Main Lite 哪套权重（[OnDeviceLlmVariant]）。 */
    suspend fun getLlmVariantForCapability(cap: AiCapability): String {
        ensureMigrated()
        val prefs = context.onDeviceLlmDataStore.data.first()
        MergedCapabilityGroups.groupIdFor(cap)?.let { gid ->
            return OnDeviceLlmVariant.forceMain(prefs[variantGroupKey(gid)])
        }
        return OnDeviceLlmVariant.forceMain(prefs[variantCapabilityKey(cap)])
    }

    suspend fun setLlmVariantForCapability(cap: AiCapability, variant: String) {
        val v = OnDeviceLlmVariant.forceMain(variant)
        context.onDeviceLlmDataStore.edit { it[variantCapabilityKey(cap)] = v }
    }

    suspend fun setLlmVariantForGroup(groupId: String, variant: String) {
        val v = OnDeviceLlmVariant.forceMain(variant)
        context.onDeviceLlmDataStore.edit { it[variantGroupKey(groupId)] = v }
    }

    /** 与 [getLlmVariantForCapability] 一致：合并组读组键，否则读能力键。 */
    fun llmVariantResolvedForCapability(cap: AiCapability): Flow<String> =
        context.onDeviceLlmDataStore.data.map { prefs ->
            MergedCapabilityGroups.groupIdFor(cap)?.let { gid ->
                OnDeviceLlmVariant.forceMain(prefs[variantGroupKey(gid)])
            } ?: OnDeviceLlmVariant.forceMain(prefs[variantCapabilityKey(cap)])
        }

    fun llmVariantForGroup(groupId: String): Flow<String> =
        context.onDeviceLlmDataStore.data.map { OnDeviceLlmVariant.forceMain(it[variantGroupKey(groupId)]) }

    suspend fun getModelPath(): String? = getModelPath(ModelSlot.SUMMARY)
    suspend fun setModelPath(path: String?) = setModelPath(ModelSlot.SUMMARY, path)
    suspend fun getModelName(): String? = getModelName(ModelSlot.SUMMARY)
    suspend fun setModelName(name: String?) = setModelName(ModelSlot.SUMMARY, name)
    suspend fun getModelSize(): Long? = getModelSize(ModelSlot.SUMMARY)
    suspend fun setModelSize(size: Long?) = setModelSize(ModelSlot.SUMMARY, size)
    suspend fun isDeployed(): Boolean = isDeployed(ModelSlot.SUMMARY)
    suspend fun setDeployed(deployed: Boolean) = setDeployed(ModelSlot.SUMMARY, deployed)
    suspend fun getDeployedAt(): Long? = getDeployedAt(ModelSlot.SUMMARY)
    suspend fun setDeployedAt(timestamp: Long?) = setDeployedAt(ModelSlot.SUMMARY, timestamp)

    fun deployProgress(slot: ModelSlot = ModelSlot.SUMMARY): Flow<Int> =
        runtimeState.deployProgress(slot)
    fun deployError(slot: ModelSlot = ModelSlot.SUMMARY): Flow<String?> =
        runtimeState.deployError(slot)
    fun deployStageMessage(slot: ModelSlot = ModelSlot.SUMMARY): Flow<String?> =
        runtimeState.deployStageMessage(slot)

    val deployProgress: Flow<Int> get() = deployProgress(ModelSlot.SUMMARY)
    val deployError: Flow<String?> get() = deployError(ModelSlot.SUMMARY)
    val deployStageMessage: Flow<String?> get() = deployStageMessage(ModelSlot.SUMMARY)

    suspend fun setDeployProgress(progress: Int, slot: ModelSlot = ModelSlot.SUMMARY) {
        runtimeState.setDeployProgress(slot, progress)
    }
    suspend fun setDeployError(error: String?, slot: ModelSlot = ModelSlot.SUMMARY) {
        runtimeState.setDeployError(slot, error)
    }
    suspend fun setDeployStageMessage(message: String?, slot: ModelSlot = ModelSlot.SUMMARY) {
        runtimeState.setDeployStageMessage(slot, message)
    }

    val webSearchEnabled: Flow<Boolean> = context.onDeviceLlmDataStore.data.map { it[WEB_SEARCH_ENABLED] ?: true }
    suspend fun setWebSearchEnabled(enabled: Boolean) {
        context.onDeviceLlmDataStore.edit { it[WEB_SEARCH_ENABLED] = enabled }
    }

    /** 后台预加载并尽量常驻 Main/Embedding（mmap/offload）；受 UI/热/内存/队列门控，默认关闭（1.4.7.17+）。 */
    val modelResidencyEnabled: Flow<Boolean> =
        context.onDeviceLlmDataStore.data.map { it[MODEL_RESIDENCY_ENABLED] ?: false }

    /**
     * 是否存在「始终端侧 × 配置 CPU 路径」的 Main 驻留需求（播客除外）。
     * 无需求时开关开着也不预热/不常驻。
     */
    val cpuResidencyConfigDemand: Flow<Boolean> =
        context.onDeviceLlmDataStore.data.map { prefs ->
            val openCl = prefs[DEVICE_OPENCL_SUPPORTED] ?: true
            val choiceByCap = AiCapability.entries.associateWith { resolveModelChoice(prefs, it) }
            val forcedByCap = AiCapability.entries.associateWith { cap ->
                ForcedBackendTier.coerce(prefs[forcedLevelCapabilityKey(cap)] ?: 0)
            }
            com.xmankevin.lightspot.data.llm.residency.ResidencyCpuDemandPolicy.hasCpuOnDeviceDemand(
                choiceByCapability = choiceByCap,
                forcedLevelByCapability = forcedByCap,
                openClSupported = openCl,
            )
        }

    suspend fun getCpuResidencyConfigDemand(): Boolean {
        ensureMigrated()
        return cpuResidencyConfigDemand.first()
    }

    suspend fun getModelResidencyEnabled(): Boolean {
        ensureMigrated()
        return context.onDeviceLlmDataStore.data.first()[MODEL_RESIDENCY_ENABLED] ?: false
    }

    suspend fun setModelResidencyEnabled(enabled: Boolean) {
        ensureMigrated()
        context.onDeviceLlmDataStore.edit { it[MODEL_RESIDENCY_ENABLED] = enabled }
    }

    /** Debug 构建下首页是否启用 AI 搜索（分区 + 排序）；Release 构建不读此键，逻辑上视为关闭 */
    val debugAiSemanticSearchEnabled: Flow<Boolean> = context.onDeviceLlmDataStore.data.map { it[DEBUG_AI_SEMANTIC_SEARCH_ENABLED] ?: true }
    suspend fun setDebugAiSemanticSearchEnabled(enabled: Boolean) {
        context.onDeviceLlmDataStore.edit { it[DEBUG_AI_SEMANTIC_SEARCH_ENABLED] = enabled }
    }

    /** 每能力端侧档位：0=自动，2=GPU(OpenCL)，3=CPU（旧存 1 读入归 CPU，见 [ForcedBackendTier.coerce]）。 */
    fun forcedLevelForCapability(capability: AiCapability): Flow<Int> =
        context.onDeviceLlmDataStore.data.map {
            ForcedBackendTier.coerce(it[forcedLevelCapabilityKey(capability)] ?: 0)
        }

    suspend fun getForcedLevelForCapability(capability: AiCapability): Int {
        ensureMigrated()
        return ForcedBackendTier.coerce(
            context.onDeviceLlmDataStore.data.first()[forcedLevelCapabilityKey(capability)] ?: 0,
        )
    }

    suspend fun setForcedLevelForCapability(capability: AiCapability, level: Int) {
        ensureMigrated()
        val v = ForcedBackendTier.coerce(level)
        context.onDeviceLlmDataStore.edit {
            if (v == 0) it.remove(forcedLevelCapabilityKey(capability)) else it[forcedLevelCapabilityKey(capability)] = v
        }
    }

    /** 供配置导出：全部能力的模型选择与端侧档位。 */
    suspend fun exportAllCapabilityModelChoices(): Map<String, String> {
        ensureMigrated()
        return AiCapability.entries.associate { it.key to getModelChoiceForCapability(it) }
    }

    suspend fun exportAllCapabilityForcedLevels(): Map<String, Int> {
        ensureMigrated()
        return AiCapability.entries.associate { it.key to getForcedLevelForCapability(it) }
    }

    fun cloudModelForCapability(capability: AiCapability): Flow<String?> =
        context.onDeviceLlmDataStore.data.map { prefs ->
            prefs[cloudModelCapabilityKey(capability)]?.takeIf {
                it == DeepSeekModel.V4_PRO || it == DeepSeekModel.V4_FLASH
            }
        }

    suspend fun getCloudModelForCapability(capability: AiCapability): String? {
        ensureMigrated()
        return context.onDeviceLlmDataStore.data.first()[cloudModelCapabilityKey(capability)]
            ?.takeIf { it == DeepSeekModel.V4_PRO || it == DeepSeekModel.V4_FLASH }
    }

    suspend fun setCloudModelForCapability(capability: AiCapability, modelId: String?) {
        ensureMigrated()
        val normalized = modelId?.takeIf { it == DeepSeekModel.V4_PRO || it == DeepSeekModel.V4_FLASH }
        context.onDeviceLlmDataStore.edit {
            if (normalized == null) it.remove(cloudModelCapabilityKey(capability))
            else it[cloudModelCapabilityKey(capability)] = normalized
        }
    }

    suspend fun exportAllCapabilityCloudModels(): Map<String, String> {
        ensureMigrated()
        return AiCapability.entries.mapNotNull { cap ->
            getCloudModelForCapability(cap)?.let { cap.key to it }
        }.toMap()
    }

    suspend fun getEncoderTuningCache(slot: ModelSlot, backend: String, isMainLitePath: Boolean = false): Int? {
        ensureMigrated()
        return runtimeState.getEncoderTuningCache(slot, backend, isMainLitePath)
    }

    /** 写入 OP_ENCODER_NUMBER 缓存（按槽位+后端+变体） */
    suspend fun setEncoderTuningCache(slot: ModelSlot, backend: String, value: Int, isMainLitePath: Boolean = false) {
        runtimeState.setEncoderTuningCache(slot, backend, value, isMainLitePath)
    }

    /** 各槽位上次加载成功的后端 */
    suspend fun getLastBackendForSlot(slot: ModelSlot): String? {
        ensureMigrated()
        return runtimeState.getLastBackendForSlot(slot)
    }

    suspend fun setLastBackendForSlot(slot: ModelSlot, backend: String) {
        runtimeState.setLastBackendForSlot(slot, backend)
    }

    // ── 设备级 OpenCL 支持 ──

    val openClSupported: Flow<Boolean> =
        context.onDeviceLlmDataStore.data.map { it[DEVICE_OPENCL_SUPPORTED] ?: true }

    val openClSupportKnown: Flow<Boolean> =
        context.onDeviceLlmDataStore.data.map { it.contains(DEVICE_OPENCL_SUPPORTED) }

    val openClProbeRaw: Flow<String?> =
        context.onDeviceLlmDataStore.data.map { it[DEVICE_OPENCL_PROBE_RAW] }

    suspend fun hasOpenClProbeResult(): Boolean =
        context.onDeviceLlmDataStore.data.first().contains(DEVICE_OPENCL_SUPPORTED)

    /** 未探测前默认 true（避免误藏选项）；探测后以落库为准。 */
    suspend fun getOpenClSupported(): Boolean =
        context.onDeviceLlmDataStore.data.first()[DEVICE_OPENCL_SUPPORTED] ?: true

    suspend fun getOpenClProbeRaw(): String? =
        context.onDeviceLlmDataStore.data.first()[DEVICE_OPENCL_PROBE_RAW]

    suspend fun setOpenClSupport(supported: Boolean, probeRaw: String) {
        context.onDeviceLlmDataStore.edit {
            it[DEVICE_OPENCL_SUPPORTED] = supported
            it[DEVICE_OPENCL_PROBE_RAW] = probeRaw
        }
    }

    /** 把所有能力里选了 GPU（OpenCL）的档位改为 CPU。 */
    suspend fun demoteOpenClCapabilityTiersToCpu(): Int {
        var changed = 0
        context.onDeviceLlmDataStore.edit { p ->
            for (cap in AiCapability.entries) {
                val key = forcedLevelCapabilityKey(cap)
                if (p[key] == ForcedBackendTier.GPU_OPENCL) {
                    p[key] = ForcedBackendTier.CPU
                    changed += 1
                }
            }
        }
        return changed
    }

    /** Embedding 全局档位若为 OpenCL 则改为 CPU。 */
    suspend fun persistCpuOnlyBackends() {
        ensureMigrated()
        context.onDeviceLlmDataStore.edit { p ->
            for (cap in AiCapability.entries) {
                p[forcedLevelCapabilityKey(cap)] = ForcedBackendTier.CPU
            }
            p[EMBEDDING_BACKEND_MODE] = EmbeddingBackendMode.CPU
        }
    }

    suspend fun demoteOpenClEmbeddingModeToCpu(): Boolean {
        var changed = false
        context.onDeviceLlmDataStore.edit { p ->
            if (normalizeEmbeddingBackendMode(p[EMBEDDING_BACKEND_MODE]) == EmbeddingBackendMode.OPENCL) {
                p[EMBEDDING_BACKEND_MODE] = EmbeddingBackendMode.CPU
                changed = true
            }
        }
        return changed
    }

    val hexagonSupported: Flow<Boolean> =
        context.onDeviceLlmDataStore.data.map { it[DEVICE_HEXAGON_SUPPORTED] ?: false }

    suspend fun getHexagonSupported(): Boolean =
        context.onDeviceLlmDataStore.data.first()[DEVICE_HEXAGON_SUPPORTED] ?: false

    suspend fun getHexagonProbeFingerprint(): String? =
        context.onDeviceLlmDataStore.data.first()[DEVICE_HEXAGON_FINGERPRINT]

    suspend fun getHexagonProbeRaw(): String? =
        context.onDeviceLlmDataStore.data.first()[DEVICE_HEXAGON_PROBE_RAW]

    suspend fun setHexagonSupport(supported: Boolean, probeRaw: String, fingerprint: String) {
        context.onDeviceLlmDataStore.edit {
            it[DEVICE_HEXAGON_SUPPORTED] = supported
            it[DEVICE_HEXAGON_PROBE_RAW] = probeRaw
            it[DEVICE_HEXAGON_FINGERPRINT] = fingerprint
        }
    }

    /** 探测不到 Hexagon 时，把已选的 Hexagon 档收成自动，避免菜单里没有这一项。 */
    suspend fun demoteHexagonSelectionsToAuto(): Int {
        var changed = 0
        context.onDeviceLlmDataStore.edit { p ->
            for (cap in AiCapability.entries) {
                val key = forcedLevelCapabilityKey(cap)
                if (p[key] == ForcedBackendTier.HEXAGON) {
                    p[key] = ForcedBackendTier.AUTO
                    changed += 1
                }
            }
            if (normalizeEmbeddingBackendMode(p[EMBEDDING_BACKEND_MODE]) == EmbeddingBackendMode.HEXAGON) {
                p[EMBEDDING_BACKEND_MODE] = EmbeddingBackendMode.AUTO
                changed += 1
            }
        }
        return changed
    }

    // ── 按功能的模型选择（始终端侧 / 无网络时端侧 / 不使用端侧 / 不运行）──
    val modelChoiceMultiSummary: Flow<String> = context.onDeviceLlmDataStore.data.map { resolveModelChoice(it, AiCapability.MULTI_SUMMARY) }
    val modelChoiceFavoriteSummary: Flow<String> = context.onDeviceLlmDataStore.data.map { resolveModelChoice(it, AiCapability.FAVORITE_SUMMARY) }
    val modelChoiceTranslation: Flow<String> = context.onDeviceLlmDataStore.data.map { resolveModelChoice(it, AiCapability.TRANSLATION) }
    val modelChoiceTopicClassify: Flow<String> = context.onDeviceLlmDataStore.data.map { resolveModelChoice(it, AiCapability.AI_TOPIC_CLASSIFY) }
    val modelChoiceSemanticSearch: Flow<String> = context.onDeviceLlmDataStore.data.map { resolveModelChoice(it, AiCapability.SEMANTIC_SEARCH) }
    val aiSearchOnDeviceVariant: Flow<String> = context.onDeviceLlmDataStore.data.map {
        it[AI_SEARCH_ON_DEVICE_VARIANT] ?: "embedding"
    }
    suspend fun getAiSearchOnDeviceVariant(): String =
        context.onDeviceLlmDataStore.data.map { it[AI_SEARCH_ON_DEVICE_VARIANT] ?: "embedding" }.first()
    suspend fun setAiSearchOnDeviceVariant(variant: String) {
        context.onDeviceLlmDataStore.edit { it[AI_SEARCH_ON_DEVICE_VARIANT] = variant }
    }
    val modelChoicePodcast: Flow<String> = context.onDeviceLlmDataStore.data.map { resolveModelChoice(it, AiCapability.PODCAST) }
    /** 与 modelChoicePodcast 绑定；已移除「仅合成语音端侧」选项，旧值视为 CLOUD_ONLY。 */
    val modelChoicePodcastTts: Flow<String> = modelChoicePodcast
    fun modelChoiceForCapability(capability: AiCapability): Flow<String> =
        context.onDeviceLlmDataStore.data.map { prefs -> resolveModelChoice(prefs, capability) }

    suspend fun getModelChoiceForCapability(capability: AiCapability): String {
        ensureMigrated()
        return resolveModelChoice(context.onDeviceLlmDataStore.data.first(), capability)
    }

    /** 7.1 持久化「上次 choice」：关闭（DISABLED）前的最后一次非 DISABLED choice，用于开关重新开启时恢复。 */
    suspend fun getLastModelChoiceForCapability(capability: AiCapability): String {
        ensureMigrated()
        return context.onDeviceLlmDataStore.data.first()[capabilityLastModelChoiceKey(capability)]
            ?: ModelChoice.CLOUD_ONLY
    }

    suspend fun setModelChoiceForCapability(capability: AiCapability, choice: String) {
        val previous = getModelChoiceForCapability(capability)
        val normalized = normalizeChoiceForCapability(capability, choice)
        context.onDeviceLlmDataStore.edit {
            it[capabilityModelChoiceKey(capability)] = normalized
            if (normalized != ModelChoice.DISABLED) {
                it[capabilityLastModelChoiceKey(capability)] = normalized
            }
            when (capability) {
                AiCapability.MULTI_SUMMARY -> it[MODEL_CHOICE_MULTI_SUMMARY] = normalized
                AiCapability.FAVORITE_SUMMARY -> it[MODEL_CHOICE_FAVORITE_SUMMARY] = normalized
                AiCapability.TRANSLATION -> it[MODEL_CHOICE_TRANSLATION] = normalized
                AiCapability.AI_TOPIC_CLASSIFY -> it[MODEL_CHOICE_TOPIC_CLASSIFY] = normalized
                AiCapability.SEMANTIC_SEARCH -> it[MODEL_CHOICE_SEMANTIC_SEARCH] = normalized
                AiCapability.PODCAST -> {
                    it[MODEL_CHOICE_PODCAST] = normalized
                    it[MODEL_CHOICE_PODCAST_TTS] = normalized
                }
                else -> { }
            }
        }
        val hooks = ProcessHooksGraph.runtime
        if (hooks?.isLlmTaskRouterInitialized() == true) {
            hooks.llmTaskRouter.updateModelChoiceSnapshot(capability, normalized)
        }
        if (hooks?.isLlmTaskRouterInitialized() == true || hooks?.isInferenceTaskCoordinatorInitialized() == true) {
            runCatching {
                ForegroundCapabilityLifecycle.onModelChoiceApplied(capability, previous, normalized)
            }.onFailure { error ->
                android.util.Log.w("OnDeviceLlmDataStore", "capability lifecycle failed: ${capability.key}", error)
            }
        }
    }

    val autoCleanMmapOnGarbage: Flow<Boolean> = context.onDeviceLlmDataStore.data.map { it[AUTO_CLEAR_MMAP_ON_GARBAGE] ?: true }
    suspend fun setAutoCleanMmapOnGarbage(enabled: Boolean) {
        context.onDeviceLlmDataStore.edit { it[AUTO_CLEAR_MMAP_ON_GARBAGE] = enabled }
    }

    internal fun normalizeEmbeddingBackendMode(raw: String?): String =
        EmbeddingBackendMode.normalize(raw)

    val embeddingBackendMode: Flow<String> =
        context.onDeviceLlmDataStore.data.map { prefs -> normalizeEmbeddingBackendMode(prefs[EMBEDDING_BACKEND_MODE]) }

    suspend fun getEmbeddingBackendMode(): String {
        ensureMigrated()
        return normalizeEmbeddingBackendMode(context.onDeviceLlmDataStore.data.first()[EMBEDDING_BACKEND_MODE])
    }

    suspend fun setEmbeddingBackendMode(mode: String) {
        context.onDeviceLlmDataStore.edit { it[EMBEDDING_BACKEND_MODE] = normalizeEmbeddingBackendMode(mode) }
    }

    /** 「前台继续预向量化」开关（默认 false）。 */
    val preVecForegroundAllowed: Flow<Boolean> =
        context.onDeviceLlmDataStore.data.map { it[PREVEC_FOREGROUND_ALLOWED] ?: false }

    suspend fun getPreVecForegroundAllowed(): Boolean =
        context.onDeviceLlmDataStore.data.first()[PREVEC_FOREGROUND_ALLOWED] ?: false

    suspend fun setPreVecForegroundAllowed(allowed: Boolean) {
        context.onDeviceLlmDataStore.edit { it[PREVEC_FOREGROUND_ALLOWED] = allowed }
    }

    // ── 播客相关：云侧音色 / 预留语速采样率（端侧朗读为系统 TTS） ──
    val podcastSingleVoice: Flow<String> = context.onDeviceLlmDataStore.data.map { it[PODCAST_SINGLE_VOICE] ?: "female" }
    suspend fun setPodcastSingleVoice(voice: String) {
        context.onDeviceLlmDataStore.edit { it[PODCAST_SINGLE_VOICE] = voice }
    }
    val podcastDualHostVoice: Flow<String> = context.onDeviceLlmDataStore.data.map { it[PODCAST_DUAL_HOST_VOICE] ?: "female" }
    suspend fun setPodcastDualHostVoice(voice: String) {
        context.onDeviceLlmDataStore.edit { it[PODCAST_DUAL_HOST_VOICE] = voice }
    }
    val podcastDualGuestVoice: Flow<String> = context.onDeviceLlmDataStore.data.map { it[PODCAST_DUAL_GUEST_VOICE] ?: "male" }
    suspend fun setPodcastDualGuestVoice(voice: String) {
        context.onDeviceLlmDataStore.edit { it[PODCAST_DUAL_GUEST_VOICE] = voice }
    }
    val ttsSpeedRatio: Flow<Float> = context.onDeviceLlmDataStore.data.map { (it[TTS_SPEED_RATIO] ?: "1.0").toFloatOrNull() ?: 1.0f }
    suspend fun setTtsSpeedRatio(ratio: Float) {
        context.onDeviceLlmDataStore.edit { it[TTS_SPEED_RATIO] = ratio.coerceIn(0.5f, 2.0f).toString() }
    }
    val ttsSampleRate: Flow<Int> = context.onDeviceLlmDataStore.data.map { it[TTS_SAMPLE_RATE] ?: 24000 }
    suspend fun setTtsSampleRate(rate: Int) {
        context.onDeviceLlmDataStore.edit { it[TTS_SAMPLE_RATE] = rate.coerceIn(8000, 48000) }
    }

    /**
     * 仅清除主模型路径与部署状态（不含 Main Lite 辅助）。
     * 与 [cleanupMainModelOnly] 配套：删除 Main 模型目录后调用。
     */
    suspend fun clearMainModelState(slot: ModelSlot) {
        runtimeState.clearSlotRuntime(slot)
        context.onDeviceLlmDataStore.edit { p ->
            p.remove(slotPath(slot))
            p.remove(slotName(slot))
            p.remove(slotSize(slot))
            p.remove(slotDeployed(slot))
            p.remove(slotDeployedAt(slot))
            p.remove(slotDeployProgress(slot))
            p.remove(slotDeployError(slot))
            p.remove(slotDeployStageMessage(slot))
            p.remove(lastBackendForSlot(slot))
        }
    }

    /** 清除单个槽位的模型数据（含 Main Lite） */
    suspend fun clearSlot(slot: ModelSlot) {
        runtimeState.clearSlotRuntime(slot)
        context.onDeviceLlmDataStore.edit { p ->
            p.remove(slotPath(slot))
            p.remove(slotName(slot))
            p.remove(slotSize(slot))
            p.remove(slotDeployed(slot))
            p.remove(slotDeployedAt(slot))
            p.remove(slotDeployProgress(slot))
            p.remove(slotDeployError(slot))
            p.remove(slotDeployStageMessage(slot))
            if (slot != ModelSlot.EMBED) {
                p.remove(slotMainLitePath(slot))
                p.remove(slotMainLiteName(slot))
                p.remove(slotMainLiteDeployed(slot))
                p.remove(slotMainLiteDeployProgress(slot))
                p.remove(slotMainLiteDeployStageMessage(slot))
            }
        }
    }

    /** 清除所有槽位的部署状态（路径、已部署标记等），保留模型选择等设置。需重新导入模型。 */
    suspend fun clearAllDeploymentState() {
        runtimeState.clearAllRuntime()
        context.onDeviceLlmDataStore.edit { prefs ->
            for (slot in ModelSlot.entries) {
                prefs.remove(slotPath(slot))
                prefs.remove(slotName(slot))
                prefs.remove(slotSize(slot))
                prefs.remove(slotDeployed(slot))
                prefs.remove(slotDeployedAt(slot))
                prefs.remove(slotDeployProgress(slot))
                prefs.remove(slotDeployError(slot))
                prefs.remove(slotDeployStageMessage(slot))
                if (slot != ModelSlot.EMBED) {
                    prefs.remove(slotMainLitePath(slot))
                    prefs.remove(slotMainLiteName(slot))
                    prefs.remove(slotMainLiteDeployed(slot))
                    prefs.remove(slotMainLiteDeployProgress(slot))
                    prefs.remove(slotMainLiteDeployStageMessage(slot))
                }
            }
        }
    }

    /** 清除所有槽位的模型数据和全局设置 */
    suspend fun clear() {
        runtimeState.clearAllRuntime()
        context.onDeviceLlmDataStore.edit { prefs ->
            for (slot in ModelSlot.entries) {
                prefs.remove(slotPath(slot))
                prefs.remove(slotName(slot))
                prefs.remove(slotSize(slot))
                prefs.remove(slotDeployed(slot))
                prefs.remove(slotDeployedAt(slot))
                prefs.remove(slotDeployProgress(slot))
                prefs.remove(slotDeployError(slot))
                prefs.remove(slotDeployStageMessage(slot))
            }
            prefs.remove(WEB_SEARCH_ENABLED)
            prefs.remove(MODEL_CHOICE_MULTI_SUMMARY)
            prefs.remove(MODEL_CHOICE_FAVORITE_SUMMARY)
            prefs.remove(MODEL_CHOICE_TRANSLATION)
            AiCapability.entries.forEach { cap ->
                prefs.remove(capabilityModelChoiceKey(cap))
                prefs.remove(forcedLevelCapabilityKey(cap))
            }
            prefs.remove(BOCHA_REMAINING)
            prefs.remove(SERPER_REMAINING)
            prefs.remove(PODCAST_SINGLE_VOICE)
            prefs.remove(PODCAST_DUAL_HOST_VOICE)
            prefs.remove(PODCAST_DUAL_GUEST_VOICE)
            prefs.remove(TTS_SPEED_RATIO)
            prefs.remove(TTS_SAMPLE_RATE)
            prefs.remove(MODEL_RESIDENCY_ENABLED)
        }
    }
}
