package com.xmankevin.lightspot.data.json

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull

/**
 * JSON 树宽松取值（解析 LLM 输出 / 第三方接口用）：类型不符一律返回 null，不抛异常。
 * 标量互通：数字可按字符串读出，带引号的数字/布尔也可按数字/布尔读出。
 */

/** 宽松解析（[LightSpotJsonEngine.lenient]）：非法 JSON 返回 null。 */
fun parseJsonOrNull(text: String): JsonElement? =
    runCatching { LightSpotJsonEngine.lenient.parseToJsonElement(text) }.getOrNull()

fun parseJsonObjectOrNull(text: String): JsonObject? = parseJsonOrNull(text) as? JsonObject

fun parseJsonArrayOrNull(text: String): JsonArray? = parseJsonOrNull(text) as? JsonArray

fun JsonElement?.asObjectOrNull(): JsonObject? = this as? JsonObject

fun JsonElement?.asArrayOrNull(): JsonArray? = this as? JsonArray

fun JsonElement?.asPrimitiveOrNull(): JsonPrimitive? = (this as? JsonPrimitive)?.takeUnless { it is JsonNull }

fun JsonElement?.asStringOrNull(): String? = asPrimitiveOrNull()?.content

fun JsonElement?.asLongOrNull(): Long? = asPrimitiveOrNull()?.let { p ->
    p.longOrNull ?: p.doubleOrNull?.takeIf { it % 1.0 == 0.0 }?.toLong()
}

fun JsonElement?.asIntOrNull(): Int? = asLongOrNull()?.takeIf { it in Int.MIN_VALUE..Int.MAX_VALUE }?.toInt()

fun JsonElement?.asBooleanOrNull(): Boolean? = asPrimitiveOrNull()?.let { p ->
    p.booleanOrNull ?: p.content.lowercase().toBooleanStrictOrNull()
}
