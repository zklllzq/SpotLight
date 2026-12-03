package com.xmankevin.lightspot.cli

import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.layout.onGloballyPositioned
import com.xmankevin.lightspot.ui.unified.field.unclippedBoundsInWindowByCoordinateChain
import com.xmankevin.lightspot.ui.unified.observe.ScreenNodeSpec

fun Modifier.cliScreenNode(spec: ScreenNodeSpec): Modifier = composed {
    val live = LocalCliHitLive.current
    DisposableEffect(spec.id, live) {
        onDispose { CliScreenNodeStore.remove(spec.id) }
    }
    // 保活栏已经不画时不再登记。横屏右栏还在淡出时 live 仍为 true。
    if (!live) return@composed Modifier
    onGloballyPositioned { coords ->
        if (!coords.cliPlacedInWindow()) {
            CliScreenNodeStore.remove(spec.id)
            return@onGloballyPositioned
        }
        val rect = coords.unclippedBoundsInWindowByCoordinateChain()
        CliScreenNodeStore.put(
            CliScreenNode(
                id = spec.id,
                kind = spec.kind,
                meaning = spec.meaning,
                text = spec.text,
                label = spec.label,
                state = spec.state,
                left = rect.left,
                top = rect.top,
                right = rect.right,
                bottom = rect.bottom,
                tappable = spec.kind == "control" || spec.kind == "image" || spec.kind == "video",
            ),
        )
    }
}
