package com.xmankevin.lightspot.util.display

/**
 * 用户可见文案格式化的唯一入口（DCS）。本对象只含纯文本接口，属 `:core:display` 预备层（不得依赖 data / ui）；
 * 文章块 / span / sidecar 接口为本对象的扩展函数，见 [DisplayCopyGatewayArticles.kt]（app 层）。
 */
object DisplayCopyGateway {

    fun formatForDisplay(text: String, kind: DisplayTextKind): String =
        when (kind) {
            DisplayTextKind.Raw, DisplayTextKind.Code -> text
            else -> DisplayCopyCache.getOrCompute(kind, text)
        }

    fun formatForDisplayUncached(text: String, kind: DisplayTextKind): String =
        DisplayCopyFormatter.formatForDisplayUncached(text, kind)
}
