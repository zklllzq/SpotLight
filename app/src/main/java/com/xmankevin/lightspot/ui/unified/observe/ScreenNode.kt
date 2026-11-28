package com.xmankevin.lightspot.ui.unified.observe

import androidx.compose.ui.Modifier

data class ScreenNodeSpec(
    val id: String,
    val kind: String,
    val meaning: String,
    val text: String = "",
    val label: String = "",
    val state: Map<String, String> = emptyMap(),
)

fun Modifier.screenNode(spec: ScreenNodeSpec): Modifier {
    if (spec.kind == "text" && spec.text.isEmpty()) return this
    val hook = UnifiedObserveHookStore.screenNode ?: return this
    return hook(this, spec)
}

fun Modifier.registerDisplay(text: String, meaning: String): Modifier =
    screenNode(
        ScreenNodeSpec(
            id = "text.${text.hashCode()}",
            kind = "text",
            meaning = meaning,
            text = text,
        ),
    )

fun Modifier.screenControl(id: String?, meaning: String, text: String = ""): Modifier {
    val label = meaning.ifBlank { text }
    if (id.isNullOrBlank() && label.isBlank()) return this
    return screenNode(
        ScreenNodeSpec(
            id = id?.takeIf { it.isNotBlank() } ?: "control.${label.hashCode()}",
            kind = "control",
            meaning = label,
            text = text,
            label = label,
        ),
    )
}
