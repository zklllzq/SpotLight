package com.xmankevin.lightspot.native

import android.content.Context
import android.os.Build
import android.provider.Settings
import android.speech.tts.TextToSpeech
import android.speech.tts.Voice
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import kotlin.coroutines.resume

private const val CATALOG_TAG = "SystemTtsVoiceCatalog"

/**
 * 系统 TTS 中文音色目录（§7 调研交付）。
 *
 * **双人播报可行性**：仅当 [SurveyResult.dualVoiceFeasible] 为 true（至少 2 个可区分性别音色）时，
 * 产品层才应启用双人模式；否则降级为单人播报。
 */
object SystemTtsVoiceCatalog {

    /** 设置项「女声」对应的系统 TTS 展示名（OPPO 等 OEM 常见命名）。 */
    const val PREFERENCE_FEMALE_VOICE_DISPLAY_NAME = "中文（温柔女声）"

    /** 设置项「男声」对应的系统 TTS 展示名（OPPO 等 OEM 常见命名）。 */
    const val PREFERENCE_MALE_VOICE_DISPLAY_NAME = "中文（明朗男声）"

    /** 将 DataStore 中的 female/male/M1 等偏好映射为系统音色展示名。 */
    internal fun resolveDisplayNameForPreference(preference: String): String =
        when (preference.trim().lowercase(Locale.ROOT)) {
            "female", "f1" -> PREFERENCE_FEMALE_VOICE_DISPLAY_NAME
            "male", "m1" -> PREFERENCE_MALE_VOICE_DISPLAY_NAME
            else -> preference
        }

    /** 按展示名精确匹配；未命中时按 OEM 关键词（温柔女声 / 明朗男声）回退。 */
    internal fun findVoiceByDisplayName(voices: List<Voice>, displayName: String): Voice? {
        voices.firstOrNull { it.name == displayName }?.let { return it }
        return when (displayName) {
            PREFERENCE_FEMALE_VOICE_DISPLAY_NAME ->
                voices.firstOrNull { it.name.contains("温柔") && it.name.contains("女声") }
            PREFERENCE_MALE_VOICE_DISPLAY_NAME ->
                voices.firstOrNull { it.name.contains("明朗") && it.name.contains("男") }
            else -> voices.firstOrNull { it.name.contains(displayName) }
        }
    }

    data class ZhVoiceInfo(
        val name: String,
        val locale: String,
        /** 男 / 女 / null（无法从名称或 features 推断） */
        val genderHint: String?,
        val enginePackage: String?,
    )

    data class SurveyResult(
        val enginePackage: String?,
        val voices: List<ZhVoiceInfo>,
        /** 可解析出性别的不同音色数（男+女去重） */
        val distinctGenderCount: Int,
        /** distinctGenderCount >= 2 时可在运行时启用双人播报 */
        val dualVoiceFeasible: Boolean,
    ) {
        val conclusion: String
            get() = when {
                voices.isEmpty() ->
                    "当前 TTS 引擎无可用中文音色，双人播报不可行。"
                dualVoiceFeasible ->
                    "检测到 $distinctGenderCount 种可区分性别中文音色（共 ${voices.size} 个），API 层可支持双人播报；OEM 实际听感需真机验证。"
                voices.size >= 2 ->
                    "有 ${voices.size} 个中文音色但性别难以区分，建议降级单人播报。"
                else ->
                    "仅 ${voices.size} 个中文音色，双人播报不可行，应降级单人播报。"
            }
    }

    /** 枚举当前系统 TTS 引擎下的中文 [Voice] 列表并输出双人播报可行性结论。 */
    suspend fun surveyZhVoices(context: Context): SurveyResult = withContext(Dispatchers.Main) {
        val appCtx = context.applicationContext
        val enginePackage = Settings.Secure.getString(appCtx.contentResolver, "tts_default_synth")
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
        val (rawVoices, chineseLangReady) = withTimeoutOrNull(15_000L) {
            listVoicesOnce(appCtx, enginePackage)
        } ?: (emptyList<Voice>() to false)
        if (rawVoices.isEmpty()) {
            Log.w(CATALOG_TAG, "survey: raw voice list empty (engine=$enginePackage langReady=$chineseLangReady)")
        } else {
            rawVoices.forEach { voice ->
                Log.d(
                    CATALOG_TAG,
                    "survey: rawVoice name=${voice.name} locale=${voice.locale} " +
                        "features=${voice.features.joinToString(",")}",
                )
            }
        }
        val zhVoices = selectChineseVoices(rawVoices, chineseLangReady)
            .map { voice ->
                ZhVoiceInfo(
                    name = voice.name,
                    locale = voice.locale.toString(),
                    genderHint = genderHintFromVoice(voice),
                    enginePackage = enginePackage,
                )
            }
            .distinctBy { it.name }
        val genderHints = zhVoices.mapNotNull { it.genderHint }.distinct()
        val distinctGenderCount = genderHints.size
        val result = SurveyResult(
            enginePackage = enginePackage,
            voices = zhVoices,
            distinctGenderCount = distinctGenderCount,
            dualVoiceFeasible = distinctGenderCount >= 2,
        )
        Log.i(
            CATALOG_TAG,
            "survey: engine=$enginePackage zhCount=${zhVoices.size} genders=$genderHints feasible=${result.dualVoiceFeasible}; ${result.conclusion}",
        )
        result
    }

    /**
     * 与 [SystemTtsService] 一致：先 setLanguage(中文) 再读 voices。
     * 部分 OEM（如 OPPO 无障碍 TTS）在默认 locale 下 [TextToSpeech.voices] 为空或不含中文项。
     */
    internal fun selectChineseVoices(
        rawVoices: List<Voice>,
        chineseLangReady: Boolean,
    ): List<Voice> {
        if (rawVoices.isEmpty()) return emptyList()
        val filtered = rawVoices.filter { isChineseVoice(it) }
        if (filtered.isNotEmpty()) return filtered.distinctBy { it.name }
        // setLanguage(中文) 成功但 locale 非标准（如 OPPO 的 chn）时，名称常含「中文」。
        if (chineseLangReady) {
            return rawVoices.filter { voice ->
                voice.name.contains("中文") ||
                    voice.locale.toString().equals("chn", ignoreCase = true)
            }.distinctBy { it.name }
        }
        return emptyList()
    }

    internal fun isChineseLanguageAvailable(langResult: Int): Boolean =
        langResult != TextToSpeech.LANG_MISSING_DATA &&
            langResult != TextToSpeech.LANG_NOT_SUPPORTED

    private suspend fun listVoicesOnce(context: Context, enginePackage: String?): Pair<List<Voice>, Boolean>? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.LOLLIPOP) return emptyList<Voice>() to false
        return suspendCancellableCoroutine { cont ->
            var tts: TextToSpeech? = null
            val onInit = TextToSpeech.OnInitListener { status ->
                if (status != TextToSpeech.SUCCESS) {
                    tts?.shutdown()
                    if (cont.isActive) cont.resume(null)
                    return@OnInitListener
                }
                val engine = tts ?: run {
                    if (cont.isActive) cont.resume(null)
                    return@OnInitListener
                }
                var chineseReady = isChineseLanguageAvailable(engine.setLanguage(Locale.CHINESE))
                if (!chineseReady) {
                    val zhCnResult = engine.setLanguage(Locale.forLanguageTag("zh-CN"))
                    chineseReady = isChineseLanguageAvailable(zhCnResult)
                    if (chineseReady) {
                        Log.d(CATALOG_TAG, "listVoices: Locale.CHINESE unavailable, zh-CN ok ($zhCnResult)")
                    } else {
                        val zhHansResult = engine.setLanguage(Locale.SIMPLIFIED_CHINESE)
                        chineseReady = isChineseLanguageAvailable(zhHansResult)
                        if (!chineseReady) {
                            Log.w(
                                CATALOG_TAG,
                                "listVoices: Chinese not available (zh-CN=$zhCnResult zh-Hans=$zhHansResult), " +
                                    "falling back to name/locale filter",
                            )
                        }
                    }
                }
                val voices = runCatching { engine.voices?.toList().orEmpty() }.getOrDefault(emptyList())
                Log.d(
                    CATALOG_TAG,
                    "listVoices: engine=$enginePackage langReady=$chineseReady rawCount=${voices.size}",
                )
                engine.shutdown()
                if (cont.isActive) cont.resume(voices to chineseReady)
            }
            tts = if (enginePackage.isNullOrBlank()) {
                TextToSpeech(context, onInit)
            } else {
                TextToSpeech(context, onInit, enginePackage)
            }
            cont.invokeOnCancellation { runCatching { tts.shutdown() } }
        }
    }

    internal fun isChineseVoice(voice: Voice): Boolean {
        val locale = voice.locale
        val lang = locale.language.lowercase(Locale.ROOT)
        if (lang in chineseLanguageCodes) return true
        if (locale.toString().lowercase(Locale.ROOT).contains("zh")) return true
        val haystack = buildString {
            append(voice.name)
            append(' ')
            append(locale)
            append(' ')
            append(voice.features.joinToString(" "))
        }
        val h = haystack.lowercase(Locale.ROOT)
        if (h.contains("chinese") || h.contains("cmn") || h.contains("mandarin")) return true
        if (h.contains("zh")) return true
        if (haystack.contains("中文") || haystack.contains("国语") || haystack.contains("普通话")) return true
        // OEM 如 OPPO：「中文（温柔女声）」；排除「英文（女声）」等
        if ((haystack.contains("女声") || haystack.contains("男声")) && !haystack.contains("英文")) return true
        return false
    }

    private val chineseLanguageCodes = setOf("zh", "zho", "cmn", "chn", "yue", "wuu", "hak", "nan")

    private fun genderHintFromVoice(voice: Voice): String? {
        val featureStr = voice.features.joinToString(" ")
        return genderHintFromVoiceNameAndHints("${voice.name} ${voice.locale} $featureStr")
    }

    private fun genderHintFromVoiceNameAndHints(haystackRaw: String): String? {
        val h = haystackRaw.lowercase(Locale.ROOT)
        if (h.contains("female") || h.contains("woman") || haystackRaw.contains("女声") || h.contains("女孩")) return "女"
        if (Regex("\\bmale\\b").containsMatchIn(h) || haystackRaw.contains("男声") || h.contains("男生")) return "男"
        if (haystackRaw.contains("温柔") || haystackRaw.contains("清冷")) return "女"
        if (haystackRaw.contains("明朗") && haystackRaw.contains("男")) return "男"
        return null
    }
}
