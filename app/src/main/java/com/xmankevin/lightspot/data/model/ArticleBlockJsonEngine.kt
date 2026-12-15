package com.xmankevin.lightspot.data.model

import com.xmankevin.lightspot.data.json.LightSpotJsonEngine
import com.xmankevin.lightspot.data.migration.ArticleBlockCacheUpgrade
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerializationException
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * 正文块落盘协议 V1：`type` + 字段；默认值与 null 不写。
 * 写出顺序即磁盘字节顺序（[com.xmankevin.lightspot.util.display.ArticleBlockFingerprint] 依赖），只许追加字段。
 */
@OptIn(ExperimentalSerializationApi::class)
object ArticleBlockJsonEngine : KSerializer<ArticleBlock> {

    override val descriptor: SerialDescriptor =
        SerialDescriptor("com.xmankevin.lightspot.ArticleBlock", JsonObject.serializer().descriptor)

    override fun serialize(encoder: Encoder, value: ArticleBlock) {
        encoder.asJson().encodeJsonElement(encode(value))
    }

    override fun deserialize(decoder: Decoder): ArticleBlock =
        decode(decoder.asJson().decodeJsonElement())
            ?: throw SerializationException("未知 ArticleBlock")

    fun encode(value: ArticleBlock): JsonObject = buildJsonObject {
        when (value) {
            is ArticleBlock.HeadingBlock -> {
                put(KEY_TYPE, "HeadingBlock")
                put(KEY_LEVEL, value.level)
                putSpans(KEY_SPANS, value.spans)
                value.textAlign?.let { put(KEY_TEXT_ALIGN, it) }
                value.direction?.let { put(KEY_DIRECTION, it) }
            }
            is ArticleBlock.ParagraphBlock -> {
                put(KEY_TYPE, "ParagraphBlock")
                putSpans(KEY_SPANS, value.spans)
                value.textAlign?.let { put(KEY_TEXT_ALIGN, it) }
                value.textIndent?.let { put(KEY_TEXT_INDENT, it.toDouble()) }
                value.direction?.let { put(KEY_DIRECTION, it) }
                value.writingMode?.let { put(KEY_WRITING_MODE, it) }
            }
            is ArticleBlock.ImageBlock -> {
                put(KEY_TYPE, "ImageBlock")
                put(KEY_URL, value.url)
                value.caption?.let { put(KEY_CAPTION, it) }
                value.width?.let { put(KEY_WIDTH, it) }
                value.height?.let { put(KEY_HEIGHT, it) }
                value.captionSpans?.let { putSpans(KEY_IMAGE_CAPTION_SPANS, it) }
            }
            is ArticleBlock.QuoteBlock -> {
                put(KEY_TYPE, "QuoteBlock")
                putSpans(KEY_SPANS, value.spans)
                value.textAlign?.let { put(KEY_TEXT_ALIGN, it) }
                if (value.children.isNotEmpty()) put(KEY_CHILDREN, encodeList(value.children))
            }
            is ArticleBlock.ListBlock -> {
                put(KEY_TYPE, "ListBlock")
                put(KEY_ORDERED, value.ordered)
                put(KEY_ITEMS, JsonArray(value.items.map(::encodeListItem)))
                if (value.startIndex != 1) put(KEY_START_INDEX, value.startIndex)
                value.listStyleType?.let { put(KEY_LIST_STYLE, it) }
                if (value.reversed) put(KEY_REVERSED, true)
            }
            is ArticleBlock.CodeBlock -> {
                put(KEY_TYPE, "CodeBlock")
                value.language?.let { put(KEY_LANGUAGE, it) }
                put(KEY_CODE, value.code)
            }
            is ArticleBlock.MathBlock -> {
                put(KEY_TYPE, "MathBlock")
                put(KEY_LATEX, value.latex)
                if (!value.display) put(KEY_DISPLAY, false)
            }
            is ArticleBlock.SvgBlock -> {
                put(KEY_TYPE, "SvgBlock")
                put(KEY_SVG_CONTENT, value.svgContent)
                value.svgSidecarKey?.let { put(KEY_SVG_SIDECAR_KEY, it) }
                value.width?.let { put(KEY_WIDTH, it) }
                value.height?.let { put(KEY_HEIGHT, it) }
            }
            is ArticleBlock.DividerBlock -> put(KEY_TYPE, "DividerBlock")
            is ArticleBlock.DefinitionListBlock -> {
                put(KEY_TYPE, "DefinitionListBlock")
                put(
                    KEY_DEF_ITEMS,
                    JsonArray(
                        value.items.map { di ->
                            buildJsonObject {
                                putSpans(KEY_TERM, di.term)
                                put(KEY_DEFINITIONS, JsonArray(di.definitions.map(SpanSegmentJsonEngine::encodeList)))
                            }
                        },
                    ),
                )
            }
            is ArticleBlock.TableBlock -> {
                put(KEY_TYPE, "TableBlock")
                value.caption?.let { putSpans(KEY_TABLE_CAPTION, it) }
                put(
                    KEY_ROWS,
                    JsonArray(
                        value.rows.map { row ->
                            buildJsonObject {
                                put(KEY_IS_HEADER, row.isHeader)
                                put(KEY_CELLS, JsonArray(row.cells.map(::encodeCell)))
                            }
                        },
                    ),
                )
            }
            is ArticleBlock.VideoBlock -> {
                put(KEY_TYPE, "VideoBlock")
                put(KEY_URL, value.url)
                value.poster?.let { put(KEY_POSTER, it) }
                value.provider?.let { put(KEY_PROVIDER, it) }
            }
            is ArticleBlock.AudioBlock -> {
                put(KEY_TYPE, "AudioBlock")
                put(KEY_URL, value.url)
                value.title?.let { put(KEY_TITLE, it) }
            }
            is ArticleBlock.CollapsibleBlock -> {
                put(KEY_TYPE, "CollapsibleBlock")
                put(KEY_SUMMARY, value.summary)
                put(KEY_CHILDREN, encodeList(value.children))
            }
            is ArticleBlock.MiniProgramBlock -> {
                put(KEY_TYPE, "MiniProgramBlock")
                put(KEY_URL, value.url)
                value.title?.let { put(KEY_TITLE, it) }
            }
            is ArticleBlock.EmbedWebBlock -> {
                put(KEY_TYPE, "EmbedWebBlock")
                put(KEY_URL, value.url)
                value.title?.let { put(KEY_TITLE, it) }
                value.estimatedHeight?.let { put(KEY_ESTIMATED_HEIGHT, it) }
            }
            is ArticleBlock.EventCardBlock -> {
                put(KEY_TYPE, "EventCardBlock")
                put(KEY_EVENT_ID, value.eventId)
                value.iframeTitle?.let { put(KEY_TITLE, it) }
            }
            is ArticleBlock.AuthorCardBlock -> {
                put(KEY_TYPE, "AuthorCardBlock")
                value.avatarUrl?.let { put(KEY_AVATAR_URL, it) }
                put(KEY_NAME, value.name)
                value.bio?.let { put(KEY_BIO, it) }
            }
            is ArticleBlock.UnsupportedBlock -> {
                put(KEY_TYPE, "UnsupportedBlock")
                put(KEY_RAW, value.raw)
                put(KEY_REASON, value.reason)
            }
        }
    }

    fun encodeList(blocks: List<ArticleBlock>): JsonArray = JsonArray(blocks.map(::encode))

    /** 未知 type / 非对象返回 null，由列表调用方跳过（与旧读法一致）。 */
    fun decode(element: JsonElement): ArticleBlock? {
        val obj = element as? JsonObject ?: return null
        return when (obj.str(KEY_TYPE)) {
            "HeadingBlock" -> ArticleBlock.HeadingBlock(
                level = obj.int(KEY_LEVEL) ?: 1,
                spans = obj.spans(KEY_SPANS),
                textAlign = obj.int(KEY_TEXT_ALIGN),
                direction = obj.str(KEY_DIRECTION),
            )
            "ParagraphBlock" -> ArticleBlock.ParagraphBlock(
                spans = obj.spans(KEY_SPANS),
                textAlign = obj.int(KEY_TEXT_ALIGN),
                textIndent = obj.double(KEY_TEXT_INDENT)?.toFloat(),
                direction = obj.str(KEY_DIRECTION),
                writingMode = obj.str(KEY_WRITING_MODE),
            )
            "ImageBlock" -> ArticleBlock.ImageBlock(
                url = obj.str(KEY_URL) ?: "",
                caption = obj.str(KEY_CAPTION),
                width = obj.int(KEY_WIDTH),
                height = obj.int(KEY_HEIGHT),
                captionSpans = if (obj[KEY_IMAGE_CAPTION_SPANS] == null) {
                    null
                } else {
                    SpanSegmentJsonEngine.decodeList(obj[KEY_IMAGE_CAPTION_SPANS]).orEmpty()
                },
            )
            "QuoteBlock" -> ArticleBlock.QuoteBlock(
                spans = obj.spans(KEY_SPANS),
                textAlign = obj.int(KEY_TEXT_ALIGN),
                children = decodeList(obj[KEY_CHILDREN]),
            )
            "ListBlock" -> ArticleBlock.ListBlock(
                ordered = obj.bool(KEY_ORDERED) ?: false,
                items = (obj[KEY_ITEMS] as? JsonArray)?.mapNotNull(::decodeListItemOrLegacy) ?: emptyList(),
                startIndex = obj.int(KEY_START_INDEX) ?: 1,
                listStyleType = obj.str(KEY_LIST_STYLE),
                reversed = obj.bool(KEY_REVERSED) ?: false,
            )
            "CodeBlock" -> ArticleBlock.CodeBlock(
                language = obj.str(KEY_LANGUAGE),
                code = obj.str(KEY_CODE) ?: "",
            )
            "MathBlock" -> ArticleBlock.MathBlock(
                latex = obj.str(KEY_LATEX) ?: "",
                display = obj.bool(KEY_DISPLAY) != false,
            )
            "SvgBlock" -> ArticleBlock.SvgBlock(
                svgContent = obj.str(KEY_SVG_CONTENT) ?: "",
                width = obj.int(KEY_WIDTH),
                height = obj.int(KEY_HEIGHT),
                svgSidecarKey = obj.str(KEY_SVG_SIDECAR_KEY),
            )
            "DividerBlock" -> ArticleBlock.DividerBlock
            "TableBlock" -> ArticleBlock.TableBlock(
                rows = (obj[KEY_ROWS] as? JsonArray)?.mapNotNull(::decodeRow) ?: emptyList(),
                caption = SpanSegmentJsonEngine.decodeList(obj[KEY_TABLE_CAPTION]),
            )
            "VideoBlock" -> ArticleBlock.VideoBlock(
                url = obj.str(KEY_URL) ?: "",
                poster = obj.str(KEY_POSTER),
                provider = obj.str(KEY_PROVIDER),
            )
            "AudioBlock" -> ArticleBlock.AudioBlock(
                url = obj.str(KEY_URL) ?: "",
                title = obj.str(KEY_TITLE),
            )
            "CollapsibleBlock" -> ArticleBlock.CollapsibleBlock(
                summary = obj.str(KEY_SUMMARY) ?: "",
                children = decodeList(obj[KEY_CHILDREN]),
            )
            "MiniProgramBlock" -> ArticleBlock.MiniProgramBlock(
                url = obj.str(KEY_URL) ?: "",
                title = obj.str(KEY_TITLE),
            )
            "EmbedWebBlock" -> ArticleBlock.EmbedWebBlock(
                url = obj.str(KEY_URL) ?: "",
                title = obj.str(KEY_TITLE),
                estimatedHeight = obj.int(KEY_ESTIMATED_HEIGHT),
            )
            "EventCardBlock" -> ArticleBlock.EventCardBlock(
                eventId = obj.int(KEY_EVENT_ID) ?: 0,
                iframeTitle = obj.str(KEY_TITLE),
            )
            "AuthorCardBlock" -> ArticleBlock.AuthorCardBlock(
                avatarUrl = obj.str(KEY_AVATAR_URL),
                name = obj.str(KEY_NAME) ?: "",
                bio = obj.str(KEY_BIO),
            )
            "UnsupportedBlock" -> ArticleBlock.UnsupportedBlock(
                raw = obj.str(KEY_RAW) ?: "",
                reason = obj.str(KEY_REASON) ?: "",
            )
            "DefinitionListBlock" -> ArticleBlock.DefinitionListBlock(
                items = (obj[KEY_DEF_ITEMS] as? JsonArray)?.mapNotNull(::decodeDefinitionItem) ?: emptyList(),
            )
            else -> null
        }
    }

    fun decodeList(element: JsonElement?): List<ArticleBlock> =
        (element as? JsonArray)?.mapNotNull(::decode) ?: emptyList()

    private fun JsonObjectBuilder.putSpans(key: String, spans: List<SpanSegment>) {
        put(key, SpanSegmentJsonEngine.encodeList(spans))
    }

    private fun JsonObject.spans(key: String): List<SpanSegment> = SpanSegmentJsonEngine.decodeList(this[key]) ?: emptyList()

    private fun encodeListItem(item: ListItem): JsonObject = buildJsonObject {
        putSpans(KEY_SPANS, item.spans)
        item.children?.let { children -> put(KEY_CHILDREN, JsonArray(children.map(::encodeListItem))) }
    }

    /** 旧缓存列表项可能是裸 span 数组。 */
    private fun decodeListItemOrLegacy(element: JsonElement): ListItem? = when (element) {
        is JsonArray -> ListItem(spans = element.mapNotNull(SpanSegmentJsonEngine::decode), children = null)
        is JsonObject -> decodeListItem(element)
        else -> null
    }

    private fun decodeListItem(obj: JsonObject): ListItem = ListItem(
        spans = obj.spans(KEY_SPANS),
        children = (obj[KEY_CHILDREN] as? JsonArray)?.mapNotNull { (it as? JsonObject)?.let(::decodeListItem) },
    )

    private fun encodeCell(cell: TableCell): JsonObject = buildJsonObject {
        putSpans(KEY_SPANS, cell.spans)
        if (cell.colSpan != 1) put(KEY_COL_SPAN, cell.colSpan)
        if (cell.rowSpan != 1) put(KEY_ROW_SPAN, cell.rowSpan)
        cell.textAlign?.let { put(KEY_TEXT_ALIGN, it) }
    }

    private fun decodeRow(element: JsonElement): TableRow? {
        val obj = element as? JsonObject ?: return null
        return TableRow(
            cells = (obj[KEY_CELLS] as? JsonArray)?.mapNotNull { cell ->
                (cell as? JsonObject)?.let {
                    TableCell(
                        spans = it.spans(KEY_SPANS),
                        colSpan = it.int(KEY_COL_SPAN) ?: 1,
                        rowSpan = it.int(KEY_ROW_SPAN) ?: 1,
                        textAlign = it.int(KEY_TEXT_ALIGN),
                    )
                }
            } ?: emptyList(),
            isHeader = obj.bool(KEY_IS_HEADER) ?: false,
        )
    }

    private fun decodeDefinitionItem(element: JsonElement): DefinitionItem? {
        val obj = element as? JsonObject ?: return null
        return DefinitionItem(
            term = obj.spans(KEY_TERM),
            definitions = (obj[KEY_DEFINITIONS] as? JsonArray)?.mapNotNull(SpanSegmentJsonEngine::decodeList) ?: emptyList(),
        )
    }
}

/** 用于序列化/反序列化 List<ArticleBlock> 与 JSON 字符串。 */
object ArticleBlockJson {

    /** 读盘原始块列表，不执行 EmbedWebBlock → EventCardBlock 升级（供迁移判等）。 */
    internal fun fromJsonWithoutUpgrade(json: String): List<ArticleBlock> {
        if (json.isBlank()) return emptyList()
        return try {
            ArticleBlockJsonEngine.decodeList(LightSpotJsonEngine.shared.parseToJsonElement(json))
        } catch (_: SerializationException) {
            emptyList()
        }
    }

    fun fromJson(json: String): List<ArticleBlock> =
        ArticleBlockCacheUpgrade.upgradeBlocks(fromJsonWithoutUpgrade(json)).blocks

    fun upgradeFromJson(json: String): ArticleBlockCacheUpgrade.UpgradeResult =
        ArticleBlockCacheUpgrade.upgradeBlocks(fromJsonWithoutUpgrade(json))

    /** 与旧 Gson 输出逐字节一致（含 HTML 安全转义），正文块指纹与判等不因迁移失效。 */
    fun toJson(blocks: List<ArticleBlock>): String =
        LightSpotJsonEngine.htmlSafe(
            LightSpotJsonEngine.shared.encodeToString(JsonElement.serializer(), ArticleBlockJsonEngine.encodeList(blocks)),
        )
}
