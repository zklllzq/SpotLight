package com.xmankevin.lightspot.data.llm.translate
/**
 * 端侧/云侧翻译任务结果。
 * [partialSuccess] 为 true 时：已落下至少一段可用译文，仍有失败段；队列记「部分运行成功」。
 * 一段都没有时不得用本类型包一层假成功，须 [Result.failure]。
 */
data class OnDeviceTranslateOutcome(
    val title: String,
    val body: String,
    val partialSuccess: Boolean,
    val committedUnitCount: Int = 0,
    val failedUnitCount: Int = 0,
    /**
     * 正文是否为段级 HTML 稿。为 true 时 finalize 只包展示壳，禁止再走整篇重解析
     * （依赖草稿在场判断会在全文成功清草稿后失效，故由出参自带）。
     */
    val isHtml: Boolean = false,
    /** 产出方已对整篇原文做过 [TranslationBodyHealth.evaluateCloudBody]；finalize 不再重复体检。 */
    val bodyHealthChecked: Boolean = false,
) {
    fun toPair(): Pair<String, String> = title to body
}

object OnDeviceTranslateLiveCommit {
    @Volatile
    var listener: ((OnDeviceTranslateLiveSnapshot) -> Unit)? = null

    fun dispatch(snapshot: OnDeviceTranslateLiveSnapshot) {
        listener?.invoke(snapshot)
    }
}

data class OnDeviceTranslateLiveSnapshot(
    val link: String,
    val title: String,
    val body: String,
    val partialSuccess: Boolean,
    val isTranslating: Boolean,
)
