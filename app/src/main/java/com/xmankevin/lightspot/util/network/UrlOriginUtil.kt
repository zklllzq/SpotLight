package com.xmankevin.lightspot.util.network
import java.net.URL

/**
 * 从任意 URL 解析站点 Origin（scheme + host + "/"），用于请求头 Referer 等。
 * 不绑定具体 RSS 源，新增订阅源无需改代码。
 *
 * 例如：https://www.tmtpost.com/7904685.html -> https://www.tmtpost.com/
 */
object UrlOriginUtil {

    fun urlOrigin(url: String?): String? {
        if (url.isNullOrBlank()) return null
        return runCatching {
            val u = URL(url)
            "${u.protocol}://${u.host}/"
        }.getOrNull()
    }
}
