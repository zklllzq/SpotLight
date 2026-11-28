package com.xmankevin.lightspot.data.json.stream

import com.xmankevin.lightspot.data.json.LightSpotJsonEngine
import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerializationStrategy
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.JsonUnquotedLiteral

/** 读出当前一个完整值（对象/数组/标量）为 [JsonElement]；数字保留原字面量。 */
@OptIn(ExperimentalSerializationApi::class)
fun JsonStreamReadEngine.readElement(): JsonElement = when (peek()) {
    JsonStreamToken.BEGIN_OBJECT -> {
        beginObject()
        val map = LinkedHashMap<String, JsonElement>()
        while (hasNext()) {
            val key = nextName()
            map[key] = readElement()
        }
        endObject()
        JsonObject(map)
    }
    JsonStreamToken.BEGIN_ARRAY -> {
        beginArray()
        val list = ArrayList<JsonElement>()
        while (hasNext()) list.add(readElement())
        endArray()
        JsonArray(list)
    }
    JsonStreamToken.STRING -> JsonPrimitive(nextString())
    JsonStreamToken.NUMBER -> JsonUnquotedLiteral(nextNumberLiteral())
    JsonStreamToken.BOOLEAN -> JsonPrimitive(nextBoolean())
    JsonStreamToken.NULL -> {
        nextNull()
        JsonNull
    }
    else -> throw JsonStreamSyntaxException("此处没有值: ${peek()}")
}

fun <T> JsonStreamReadEngine.decode(
    deserializer: DeserializationStrategy<T>,
    json: Json = LightSpotJsonEngine.shared,
): T = json.decodeFromJsonElement(deserializer, readElement())

/** 写出 [element]；对象内 null 成员按 [JsonStreamWriteEngine.serializeNulls] 处理。 */
fun JsonStreamWriteEngine.writeElement(element: JsonElement) {
    when (element) {
        is JsonObject -> {
            beginObject()
            for ((key, value) in element) {
                name(key)
                writeElement(value)
            }
            endObject()
        }
        is JsonArray -> {
            beginArray()
            element.forEach { writeElement(it) }
            endArray()
        }
        JsonNull -> nullValue()
        is JsonPrimitive -> if (element.isString) value(element.content) else jsonValue(element.content)
    }
}

fun <T> JsonStreamWriteEngine.encode(
    serializer: SerializationStrategy<T>,
    value: T,
    json: Json = LightSpotJsonEngine.shared,
) {
    writeElement(json.encodeToJsonElement(serializer, value))
}
