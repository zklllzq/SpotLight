package com.xmankevin.lightspot.data.parser

/**
 * 正文解析用到的 CSS 行内 `style` 子集：字重 / 斜体 / 装饰 / 颜色 / 对齐 / 字号比例 / 空白保留 /
 * 缩进 / 书写方向 / 列表样式。所有解析都是纯字符串到 [InlineStyleAttrs] 的映射。
 */
internal data class InlineStyleAttrs(
    val bold: Boolean = false,
    val italic: Boolean = false,
    val underline: Boolean = false,
    val strikethrough: Boolean = false,
    val color: Long? = null,
    val backgroundColor: Long? = null,
    val display: String? = null,
    val visibility: String? = null,
    val textAlign: String? = null,
    val fontSize: Float? = null,
    val whiteSpace: String? = null,
    val textTransform: String? = null,
    val letterSpacing: Float? = null,
    val textIndent: Float? = null,
    val opacity: Float? = null,
    val direction: String? = null,
    val writingMode: String? = null,
    val listStyleType: String? = null
)

internal fun ArticleContentParser.parseInlineStyle(style: String): InlineStyleAttrs {
    val props = style.split(';')
        .associate { part ->
            val kv = part.split(':', limit = 2)
            (kv.getOrNull(0)?.trim()?.lowercase() ?: "") to (kv.getOrNull(1)?.trim() ?: "")
        }
    return InlineStyleAttrs(
        bold = props["font-weight"]?.let {
            it == "bold" || it == "bolder" || (it.toIntOrNull() ?: 0) >= 700
        } ?: false,
        italic = props["font-style"]?.let { it == "italic" || it == "oblique" } ?: false,
        underline = props["text-decoration"]?.contains("underline") ?: false,
        strikethrough = props["text-decoration"]?.contains("line-through") ?: false,
        color = props["color"]?.let { CssColorParser.parse(it) },
        backgroundColor = props["background-color"]?.let { CssColorParser.parse(it) }
            ?: props["background"]?.let { CssColorParser.parse(it) },
        display = props["display"]?.trim()?.takeIf { it.isNotEmpty() },
        visibility = props["visibility"]?.trim()?.takeIf { it.isNotEmpty() },
        textAlign = props["text-align"]?.trim()?.takeIf { it.isNotEmpty() },
        fontSize = props["font-size"]?.let { parseFontSizeToRatio(it) },
        whiteSpace = props["white-space"]?.trim()?.takeIf { it.isNotEmpty() },
        textTransform = props["text-transform"]?.trim()?.takeIf { it.isNotEmpty() },
        letterSpacing = props["letter-spacing"]?.let { parseLetterSpacing(it) },
        textIndent = props["text-indent"]?.let { parseTextIndent(it) },
        opacity = props["opacity"]?.trim()?.toFloatOrNull()?.coerceIn(0f, 1f),
        direction = props["direction"]?.trim()?.takeIf { it.isNotEmpty() },
        writingMode = props["writing-mode"]?.trim()?.takeIf { it.isNotEmpty() },
        listStyleType = props["list-style-type"]?.trim()?.takeIf { it.isNotEmpty() }
    )
}

internal fun ArticleContentParser.parseFontSizeToRatio(value: String): Float? {
    val v = value.trim().lowercase()
    return when (v) {
        "xx-small" -> 0.6f
        "x-small" -> 0.75f
        "small", "smaller" -> 0.85f
        "medium" -> 1.0f
        "large", "larger" -> 1.2f
        "x-large" -> 1.5f
        "xx-large" -> 2.0f
        else -> {
            when {
                v.endsWith("px") -> v.dropLast(2).trim().toFloatOrNull()?.let { it / 16f }
                v.endsWith("em") -> v.dropLast(2).trim().toFloatOrNull()
                v.endsWith("rem") -> v.dropLast(3).trim().toFloatOrNull()
                v.endsWith("%") -> v.dropLast(1).trim().toFloatOrNull()?.let { it / 100f }
                v.endsWith("pt") -> v.dropLast(2).trim().toFloatOrNull()?.let { it / 12f }
                else -> v.toFloatOrNull()?.let { it / 16f }
            }
        }
    }
}

internal fun ArticleContentParser.parseLetterSpacing(value: String): Float? {
    val v = value.trim().lowercase()
    if (v == "normal") return null
    return when {
        v.endsWith("px") -> v.dropLast(2).trim().toFloatOrNull()
        v.endsWith("em") -> v.dropLast(2).trim().toFloatOrNull()?.times(16f)
        else -> null
    }
}

/** 解析 text-indent，近似为 dp（密度 3 时 1px ≈ 0.33dp）。 */
/** 1=Start/Left, 2=Center, 3=End/Right, 4=Justify */
internal fun ArticleContentParser.parseTextAlignToInt(value: String?): Int? {
    if (value.isNullOrBlank()) return null
    return when (value.trim().lowercase()) {
        "left", "start" -> 1
        "center" -> 2
        "right", "end" -> 3
        "justify" -> 4
        else -> null
    }
}

internal fun ArticleContentParser.parseTextIndent(value: String): Float? {
    val v = value.trim().lowercase()
    return when {
        v.endsWith("px") -> v.dropLast(2).trim().toFloatOrNull()?.div(3f)
        v.endsWith("em") -> v.dropLast(2).trim().toFloatOrNull()?.times(16f)?.div(3f)
        else -> null
    }
}
