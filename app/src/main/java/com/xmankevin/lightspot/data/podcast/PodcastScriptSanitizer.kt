package com.xmankevin.lightspot.data.podcast

/**
 * 单人播客脚本的展示与 TTS 前清理：模型偶发先输出一行「约束复述」（如 【播客文案｜…字以内｜…】），需去掉以免被朗读。
 */
object PodcastScriptSanitizer {
    private val singleNarrateLineSpeakerPrefix = Regex("""^\s*(男|女)\s*[：:]\s*""")
    private val singleNarrateInlineSpeakerPrefix = Regex("""([。！？!?；;，,]\s*)(男|女)\s*[：:]\s*""")

    /**
     * 去掉开头的元信息行（可多行），保留真正的播客正文。
     */
    fun stripLeadingSingleNarrateMeta(script: String): String {
        var s = script.trimStart()
        var safety = 0
        while (s.isNotEmpty() && safety++ < 8) {
            val lineEnd = s.indexOf('\n')
            val firstLine = if (lineEnd < 0) s else s.substring(0, lineEnd)
            val trimmed = firstLine.trim()
            if (!isMetaConstraintBracketLine(trimmed)) break
            s = if (lineEnd < 0) "" else s.substring(lineEnd + 1).trimStart()
        }
        return stripSingleNarrateSpeakerPrefix(s)
    }

    /**
     * 判断整行是否为【】包裹的「字数/风格约束复述」而非正文。
     * 保守：仅当明显含「播客文案」或「多段｜+ 字数/口语」等组合时判定为元行。
     */
    internal fun isMetaConstraintBracketLine(line: String): Boolean {
        if (line.length < 6) return false
        val inner = bracketedInner(line) ?: return false
        if (inner.contains("播客文案")) return true
        val pipeCount = inner.count { it == '｜' || it == '|' }
        if (pipeCount >= 2 && (inner.contains("字以内") || inner.contains("字数"))) return true
        if (inner.contains("口语化") && inner.contains("有头有尾")) return true
        if (inner.contains("口语") && inner.contains("有头有尾") && inner.contains("字")) return true
        return false
    }

    private fun bracketedInner(line: String): String? {
        if (line.startsWith('【') && line.endsWith('】') && line.length >= 4) return line.substring(1, line.length - 1)
        if (line.startsWith('[') && line.endsWith(']') && line.length >= 4) return line.substring(1, line.length - 1)
        return null
    }

    /**
     * D7：单人播报稿不应包含「男：/女：」说话人前缀。
     * 这里同时处理行首与句内（例如「……。男：……」）前缀，避免被 TTS 读出来。
     */
    private fun stripSingleNarrateSpeakerPrefix(script: String): String {
        if (script.isBlank()) return script
        val lineStripped = script
            .lines()
            .joinToString("\n") { line -> line.replaceFirst(singleNarrateLineSpeakerPrefix, "") }
        return lineStripped.replace(singleNarrateInlineSpeakerPrefix, "$1")
    }
}
