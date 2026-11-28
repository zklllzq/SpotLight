package com.xmankevin.lightspot.data.model

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerializationException
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put

/**
 * SpanSegment 落盘协议：`type` + 字段；布尔仅 true 时写、可空仅非空时写。
 * 写出顺序即磁盘字节顺序（正文块指纹依赖），只许追加字段。
 */
@OptIn(ExperimentalSerializationApi::class)
object SpanSegmentJsonEngine : KSerializer<SpanSegment> {

    override val descriptor: SerialDescriptor =
        SerialDescriptor("com.xmankevin.lightspot.SpanSegment", JsonObject.serializer().descriptor)

    override fun serialize(encoder: Encoder, value: SpanSegment) {
        encoder.asJson().encodeJsonElement(encode(value))
    }

    override fun deserialize(decoder: Decoder): SpanSegment =
        decode(decoder.asJson().decodeJsonElement())
            ?: throw SerializationException("未知 SpanSegment")

    fun encode(value: SpanSegment): JsonObject = buildJsonObject {
        when (value) {
            is SpanSegment.TextSpan -> {
                put(KEY_TYPE, "TextSpan")
                put(KEY_TEXT, value.text)
                if (value.bold) put(KEY_BOLD, true)
                if (value.italic) put(KEY_ITALIC, true)
                if (value.underline) put(KEY_UNDERLINE, true)
                if (value.strikethrough) put(KEY_STRIKETHROUGH, true)
                if (value.code) put(KEY_CODE_SPAN, true)
                if (value.superscript) put(KEY_SUPERSCRIPT, true)
                if (value.subscript) put(KEY_SUBSCRIPT, true)
                if (value.highlight) put(KEY_HIGHLIGHT, true)
                if (value.small) put(KEY_SMALL, true)
                value.color?.let { put(KEY_COLOR, it) }
                value.backgroundColor?.let { put(KEY_BG_COLOR, it) }
                value.link?.let { put(KEY_LINK, it) }
                value.fontSize?.let { put(KEY_FONT_SIZE, it.toDouble()) }
                if (value.preserveWhitespace) put(KEY_PRESERVE_WS, true)
                value.textTransform?.let { put(KEY_TEXT_TRANSFORM, it) }
                value.letterSpacing?.let { put(KEY_LETTER_SPACING, it.toDouble()) }
                value.tooltip?.let { put(KEY_TOOLTIP, it) }
            }
            is SpanSegment.LinkDecorationSpan -> {
                put(KEY_TYPE, "LinkDecorationSpan")
                put(KEY_SYMBOL, value.symbol)
                value.link?.let { put(KEY_LINK, it) }
            }
            is SpanSegment.InlineImageSpan -> {
                put(KEY_TYPE, "InlineImageSpan")
                put(KEY_URL, value.url)
            }
        }
    }

    /** 未知 type / 非对象返回 null，由列表调用方跳过（与旧读法一致）。 */
    fun decode(element: JsonElement): SpanSegment? {
        val obj = element as? JsonObject ?: return null
        return when (obj.str(KEY_TYPE)) {
            "TextSpan" -> SpanSegment.TextSpan(
                text = obj.str(KEY_TEXT) ?: "",
                bold = obj.bool(KEY_BOLD) ?: false,
                italic = obj.bool(KEY_ITALIC) ?: false,
                underline = obj.bool(KEY_UNDERLINE) ?: false,
                strikethrough = obj.bool(KEY_STRIKETHROUGH) ?: false,
                code = obj.bool(KEY_CODE_SPAN) ?: false,
                superscript = obj.bool(KEY_SUPERSCRIPT) ?: false,
                subscript = obj.bool(KEY_SUBSCRIPT) ?: false,
                highlight = obj.bool(KEY_HIGHLIGHT) ?: false,
                small = obj.bool(KEY_SMALL) ?: false,
                color = obj.long(KEY_COLOR),
                backgroundColor = obj.long(KEY_BG_COLOR),
                link = obj.str(KEY_LINK),
                fontSize = obj.double(KEY_FONT_SIZE)?.toFloat(),
                preserveWhitespace = obj.bool(KEY_PRESERVE_WS) ?: false,
                textTransform = obj.str(KEY_TEXT_TRANSFORM),
                letterSpacing = obj.double(KEY_LETTER_SPACING)?.toFloat(),
                tooltip = obj.str(KEY_TOOLTIP),
            )
            "LinkDecorationSpan" -> SpanSegment.LinkDecorationSpan(
                symbol = obj.str(KEY_SYMBOL) ?: "",
                link = obj.str(KEY_LINK)?.takeIf { it.isNotEmpty() },
            )
            "InlineImageSpan" -> SpanSegment.InlineImageSpan(url = obj.str(KEY_URL) ?: "")
            else -> null
        }
    }

    fun encodeList(spans: List<SpanSegment>): JsonArray = JsonArray(spans.map(::encode))

    fun decodeList(element: JsonElement?): List<SpanSegment>? =
        (element as? JsonArray)?.mapNotNull(::decode)
}

internal fun JsonObject.str(key: String): String? =
    (this[key] as? JsonPrimitive)?.takeUnless { it is JsonNull }?.content

internal fun JsonObject.long(key: String): Long? =
    (this[key] as? JsonPrimitive)?.takeUnless { it is JsonNull }?.let { p ->
        p.longOrNull ?: p.doubleOrNull?.takeIf { it % 1.0 == 0.0 }?.toLong()
    }

internal fun JsonObject.int(key: String): Int? = long(key)?.toInt()

internal fun JsonObject.bool(key: String): Boolean? =
    (this[key] as? JsonPrimitive)?.takeUnless { it is JsonNull }?.booleanOrNull

internal fun JsonObject.double(key: String): Double? =
    (this[key] as? JsonPrimitive)?.takeUnless { it is JsonNull }?.doubleOrNull

internal fun Encoder.asJson() = this as? kotlinx.serialization.json.JsonEncoder
    ?: throw SerializationException("正文块只支持 JSON 编码")

internal fun Decoder.asJson() = this as? kotlinx.serialization.json.JsonDecoder
    ?: throw SerializationException("正文块只支持 JSON 解码")
