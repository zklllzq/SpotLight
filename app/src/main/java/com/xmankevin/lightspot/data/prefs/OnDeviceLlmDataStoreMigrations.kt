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

/** 旧版 variant 字符串（如 `main_lite`）→ [OnDeviceLlmVariant] 常量。 */
internal fun OnDeviceLlmDataStore.normalizeLegacyVariantPreference(raw: String): String =
    OnDeviceLlmVariant.forceMain(raw)

/**
 * legacy read_later_organize → home_inbox_triage：model choice + variant 须在 v14305 默认 MAIN 之前写入。
 */
internal suspend fun OnDeviceLlmDataStore.migrateLegacyReadLaterOrganizeChoiceAndVariantIfNeeded() {
    val prefs = context.onDeviceLlmDataStore.data.first()
    val inbox = AiCapability.HOME_INBOX_TRIAGE
    val hasChoiceOrVariant = prefs[OnDeviceLlmDataStore.LEGACY_CAPABILITY_READ_LATER_ORGANIZE] != null ||
        prefs[OnDeviceLlmDataStore.LEGACY_VARIANT_READ_LATER_ORGANIZE] != null
    if (!hasChoiceOrVariant) return
    context.onDeviceLlmDataStore.edit { p ->
        prefs[OnDeviceLlmDataStore.LEGACY_CAPABILITY_READ_LATER_ORGANIZE]?.let { legacy ->
            if (p[OnDeviceLlmDataStore.capabilityModelChoiceKey(inbox)] == null) {
                p[OnDeviceLlmDataStore.capabilityModelChoiceKey(inbox)] = legacy
            }
            p.remove(OnDeviceLlmDataStore.LEGACY_CAPABILITY_READ_LATER_ORGANIZE)
        }
        prefs[OnDeviceLlmDataStore.LEGACY_VARIANT_READ_LATER_ORGANIZE]?.let { legacy ->
            val normalized = normalizeLegacyVariantPreference(legacy)
            p[OnDeviceLlmDataStore.variantCapabilityKey(inbox)] = normalized
            MergedCapabilityGroups.groupIdFor(inbox)?.let { gid ->
                p[OnDeviceLlmDataStore.variantGroupKey(gid)] = normalized
            }
            p.remove(OnDeviceLlmDataStore.LEGACY_VARIANT_READ_LATER_ORGANIZE)
        }
    }
}

/**
 * legacy read_later_organize forced_level → home_inbox_triage：须在 tier 迁移之后 map L1–L5 → 0–3。
 */
internal suspend fun OnDeviceLlmDataStore.migrateLegacyReadLaterOrganizeForcedLevelIfNeeded() {
    val prefs = context.onDeviceLlmDataStore.data.first()
    if (prefs[OnDeviceLlmDataStore.LEGACY_READ_LATER_ORGANIZE_MIGRATED] == true) return
    val inbox = AiCapability.HOME_INBOX_TRIAGE
    val hasLegacy = prefs[OnDeviceLlmDataStore.LEGACY_CAPABILITY_READ_LATER_ORGANIZE] != null ||
        prefs[OnDeviceLlmDataStore.LEGACY_FORCED_LEVEL_READ_LATER_ORGANIZE] != null ||
        prefs[OnDeviceLlmDataStore.LEGACY_VARIANT_READ_LATER_ORGANIZE] != null
    if (!hasLegacy) {
        context.onDeviceLlmDataStore.edit { it[OnDeviceLlmDataStore.LEGACY_READ_LATER_ORGANIZE_MIGRATED] = true }
        return
    }
    context.onDeviceLlmDataStore.edit { p ->
        val legacyForced = prefs[OnDeviceLlmDataStore.LEGACY_FORCED_LEVEL_READ_LATER_ORGANIZE]
        if (legacyForced != null) {
            if (p[OnDeviceLlmDataStore.forcedLevelCapabilityKey(inbox)] == null) {
                p[OnDeviceLlmDataStore.forcedLevelCapabilityKey(inbox)] = mapLegacyForcedLevelToTierV14305(legacyForced)
            }
            p -= OnDeviceLlmDataStore.LEGACY_FORCED_LEVEL_READ_LATER_ORGANIZE
        }
        p[OnDeviceLlmDataStore.LEGACY_READ_LATER_ORGANIZE_MIGRATED] = true
    }
}

/**
 * 将 legacy `article_relevance_now` / `article_change_delta` 键 copy 到 `article_quick_read`
 *（quick_read 缺失时），然后 remove legacy 键。
 */
internal suspend fun OnDeviceLlmDataStore.migrateLegacyArticleInsightCapabilitiesIntoQuickReadIfNeeded() {
    val prefs = context.onDeviceLlmDataStore.data.first()
    if (prefs[OnDeviceLlmDataStore.LEGACY_ARTICLE_INSIGHT_CAPS_MIGRATED] == true) return
    val target = AiCapability.ARTICLE_QUICK_READ
    val legacyChoiceKeys = listOf(
        OnDeviceLlmDataStore.LEGACY_CAPABILITY_ARTICLE_RELEVANCE_NOW,
        OnDeviceLlmDataStore.LEGACY_CAPABILITY_ARTICLE_CHANGE_DELTA,
    )
    val legacyForcedKeys = listOf(
        OnDeviceLlmDataStore.LEGACY_FORCED_LEVEL_ARTICLE_RELEVANCE_NOW,
        OnDeviceLlmDataStore.LEGACY_FORCED_LEVEL_ARTICLE_CHANGE_DELTA,
    )
    val hasLegacy = legacyChoiceKeys.any { prefs[it] != null } || legacyForcedKeys.any { prefs[it] != null }
    if (!hasLegacy) {
        context.onDeviceLlmDataStore.edit { it[OnDeviceLlmDataStore.LEGACY_ARTICLE_INSIGHT_CAPS_MIGRATED] = true }
        return
    }
    context.onDeviceLlmDataStore.edit { p ->
        for (legacyKey in legacyChoiceKeys) {
            prefs[legacyKey]?.let { legacy ->
                if (p[OnDeviceLlmDataStore.capabilityModelChoiceKey(target)] == null) {
                    p[OnDeviceLlmDataStore.capabilityModelChoiceKey(target)] = legacy
                }
                p.remove(legacyKey)
            }
        }
        for (legacyKey in legacyForcedKeys) {
            prefs[legacyKey]?.let { legacy ->
                if (p[OnDeviceLlmDataStore.forcedLevelCapabilityKey(target)] == null) {
                    p[OnDeviceLlmDataStore.forcedLevelCapabilityKey(target)] = mapLegacyForcedLevelToTierV14305(legacy)
                }
                p.remove(legacyKey)
            }
        }
        p[OnDeviceLlmDataStore.LEGACY_ARTICLE_INSIGHT_CAPS_MIGRATED] = true
    }
}

/** 移除已合并到「AI 分流」的旧能力独立键（幂等；首次遇到即静默清理，读取路径正常回落到分流能力配置）。 */
internal suspend fun OnDeviceLlmDataStore.stripLegacyAnomalyAlertCapabilityKeyIfNeeded() {
    val prefs = context.onDeviceLlmDataStore.data.first()
    if (prefs[OnDeviceLlmDataStore.LEGACY_CAPABILITY_HOME_ANOMALY_ALERT] == null) return
    context.onDeviceLlmDataStore.edit { p ->
        p.remove(OnDeviceLlmDataStore.LEGACY_CAPABILITY_HOME_ANOMALY_ALERT)
    }
}

/** 移除全局「强制端侧运行模式」与自定义顺序（1.4.3 起改按能力档位）。 */
internal suspend fun OnDeviceLlmDataStore.stripLegacyDebugForcedPrefsIfNeeded() {
    val prefs = context.onDeviceLlmDataStore.data.first()
    if (prefs[OnDeviceLlmDataStore.LEGACY_DEBUG_FORCED_PREFS_STRIPPED] == true) return
    context.onDeviceLlmDataStore.edit { p ->
        p.remove(OnDeviceLlmDataStore.DEBUG_FORCED_LEVEL)
        p.remove(OnDeviceLlmDataStore.CUSTOM_LEVEL_ORDER)
        p.remove(OnDeviceLlmDataStore.LEGACY_SAVED_FORCED)
        p[OnDeviceLlmDataStore.LEGACY_DEBUG_FORCED_PREFS_STRIPPED] = true
    }
}

/** 移除已废弃的 TTS 模型槽位偏好及磁盘目录 `on_device_llm_models/tts`（端侧播客仅系统 TTS）。 */
internal suspend fun OnDeviceLlmDataStore.stripTtsModelSlotIfNeeded() {
    val prefs = context.onDeviceLlmDataStore.data.first()
    if (prefs[OnDeviceLlmDataStore.TTS_MODEL_SLOT_STRIPPED_V1] == true) return
    val slot = ModelSlot.TTS
    context.onDeviceLlmDataStore.edit { p ->
        p.remove(OnDeviceLlmDataStore.slotPath(slot))
        p.remove(OnDeviceLlmDataStore.slotName(slot))
        p.remove(OnDeviceLlmDataStore.slotSize(slot))
        p.remove(OnDeviceLlmDataStore.slotDeployed(slot))
        p.remove(OnDeviceLlmDataStore.slotDeployedAt(slot))
        p.remove(OnDeviceLlmDataStore.slotDeployProgress(slot))
        p.remove(OnDeviceLlmDataStore.slotDeployError(slot))
        p.remove(OnDeviceLlmDataStore.slotDeployStageMessage(slot))
        p.remove(OnDeviceLlmDataStore.lastBackendForSlot(slot))
        p.remove(OnDeviceLlmDataStore.slotMainLitePath(slot))
        p.remove(OnDeviceLlmDataStore.slotMainLiteName(slot))
        p.remove(OnDeviceLlmDataStore.slotMainLiteDeployed(slot))
        p.remove(OnDeviceLlmDataStore.slotMainLiteDeployProgress(slot))
        p.remove(OnDeviceLlmDataStore.slotMainLiteDeployStageMessage(slot))
        // 旧键名（TTS 槽位已废弃，一并清理历史 draft/draft_lite 键名）
        for (suf in listOf("draft", "draft_lite", "main_lite")) {
            p.remove(stringPreferencesKey("${slot.prefix}_${suf}_path"))
            p.remove(stringPreferencesKey("${slot.prefix}_${suf}_name"))
            p.remove(stringPreferencesKey("${slot.prefix}_${suf}_deployed"))
            p.remove(intPreferencesKey("${slot.prefix}_${suf}_deploy_progress"))
            p.remove(stringPreferencesKey("${slot.prefix}_${suf}_deploy_stage_message"))
        }
        p.remove(booleanPreferencesKey("${slot.prefix}_draft_usable_as_main"))
        p[OnDeviceLlmDataStore.TTS_MODEL_SLOT_STRIPPED_V1] = true
    }
    runCatching {
        File(File(context.filesDir, "on_device_llm_models"), slot.prefix).deleteRecursively()
    }
}

/** 1.4.6.18：移除 Vulkan 档，五档/四档 forced 与 embedding vulkan 归一为四档 + OpenCL。 */
internal suspend fun OnDeviceLlmDataStore.applyRemoveVulkanTierMigrationV14618() {
    if (context.onDeviceLlmDataStore.data.first()[OnDeviceLlmMigrationFlags.TIER_MIGRATION_V14618_NO_VULKAN_DONE] == true) return
    val v14617Done = context.onDeviceLlmDataStore.data.first()[OnDeviceLlmMigrationFlags.TIER_MIGRATION_V14617_DONE] == true
    context.onDeviceLlmDataStore.edit { p ->
        for (cap in AiCapability.entries) {
            val k = OnDeviceLlmDataStore.forcedLevelCapabilityKey(cap)
            val v = p[k] ?: continue
            val nv = ForcedBackendTier.migrateStoredTierToFourTier(v, v14617Done)
            if (nv == 0) p.remove(k) else p[k] = nv
        }
        if (p[OnDeviceLlmDataStore.EMBEDDING_BACKEND_MODE]?.trim()?.lowercase() == "vulkan") {
            p[OnDeviceLlmDataStore.EMBEDDING_BACKEND_MODE] = EmbeddingBackendMode.OPENCL
        }
        p[OnDeviceLlmMigrationFlags.TIER_MIGRATION_V14618_NO_VULKAN_DONE] = true
    }
}

/** 1.4.7.16：NPU 档→CPU；Main Lite variant→MAIN 并删 main_lite 目录。 */
internal suspend fun OnDeviceLlmDataStore.applyNpuAndMainLiteRemovalV14716() {
    if (context.onDeviceLlmDataStore.data.first()[OnDeviceLlmMigrationFlags.V14716_NPU_MAINLITE_REMOVED] == true) return
    context.onDeviceLlmDataStore.edit { p ->
        for (cap in AiCapability.entries) {
            val k = OnDeviceLlmDataStore.forcedLevelCapabilityKey(cap)
            val v = p[k] ?: continue
            val nv = ForcedBackendTier.coerce(v)
            if (nv == ForcedBackendTier.AUTO) p.remove(k) else p[k] = nv
            p[OnDeviceLlmDataStore.variantCapabilityKey(cap)] = OnDeviceLlmVariant.MAIN
        }
        for (gid in MergedCapabilityGroups.byId.keys) {
            p[OnDeviceLlmDataStore.variantGroupKey(gid)] = OnDeviceLlmVariant.MAIN
        }
        if (p[OnDeviceLlmDataStore.EMBEDDING_BACKEND_MODE]?.trim()?.lowercase() == EmbeddingBackendMode.NPU) {
            p[OnDeviceLlmDataStore.EMBEDDING_BACKEND_MODE] = EmbeddingBackendMode.CPU
        }
        val slot = ModelSlot.SUMMARY
        p.remove(OnDeviceLlmDataStore.slotMainLitePath(slot))
        p.remove(OnDeviceLlmDataStore.slotMainLiteName(slot))
        p.remove(OnDeviceLlmDataStore.slotMainLiteDeployed(slot))
        p.remove(OnDeviceLlmDataStore.slotMainLiteDeployProgress(slot))
        p.remove(OnDeviceLlmDataStore.slotMainLiteDeployStageMessage(slot))
        p[OnDeviceLlmMigrationFlags.V14716_NPU_MAINLITE_REMOVED] = true
    }
    File(File(context.filesDir, "on_device_llm_models"), "summary/main_lite").deleteRecursively()
}

internal suspend fun OnDeviceLlmDataStore.applyCpuResidencyDefaultsV14717() {
    if (context.onDeviceLlmDataStore.data.first()[OnDeviceLlmMigrationFlags.V14717_CPU_RESIDENCY_MIGRATED] == true) return
    context.onDeviceLlmDataStore.edit { p ->
        p[OnDeviceLlmDataStore.MODEL_RESIDENCY_ENABLED] = false
        p.remove(OnDeviceLlmDataStore.NPU_GARBAGE_COUNT_PERSISTENT)
        p.remove(OnDeviceLlmDataStore.NPU_GARBAGE_LAST_TIMESTAMP)
        p.remove(OnDeviceLlmDataStore.NPU_GARBAGE_MNN_VERSION)
        p.remove(OnDeviceLlmDataStore.DEBUG_NPU_TUNING_ENABLED)
        p.remove(OnDeviceLlmDataStore.NPU_FIRST_LOAD_TUNING_ALLOWED)
        p[OnDeviceLlmMigrationFlags.V14717_CPU_RESIDENCY_MIGRATED] = true
    }
    runCatching {
        com.xmankevin.lightspot.data.llm.residency.ResidencyRetryUnloadPolicy.deleteNpuMmapBuckets(
            File(context.filesDir, "mnn_data"),
        )
    }
}

/**
 * 设置库里旧 NPU 功能写下的键：设置页「模型能否用 NPU」探测（按槽位）、NPU 调优开关、NPU 垃圾计数。
 * 1.4.7.17 只删过一次调优 / 计数键，之后旧版本仍会重新写入，所以 1.4.9.07 按键名再收一次。
 */
private fun legacyNpuSettingsKeyNames(): Set<String> =
    ModelSlot.entries.flatMap { slot ->
        listOf(
            "${slot.prefix}_npu_supported",
            "${slot.prefix}_npu_probe_fingerprint",
            "${slot.prefix}_npu_unsupported_reason",
        )
    }.toSet() + setOf(
        OnDeviceLlmDataStore.DEBUG_NPU_TUNING_ENABLED.name,
        OnDeviceLlmDataStore.NPU_FIRST_LOAD_TUNING_ALLOWED.name,
        OnDeviceLlmDataStore.NPU_GARBAGE_COUNT_PERSISTENT.name,
        OnDeviceLlmDataStore.NPU_GARBAGE_LAST_TIMESTAMP.name,
        OnDeviceLlmDataStore.NPU_GARBAGE_MNN_VERSION.name,
    )

/** 1.4.9.07：设置库或运行态库是否还残留旧 NPU 键。 */
internal suspend fun OnDeviceLlmDataStore.hasLegacyNpuKeys(): Boolean {
    val names = legacyNpuSettingsKeyNames()
    return context.onDeviceLlmDataStore.data.first().asMap().keys.any { it.name in names } ||
        runtimeState.hasLegacyNpuGarbageKeys()
}

/** 1.4.9.07：删除设置库与运行态库里的旧 NPU 键；返回删除的键数。 */
internal suspend fun OnDeviceLlmDataStore.removeLegacyNpuKeys(): Int {
    val names = legacyNpuSettingsKeyNames()
    var removed = 0
    context.onDeviceLlmDataStore.edit { p ->
        p.asMap().keys.filter { it.name in names }.forEach { key ->
            p.remove(key)
            removed++
        }
    }
    return removed + runtimeState.removeLegacyNpuGarbageKeys()
}

/** 1.4.6.17：已存 forced_level 从四档映射到五档（幂等）。 */
internal suspend fun OnDeviceLlmDataStore.applyTierMigrationV14617() {
    if (context.onDeviceLlmDataStore.data.first()[OnDeviceLlmMigrationFlags.TIER_MIGRATION_V14617_DONE] == true) return
    context.onDeviceLlmDataStore.edit { p ->
        for (cap in AiCapability.entries) {
            val k = OnDeviceLlmDataStore.forcedLevelCapabilityKey(cap)
            val v = p[k] ?: continue
            if (v == 0) continue
            val nv = ForcedBackendTier.mapFourTierToFive(v)
            if (nv == 0) p.remove(k) else p[k] = nv
        }
        p[OnDeviceLlmMigrationFlags.TIER_MIGRATION_V14617_DONE] = true
    }
}

/** 1.4.3.05：L1–L5 → 0–3 三档、summary_draft→main_lite、删 draft_lite 与 use_lookahead、缺省 variant=MAIN。 */
internal suspend fun OnDeviceLlmDataStore.applyTierSlotMigrationV14305() {
    if (context.onDeviceLlmDataStore.data.first()[OnDeviceLlmMigrationFlags.TIER_SLOT_MIGRATION_V14305_DONE] == true) return
    context.onDeviceLlmDataStore.edit { p ->
        for (cap in AiCapability.entries) {
            val k = OnDeviceLlmDataStore.forcedLevelCapabilityKey(cap)
            val v = p[k] ?: continue
            val nv = mapLegacyForcedLevelToTierV14305(v)
            if (nv == 0) p.remove(k) else p[k] = nv
        }
        fun sk(prefix: String, suffix: String) = stringPreferencesKey("${prefix}_$suffix")
        fun ik(prefix: String, suffix: String) = intPreferencesKey("${prefix}_$suffix")
        val prefix = ModelSlot.SUMMARY.prefix
        if (p[sk(prefix, "main_lite_path")] == null) p[sk(prefix, "draft_path")]?.let { p[sk(prefix, "main_lite_path")] = it }
        if (p[sk(prefix, "main_lite_name")] == null) p[sk(prefix, "draft_name")]?.let { p[sk(prefix, "main_lite_name")] = it }
        if (p[sk(prefix, "main_lite_deployed")] == null) p[sk(prefix, "draft_deployed")]?.let { p[sk(prefix, "main_lite_deployed")] = it }
        if (p[ik(prefix, "main_lite_deploy_progress")] == null) {
            p[ik(prefix, "draft_deploy_progress")]?.let { p[ik(prefix, "main_lite_deploy_progress")] = it }
        }
        if (p[sk(prefix, "main_lite_deploy_stage_message")] == null) {
            p[sk(prefix, "draft_deploy_stage_message")]?.let { p[sk(prefix, "main_lite_deploy_stage_message")] = it }
        }
        p.remove(sk(prefix, "draft_path"))
        p.remove(sk(prefix, "draft_name"))
        p.remove(sk(prefix, "draft_deployed"))
        p.remove(ik(prefix, "draft_deploy_progress"))
        p.remove(sk(prefix, "draft_deploy_stage_message"))
        p.remove(sk(prefix, "draft_lite_path"))
        p.remove(sk(prefix, "draft_lite_name"))
        p.remove(sk(prefix, "draft_lite_deployed"))
        p.remove(ik(prefix, "draft_lite_deploy_progress"))
        p.remove(sk(prefix, "draft_lite_deploy_stage_message"))
        p.remove(booleanPreferencesKey("${prefix}_draft_usable_as_main"))
        p.remove(OnDeviceLlmDataStore.USE_LOOKAHEAD)
        for (cap in AiCapability.entries) {
            if (p[OnDeviceLlmDataStore.variantCapabilityKey(cap)] == null) p[OnDeviceLlmDataStore.variantCapabilityKey(cap)] = OnDeviceLlmVariant.MAIN
        }
        for (groupId in MergedCapabilityGroups.byId.keys) {
            if (p[OnDeviceLlmDataStore.variantGroupKey(groupId)] == null) p[OnDeviceLlmDataStore.variantGroupKey(groupId)] = OnDeviceLlmVariant.MAIN
        }
        p[OnDeviceLlmMigrationFlags.TIER_SLOT_MIGRATION_V14305_DONE] = true
    }
    runCatching {
        val root = File(File(context.filesDir, "on_device_llm_models"), ModelSlot.SUMMARY.prefix)
        File(root, "draft_lite").takeIf { it.exists() }?.deleteRecursively()
    }
}
