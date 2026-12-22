package com.xmankevin.lightspot.test.guard

import com.xmankevin.lightspot.data.prefs.ExportedInboxTriage
import com.xmankevin.lightspot.data.prefs.InboxTriageHeapRecord
import com.xmankevin.lightspot.data.prefs.InboxTriageHomeSnapshotHeader
import com.xmankevin.lightspot.data.prefs.InboxTriageUserRulesBlob
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.descriptors.elementNames
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 分流库（`InboxTriageDataStore`）每个落盘的命名空间 / 状态行、每个 JSON 行里的每个字段，都必须二选一：
 * 进个人配置导出（`inbox_triage` 下的字段，且导出写、导入读、写库三处都接上），或在下面登记不导出的理由。
 * 新增键 / 字段没登记即红；登记了但代码里已没有也红。禁止为变绿把字段塞进不导出名单而不写理由。
 */
class InboxTriageConfigExportCoverageGuardTest {

    /** 导出字段：`inbox_triage` 下的 JSON 名 → 导出模型属性名、导入暂存字段名。 */
    private data class ExportField(val serialName: String, val property: String, val stateField: String)

    private val fields = listOf(
        ExportField("done_links", "doneLinks", "inboxDoneLinks"),
        ExportField("buckets", "buckets", "inboxBuckets"),
        ExportField("anomaly_alerts", "anomalyAlerts", "inboxAnomalyAlerts"),
        ExportField("heap_merge_rules", "heapMergeRules", "inboxHeapMergeRules"),
        ExportField("ignored_surge_topics", "ignoredSurgeTopics", "inboxIgnoredSurgeTopics"),
        ExportField("ignored_surge_seeds", "ignoredSurgeSeeds", "inboxIgnoredSurgeSeeds"),
        ExportField("followed_heap_titles", "followedHeapTitles", "inboxFollowedHeapTitles"),
        ExportField("member_placements", "memberPlacements", "inboxMemberPlacements"),
        ExportField("locked_heap_titles", "lockedHeapTitles", "inboxLockedHeapTitles"),
        ExportField("heaps", "heaps", "inboxHeaps"),
        ExportField("home_list_mode", "homeListMode", "inboxListMode"),
        ExportField("label_by_link", "labelByLink", "inboxLabelByLink"),
    ).associateBy { it.serialName }

    /** 落盘命名空间 / 状态行 → 承载它的导出字段。 */
    private val exportedKeys = mapOf(
        "inbox_triage_done_links" to listOf("done_links"),
        "inbox_triage_bucket_items" to listOf("buckets"),
        "inbox_triage_home_snapshot" to listOf("buckets", "anomaly_alerts"),
        "inbox_triage_heaps" to listOf("heaps"),
        "inbox_triage_label_by_link" to listOf("label_by_link"),
        "inbox_triage_user_rules" to listOf(
            "heap_merge_rules",
            "ignored_surge_topics",
            "ignored_surge_seeds",
            "followed_heap_titles",
            "member_placements",
            "locked_heap_titles",
        ),
        "inbox_triage_home_list_mode" to listOf("home_list_mode"),
    )

    /** 落盘键 → 不导出的理由。 */
    private val notExportedKeys = mapOf(
        "inbox_triage_run_pending" to "运行中标记：上一轮分流没收尾才为 true，换机后无意义",
        "inbox_triage_last_candidate_key" to "候选集指纹：由当前资讯派生，导入后按新资讯重算",
        "inbox_triage_full_rerun_pending" to "清理后第一次切到 AI 列表才消费的完整分流记号，换机后不应自动整表替换",
        "inbox_triage_evidence_time_parse_rev" to "本机证据时间解析版本号：导入的证据按本机版本重算，不随配置走",
    )

    /** JSON 键里的字段 → 导出字段，或以 `-` 开头的不导出理由。 */
    private val blobFields: Map<SerialDescriptor, Map<String, String>> = mapOf(
        InboxTriageHomeSnapshotHeader.serializer().descriptor to mapOf(
            "bucketOrder" to "buckets",
            "anomalyAlerts" to "anomaly_alerts",
            "snapshotFormat" to "-格式号：导入时按落库后有没有分组重算",
        ),
        InboxTriageHeapRecord.serializer().descriptor to mapOf(
            "heapId" to "heaps",
            "title" to "heaps",
            "members" to "heaps",
        ),
        InboxTriageUserRulesBlob.serializer().descriptor to mapOf(
            "merges" to "heap_merge_rules",
            "ignoredSurgeTopics" to "ignored_surge_topics",
            "ignoredSurgeSeeds" to "ignored_surge_seeds",
            "followedHeapTitles" to "followed_heap_titles",
            "memberPlacements" to "member_placements",
            "lockedHeapTitles" to "locked_heap_titles",
        ),
    )

    @Test
    fun everyStoreKey_isExportedOrDeclaredNotExported() {
        val src = SourceGuard.read("data/prefs/InboxTriageDataStore.kt")
        val declared = Regex("""const val (?:NS|ROW)_\w+ = "([a-z0-9_]+)"""").findAll(src).map { it.groupValues[1] }.toSet()
        assertTrue("没扫到分流库的命名空间 / 状态行，锚点失效", declared.size >= 10)
        assertEquals(
            "分流库的键必须逐一登记为导出或不导出（新增 / 删除键都要改这里）",
            declared,
            exportedKeys.keys + notExportedKeys.keys,
        )
        assertTrue(exportedKeys.keys.intersect(notExportedKeys.keys).isEmpty())
        notExportedKeys.forEach { (key, reason) -> assertTrue("$key 必须写不导出理由", reason.isNotBlank()) }
    }

    @Test
    fun exportFields_matchExportModel_bothWays() {
        val modelFields = ExportedInboxTriage.serializer().descriptor.elementNames.toSet()
        assertEquals("导出模型字段与登记表不一致", modelFields, fields.keys)
        assertEquals(
            "每个导出字段都要有落盘键来源",
            fields.keys,
            exportedKeys.values.flatten().toSet(),
        )
    }

    @Test
    fun jsonBlobFields_areExportedOrDeclaredNotExported() {
        blobFields.forEach { (descriptor, mapping) ->
            assertEquals(
                "${descriptor.serialName} 的字段必须逐一登记",
                descriptor.elementNames.toSet(),
                mapping.keys,
            )
            mapping.forEach { (name, target) ->
                if (target.startsWith("-")) {
                    assertTrue("${descriptor.serialName}.$name 必须写不导出理由", target.length > 1)
                } else {
                    assertTrue("${descriptor.serialName}.$name 指向未登记的导出字段 $target", target in fields)
                }
            }
        }
    }

    @Test
    fun everyExportField_isWrittenOnExport_readOnImport_andApplied() {
        val export = SourceGuard.read("data/prefs/ConfigExportImport.kt")
        val exportBlock = com.xmankevin.lightspot.test.guard.KotlinAst.functionTail(export, "exportInboxTriageForConfig")
        val handlers = SourceGuard.read("data/prefs/ConfigImportAiHandlers.kt")
        val handler = handlers.substringAfter("ConfigImportKeyHandler(\"inbox_triage\")")
            .substringBefore("ConfigImportKeyHandler(\"ai_user_profile\")")
        val stream = SourceGuard.read("data/prefs/ConfigExportImportStreamImport.kt")
        val apply = stream.substringAfter("deps.ai.inboxTriageDataStore?.let { ds ->")
            .substringBefore("state.importedAiUserProfile")
        fields.values.forEach { field ->
            assertTrue("导出没写 ${field.serialName}", exportBlock.hasCode("${field.property} ="))
            assertTrue("导入没读 ${field.serialName}", handler.hasCode("\"${field.serialName}\" ->"))
            assertTrue("导入读了 ${field.serialName} 但没写库", apply.hasCode("state.${field.stateField}"))
        }
    }
}
