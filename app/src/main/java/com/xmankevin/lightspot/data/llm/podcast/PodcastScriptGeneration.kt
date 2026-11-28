package com.xmankevin.lightspot.data.llm.podcast

/** 播客脚本生成结果：脚本 + 生成时的提示词版本（只记录，不参与缓存命中）。 */
data class PodcastScriptGeneration(
    val script: String,
    val promptVersion: Int = PodcastRunner.PROMPT_VERSION,
)
