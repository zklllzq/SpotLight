package com.xmankevin.lightspot.data.prefs

/** 资讯正文自动缓存的网络条件：关 / 仅 WLAN / WLAN 与蜂窝均可（会消耗移动数据）。 */
enum class ArticleAutoCacheMode {
    OFF,
    WLAN_ONLY,
    ALWAYS;

    companion object {
        fun fromStorage(value: String?): ArticleAutoCacheMode =
            entries.firstOrNull { it.name == value } ?: OFF
    }
}
