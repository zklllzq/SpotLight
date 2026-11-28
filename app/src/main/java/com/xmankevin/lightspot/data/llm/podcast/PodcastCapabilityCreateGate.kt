package com.xmankevin.lightspot.data.llm.podcast
import com.xmankevin.lightspot.data.prefs.AiCapability
import com.xmankevin.lightspot.data.prefs.disabledActionToast

/**
 * AI 播客在能力管理中设为「不运行」时，禁止新建播客卡片。
 * Toast 文案与其它手动触发能力共用 [AiCapability.disabledActionToast]。
 */
internal object PodcastCapabilityCreateGate {

    /**
     * @return 应展示的 Toast；`null` 表示可以创建。
     */
    fun blockedCreateToast(capabilityDisabled: Boolean): String? =
        if (capabilityDisabled) AiCapability.PODCAST.disabledActionToast() else null
}
