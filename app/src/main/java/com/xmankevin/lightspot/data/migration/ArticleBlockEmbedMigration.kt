package com.xmankevin.lightspot.data.migration

import com.xmankevin.lightspot.data.model.ArticleBlock

/**
 * 将磁盘/内存中的 IT 之家日程 [ArticleBlock.EmbedWebBlock] 升级为 [ArticleBlock.EventCardBlock]。
 * 升级入口统一由 [com.xmankevin.lightspot.data.model.ArticleBlockJson.fromJson] 调用。
 */
object ArticleBlockEmbedMigration {

    data class UpgradeResult(
        val blocks: List<ArticleBlock>,
        val changed: Boolean,
    )

    fun isIthomeEventCardUrl(url: String): Boolean {
        val lower = url.lowercase()
        return lower.contains("img.ithome.com/app/calendar/event_card.html")
    }

    /** 从 event_card URL 解析 id 参数；支持 `id=1,2` 多值（纯字符串解析，单测/JVM 可用）。 */
    fun parseEventIds(url: String): List<Int> {
        val query = url.substringAfter('?', "")
        if (query.isBlank()) return emptyList()
        val idParam = query.split('&')
            .mapNotNull { part ->
                val kv = part.split('=', limit = 2)
                if (kv.size == 2 && kv[0].equals("id", ignoreCase = true)) kv[1] else null
            }
            .firstOrNull()
            ?.trim()
            .orEmpty()
        if (idParam.isBlank()) return emptyList()
        return idParam.split(',')
            .mapNotNull { part -> part.trim().takeIf { it.isNotEmpty() }?.toIntOrNull() }
    }

    fun upgradeBlocks(blocks: List<ArticleBlock>): UpgradeResult {
        var changed = false
        val upgraded = blocks.flatMap { block ->
            when (block) {
                is ArticleBlock.EmbedWebBlock -> upgradeEmbed(block)?.also { changed = true } ?: listOf(block)
                is ArticleBlock.CollapsibleBlock -> {
                    val nested = upgradeBlocks(block.children)
                    if (nested.changed) {
                        changed = true
                        listOf(block.copy(children = nested.blocks))
                    } else {
                        listOf(block)
                    }
                }
                else -> listOf(block)
            }
        }
        return UpgradeResult(blocks = upgraded, changed = changed)
    }

    fun needsUpgrade(blockJson: String): Boolean {
        if (blockJson.isBlank()) return false
        if (!blockJson.contains("EmbedWebBlock") || !blockJson.contains("event_card.html", ignoreCase = true)) {
            return false
        }
        return runCatching {
            val raw = com.xmankevin.lightspot.data.model.ArticleBlockJson.fromJsonWithoutUpgrade(blockJson)
            upgradeBlocks(raw).changed
        }.getOrDefault(false)
    }

    private fun upgradeEmbed(block: ArticleBlock.EmbedWebBlock): List<ArticleBlock>? {
        if (!isIthomeEventCardUrl(block.url)) return null
        val ids = parseEventIds(block.url)
        if (ids.isEmpty()) return null
        return ids.map { id ->
            ArticleBlock.EventCardBlock(eventId = id, iframeTitle = block.title)
        }
    }
}
