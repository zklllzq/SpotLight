package com.xmankevin.lightspot.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.xmankevin.lightspot.data.prefs.core.JsonPreferenceStore
import com.xmankevin.lightspot.data.prefs.sql.LegacyListImportCoordinator
import com.xmankevin.lightspot.data.prefs.sql.ListSqlStore
import com.xmankevin.lightspot.data.prefs.sql.ListRowJsonEngine
import com.xmankevin.lightspot.data.prefs.sql.ListSqlTransactionStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import java.io.File
import java.util.concurrent.TimeUnit

@Serializable
enum class PodcastType { ARTICLE, DAILY, TOPIC }
@Serializable
enum class PodcastStyle { DUAL_DIALOGUE, SINGLE_NARRATE }
@Serializable
enum class PodcastStatus { GENERATING, SUCCESS, FAILED }

@Serializable
enum class PodcastScriptOrigin { ON_DEVICE_LLM, CLOUD_LLM }

@Serializable
enum class PodcastSynthesisOrigin {
    ANDROID_SYSTEM_TTS_ON_DEVICE,
    VOLC_CLOUD_SINGLE,
    VOLC_CLOUD_DUAL,
}

/**
 * 单轮播客字幕：来自引擎事件 360 或端侧 TTS，用于全屏按轮次/说话人展示。
 * @param audioByteSize 该轮 PCM 总字节数（含段内子句之间的静音）。
 * @param subChunkByteOffsetsFromRoundStart [text] 按 `\n\n` 拆句后，各子句在**本段 PCM** 内的起始字节偏移（首句恒为 0）；端侧按子句分别合成时写入；云端或旧数据为 null。
 */
@Serializable
data class PodcastRoundInfo(
    val roundId: String,
    val speaker: String,
    val text: String,
    val audioByteSize: Long = 0L,
    val subChunkByteOffsetsFromRoundStart: List<Long>? = null,
    /** 本段每个字结束的毫秒（相对本段起点）。合成方没给则为 null，全屏保持整段高亮。 */
    val charEndTimesMs: List<Long>? = null,
)

/**
 * 端侧 Sherpa TTS 合成结果：PCM 与按分段的时间轴（每段含该段 PCM 及紧随其后的段间静音字节，末段无尾随静音）。
 * 与 [PodcastEntry.rounds] 一致，供全屏字幕与 ExoPlayer 进度按字节对齐。
 */
@Serializable
data class TtsAudioWithRounds(
    val pcm: ByteArray,
    val sampleRate: Int,
    val rounds: List<PodcastRoundInfo>,
    val preRoundAudioBytes: Long = 0L,
    /** 流式路径累计的单声道 PCM 字节（含段间静音）；[pcm] 可为空。 */
    val encodedTotalPcmBytes: Long = pcm.size.toLong(),
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is TtsAudioWithRounds) return false
        return pcm.contentEquals(other.pcm) && sampleRate == other.sampleRate &&
            rounds == other.rounds && preRoundAudioBytes == other.preRoundAudioBytes &&
            encodedTotalPcmBytes == other.encodedTotalPcmBytes
    }

    override fun hashCode(): Int {
        var h = pcm.contentHashCode()
        h = 31 * h + sampleRate
        h = 31 * h + rounds.hashCode()
        h = 31 * h + preRoundAudioBytes.hashCode()
        h = 31 * h + encodedTotalPcmBytes.hashCode()
        return h
    }
}

@Serializable
data class PodcastEntry(
    val id: String,
    val type: PodcastType,
    val style: PodcastStyle,
    val title: String,
    val articleLink: String? = null,
    val articleTitle: String? = null,
    /** 文章播客：文章来源，用于卡片副标题，样式参考资讯卡片 */
    val articleSource: String? = null,
    /** 文章播客：文章封面图 URL，用于系统媒体控制专辑图；无则用 articleSourceIconUrl */
    val articleImageUrl: String? = null,
    /** 文章播客：资讯来源 icon URL，无封面图时用于系统媒体控制专辑图 */
    val articleSourceIconUrl: String? = null,
    /** 文章播客：文章发布时间（原始字符串，用于 formatPubDateDisplay），用于卡片副标题 */
    val articlePubDate: String? = null,
    val topicQuery: String? = null,
    val topicTags: List<String>? = null,
    /** 话题/每日播客：取材截止时间本地 epoch（由选材 max pubDate，含时分）；收藏播客随 [favorite_podcasts] 导入/导出。 */
    val topicSourceCutoffEpochMs: Long? = null,
    /** 话题/每日播客：选材来源名；收藏播客随 [favorite_podcasts] 导入/导出。 */
    val topicSourceNames: List<String>? = null,
    val dailyDate: String? = null,
    val script: String? = null,
    /** 生成脚本时的 PodcastRunner.PROMPT_VERSION；旧条目为 null。只记录，不参与命中。 */
    val scriptPromptVersion: Int? = null,
    /** 按轮次字幕（引擎实际朗读），有则全屏优先按轮展示；空则用 script 分句。 */
    val rounds: List<PodcastRoundInfo>? = null,
    /** 首段对话前音频字节（如 head music），用于全屏时间轴偏移。 */
    val preRoundAudioBytes: Long? = null,
    val audioFilePath: String? = null,
    val audioDurationMs: Long? = null,
    val status: PodcastStatus,
    val createdAt: Long,
    /**
     * 最近一次进入 [PodcastStatus.GENERATING] 的时间戳；用于区分「尚未登记到推理任务列表」与真正的孤儿生成态。
     * 历史数据反序列化缺失该字段时为 0，兜底逻辑可回退到 [createdAt]。
     */
    val generationStartedAt: Long = 0L,
    val generatedAt: Long? = null,
    val isFavoriteLinked: Boolean = false,
    /** 播客本身被用户收藏（与 isFavoriteLinked 区分：此为播客卡片收藏，彼为文章收藏联动） */
    val isFavorite: Boolean = false,
    /** 进度记忆：上次播放位置（ms），播放完毕时为 0 */
    val lastPlaybackPositionMs: Long = 0L,
    /** 失败时展示给用户的原因（如 API Key 无效），便于不查 log 也能排查。 */
    val failureReason: String? = null,
    /** 14807+ 写稿来源；旧 JSON 缺省为 null，无动态 BGM。 */
    val scriptOrigin: PodcastScriptOrigin? = null,
    /** 14807+ 语音合成来源；旧 JSON 缺省为 null，无动态 BGM。 */
    val synthesisOrigin: PodcastSynthesisOrigin? = null,
    val generatedByVersionCode: Int? = null,
    val introAssetVersion: Int? = null,
    val narrationStartMs: Long? = null,
)

/** 旧版整表 JSON 键，仅作一次性导入源。 */
private val Context.podcastDataStore: DataStore<Preferences> by aiAppPreferencesDataStore(
    name = "podcast_data",
)

private const val LEGACY_KEY = "entries"

/** 播客卡片列表：[ListSqlStore] 一行一条（键 = id，ord = 列表顺序；保存即移到末尾，与旧整表语义一致）。 */
class PodcastDataStore(private val context: Context, private val db: ListSqlStore) {

    private val rows = ListRowJsonEngine("podcasts", PodcastEntry.serializer())

    private val legacyStore = JsonPreferenceStore<List<PodcastEntry>>(
        dataStore = context.podcastDataStore,
        keyName = LEGACY_KEY,
        serializer = JsonPreferenceStore.serializerOf<List<PodcastEntry>>(),
        default = emptyList(),
    )

    private val legacy = LegacyListImportCoordinator(
        db = db,
        id = rows.ns,
        touched = listOf(rows.ns),
        readLegacy = {
            val list = legacyStore.read()
            if (list.isEmpty()) null else ({ writeList(this, list) })
        },
        clearLegacy = {
            val key = stringPreferencesKey(LEGACY_KEY)
            if (context.podcastDataStore.data.first()[key] != null) {
                context.podcastDataStore.edit { it.remove(key) }
            }
        },
    )

    /** id 为主键：同 id 只留最后一条（保持其位置）。 */
    private fun writeList(tx: ListSqlTransactionStore, list: List<PodcastEntry>) {
        val latestFirst = list.asReversed().distinctBy { it.id }
        rows.replaceOrdered(tx, latestFirst.asReversed().map { it.id to it }, tsOf = { it.createdAt })
    }

    private val allEntries = db.sharedRead(listOf(rows.ns)) { rows.readList(it) }

    private suspend fun read(): List<PodcastEntry> {
        legacy.ensure()
        return allEntries.get()
    }

    fun getAll(): Flow<List<PodcastEntry>> = flow {
        legacy.ensure()
        emitAll(allEntries.observe())
    }

    /** 按 id 获取单条播客的实时数据，用于全屏展示时始终显示最新 script（与音频一致）。 */
    fun getEntryById(id: String): Flow<PodcastEntry?> =
        if (id.isBlank()) flowOf(null)
        else getAll().map { list -> list.firstOrNull { it.id == id } }.distinctUntilChanged()

    suspend fun save(entry: PodcastEntry) {
        legacy.ensure()
        db.edit(listOf(rows.ns)) { tx ->
            rows.put(tx, entry.id, entry, ts = entry.createdAt, ord = tx.maxOrd(rows.ns) + 1)
        }
    }

    /** 移除指定播客并从列表中删除；若该播客有本地音频文件则一并删除。 */
    suspend fun remove(id: String) {
        legacy.ensure()
        val removed = db.edit(listOf(rows.ns)) { tx ->
            rows.get(tx, id).also { tx.delete(rows.ns, id) }
        }
        removed?.audioFilePath?.let { path -> runCatching { File(context.filesDir, path).delete() } }
    }

    suspend fun getByArticleLink(link: String): PodcastEntry? =
        read().firstOrNull { it.articleLink == link }

    /** 清理超过指定天数的非收藏播客及音频。收藏的播客（播客卡片收藏 isFavorite 或关联已收藏文章 isFavoriteLinked）一律保留，不受 7 天清理影响。 */
    suspend fun pruneNonFavoritePodcastsOlderThan(days: Int) {
        val cutoff = System.currentTimeMillis() - TimeUnit.DAYS.toMillis(days.toLong())
        legacy.ensure()
        val removed = db.edit(listOf(rows.ns)) { tx ->
            val stale = rows.readList(tx).filter { !it.isFavoriteLinked && !it.isFavorite && it.createdAt < cutoff }
            tx.deleteAll(rows.ns, stale.map { it.id })
            stale
        }
        // audioFilePath 为 filesDir 相对路径（如 podcasts/xxx.m4a），与 [remove] 一致；勿再拼 podcastDir 导致 podcasts/podcasts/ 错误路径删不掉文件
        removed.forEach { entry -> entry.audioFilePath?.let { path -> File(context.filesDir, path).delete() } }
    }

    /** 用于个人配置导出：返回所有收藏的播客（含播客卡片收藏 isFavorite、关联已收藏文章 isFavoriteLinked），与是否关联已收藏文章无关，均参与导入/导出且不受 7 天清理。 */
    suspend fun getFavoritePodcasts(): List<PodcastEntry> =
        read().filter { it.isFavoriteLinked || it.isFavorite }

    /** 切换指定播客的收藏状态，返回新的 isFavorite 值。 */
    suspend fun toggleFavorite(podcastId: String): Boolean {
        if (podcastId.isBlank()) return false
        legacy.ensure()
        return db.edit(listOf(rows.ns)) { tx ->
            val row = tx.row(rows.ns, podcastId) ?: return@edit false
            val entry = rows.decode(row) ?: return@edit false
            val toggled = entry.copy(isFavorite = !entry.isFavorite)
            rows.put(tx, podcastId, toggled, ts = row.ts, ord = row.ord)
            toggled.isFavorite
        }
    }

    /** 清理所有播客数据：清空卡片列表并删除本地播客缓存目录下全部音频文件。 */
    suspend fun clearAll() {
        val podcastDir = File(context.filesDir, "podcasts")
        legacy.ensure()
        db.edit(listOf(rows.ns)) { it.clear(rows.ns) }
        podcastDir.listFiles()?.forEach { it.delete() }
    }
}
