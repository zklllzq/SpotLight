package com.xmankevin.lightspot.data.llm.aisearch
import android.util.Log
import com.xmankevin.lightspot.data.json.asStringOrNull
import com.xmankevin.lightspot.data.json.parseJsonArrayOrNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import com.xmankevin.lightspot.data.prefs.core.JsonPreferenceStore
import com.xmankevin.lightspot.data.llm.LlmTaskRouter.Companion.TAG
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.prefs.AiCapability
import com.xmankevin.lightspot.data.prefs.FavoriteAutoSummaryEntry
import com.xmankevin.lightspot.data.prefs.ModelSlot
import com.xmankevin.lightspot.native.MnnNative

import com.xmankevin.lightspot.data.llm.CloudLlmOutput
import com.xmankevin.lightspot.data.llm.LlmTaskRouter
import com.xmankevin.lightspot.data.llm.engine.OpenClRuntimeCachePolicy
import com.xmankevin.lightspot.data.llm.favoritesummary.QUERY_EXPANSION_TIMEOUT_MS
import com.xmankevin.lightspot.data.llm.engine.generateWithTimeout
import com.xmankevin.lightspot.data.llm.engine.invokeCloudLlmForCapability
import com.xmankevin.lightspot.data.llm.engine.resolveCloudPipelineLabelForCapability
import com.xmankevin.lightspot.data.llm.engine.safeUnloadForRetry
import com.xmankevin.lightspot.data.llm.orchestration.AiRunnerGraph
import com.xmankevin.lightspot.data.llm.policy.OnDeviceOutputAnomalyPolicy
class SemanticSearchRunner(
    private val llm: LlmTaskRouter,
) {
    private val rt get() = AiRunnerGraph.require()
    fun passesQueryExpansionTermGate(query: String, term: String): Boolean {
        val t = term.trim()
        if (t.length < 2 || t.length > 48) return false
        if (t.all { ch -> ch == t[0] } && t.length >= 4) return false
        val q = query.trim()
        if (q.isEmpty()) return false
        val ql = q.lowercase()
        val tl = t.lowercase()
        if (ql.contains(tl) || tl.contains(ql)) return true
        if (tl.length >= 2) {
            for (i in 0..tl.length - 2) {
                val bigram = tl.substring(i, i + 2)
                if (bigram.isNotBlank() && ql.contains(bigram)) return true
            }
        }
        return false
    }

    /**
     * 将分流输出第二列「类别」规范为 NOW/LATER/SKIP。端侧中文模型常输出「现在读」「稍后」等，原仅匹配英文导致整段解析失败并回退启发式。
     */
    suspend fun generateQueryExpansion(query: String): Result<Triple<Set<String>, String?, String>> = com.xmankevin.lightspot.util.perf.PerfTrace.asyncSection("SemanticSearchRunner.generateQueryExpansion") {
        val access = rt.engineAccess
        val mainDeployed = access.manager.getDeployedModelPath(ModelSlot.SUMMARY) != null
        val liteDeployed = access.manager.getDeployedMainLitePath(ModelSlot.SUMMARY) != null
        if (!mainDeployed && !liteDeployed) {
            return Result.success(Triple(emptySet<String>(), null, ""))
        }
        val fl = llm.resolveForcedLevel(AiCapability.SEMANTIC_SEARCH)
        val loaded = llm.ensureEngineLoaded(
            ModelSlot.SUMMARY,
            includeDraft = false,
            taskType = null,
            forcedLevel = fl,
            capability = AiCapability.SEMANTIC_SEARCH,
        )
        if (!loaded) {
            return Result.success(Triple(emptySet<String>(), null, ""))
        }
        val mmapPath = access.lastLoadedMmapDir.get()
        if (!mmapPath.isNullOrBlank() &&
            MnnNative.getLastLoadBackend().contains("opencl", ignoreCase = true)
        ) {
            val dir = java.io.File(mmapPath)
            if (OpenClRuntimeCachePolicy.restoreReadyCacheIfClobbered(dir)) {
                llm.infoAndCaptureToDisk(
                    "generateQueryExpansion: restored OpenCL ready snapshot bytes=" +
                        "${OpenClRuntimeCachePolicy.runtimeCacheBytes(dir)}",
                )
            }
            if (!OpenClRuntimeCachePolicy.isSerialChunkCacheReady(dir)) {
                Log.w(
                    TAG,
                    "generateQueryExpansion: skip expansion, OpenCL serial cache not ready " +
                        "bytes=${OpenClRuntimeCachePolicy.runtimeCacheBytes(dir)} " +
                        "needed=${OpenClRuntimeCachePolicy.sizesNeedingWarmup(dir).joinToString(",")}",
                )
                llm.safeUnloadForRetry()
                return Result.success(Triple(emptySet<String>(), null, MnnNative.getLastLoadBackend()))
            }
        }
        val systemPrompt = "你是搜索查询扩展助手。根据用户搜索词，列出关键实体、品牌、产品、活动名称及其常见同义或别称（中英文均可），每行一个词，仅输出词，不要编号、解释或标点。"
        val userPrompt = "用户搜索词：$query"
        val genResult = llm.generateWithTimeout(
            systemPrompt,
            userPrompt,
            prefixCacheKey = null,
            maxNewTokens = 64,
            timeoutMs = QUERY_EXPANSION_TIMEOUT_MS,
            skipOpenClChunkWarmup = true,
        )
        if (genResult.isSuccess) {
            llm.recordMnnExecutionStagesFromLastContext()
        }
        val terms = when {
            genResult.isFailure -> emptySet<String>()
            MnnNative.wasLastGenerationGarbage() -> {
                Log.w(TAG, "generateQueryExpansion: discarding output (JNI garbage flag)")
                emptySet()
            }
            else -> {
                val text = genResult.getOrNull().orEmpty()
                if (OnDeviceOutputAnomalyPolicy.isGraphCorruptionOutput(text)) {
                    Log.w(TAG, "generateQueryExpansion: discarding output (freeform garbage heuristic)")
                    emptySet()
                } else {
                    text.lines()
                        .map { it.trim() }
                        .filter { it.isNotBlank() }
                        .take(30)
                        .filter { passesQueryExpansionTermGate(query, it) }
                        .toSet()
                }
            }
        }
        // JNI 对 Main / Main Lite 可能都报「main」；展示以 [afterEngineLoadSuccess] 写入的 lastLoadedSummaryUsedMainLite 为准。
        val expansionPipeline = "Main"
        val expansionBackend = MnnNative.getLastLoadBackend()
        llm.safeUnloadForRetry()
        return Result.success(Triple(terms, expansionPipeline, expansionBackend))
    }

    suspend fun rerankLinksCloud(
        query: String,
        candidates: List<FeedItem>,
        summaryByLink: Map<String, FavoriteAutoSummaryEntry> = emptyMap(),
        topN: Int = 20,
        logFlowId: String? = null,
    ): Result<List<String>> = com.xmankevin.lightspot.util.perf.PerfTrace.asyncSection("SemanticSearchRunner.rerankLinksCloud") {
        val trimmed = query.trim()
        if (trimmed.isBlank()) return Result.success(emptyList())
        if (candidates.isEmpty()) return Result.success(emptyList())
        val clampedTopN = topN.coerceIn(1, 30)
        val maxCandidates = 50
        val input = candidates.take(maxCandidates).mapIndexed { idx, item ->
            val title = item.title.replace("\n", " ").take(120)
            val desc = item.description.replace("\n", " ").take(180)
            val link = item.link
            val entry = summaryByLink[link]
            val extra = if (entry != null) {
                val sum = entry.oneLineSummary.takeIf { it.isNotBlank() }?.take(80).orEmpty()
                val tags = entry.tags.take(5).joinToString(",").take(60)
                when {
                    sum.isNotEmpty() && tags.isNotEmpty() -> " | 一句话: $sum | 标签: $tags"
                    sum.isNotEmpty() -> " | 一句话: $sum"
                    tags.isNotEmpty() -> " | 标签: $tags"
                    else -> ""
                }
            } else ""
            "${idx + 1}. 标题: $title | 摘要: $desc$extra | link: $link"
        }.joinToString("\n")
        val allowedLinks = candidates.take(maxCandidates).joinToString("\n") { it.link }
        val userPrompt = """
你是一个语义检索排序助手。根据用户 query 与候选资讯的语义相关性及关键词匹配程度，从候选中选出最相关的至多 $clampedTopN 条，并按相关性从高到低输出其 link。

指令：
1) 仅能返回下方「候选 link 白名单」中的 link，不得编造。
2) 只输出一个 JSON 数组，格式为 ["link1","link2",...]，不要输出其它任何文字或解释。
3) 综合考虑：与 query 主题/实体/意图的语义相关度、标题与摘要中的关键词匹配；相关即应入选，仅当所有候选与 query 明显完全无关时才输出 []。在相关性相近时，标题与 query 更相关、或发布时间更新的条目可适当优先。

query:
$trimmed

候选列表（每行格式：标题、摘要、link）:
$input

候选 link 白名单（必须从中选）:
$allowedLinks
            """.trimIndent()
        Log.i(TAG_AI_SEMANTIC, "cloud_request_start flowId=$logFlowId query_len=${trimmed.length} candidates=${candidates.size} topN=$clampedTopN prompt_len=${userPrompt.length}")
        return llm.reportCloudTask(
            "语义搜索",
            cloudPipelineDescription = llm.resolveCloudPipelineLabelForCapability(AiCapability.SEMANTIC_SEARCH),
        ) {
            val rawResult = llm.invokeCloudLlmForCapability(
                capability = AiCapability.SEMANTIC_SEARCH,
                systemPrompt = "你是语义检索与排序助手，只输出严格 JSON。",
                userPrompt = userPrompt,
                maxTokens = 1024,
                output = CloudLlmOutput.TEXT,
                temperature = 0.2f,
            )
            val raw = rawResult.getOrElse {
                Log.i(TAG_AI_SEMANTIC, "cloud_failure flowId=$logFlowId error=${it.message}")
                return@reportCloudTask Result.failure(it)
            }
            Result.success(parseCloudSemanticLinks(raw, candidates.take(maxCandidates).map { it.link }.toSet(), clampedTopN, logFlowId))
        }
    }

    private fun parseCloudSemanticLinks(
        raw: String,
        whitelist: Set<String>,
        clampedTopN: Int,
        logFlowId: String?,
    ): List<String> {
        val stripped = raw
            .replace(Regex("```\\w*\\n?"), "")
            .replace(Regex("```\\s*$"), "")
            .trim()
        val arrayStart = stripped.indexOf('[')
        val arrayEnd = stripped.lastIndexOf(']')
        val json = if (arrayStart >= 0 && arrayEnd > arrayStart) {
            stripped.substring(arrayStart, arrayEnd + 1)
        } else {
            stripped
        }
        var parsed: List<String> = runCatching {
            com.xmankevin.lightspot.data.json.LightSpotJsonEngine.lenient.decodeFromString(stringListSerializer, json)
        }.getOrElse { emptyList() }
        if (parsed.isEmpty()) {
            val urlPattern = Regex("https?://[^\\s\\]\"',}+]+")
            parsed = urlPattern.findAll(raw).map { it.value }.toList()
                .map { it.trim() }.filter { it.isNotBlank() && it in whitelist }.distinct()
        }
        if (parsed.isEmpty() && json.startsWith("[")) {
            val fromArr: List<String>? = runCatching {
                val arr = parseJsonArrayOrNull(json) ?: return@runCatching emptyList<String>()
                arr.mapNotNull { el ->
                    when (el) {
                        is JsonPrimitive -> el.asStringOrNull()?.takeIf { it.isNotBlank() }
                        is JsonObject -> el["link"].asStringOrNull() ?: el["url"].asStringOrNull()
                        else -> null
                    }
                }
            }.getOrNull()
            if (!fromArr.isNullOrEmpty()) parsed = fromArr
        }
        val filtered = parsed.map { it.trim() }.filter { it.isNotBlank() && it in whitelist }.distinct().take(clampedTopN)
        Log.i(TAG_AI_SEMANTIC, "cloud_parse_done flowId=$logFlowId parsed=${parsed.size} filtered=${filtered.size} whitelist_size=${whitelist.size}")
        return filtered
    }

    companion object {
        /** 改提示词或输入预处理就 +1；见 docs/architecture/constraints.md ADR-06。 */
        const val PROMPT_VERSION = 1

        private const val TAG_AI_SEMANTIC = "LightSpot/AiSemanticSearch"
        private val stringListSerializer = JsonPreferenceStore.serializerOf<List<String>>()
    }
}
