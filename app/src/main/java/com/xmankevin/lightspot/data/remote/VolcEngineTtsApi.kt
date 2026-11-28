package com.xmankevin.lightspot.data.remote

import android.os.Handler
import android.os.Looper
import android.util.Base64
import android.util.Log
import com.xmankevin.lightspot.data.json.LightSpotJsonEngine
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import kotlinx.serialization.json.add
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.*
import okio.ByteString
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import com.xmankevin.lightspot.data.prefs.VolcEngineTtsDataStore

/**
 * 火山引擎豆包语音 播客 API WebSocket V3 协议客户端。
 * 与官方 volcengine_podcasts_demo（volc_speech_java_sdk）一致：同一端点使用二进制协议。
 * 请求地址：wss://openspeech.bytedance.com/api/v3/sami/podcasttts
 *
 * 协议要点：
 * - 双人对话与长文本均使用二进制：StartConnection → StartSession(req_params) → FinishSession；收 PODCAST_ROUND_START(360)/ROUND_RESPONSE(361)/ROUND_END(362)/PODCAST_END(363)。
 * - 鉴权：Authorization: Bearer; &lt;api_key&gt; 及 X-Api-Resource-Id、X-Api-App-Key、X-Api-App-Id、X-Api-Access-Key、X-Api-Instance-Id、X-Api-Connect-Id。
 * - User-Agent、Origin 用于避免建连后被关闭。
 */
object VolcEngineTtsApi {

    /** 可选分阶段遥测：由 [com.xmankevin.lightspot.data.llm.inference.VolcEngineTtsTelemetryBridge] 写入推理协调器。 */
    interface TelemetryListener {
        fun onConnectStart() {}
        fun onSessionReady(connectMs: Long) {}
        fun onFirstAudioChunk(waitMs: Long, chunkBytes: Int) {}
        fun onStreamingProgress(totalAudioBytes: Int) {}
        fun onComplete(streamMs: Long, totalAudioBytes: Int, roundCount: Int, audioSegmentBytes: List<Long> = emptyList()) {}

        companion object {
            val NONE: TelemetryListener = object : TelemetryListener {}
        }
    }

    private const val TAG = "VolcEngineTtsApi"
    private const val HEADER_RESOURCE_ID = "X-Api-Resource-Id"
    private const val HEADER_APP_KEY = "X-Api-App-Key"
    private const val HEADER_APP_ID = "X-Api-App-Id"
    private const val HEADER_ACCESS_KEY = "X-Api-Access-Key"
    private const val HEADER_INSTANCE_ID = "X-Api-Instance-Id"
    /** 与官方 SDK 一致：建连时必带，用于服务端区分连接。 */
    private const val HEADER_CONNECT_ID = "X-Api-Connect-Id"

    private val WS_URL: String get() = com.xmankevin.lightspot.BuildConfig.VOLC_ENGINE_TTS_WS_URL
    /**
     * 资源 ID：播客语音合成 = volc.service_type.10050，可通过 BuildConfig 覆盖。
     */
    private val RESOURCE_ID_PODCAST_TTS: String
        get() = com.xmankevin.lightspot.BuildConfig.VOLC_ENGINE_TTS_RESOURCE_ID
            .ifBlank { "volc.service_type.10050" }
            .trim()
    /** 播客 WebSocket 固定 App-Key，文档要求必填，可通过 BuildConfig 覆盖。 */
    private val APP_KEY: String
        get() = com.xmankevin.lightspot.BuildConfig.VOLC_ENGINE_TTS_APP_KEY
            .ifBlank { "aGjiRDfUWi" }
            .trim()

    private fun buildWsUrl(): String {
        // 兼容服务端对字段名差异：同时写入 resource_id 与 resourceId。
        return VolcEngineTtsWsUrl.upsertResourceIdForUrl(WS_URL, RESOURCE_ID_PODCAST_TTS)
    }

    private val client = OkHttpClient.Builder()
        .readTimeout(300, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .connectTimeout(30, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    private val json = LightSpotJsonEngine.shared

    /**
     * 火山播客 StartSession 的 req_params 配置。
     * @param speakers 为空时不写 speaker_info（服务端默认双人）；须为 1～2 个音色 ID。
     * 仅 1 个时会在 [buildPodcastSessionReqParams] 内复制为同一音色双槽（火山 PodcastTTS 要求恰好 2 位说话人）。
     */
    internal data class PodcastSessionConfig(
        val inputId: String,
        val inputText: String,
        val useHeadMusic: Boolean,
        val promptText: String = "",
        val action: Int = 0,
        val speakers: List<String>? = null,
        val randomSpeakerOrder: Boolean = false,
        /** 火山 PodcastTTS 提示性参数：`zh_male` / `zh_female` / `multi`；单人旁白用单性别而非 multi。 */
        val voiceType: String? = null,
        /** 为 true 时仅走火山侧 NLP 成稿（[input_info.only_nlp_text]），不合成音频；见豆包语音播客 API 文档。 */
        val onlyNlpText: Boolean = false,
    )

    /** 单人旁白 prompt：避免未指定 speaker_info 时服务端按双人对话生成。 */
    internal const val PROMPT_SINGLE_NARRATE =
        "请采用单人播报形式，由一位主播连续旁白解读以下材料，语言自然流畅，不要生成双人对话或问答互动。"

    internal fun buildPodcastSessionReqParams(config: PodcastSessionConfig): JsonObject {
        return buildJsonObject {
            put("input_id", config.inputId)
            put("input_text", config.inputText)
            put("prompt_text", config.promptText)
            put("action", config.action)
            put("use_head_music", config.useHeadMusic)
            put("use_tail_music", false)
            putJsonObject("audio_config") {
                put("format", "mp3")
                put("sample_rate", 24000)
                put("speech_rate", 0)
            }
            putJsonObject("input_info") {
                put("input_url", "")
                put("return_audio_url", false)
                put("only_nlp_text", config.onlyNlpText)
            }
            config.speakers?.takeIf { it.isNotEmpty() }?.let { speakers ->
                val normalizedSpeakers = when (speakers.size) {
                    1 -> listOf(speakers[0], speakers[0])
                    else -> speakers
                }
                putJsonObject("speaker_info") {
                    put("random_order", config.randomSpeakerOrder)
                    putJsonArray("speakers") { normalizedSpeakers.forEach { add(it) } }
                }
            }
            config.voiceType?.takeIf { it.isNotBlank() }?.let { put("voice_type", it) }
        }
    }

    internal fun voiceTypeHintForVolcVoiceId(voiceId: String): String =
        if (voiceId.contains("female", ignoreCase = true)) "zh_female" else "zh_male"

    /** 短暂断网/连接失效自动重试上限（首次连接外再试 [MAX_WS_RETRIES] 次）。 */
    private const val MAX_WS_RETRIES = 2
    /** 指数退避基数：第 n 次重试等待 BASE * n 毫秒，给短暂断网恢复留时间。 */
    private const val WS_RETRY_BASE_DELAY_MS = 600L
    // 懒初始化：避免对象加载时即触碰 Looper（JVM 单测无主线程 Looper 会抛 ExceptionInInitializerError）。
    private val retryHandler by lazy { Handler(Looper.getMainLooper()) }

    /**
     * 是否属于「短暂断网/连接失效」可重试错误：覆盖建连后立刻被关（EOF）、读写超时、连接重置/中断等。
     * 不重试鉴权/参数类业务错误（那些走 type=15 错误帧，不进 onFailure 网络分支）。
     */
    internal fun isTransientWsFailure(t: Throwable): Boolean {
        return when (t) {
            is java.io.EOFException,
            is java.net.SocketTimeoutException,
            is java.net.ConnectException,
            is java.net.UnknownHostException,
            is java.io.InterruptedIOException -> true
            is java.net.SocketException -> true
            else -> {
                val m = t.message?.lowercase().orEmpty()
                m.contains("reset") || m.contains("timeout") ||
                    m.contains("broken pipe") || m.contains("unexpected end of stream") ||
                    m.contains("software caused connection abort")
            }
        }
    }

    private fun JsonObject.primitiveText(key: String): String =
        (this[key] as? JsonPrimitive)?.takeUnless { it is JsonNull }?.content?.trim() ?: ""

    /** 合成方若给出每个字的结束时间就记下。没有该字段时返回 null，播放保持整段高亮。 */
    internal fun charEndTimesMsFromPodcastMeta(meta: JsonObject): List<Long>? {
        val words = (meta["words"] as? JsonArray) ?: (meta["word_list"] as? JsonArray) ?: return null
        val raw = words.mapNotNull { element ->
            val obj = element as? JsonObject ?: return@mapNotNull null
            val text = obj.primitiveText("end_time").ifBlank { obj.primitiveText("endTime") }
            text.toDoubleOrNull()
        }
        if (raw.isEmpty()) return null
        val asMillis = raw.max() >= 200.0
        return raw.map { value -> if (asMillis) value.toLong() else (value * 1000.0).toLong() }
    }

    /** 从 event 360 payload 解析 response_meta_json，提取 text、speaker、round_id；兼容 payload 即 meta 或嵌套 response_meta_json。 */
    private fun parseRoundFromPayload(payload: ByteArray): PodcastRound? {
        return runCatching {
            val raw = String(payload, StandardCharsets.UTF_8)
            val root = json.parseToJsonElement(raw) as? JsonObject ?: return@runCatching null
            val metaObj = when (val meta = root["response_meta_json"]) {
                null, JsonNull -> if ("text" in root || "speaker" in root || "round_id" in root) root else return@runCatching null
                is JsonObject -> meta
                is JsonPrimitive -> if (meta.isString) {
                    runCatching { json.parseToJsonElement(meta.content) as? JsonObject }.getOrNull() ?: return@runCatching null
                } else {
                    return@runCatching null
                }
                else -> return@runCatching null
            }
            val text = metaObj.primitiveText("text")
            val speaker = metaObj.primitiveText("speaker")
            val roundId = metaObj.primitiveText("round_id")
            val charEnds = charEndTimesMsFromPodcastMeta(metaObj)
            if (text.isEmpty() && speaker.isEmpty() && roundId.isEmpty()) null else PodcastRound(
                roundId = roundId,
                speaker = speaker,
                text = text,
                charEndTimesMs = charEnds,
            )
        }.getOrNull().also { round ->
            if (round == null && com.xmankevin.lightspot.BuildConfig.DEBUG && payload.isNotEmpty()) {
                Log.d(TAG, "[播客-360] parseRoundFromPayload empty or failed, payloadHead=${String(payload, StandardCharsets.UTF_8).take(200)}")
            }
        }
    }

    /**
     * 播客合成（双人对话）：与官方 volcengine_podcasts_demo 一致，使用二进制协议。
     * StartConnection → StartSession(req_params) → FinishSession，收 PODCAST_ROUND_START(360) 文本、PODCAST_ROUND_RESPONSE(361) 音频。
     * 资源 ID 固定为 volc.service_type.10050。
     */
    suspend fun synthesizePodcast(
        account: VolcEngineTtsDataStore.SavedAccount,
        text: String,
        voiceIdA: String = VolcPodcastVoices.FEMALE_HOST,
        voiceIdB: String = VolcPodcastVoices.MALE_HOST,
        promptText: String = "",
        telemetry: TelemetryListener? = null,
    ): PodcastResult = suspendCancellableCoroutine { cont ->
        val taskId = UUID.randomUUID().toString().replace("-", "")
        val sessionId = UUID.randomUUID().toString()
        val audioBuffer = ByteArrayOutputStream()
        val rounds = mutableListOf<PodcastRound>()
        var preRoundAudioBytes = 0L
        var currentRoundAudioBytes = 0L
        var inRound = false
        val roundAudioSizes = mutableListOf<Long>()
        val url = buildWsUrl()
        Log.i(TAG, "[播客-云] synthesizePodcast: taskId=$taskId, textLen=${text.length}, speakers=($voiceIdA, $voiceIdB)")
        if (com.xmankevin.lightspot.BuildConfig.DEBUG) {
            Log.d(TAG, "Podcast TTS WebSocket URL: $url")
        }

        var currentWs: WebSocket? = null
        var retryCount = 0
        var connectId = UUID.randomUUID().toString()
        val wsTelemetry = VolcEngineTtsWsTelemetryTracker(telemetry)
        fun buildRequest() = Request.Builder()
            .url(url)
            .addHeader("Authorization", "Bearer; ${account.apiKey}")
            .addHeader(HEADER_RESOURCE_ID, RESOURCE_ID_PODCAST_TTS)
            .addHeader(HEADER_APP_KEY, APP_KEY)
            .addHeader(HEADER_APP_ID, account.appId)
            .addHeader(HEADER_ACCESS_KEY, account.accessKey)
            .addHeader(HEADER_INSTANCE_ID, account.instanceId)
            .addHeader(HEADER_CONNECT_ID, connectId)
            .addHeader("User-Agent", "LightSpot-Android/1.0")
            .addHeader("Origin", "https://openspeech.bytedance.com")
            .build()

        fun tryOnce() {
            wsTelemetry.reset()
            currentWs = client.newWebSocket(buildRequest(), object : WebSocketListener() {
                override fun onOpen(webSocket: WebSocket, response: Response) {
                    wsTelemetry.onOpen()
                    // 与官方 volcengine_podcasts_demo 一致：二进制 StartConnection → StartSession(req_params) → FinishSession
                    val reqParams = buildPodcastSessionReqParams(
                        PodcastSessionConfig(
                            inputId = taskId,
                            inputText = text,
                            useHeadMusic = true,
                            promptText = promptText,
                            speakers = listOf(voiceIdA, voiceIdB),
                            randomSpeakerOrder = false,
                            voiceType = "multi",
                        ),
                    )
                    val reqParamsBytes = json.encodeToString(JsonElement.serializer(), reqParams).toByteArray(StandardCharsets.UTF_8)
                    webSocket.send(ByteString.of(*VolcEngineBinaryProtocol.marshalClientMessage(VolcEngineBinaryProtocol.EVENT_START_CONNECTION, null, "{}".toByteArray(StandardCharsets.UTF_8))))
                    webSocket.send(ByteString.of(*VolcEngineBinaryProtocol.marshalClientMessage(VolcEngineBinaryProtocol.EVENT_START_SESSION, sessionId, reqParamsBytes)))
                    webSocket.send(ByteString.of(*VolcEngineBinaryProtocol.marshalClientMessage(VolcEngineBinaryProtocol.EVENT_FINISH_SESSION, sessionId, "{}".toByteArray(StandardCharsets.UTF_8))))
                    wsTelemetry.onSessionSent()
                }

                override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
                    val msg = VolcEngineBinaryProtocol.unmarshalServerMessage(bytes.toByteArray()) ?: return
                    when (msg.type) {
                        11 -> {
                            if (msg.event == VolcEngineBinaryProtocol.EVENT_PODCAST_ROUND_RESPONSE && msg.payload.isNotEmpty()) {
                                val size = msg.payload.size
                                wsTelemetry.onAudioChunk(size)
                                audioBuffer.write(msg.payload)
                                if (inRound) currentRoundAudioBytes += size else preRoundAudioBytes += size
                            }
                        }
                        9 -> {
                            if (msg.event == VolcEngineBinaryProtocol.EVENT_PODCAST_ROUND_START && msg.payload.isNotEmpty()) {
                                inRound = true
                                currentRoundAudioBytes = 0L
                                parseRoundFromPayload(msg.payload)?.let { rounds.add(it) }
                            }
                            if (msg.event == VolcEngineBinaryProtocol.EVENT_PODCAST_ROUND_END) {
                                roundAudioSizes.add(currentRoundAudioBytes)
                                inRound = false
                            }
                            if (msg.event == VolcEngineBinaryProtocol.EVENT_SESSION_FINISHED || msg.event == VolcEngineBinaryProtocol.EVENT_PODCAST_END) {
                                webSocket.close(1000, null)
                            }
                        }
                        15 -> {
                            val errMsg = String(msg.payload, StandardCharsets.UTF_8)
                            Log.e(TAG, "Podcast TTS server error: $errMsg")
                            if (cont.isActive) cont.resumeWithException(Exception("Podcast TTS: $errMsg"))
                            webSocket.close(1000, null)
                        }
                        else -> { }
                    }
                }

                override fun onMessage(webSocket: WebSocket, text: String) {
                    // 二进制协议下忽略文本帧
                }

                override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                    val bytes = audioBuffer.toByteArray()
                    val roundsWithSizes = rounds.mapIndexed { i, r -> r.copy(audioByteSize = roundAudioSizes.getOrElse(i) { 0L }) }
                    wsTelemetry.onClosed(roundsWithSizes.size, preRoundAudioBytes, roundAudioSizes.toList())
                    Log.i(TAG, "[播客-云] synthesizePodcast 完成: taskId=$taskId, audioBytes=${bytes.size}, rounds=${rounds.size}, preRound=$preRoundAudioBytes")
                    if (cont.isActive) cont.resume(PodcastResult(bytes, roundsWithSizes, preRoundAudioBytes))
                }

                override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                    logWebSocketFailure(response, t)
                    if (isTransientWsFailure(t) && retryCount < MAX_WS_RETRIES && cont.isActive) {
                        retryCount++
                        audioBuffer.reset()
                        rounds.clear()
                        roundAudioSizes.clear()
                        preRoundAudioBytes = 0L
                        currentRoundAudioBytes = 0L
                        inRound = false
                        connectId = UUID.randomUUID().toString()
                        val backoff = WS_RETRY_BASE_DELAY_MS * retryCount
                        Log.w(TAG, "[播客-云] 第 $retryCount 次重试 synthesizePodcast（${t.javaClass.simpleName}），退避 ${backoff}ms")
                        retryHandler.postDelayed({ if (cont.isActive) tryOnce() }, backoff)
                    } else if (cont.isActive) {
                        cont.resumeWithException(t)
                    }
                }
            })
        }
        tryOnce()
        cont.invokeOnCancellation { retryHandler.removeCallbacksAndMessages(null); currentWs?.cancel() }
    }

    /**
     * 长文本播客合成（单人播报）：与双人共用 PodcastTTS 二进制协议；
     * 通过单说话人 [speaker_info] + [PROMPT_SINGLE_NARRATE] 约束旁白形态，并启用火山 head_music（与双人一致，不用本地片头）。
     * 资源 ID 固定为 volc.service_type.10050。
     */
    suspend fun synthesizeLongText(
        account: VolcEngineTtsDataStore.SavedAccount,
        text: String,
        voiceId: String = VolcPodcastVoices.FEMALE_HOST,
        speed: Float = 1.0f,
        promptText: String = PROMPT_SINGLE_NARRATE,
        onlyNlpText: Boolean = false,
        useHeadMusic: Boolean = true,
        telemetry: TelemetryListener? = null,
    ): PodcastResult = suspendCancellableCoroutine { cont ->
        val taskId = UUID.randomUUID().toString().replace("-", "")
        val sessionId = UUID.randomUUID().toString()
        val audioBuffer = ByteArrayOutputStream()
        val rounds = mutableListOf<PodcastRound>()
        var preRoundAudioBytes = 0L
        var currentRoundAudioBytes = 0L
        var inRound = false
        val roundAudioSizes = mutableListOf<Long>()
        val url = buildWsUrl()
        Log.i(
            TAG,
            "[播客-云TTS] synthesizeLongText: taskId=$taskId, textLen=${text.length}, speed=$speed, " +
                "onlyNlpText=$onlyNlpText, useHeadMusic=$useHeadMusic",
        )
        if (com.xmankevin.lightspot.BuildConfig.DEBUG) {
            Log.d(TAG, "Long text TTS WebSocket URL: $url")
        }

        var currentWs: WebSocket? = null
        var retryCount = 0
        var connectId = UUID.randomUUID().toString()
        val wsTelemetry = VolcEngineTtsWsTelemetryTracker(telemetry)
        fun buildRequest() = Request.Builder()
            .url(url)
            .addHeader("Authorization", "Bearer; ${account.apiKey}")
            .addHeader(HEADER_RESOURCE_ID, RESOURCE_ID_PODCAST_TTS)
            .addHeader(HEADER_APP_KEY, APP_KEY)
            .addHeader(HEADER_APP_ID, account.appId)
            .addHeader(HEADER_ACCESS_KEY, account.accessKey)
            .addHeader(HEADER_INSTANCE_ID, account.instanceId)
            .addHeader(HEADER_CONNECT_ID, connectId)
            .addHeader("User-Agent", "LightSpot-Android/1.0")
            .addHeader("Origin", "https://openspeech.bytedance.com")
            .build()

        fun tryOnce() {
            wsTelemetry.reset()
            currentWs = client.newWebSocket(buildRequest(), object : WebSocketListener() {
                override fun onOpen(webSocket: WebSocket, response: Response) {
                    wsTelemetry.onOpen()
                    // 与官方 SDK 一致：先发 StartConnection，再 StartSession(req_params)，再 FinishSession
                    val reqParams = buildPodcastSessionReqParams(
                        PodcastSessionConfig(
                            inputId = taskId,
                            inputText = text,
                            useHeadMusic = useHeadMusic,
                            promptText = promptText,
                            speakers = listOf(voiceId),
                            randomSpeakerOrder = false,
                            voiceType = voiceTypeHintForVolcVoiceId(voiceId),
                            onlyNlpText = onlyNlpText,
                        ),
                    )
                    val reqParamsBytes = json.encodeToString(JsonElement.serializer(), reqParams).toByteArray(StandardCharsets.UTF_8)
                    webSocket.send(ByteString.of(*VolcEngineBinaryProtocol.marshalClientMessage(VolcEngineBinaryProtocol.EVENT_START_CONNECTION, null, "{}".toByteArray(StandardCharsets.UTF_8))))
                    webSocket.send(ByteString.of(*VolcEngineBinaryProtocol.marshalClientMessage(VolcEngineBinaryProtocol.EVENT_START_SESSION, sessionId, reqParamsBytes)))
                    webSocket.send(ByteString.of(*VolcEngineBinaryProtocol.marshalClientMessage(VolcEngineBinaryProtocol.EVENT_FINISH_SESSION, sessionId, "{}".toByteArray(StandardCharsets.UTF_8))))
                    wsTelemetry.onSessionSent()
                }

                override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
                    val msg = VolcEngineBinaryProtocol.unmarshalServerMessage(bytes.toByteArray()) ?: return
                    when (msg.type) {
                        11 -> { // AUDIO_ONLY_SERVER
                            if (msg.event == VolcEngineBinaryProtocol.EVENT_PODCAST_ROUND_RESPONSE && msg.payload.isNotEmpty()) {
                                val size = msg.payload.size
                                wsTelemetry.onAudioChunk(size)
                                audioBuffer.write(msg.payload)
                                if (inRound) currentRoundAudioBytes += size else preRoundAudioBytes += size
                            }
                        }
                        9 -> { // FULL_SERVER_RESPONSE
                            if (msg.event == VolcEngineBinaryProtocol.EVENT_PODCAST_ROUND_START && msg.payload.isNotEmpty()) {
                                inRound = true
                                currentRoundAudioBytes = 0L
                                parseRoundFromPayload(msg.payload)?.let { rounds.add(it) }
                            }
                            if (msg.event == VolcEngineBinaryProtocol.EVENT_PODCAST_ROUND_END) {
                                roundAudioSizes.add(currentRoundAudioBytes)
                                inRound = false
                            }
                            if (msg.event == VolcEngineBinaryProtocol.EVENT_SESSION_FINISHED || msg.event == VolcEngineBinaryProtocol.EVENT_PODCAST_END) {
                                webSocket.close(1000, null)
                            }
                        }
                        15 -> { // ERROR
                            val errMsg = String(msg.payload, StandardCharsets.UTF_8)
                            Log.e(TAG, "Long text TTS server error: $errMsg")
                            if (cont.isActive) cont.resumeWithException(Exception("Long text TTS: $errMsg"))
                            webSocket.close(1000, null)
                        }
                        else -> { }
                    }
                }

                override fun onMessage(webSocket: WebSocket, text: String) {
                    // 二进制协议下服务端通常只回二进制帧，文本忽略
                }

                override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                    val bytes = audioBuffer.toByteArray()
                    val roundsWithSizes = rounds.mapIndexed { i, r -> r.copy(audioByteSize = roundAudioSizes.getOrElse(i) { 0L }) }
                    wsTelemetry.onClosed(roundsWithSizes.size, preRoundAudioBytes, roundAudioSizes.toList())
                    Log.i(TAG, "[播客-云TTS] synthesizeLongText 完成: taskId=$taskId, audioBytes=${bytes.size}, rounds=${rounds.size}, preRound=$preRoundAudioBytes")
                    if (cont.isActive) cont.resume(PodcastResult(bytes, roundsWithSizes, preRoundAudioBytes))
                }

                override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                    logWebSocketFailure(response, t)
                    if (isTransientWsFailure(t) && retryCount < MAX_WS_RETRIES && cont.isActive) {
                        retryCount++
                        audioBuffer.reset()
                        rounds.clear()
                        roundAudioSizes.clear()
                        preRoundAudioBytes = 0L
                        currentRoundAudioBytes = 0L
                        inRound = false
                        connectId = UUID.randomUUID().toString()
                        val backoff = WS_RETRY_BASE_DELAY_MS * retryCount
                        Log.w(TAG, "[播客-云TTS] 第 $retryCount 次重试 synthesizeLongText（${t.javaClass.simpleName}），退避 ${backoff}ms")
                        retryHandler.postDelayed({ if (cont.isActive) tryOnce() }, backoff)
                    } else if (cont.isActive) {
                        cont.resumeWithException(t)
                    }
                }
            })
        }
        tryOnce()
        cont.invokeOnCancellation { retryHandler.removeCallbacksAndMessages(null); currentWs?.cancel() }
    }

    private fun logWebSocketFailure(response: Response?, t: Throwable) {
        Log.e(TAG, "WebSocket failure", t)
        response?.let { r ->
            val body = try { r.body.string().take(512) } catch (_: Exception) { null }
            Log.e(TAG, "WebSocket upgrade response: code=${r.code}, body=$body")
            if (r.code == 101 && t is java.io.EOFException) {
                Log.e(TAG, "Connection closed right after 101 upgrade — server may have rejected auth or params")
            }
        }
    }
}
