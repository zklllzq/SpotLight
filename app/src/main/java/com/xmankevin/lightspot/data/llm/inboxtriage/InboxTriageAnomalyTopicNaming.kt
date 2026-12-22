package com.xmankevin.lightspot.data.llm.inboxtriage

import android.util.Log
import com.xmankevin.lightspot.data.insight.anomaly.AnomalyAlert
import com.xmankevin.lightspot.data.insight.anomaly.AnomalyAlertRuleBuilder
import com.xmankevin.lightspot.data.insight.anomaly.AnomalyStatsSummary
import com.xmankevin.lightspot.data.insight.anomaly.AnomalyTopicCandidate
import com.xmankevin.lightspot.data.insight.anomaly.AnomalyTopicPolicy
import com.xmankevin.lightspot.data.llm.LlmTaskRouter
import com.xmankevin.lightspot.data.llm.LlmTaskRouter.Companion.NO_THINK
import com.xmankevin.lightspot.data.llm.engine.generateWithTimeout
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.util.perf.PerfTrace
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.ensureActive

private const val NAMING_CHUNK_SIZE = 12
private const val NAMING_MAX_TITLES = 5
private const val NAMING_MAX_ATTEMPTS = 2
private const val NAMING_TOKENS_PER_GROUP = 48
private const val NAMING_TIMEOUT_MS = 120_000L
private const val NO_TOPIC = "无"

private const val NAMING_SYSTEM_PROMPT =
    "你是资讯主题编辑。每组给你类型和组内标题，你写出这组在说哪一件事。最终输出只能是多行「编号|主题」。" +
        "主题必须写清谁或什么、发生了什么，单独拿出来也能看懂，不超过12个字，带日期时不超过${AnomalyTopicPolicy.MAX_CHARS}个字。" +
        "日期要么照标题写完整，要么整个不写。禁止照抄半句标题，禁止省略号，禁止只写人名、公司名或一个词，禁止写标题里没有的事。" +
        "辟谣组写被辟谣的那条说法，不写「辟谣」「不实」；反转组写发生变化的那件事，不写「反转」；骤增组写这些标题共同在说的事，尽量保留反复出现的词。" +
        "标题说的不是同一件具体的事，主题写「$NO_TOPIC」。禁止解释。"

private val NAMING_LINE = Regex("""^\s*(?:[-*•]\s+)?(\d+)\s*[|｜]\s*([^|｜]+?)\s*$""")

/** 规则圈组，模型起主题，[AnomalyTopicPolicy] 验收。没有合格主题的不成组，不拿标题片段顶上。没有候选时不调用模型，也不报起名进度。 */
internal suspend fun nameInboxTriageAnomalyAlerts(
    compact: List<FeedItem>,
    summary: AnomalyStatsSummary,
    onNamingStart: () -> Unit = {},
    generate: suspend (systemPrompt: String, userPrompt: String, maxTokens: Int) -> String,
): List<AnomalyAlert> = PerfTrace.asyncSection("InboxTriageRunner.nameAnomalyTopics") {
    val candidates = AnomalyAlertRuleBuilder.candidates(compact, summary)
    if (candidates.isNotEmpty()) onNamingStart()
    val topics = HashMap<Int, String>()
    val rejected = ArrayList<String>()
    for (chunk in candidates.indices.chunked(NAMING_CHUNK_SIZE)) {
        var pending = chunk
        // 模型明确答「无」就不再问；没答到或答得不合格的再问一次。
        repeat(NAMING_MAX_ATTEMPTS) {
            if (pending.isEmpty()) return@repeat
            coroutineContext.ensureActive()
            val raw = generate(
                NAMING_SYSTEM_PROMPT,
                buildAnomalyNamingPrompt(pending.map(candidates::get)),
                pending.size * NAMING_TOKENS_PER_GROUP + NAMING_TOKENS_PER_GROUP,
            )
            val answers = parseAnomalyTopicLines(raw)
            pending = pending.filterIndexed { position, index ->
                val answer = answers[position + 1] ?: return@filterIndexed true
                if (answer == NO_TOPIC) return@filterIndexed false
                val candidate = candidates[index]
                val topic = AnomalyTopicPolicy.qualifyNamed(answer, candidate.kind, candidate.evidence.map { it.title })
                if (topic != null) topics[index] = topic else rejected += answer
                topic == null
            }
        }
    }
    Log.w("LightSpot/TriageParseDiag", "anomaly topics: candidates=${candidates.size} named=${topics.size} rejected=$rejected")
    AnomalyAlertRuleBuilder.alerts(candidates, topics)
}

internal suspend fun generateAnomalyTopicsOnDevice(
    llm: LlmTaskRouter,
    systemPrompt: String,
    userPrompt: String,
    maxTokens: Int,
): String = llm.generateWithTimeout(
    "$systemPrompt$NO_THINK",
    userPrompt,
    maxNewTokens = maxTokens,
    timeoutMs = NAMING_TIMEOUT_MS,
).inboxTriageCloudTextOrEmpty()

private fun buildAnomalyNamingPrompt(groups: List<AnomalyTopicCandidate>): String = buildString {
    groups.forEachIndexed { position, group ->
        val label = when (group.kind) {
            AnomalyAlert.Kind.DEBUNK -> "辟谣"
            AnomalyAlert.Kind.REVERSAL -> "反转"
            AnomalyAlert.Kind.SURGE, AnomalyAlert.Kind.BREAKING -> "骤增"
        }
        appendLine("${position + 1}. 类型：$label；线索：${group.seed}")
        group.evidence.take(NAMING_MAX_TITLES).forEach { item ->
            appendLine("- ${item.title.replace('\n', ' ').trim()}")
        }
    }
}

internal fun parseAnomalyTopicLines(raw: String): Map<Int, String> =
    raw.lineSequence()
        .mapNotNull { line -> NAMING_LINE.matchEntire(line)?.destructured }
        .mapNotNull { (number, topic) -> number.toIntOrNull()?.let { it to topic } }
        .toMap()
