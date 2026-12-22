package com.xmankevin.lightspot.core.startup

import android.util.Log
import com.xmankevin.lightspot.data.json.LightSpotJsonEngine
import com.xmankevin.lightspot.data.insight.anomaly.AnomalyAlert
import com.xmankevin.lightspot.data.insight.triage.HomeFeedListMode
import com.xmankevin.lightspot.data.insight.triage.InboxTriageHeapMemberOrderPolicy
import com.xmankevin.lightspot.data.insight.triage.InboxTriageHeapMergeRule
import com.xmankevin.lightspot.data.insight.triage.InboxTriageHeapUserPolicy
import com.xmankevin.lightspot.data.insight.triage.InboxTriageUserRules
import com.xmankevin.lightspot.data.insight.triage.parseHomeFeedListMode
import com.xmankevin.lightspot.data.insight.triage.toStorageValue
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.prefs.InboxTriageHeapRecord
import java.io.File
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.nullable
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.descriptors.buildClassSerialDescriptor
import kotlinx.serialization.descriptors.element
import kotlinx.serialization.encoding.CompositeDecoder
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.encoding.decodeStructure
import kotlinx.serialization.encoding.encodeStructure
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.decodeFromStream
import kotlinx.serialization.json.encodeToStream
import kotlinx.serialization.json.longOrNull

private typealias ColdStartFeedItem = @Serializable(with = ColdStartFeedItemJsonEngine::class) FeedItem

/**
 * 冷启动首屏快照：上一进程已算好的分组前缀，避免整表 JSON 挡住首页树。
 * 由 [ColdStartFeedHost] 读写，不另开缓存旁路。
 */
class ColdStartFirstScreenStore(
    private val filesDirProvider: () -> File?,
) {
    @Serializable
    data class Group(
        val label: String,
        val items: List<ColdStartFeedItem>,
    )

    @Serializable
    data class InboxLayoutRecord(
        val listMode: String = "",
        val heapRecords: List<InboxTriageHeapRecord> = emptyList(),
        val anomalyAlerts: List<AnomalyAlert> = emptyList(),
        val lastAutoBumpKey: String? = null,
        val memberItems: List<ColdStartFeedItem> = emptyList(),
        val seated: Boolean = false,
        val merges: List<InboxTriageHeapMergeRule> = emptyList(),
        val ignoredSurgeTopics: List<String> = emptyList(),
        val ignoredSurgeSeeds: Map<String, String> = emptyMap(),
    )

    @Serializable
    data class Record(
        val fullSignature: String = "",
        val groups: List<Group> = emptyList(),
        val formattedTitles: Map<String, String> = emptyMap(),
        val pinnedItems: List<ColdStartFeedItem> = emptyList(),
        val items: List<ColdStartFeedItem> = emptyList(),
        val inboxLayout: InboxLayoutRecord? = null,
        val datePrefixOfComplete: Boolean = false,
    )

    @OptIn(ExperimentalSerializationApi::class)
    fun read(): ColdStartFeedBootstrap? {
        val file = snapshotFile() ?: return null
        if (!file.isFile || file.length() <= 2L) return null
        val record = runCatching {
            file.inputStream().buffered().use { LightSpotJsonEngine.shared.decodeFromStream(Record.serializer(), it) }
        }.getOrNull() ?: return null
        if (record.groups.isEmpty()) return null
        val groupedItems = record.groups.flatMap { it.items }
        if (groupedItems.isEmpty()) return null
        val groupedLinks = HashSet<String>(groupedItems.size)
        for (item in groupedItems) {
            if (item.link.isNotBlank()) groupedLinks.add(item.link)
        }
        val sections = record.groups.map { it.label to it.items } to record.groups.map { it.label }
        val rawLayout = record.inboxLayout
        val sidecar = ArrayList<FeedItem>()
        val seen = HashSet<String>()
        fun addSidecar(item: FeedItem) {
            val link = item.link
            if (link.isBlank() || !seen.add(link)) return
            sidecar.add(item)
        }
        if (rawLayout != null) {
            for (item in rawLayout.memberItems) addSidecar(item)
        }
        if (sidecar.isEmpty()) {
            for (item in record.pinnedItems) addSidecar(item)
            for (item in record.items) {
                if (item.link !in groupedLinks) addSidecar(item)
            }
        }
        val layout = rawLayout?.let { raw ->
            ColdStartInboxLayout(
                listMode = parseHomeFeedListMode(raw.listMode),
                heapRecords = raw.heapRecords,
                anomalyAlerts = raw.anomalyAlerts,
                lastAutoBumpKey = raw.lastAutoBumpKey,
                memberItems = sidecar,
                seated = raw.seated,
                userRules = InboxTriageUserRules(
                    merges = InboxTriageHeapUserPolicy.withRuleTitles(raw.merges, raw.heapRecords),
                    ignoredSurgeTopics = raw.ignoredSurgeTopics,
                    ignoredSurgeSeeds = raw.ignoredSurgeSeeds,
                ),
            )
        }
        val feedItems = if (layout?.listMode == HomeFeedListMode.AI) {
            groupedItems
        } else {
            val extra = sidecar.filter { it.link !in groupedLinks }
            if (extra.isEmpty()) groupedItems else extra + groupedItems
        }
        return ColdStartFeedBootstrap(
            items = feedItems,
            sections = sections,
            formattedTitles = record.formattedTitles,
            inboxLayout = layout,
            persistedFullItemCount = ColdStartWorkPolicy.fullItemCountFromSignature(record.fullSignature),
            datePrefixOfComplete = record.datePrefixOfComplete,
        )
    }

    /** 写快照与组内次序清洗都是「读-改-写」同一个文件，必须互斥。 */
    private val diskLock = Any()

    fun write(slice: ColdStartFeedBootstrap, fullSignature: String) {
        val groups = slice.sections?.first.orEmpty()
        if (groups.isEmpty() || slice.items.isEmpty()) return
        val dir = filesDirProvider() ?: return
        if (!dir.exists() && !dir.mkdirs()) return
        val groupedLinks = HashSet<String>()
        for ((_, groupItems) in groups) {
            for (item in groupItems) {
                if (item.link.isNotBlank()) groupedLinks.add(item.link)
            }
        }
        val pinnedItems = slice.items.filter { it.link.isNotBlank() && it.link !in groupedLinks }
            .forColdStartDisk()
        val layout = slice.inboxLayout
        val record = Record(
            fullSignature = fullSignature,
            groups = groups.map { (label, items) -> Group(label, items.forColdStartDisk()) },
            formattedTitles = slice.formattedTitles,
            pinnedItems = pinnedItems,
            items = slice.items.forColdStartDisk(),
            inboxLayout = layout?.let { raw ->
                InboxLayoutRecord(
                    listMode = raw.listMode.toStorageValue().orEmpty(),
                    heapRecords = InboxTriageHeapMemberOrderPolicy.orderRecords(
                        raw.heapRecords,
                        InboxTriageHeapMemberOrderPolicy.pubMsByLink(raw.memberItems + slice.items),
                    ),
                    anomalyAlerts = raw.anomalyAlerts,
                    lastAutoBumpKey = raw.lastAutoBumpKey,
                    memberItems = raw.memberItems.forColdStartDisk(),
                    seated = raw.seated,
                    merges = InboxTriageHeapUserPolicy.withRuleTitles(raw.userRules.merges, raw.heapRecords),
                    ignoredSurgeTopics = raw.userRules.ignoredSurgeTopics,
                    ignoredSurgeSeeds = raw.userRules.ignoredSurgeSeeds,
                )
            },
            datePrefixOfComplete = slice.datePrefixOfComplete,
        )
        synchronized(diskLock) { writeRecord(dir, record) }
    }

    /**
     * 覆盖安装 / 配置导入后清洗：把磁盘快照里分组的组内次序改成 [InboxTriageHeapMemberOrderPolicy]。
     * [dryRun] 只数不写。返回需改（或已改）的组数。
     */
    fun reorderInboxHeapMembers(dryRun: Boolean): Int = rewriteInboxLayout(dryRun) { record, layout ->
        if (layout.heapRecords.isEmpty()) return@rewriteInboxLayout null
        val pubByLink = InboxTriageHeapMemberOrderPolicy.pubMsByLink(
            layout.memberItems + record.items + record.pinnedItems + record.groups.flatMap { it.items },
        )
        val ordered = InboxTriageHeapMemberOrderPolicy.orderRecords(layout.heapRecords, pubByLink)
        if (ordered === layout.heapRecords) return@rewriteInboxLayout null
        layout.copy(heapRecords = ordered) to ordered.indices.count { ordered[it] !== layout.heapRecords[it] }
    }

    /**
     * 覆盖安装 / 配置导入后清洗：快照里那份合并规则副本补组名。先抄 [authority]（分流库里已补好的规则），
     * 再按快照自己的分组补。[dryRun] 只数不写。返回需补（或已补）的规则条数。
     */
    fun fillInboxMergeRuleTitles(dryRun: Boolean, authority: List<InboxTriageHeapMergeRule>): Int =
        rewriteInboxLayout(dryRun) { _, layout ->
            if (layout.merges.isEmpty()) return@rewriteInboxLayout null
            val filled = InboxTriageHeapUserPolicy.withRuleTitles(
                InboxTriageHeapUserPolicy.withTitlesFrom(layout.merges, authority),
                layout.heapRecords,
            )
            if (filled === layout.merges) return@rewriteInboxLayout null
            layout.copy(merges = filled) to filled.indices.count { filled[it] !== layout.merges[it] }
        }

    /** [change] 返回改后的分流布局与改动条数；返回 null 表示不用改。 */
    @OptIn(ExperimentalSerializationApi::class)
    private fun rewriteInboxLayout(
        dryRun: Boolean,
        change: (Record, InboxLayoutRecord) -> Pair<InboxLayoutRecord, Int>?,
    ): Int = synchronized(diskLock) {
        val file = snapshotFile() ?: return 0
        if (!file.isFile || file.length() <= 2L) return 0
        val record = runCatching {
            file.inputStream().buffered().use { LightSpotJsonEngine.shared.decodeFromStream(Record.serializer(), it) }
        }.getOrNull() ?: return 0
        val layout = record.inboxLayout ?: return 0
        val (next, changed) = change(record, layout) ?: return 0
        if (!dryRun) {
            val dir = file.parentFile ?: return 0
            writeRecord(dir, record.copy(inboxLayout = next))
        }
        changed
    }

    @OptIn(ExperimentalSerializationApi::class)
    private fun writeRecord(dir: File, record: Record) {
        val tmp = File(dir, "${FILE_NAME}.${System.nanoTime()}.tmp")
        val target = File(dir, FILE_NAME)
        runCatching {
            tmp.outputStream().buffered().use { LightSpotJsonEngine.shared.encodeToStream(Record.serializer(), record, it) }
            if (!tmp.renameTo(target)) {
                tmp.copyTo(target, overwrite = true)
                tmp.delete()
            }
        }.onFailure { e ->
            Log.w(LOG, "write first-screen snapshot failed", e)
            tmp.delete()
        }
    }

    fun clear() {
        snapshotFile()?.delete()
    }

    private fun snapshotFile(): File? = filesDirProvider()?.let { File(it, FILE_NAME) }

    private fun List<FeedItem>.forColdStartDisk(): List<FeedItem> = map { it.forColdStartDisk() }

    private companion object {
        const val FILE_NAME = "cold_start_first_screen.json"
        const val LOG = "AppContainer"
    }
}

private fun FeedItem.forColdStartDisk(): FeedItem {
    val cover = imageUrl?.takeIf { it.isNotBlank() }
        ?: imageUrls.firstOrNull { it.isNotBlank() }
    val dropBody = description.isNotEmpty() || descriptionHtml != null
    val dropGallery = imageUrls.isNotEmpty() || (cover != null && cover != imageUrl)
    if (!dropBody && !dropGallery) return this
    return copy(
        description = "",
        descriptionHtml = null,
        imageUrl = cover,
        imageUrls = emptyList(),
    )
}

/**
 * 首屏快照读路径跳过正文和多图数组：未登记的字段由解析器直接跳过，设备上已有的大文件也不再为这些字段分配字符串。
 * 封面只留 image_url；多图在首帧后的整表里。
 */
private object ColdStartFeedItemJsonEngine : KSerializer<FeedItem> {
    private const val TITLE = 0
    private const val LINK = 1
    private const val PUB_DATE = 2
    private const val SOURCE = 3
    private const val IMAGE_URL = 4
    private const val SOURCE_URL = 5
    private const val FIRST_SEEN_AT = 6
    private const val IMAGE_URLS = 7

    private val nullableString = String.serializer().nullable
    private val nullableStringList = ListSerializer(nullableString)

    override val descriptor: SerialDescriptor = buildClassSerialDescriptor("com.xmankevin.lightspot.ColdStartFeedItem") {
        element<String?>("title", isOptional = true)
        element<String?>("link", isOptional = true)
        element<String?>("pub_date", isOptional = true)
        element<String?>("source", isOptional = true)
        element<String?>("image_url", isOptional = true)
        element<String?>("source_url", isOptional = true)
        element<JsonElement?>("first_seen_at", isOptional = true)
        element<List<String?>?>("image_urls", isOptional = true)
    }

    override fun serialize(encoder: Encoder, value: FeedItem) {
        val item = value.forColdStartDisk()
        encoder.encodeStructure(descriptor) {
            encodeStringElement(descriptor, TITLE, item.title)
            encodeStringElement(descriptor, LINK, item.link)
            encodeStringElement(descriptor, PUB_DATE, item.pubDate)
            encodeStringElement(descriptor, SOURCE, item.source)
            item.imageUrl?.takeIf { it.isNotBlank() }?.let { encodeStringElement(descriptor, IMAGE_URL, it) }
            item.sourceUrl?.takeIf { it.isNotBlank() }?.let { encodeStringElement(descriptor, SOURCE_URL, it) }
            if (item.firstSeenAt != 0L) {
                encodeSerializableElement(descriptor, FIRST_SEEN_AT, JsonElement.serializer(), JsonPrimitive(item.firstSeenAt))
            }
        }
    }

    @OptIn(ExperimentalSerializationApi::class)
    override fun deserialize(decoder: Decoder): FeedItem = decoder.decodeStructure(descriptor) {
        var title = ""
        var link = ""
        var pubDate = ""
        var source = ""
        var imageUrl: String? = null
        var sourceUrl: String? = null
        var firstSeenAt = 0L
        while (true) {
            when (val index = decodeElementIndex(descriptor)) {
                CompositeDecoder.DECODE_DONE -> break
                TITLE -> title = decodeNullableSerializableElement(descriptor, index, nullableString).orEmpty()
                LINK -> link = decodeNullableSerializableElement(descriptor, index, nullableString).orEmpty()
                PUB_DATE -> pubDate = decodeNullableSerializableElement(descriptor, index, nullableString).orEmpty()
                SOURCE -> source = decodeNullableSerializableElement(descriptor, index, nullableString).orEmpty()
                IMAGE_URL -> imageUrl = decodeNullableSerializableElement(descriptor, index, nullableString)
                SOURCE_URL -> sourceUrl = decodeNullableSerializableElement(descriptor, index, nullableString)
                FIRST_SEEN_AT -> firstSeenAt =
                    (decodeSerializableElement(descriptor, index, JsonElement.serializer()) as? JsonPrimitive)
                        ?.longOrNull ?: 0L
                IMAGE_URLS -> {
                    val urls = decodeNullableSerializableElement(descriptor, index, nullableStringList)
                    if (imageUrl.isNullOrBlank()) imageUrl = urls?.firstOrNull { !it.isNullOrBlank() }
                }
            }
        }
        FeedItem(
            title = title,
            link = link,
            description = "",
            pubDate = pubDate,
            source = source,
            imageUrl = imageUrl,
            imageUrls = emptyList(),
            descriptionHtml = null,
            sourceUrl = sourceUrl,
            firstSeenAt = firstSeenAt,
        )
    }
}
