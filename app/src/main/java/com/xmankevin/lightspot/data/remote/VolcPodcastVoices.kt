package com.xmankevin.lightspot.data.remote

/**
 * 火山 PodcastTTS（`volc.service_type.10050`）专用说话人音色。
 *
 * 勿使用普通语音合成音色（如 `*_moon_bigtts`），否则会报
 * `resource ID is mismatched with speaker related resource`。
 * 与官方播客示例一致：一男一女 saturn 播客音色。
 */
object VolcPodcastVoices {
    const val FEMALE_HOST = "zh_female_mizaitongxue_v2_saturn_bigtts"
    const val MALE_HOST = "zh_male_dayixiansheng_v2_saturn_bigtts"

    /** 个性化「女声 / 男声」→ 播客 API 音色 ID。 */
    fun voiceIdForGender(gender: String): String =
        if (gender.equals("female", ignoreCase = true)) FEMALE_HOST else MALE_HOST

    fun dualSpeakerIds(hostGender: String, guestGender: String): Pair<String, String> =
        voiceIdForGender(hostGender) to voiceIdForGender(guestGender)
}
