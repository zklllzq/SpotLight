package com.xmankevin.lightspot.data.prefs

/** 模型选择：始终使用端侧 / 无网络时使用端侧 / 不使用端侧。 */
object ModelChoice {
    const val ALWAYS_ON_DEVICE = "always_on_device"
    const val ON_DEVICE_WHEN_OFFLINE = "on_device_when_offline"
    const val CLOUD_ONLY = "cloud_only"
    /** 该能力云端与端侧均不执行（需在路由层显式处理）。 */
    const val DISABLED = "disabled"
    /** 播客专用（历史值）：曾表示「云端改写 + 端侧语音」；语音侧已固定为系统 TTS，读配置时归一为 [CLOUD_ONLY]。 */
    const val CLOUD_REWRITE_TTS_ON_DEVICE = "cloud_rewrite_tts_on_device"
    /** 播客专用：DeepSeek 云端生成脚本 + Android 系统 TTS 合成（不走火山 TTS）。 */
    const val CLOUD_TEXT_SYSTEM_TTS = "cloud_text_system_tts"
}
