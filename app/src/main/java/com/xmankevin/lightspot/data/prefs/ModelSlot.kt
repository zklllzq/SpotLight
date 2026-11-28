package com.xmankevin.lightspot.data.prefs

/**
 * 模型槽位枚举：主模型（摘要+翻译等）+ Embedding。
 * 所有端侧 AI 任务（摘要、翻译、收藏一句话等）共用 [SUMMARY] 槽位上可选 Main 或 Main Lite 权重；Embedding 独立。
 */
enum class ModelSlot(val prefix: String, val displayName: String) {
    /** 主模型（多文/收藏/单篇摘要、文章翻译等）；可部署第二套 [main_lite] 权重。 */
    SUMMARY("summary", "Main 模型"),
    /** Embedding 模型（语义去重） */
    EMBED("embed", "Embedding 模型"),
    /**
     * 已废弃：原预留 TTS 模型槽位；端侧播客语音现仅使用 Android 系统 TTS，勿再导入此槽位。
     * 枚举保留以兼容旧键名与 `when` 穷尽分支。
     */
    TTS("tts", "TTS 模型（已废弃）");
}
