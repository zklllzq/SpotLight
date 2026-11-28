package com.xmankevin.lightspot.ui.screens

/** 首页下拉胶囊要不要走演练。正式包恒为真实刷新。 */
internal data class DebugPullScript(
    val dryRun: Boolean,
    val pull: DebugPullTriagePreview,
    val auto: DebugPullTriagePreview,
    val fakeAutoToken: Int,
) {
    companion object {
        val Live = DebugPullScript(
            dryRun = false,
            pull = DebugPullTriagePreview.None,
            auto = DebugPullTriagePreview.None,
            fakeAutoToken = 0,
        )
    }
}
