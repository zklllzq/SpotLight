package com.xmankevin.lightspot.native

import android.content.Context
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale
import kotlin.coroutines.resume

private const val TAG = "SystemTtsService"

/** TextToSpeech 偶发返回 ERROR(-1)；短延迟重试可恢复部分机型上的服务未就绪。 */
private const val INIT_RETRY_MAX = 3

private const val INIT_RETRY_DELAY_MS = 200L

/**
 * 与系统「文字转语音」里显示的首选引擎一致（用户选中的 com.xxx 包名）。
 * 部分机型隐式 `TextToSpeech(context, listener)` 会 ERROR(-1)，显式包名可恢复绑定。
 */
private fun preferredTtsEnginePackage(context: Context): String? =
    Settings.Secure.getString(context.contentResolver, "tts_default_synth")?.trim()?.takeIf { it.isNotEmpty() }

/**
 * 封装 Android 系统 TTS（`android.speech.tts.TextToSpeech`），将文本合成为 PCM 字节数组。
 *
 * 使用 `synthesizeToFile()` 将结果写入临时 WAV 文件再读回，与 [TtsAudioResult] 接口保持一致。
 * - 支持播放速度调节（通过 `TextToSpeech.Engine.KEY_PARAM_RATE` 参数）
 * - 合成完成后自动清理临时文件
 * - 初始化失败时返回 `null`（调用方应回退到其他引擎）
 */
object SystemTtsService {

    /**
     * 与系统「文字转语音」当前引擎、在中文语言下的默认 [Voice] 对齐，推断全屏字幕用的「男」「女」前缀。
     * 各 OEM / Google 对 [Voice] 命名与 [Voice.getFeatures] 无统一标准，仅在可识别时返回对应字，否则返回 `"女"`。
     */
    suspend fun inferSubtitleGenderLabelFromSystemDefaultVoice(context: Context): String =
        withContext(Dispatchers.Main) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.LOLLIPOP) return@withContext "女"
            inferVoiceGenderLabelOnce(context.applicationContext) ?: "女"
        }

    /** 合成文本为 PCM 字节数组；失败或系统 TTS 不可用时返回 `null`。 */
    suspend fun synthesize(
        context: Context,
        text: String,
        speedMultiplier: Float = 1.0f,
    ): TtsAudioResult? = withContext(Dispatchers.Main) {
        val appCtx = context.applicationContext
        val userEngine = preferredTtsEnginePackage(appCtx)
        if (userEngine != null) {
            Log.d(TAG, "首选 TTS 引擎包名(与系统设置一致): $userEngine")
        } else {
            Log.d(TAG, "未读到 tts_default_synth，将使用系统隐式默认引擎")
        }
        repeat(INIT_RETRY_MAX) { attempt ->
            val out = when {
                userEngine != null -> {
                    synthesizeOnce(appCtx, text, speedMultiplier, userEngine)
                        ?: synthesizeOnce(appCtx, text, speedMultiplier, null)
                }
                else -> synthesizeOnce(appCtx, text, speedMultiplier, null)
            }
            if (out != null) return@withContext out
            if (attempt < INIT_RETRY_MAX - 1) {
                Log.w(
                    TAG,
                    "System TTS 不可用或初始化失败，${INIT_RETRY_DELAY_MS}ms 后重试 (${attempt + 2}/$INIT_RETRY_MAX)",
                )
                delay(INIT_RETRY_DELAY_MS)
            }
        }
        null
    }

    private suspend fun inferVoiceGenderLabelOnce(context: Context): String? =
        suspendCancellableCoroutine { cont ->
            val userEngine = preferredTtsEnginePackage(context)
            var tts: TextToSpeech? = null
            val onInit = TextToSpeech.OnInitListener { status ->
                if (status != TextToSpeech.SUCCESS) {
                    Log.w(TAG, "inferVoiceGender: TextToSpeech init failed, status=$status")
                    tts?.shutdown()
                    if (cont.isActive) cont.resume(null)
                    return@OnInitListener
                }
                val langResult = tts?.setLanguage(Locale.CHINESE)
                if (langResult == TextToSpeech.LANG_MISSING_DATA || langResult == TextToSpeech.LANG_NOT_SUPPORTED) {
                    Log.d(TAG, "inferVoiceGender: Chinese not fully supported (result=$langResult), using default locale")
                    tts?.language = Locale.getDefault()
                }
                val voice = runCatching { tts?.voice }.getOrNull()
                val label = genderLabelFromSystemVoice(voice)
                if (label != null) {
                    Log.d(TAG, "inferVoiceGender: voice=${voice?.name} → $label")
                } else {
                    Log.d(TAG, "inferVoiceGender: voice=${voice?.name}, features=${voice?.features}, no gender hint")
                }
                tts?.shutdown()
                if (cont.isActive) cont.resume(label)
            }
            tts = if (userEngine.isNullOrBlank()) {
                TextToSpeech(context, onInit)
            } else {
                TextToSpeech(context, onInit, userEngine)
            }
            cont.invokeOnCancellation {
                runCatching { tts.shutdown() }
            }
        }

    /** 从系统 [Voice] 尽力解析；必须先于 `male` 匹配 `female`（避免子串误伤）。 */
    private fun genderLabelFromSystemVoice(voice: Voice?): String? {
        if (voice == null) return null
        val featureStr = voice.features.joinToString(" ")
        return genderLabelFromVoiceNameAndHints("${voice.name} ${voice.locale} $featureStr")
    }

    private fun genderLabelFromVoiceNameAndHints(haystackRaw: String): String? {
        val h = haystackRaw.lowercase(Locale.ROOT)
        if (h.contains("female") || h.contains("woman") || h.contains("女声") || h.contains("女孩")) return "女"
        if (Regex("\\bmale\\b").containsMatchIn(h) || h.contains("男声") || h.contains("男生")) return "男"
        if ('女' in haystackRaw) return "女"
        if ('男' in haystackRaw) return "男"
        return null
    }

    /**
     * 建立一次 TextToSpeech 连接并完成语言/语速初始化；失败时返回 null（引擎已 shutdown）。
     */
    private suspend fun connectTtsOnce(
        context: Context,
        enginePackage: String?,
    ): TextToSpeech? = suspendCancellableCoroutine { cont ->
        var tts: TextToSpeech? = null
        val onInit = TextToSpeech.OnInitListener { status ->
            if (status != TextToSpeech.SUCCESS) {
                Log.e(
                    TAG,
                    "TextToSpeech init failed, status=$status, engine=${enginePackage ?: "implicit"} " +
                        "(设置里能试听只说明引擎支持朗读；应用仍可能因绑定失败得到 ERROR。可尝试省电白名单或换用 Google 语音服务)",
                )
                tts?.shutdown()
                if (cont.isActive) cont.resume(null)
                return@OnInitListener
            }
            val langResult = tts?.setLanguage(Locale.CHINESE)
            if (langResult == TextToSpeech.LANG_MISSING_DATA || langResult == TextToSpeech.LANG_NOT_SUPPORTED) {
                Log.w(TAG, "System TTS: Chinese not supported (result=$langResult), trying default locale")
                tts?.language = Locale.getDefault()
            }
            if (cont.isActive) cont.resume(tts!!)
        }
        tts = if (enginePackage.isNullOrBlank()) {
            TextToSpeech(context, onInit)
        } else {
            TextToSpeech(context, onInit, enginePackage)
        }
        cont.invokeOnCancellation {
            runCatching {
                tts.stop()
                tts.shutdown()
            }
        }
    }

    /**
     * @param shutdownEngineAfter true：单次调用路径，完成后 shutdown；false：会话复用，仅 stop/清文件。
     */
    private suspend fun runSynthesizeToPcm(
        tts: TextToSpeech,
        context: Context,
        text: String,
        speedMultiplier: Float,
        shutdownEngineAfter: Boolean,
    ): TtsAudioResult? = suspendCancellableCoroutine { cont ->
        val utteranceId = "system_tts_${System.nanoTime()}"
        val tmpFile = File(context.cacheDir, "system_tts_$utteranceId.wav")
        runCatching { tts.stop() }
        tts.setSpeechRate(speedMultiplier)
        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(uid: String?) {}
            @Suppress("OVERRIDE_DEPRECATION")
            override fun onError(uid: String?) {
                Log.e(TAG, "System TTS synthesis error for utterance $uid")
                if (shutdownEngineAfter) runCatching { tts.shutdown() }
                tmpFile.delete()
                if (cont.isActive) cont.resume(null)
            }
            override fun onDone(uid: String?) {
                if (uid != utteranceId) return
                try {
                    val result = readWavAsPcm(tmpFile)
                    if (cont.isActive) cont.resume(result)
                } catch (e: Exception) {
                    Log.e(TAG, "System TTS: failed to read output WAV", e)
                    if (cont.isActive) cont.resume(null)
                } finally {
                    if (shutdownEngineAfter) runCatching { tts.shutdown() }
                    tmpFile.delete()
                }
            }
        })
        val params = Bundle().apply {
            putString(TextToSpeech.Engine.KEY_PARAM_UTTERANCE_ID, utteranceId)
        }
        val queueResult = tts.synthesizeToFile(text, params, tmpFile, utteranceId)
        if (queueResult != TextToSpeech.SUCCESS) {
            Log.e(TAG, "System TTS: synthesizeToFile failed ($queueResult)")
            if (shutdownEngineAfter) runCatching { tts.shutdown() }
            tmpFile.delete()
            if (cont.isActive) cont.resume(null)
        }
        cont.invokeOnCancellation {
            runCatching {
                tts.stop()
                if (shutdownEngineAfter) tts.shutdown()
            }
            tmpFile.delete()
        }
    }

    private suspend fun synthesizeOnce(
        context: Context,
        text: String,
        speedMultiplier: Float,
        enginePackage: String?,
    ): TtsAudioResult? {
        val tts = connectTtsOnce(context, enginePackage) ?: return null
        return runSynthesizeToPcm(tts, context, text, speedMultiplier, shutdownEngineAfter = true)
    }

    /**
     * 播客等批量合成时复用同一 [TextToSpeech]，避免每次 init/shutdown 导致系统侧反复绑定/断开。
     */
    class TtsSynthesisSession private constructor(
        private val appCtx: Context,
    ) {
        companion object {
            fun create(context: Context): TtsSynthesisSession =
                TtsSynthesisSession(context.applicationContext)
        }

        private val mutex = Mutex()
        private var tts: TextToSpeech? = null
        private var loggedReuseHint = false

        /**
         * 端侧 / 端云协同播客统一单人播报：系统 TTS 跟随系统设置中选定的音色，不再按 speaker 调 setVoice。
         * （部分 OEM 引擎如 OPPO 无障碍引擎在 synthesizeToFile 下会忽略 setVoice，只用系统全局选定音色，
         * 逐句 setVoice 无效；双人多音色仅在纯云端火山引擎 TTS 下支持。）
         */
        suspend fun synthesize(
            text: String,
            speedMultiplier: Float = 1.0f,
        ): TtsAudioResult? =
            mutex.withLock {
                withContext(Dispatchers.Main) {
                    if (tts == null) {
                        val userEngine = preferredTtsEnginePackage(appCtx)
                        repeat(INIT_RETRY_MAX) { attempt ->
                            val engine = when {
                                userEngine != null -> connectTtsOnce(appCtx, userEngine) ?: connectTtsOnce(appCtx, null)
                                else -> connectTtsOnce(appCtx, null)
                            }
                            if (engine != null) {
                                tts = engine
                                if (!loggedReuseHint) {
                                    loggedReuseHint = true
                                    Log.i(TAG, "TTS session: 引擎已绑定，本段播客后续合成复用此连接（减少反复断连）")
                                }
                                return@repeat
                            }
                            if (attempt < INIT_RETRY_MAX - 1) {
                                Log.w(
                                    TAG,
                                    "TTS session init 失败，${INIT_RETRY_DELAY_MS}ms 后重试 (${attempt + 2}/$INIT_RETRY_MAX)",
                                )
                                delay(INIT_RETRY_DELAY_MS)
                            }
                        }
                    }
                    val engine = tts ?: return@withContext null
                    runSynthesizeToPcm(engine, appCtx, text, speedMultiplier, shutdownEngineAfter = false)
                }
            }

        suspend fun close() {
            mutex.withLock {
                withContext(Dispatchers.Main) {
                    runCatching {
                        tts?.stop()
                        tts?.shutdown()
                    }
                    tts = null
                }
            }
        }
    }

    /**
     * 读取 WAV 文件，跳过 44 字节标准 PCM WAV header，返回 [TtsAudioResult]。
     * 从 header 中解析采样率；不支持非标准 header 的 WAV。
     */
    private fun readWavAsPcm(file: File): TtsAudioResult? {
        if (!file.exists() || file.length() < 44) {
            Log.e(TAG, "WAV file missing or too small: ${file.length()} bytes")
            return null
        }
        val bytes = file.readBytes()
        val buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        // Validate "RIFF" and "WAVE"
        val riff = ByteArray(4).also { buffer.get(it) }
        if (String(riff) != "RIFF") {
            Log.e(TAG, "Not a RIFF file")
            return null
        }
        buffer.int  // file size - 8
        val wave = ByteArray(4).also { buffer.get(it) }
        if (String(wave) != "WAVE") {
            Log.e(TAG, "Not a WAVE file")
            return null
        }
        // Find "fmt " chunk
        var sampleRate = 16000
        var dataOffset = 44
        var pos = 12
        while (pos < bytes.size - 8) {
            buffer.position(pos)
            val chunkId = ByteArray(4).also { buffer.get(it) }
            val chunkSize = buffer.int
            val chunkIdStr = String(chunkId)
            if (chunkIdStr == "fmt ") {
                buffer.short  // audioFormat (PCM = 1)
                buffer.short  // numChannels
                sampleRate = buffer.int
            } else if (chunkIdStr == "data") {
                dataOffset = pos + 8
                break
            }
            pos += 8 + chunkSize
        }
        val pcm = bytes.copyOfRange(dataOffset, bytes.size)
        return TtsAudioResult(pcm = pcm, sampleRate = sampleRate)
    }
}
