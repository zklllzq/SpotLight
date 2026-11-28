package com.xmankevin.lightspot.data.json

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json

/**
 * 全仓库唯一的 JSON 配置入口。落盘 JSON（DataStore / sidecar / 配置导入导出）与网络响应解析都走 [shared]。
 *
 * 选项对齐旧 Gson 磁盘格式：
 * - [Json.configuration] `encodeDefaults`：默认值照写（旧包读得回来）；
 * - `explicitNulls = false`：null 字段不写、缺字段的可空属性解为 null；
 * - `coerceInputValues`：非空属性遇 null / 未知枚举时回落 Kotlin 默认值；
 * - `ignoreUnknownKeys`：新包写的字段旧包能跳过，反之亦然；
 * - `isLenient`：兼容引号包裹的数字/布尔（旧 Gson 宽松读写产物）。
 */
object LightSpotJsonEngine {

    val shared: Json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        explicitNulls = false
        encodeDefaults = true
        isLenient = true
        allowSpecialFloatingPointValues = true
    }

    /** 解析 LLM / 第三方输出：在 [shared] 之上再容忍注释与尾逗号（对齐旧 Gson `JsonParser` 宽松读法）。 */
    @OptIn(ExperimentalSerializationApi::class)
    val lenient: Json = Json(shared) {
        allowComments = true
        allowTrailingComma = true
    }

    /**
     * 与旧 Gson 默认 `htmlSafe` 输出逐字节一致：`< > & = '` 与 U+2028/U+2029 转成 `\uXXXX`。
     * 只用于参与指纹/判等的序列化结果（正文块），其余落盘格式无须对齐字节。
     * 这几个字符在合法 JSON 里只可能出现在字符串内，整串替换安全。
     */
    fun htmlSafe(json: String): String {
        var firstHit = -1
        for (i in json.indices) {
            if (needsHtmlEscape(json[i])) {
                firstHit = i
                break
            }
        }
        if (firstHit < 0) return json
        val out = StringBuilder(json.length + 16)
        out.append(json, 0, firstHit)
        for (i in firstHit until json.length) {
            val c = json[i]
            if (needsHtmlEscape(c)) {
                out.append("\\u")
                val hex = c.code.toString(16)
                repeat(4 - hex.length) { out.append('0') }
                out.append(hex)
            } else {
                out.append(c)
            }
        }
        return out.toString()
    }

    private fun needsHtmlEscape(c: Char): Boolean =
        c == '<' || c == '>' || c == '&' || c == '=' || c == '\'' || c == '\u2028' || c == '\u2029'
}
