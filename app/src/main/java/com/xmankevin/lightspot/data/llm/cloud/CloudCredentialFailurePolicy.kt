package com.xmankevin.lightspot.data.llm.cloud

/**
 * 云端账号/密钥缺失类失败的用户可见文案。
 * 推理任务列表用它区分「模型抽风」与「根本没配 Key」。
 */
object CloudCredentialFailurePolicy {
    const val DEEPSEEK_MISSING =
        "未配置 DeepSeek 密钥，请到「设置 → 云端大模型」配置后再试"
    const val VOLC_MISSING =
        "未配置火山引擎账号，请到「设置 → 云端大模型」配置后再试"
    const val STATUS_LABEL = "未配置密钥"

    /** 判定沿异常链找 [CloudCredentialMissingException]；已落盘的失败原因只认上面两条原文。 */
    fun isCredentialFailure(error: Throwable?): Boolean = missingCopyOrNull(error) != null

    fun isCredentialFailureMessage(message: String?): Boolean =
        message?.trim() == DEEPSEEK_MISSING || message?.trim() == VOLC_MISSING

    /** 映射为列表/详情展示文案；非密钥类返回 null。 */
    fun userFacingOrNull(error: Throwable?): String? = missingCopyOrNull(error)

    private fun missingCopyOrNull(error: Throwable?): String? =
        generateSequence(error) { it.cause }
            .take(8)
            .firstNotNullOfOrNull { e ->
                (e as? CloudCredentialMissingException)?.message
                    ?: e.message?.takeIf { isCredentialFailureMessage(it) }?.trim()
            }
}

/** 云端账号或密钥没配。由抛出点指明是哪一家，不靠文案子串猜。 */
class CloudCredentialMissingException private constructor(copy: String) : IllegalStateException(copy) {
    companion object {
        fun deepSeek() = CloudCredentialMissingException(CloudCredentialFailurePolicy.DEEPSEEK_MISSING)
        fun volc() = CloudCredentialMissingException(CloudCredentialFailurePolicy.VOLC_MISSING)
    }
}
