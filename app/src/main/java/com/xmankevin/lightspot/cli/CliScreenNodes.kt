package com.xmankevin.lightspot.cli

import java.util.concurrent.ConcurrentHashMap

data class CliScreenNode(
    val id: String,
    val kind: String,
    val meaning: String,
    val text: String = "",
    val label: String = "",
    val state: Map<String, String> = emptyMap(),
    val left: Float = 0f,
    val top: Float = 0f,
    val right: Float = 0f,
    val bottom: Float = 0f,
    val tappable: Boolean = false,
)

object CliScreenNodeStore {
    private val nodes = ConcurrentHashMap<String, CliScreenNode>()

    fun put(node: CliScreenNode) {
        val previous = nodes[node.id]
        val merged = if (
            previous != null &&
            previous.meaning.isNotBlank() &&
            previous.meaning != previous.id &&
            node.meaning == node.id
        ) {
            node.copy(
                meaning = previous.meaning,
                text = previous.text.ifBlank { node.text },
                label = previous.label.ifBlank { node.label },
            )
        } else {
            node
        }
        nodes[node.id] = merged
    }

    fun removePlain(id: String) {
        val current = nodes[id] ?: return
        if (current.meaning == id && current.text == id) nodes.remove(id)
    }

    fun remove(id: String) {
        nodes.remove(id)
    }

    fun snapshot(): List<CliScreenNode> = nodes.values.sortedWith(compareBy({ it.top }, { it.left }))

    fun onScreen(width: Float, height: Float): List<CliScreenNode> =
        snapshot().filter { it.right > 0f && it.bottom > 0f && it.left < width && it.top < height }
}
