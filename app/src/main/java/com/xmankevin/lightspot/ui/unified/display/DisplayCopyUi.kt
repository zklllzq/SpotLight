package com.xmankevin.lightspot.ui.unified.display

import com.xmankevin.lightspot.util.display.DisplayTextKind
import com.xmankevin.lightspot.util.display.DisplayCopyGateway

/** Unified / business 组件内短文案格式化（DCS 内部 API，Screen 层请用 [DisplayText]）。 */
internal fun displayCopyForUi(text: String, kind: DisplayTextKind): String =
    DisplayCopyGateway.formatForDisplay(text, kind)
