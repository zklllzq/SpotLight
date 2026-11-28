package com.xmankevin.lightspot.ui.business.feed

/** 横屏父栏描边：位移到位后先放开描边，文章本身仍留到收回结束。 */
internal fun feedCardSelectionBorderVisible(
    link: String,
    selectedLink: String?,
    borderReleased: Boolean,
): Boolean = selectedLink != null && link == selectedLink && !borderReleased
