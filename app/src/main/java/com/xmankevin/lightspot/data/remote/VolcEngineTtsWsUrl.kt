package com.xmankevin.lightspot.data.remote

/** 播客 WebSocket 地址拼装：把 resource_id / resourceId 两种写法都写入 query（覆盖已有同名参数）。 */
internal object VolcEngineTtsWsUrl {
    internal fun upsertResourceIdForUrl(baseUrl: String, resourceId: String): String {
        val url = baseUrl.trim()
        val normalizedResourceId = resourceId.trim()
        if (url.isEmpty() || normalizedResourceId.isEmpty()) return url

        val split = url.split("?", limit = 2)
        if (split.size == 1) {
            return "$url?resource_id=$normalizedResourceId&resourceId=$normalizedResourceId"
        }

        val base = split[0]
        val query = split[1]
        val keptParams = query
            .split("&")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .filterNot { param ->
                val key = param.substringBefore("=").trim()
                key.equals("resource_id", ignoreCase = true) ||
                    key.equals("resourceId", ignoreCase = true)
            }

        val mergedQuery = (
            keptParams +
                "resource_id=$normalizedResourceId" +
                "resourceId=$normalizedResourceId"
            ).joinToString("&")
        return "$base?$mergedQuery"
    }
}
