package com.xmankevin.lightspot.cli

import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import com.xmankevin.lightspot.ui.unified.field.unclippedBoundsInWindowByCoordinateChain

/**
 * 命中框登记（仅调试包）。正式包同名函数在 `src/release` 原样返回 [Modifier]，
 * 不得在 `src/main` 再写实现：每帧 onGloballyPositioned + CopyOnWrite 写入会进正式包滚动帧。
 */
fun Modifier.cliChromeOcclusion(role: String): Modifier {
    if (role.isBlank()) return this
    return composed {
        DisposableEffect(role) {
            onDispose { CliHitTargets.removeOcclusion(role) }
        }
        onGloballyPositioned { coords ->
            val r = coords.boundsInWindow()
            CliHitTargets.putOcclusion(role, r.left, r.top, r.right, r.bottom)
        }
    }
}

fun Modifier.cliListViewport(surface: String): Modifier {
    if (surface.isBlank()) return this
    return composed {
        DisposableEffect(surface) {
            onDispose { CliHitTargets.removeViewport(surface) }
        }
        onGloballyPositioned { coords ->
            val r = coords.boundsInWindow()
            CliHitTargets.putViewport(surface, r.left, r.top, r.right, r.bottom)
        }
    }
}

fun Modifier.cliHitIf(id: String?, layer: String = "default"): Modifier =
    if (id.isNullOrBlank()) this else this.cliHit(id, layer)

fun Modifier.cliHit(id: String, layer: String = "default"): Modifier {
    if (id.isBlank()) return this
    return composed {
        val live = LocalCliHitLive.current
        val owned = remember(id, layer) { OwnedHitRect() }
        DisposableEffect(id, layer, live) {
            onDispose { dropOwnedHit(id, layer, owned) }
        }
        // 保活栏已经不画：坐标还停在原处，会盖住当前页。只撤自己写下的框。
        // 横屏右栏淡出没完时 live 仍为 true，看得见的返回钮留着。
        if (!live) return@composed Modifier
        onGloballyPositioned { coords ->
            if (!coords.cliPlacedInWindow()) {
                dropOwnedHit(id, layer, owned)
                return@onGloballyPositioned
            }
            val r = coords.boundsInWindow()
            owned.record(r.left, r.top, r.right, r.bottom)
            CliHitTargets.put(id, r.left, r.top, r.right, r.bottom, layer = layer)
            val chain = coords.unclippedBoundsInWindowByCoordinateChain()
            CliScreenNodeStore.put(
                CliScreenNode(
                    id = id,
                    kind = "control",
                    meaning = id,
                    text = id,
                    label = id,
                    left = chain.left,
                    top = chain.top,
                    right = chain.right,
                    bottom = chain.bottom,
                    tappable = true,
                ),
            )
        }
    }
}

private class OwnedHitRect {
    var valid: Boolean = false
    var left: Float = 0f
    var top: Float = 0f
    var right: Float = 0f
    var bottom: Float = 0f

    fun record(left: Float, top: Float, right: Float, bottom: Float) {
        valid = true
        this.left = left
        this.top = top
        this.right = right
        this.bottom = bottom
    }
}

private fun dropOwnedHit(id: String, layer: String, owned: OwnedHitRect) {
    if (
        CliHitTargets.unpublishOwnedHit(
            id,
            layer,
            owned.left,
            owned.top,
            owned.right,
            owned.bottom,
            owned.valid,
        )
    ) {
        CliScreenNodeStore.removePlain(id)
    }
    owned.valid = false
}

/** 布局框还落在窗口里。滑出屏幕的保活 TAB 为 false；横屏右栏残留子页为 true。 */
internal fun LayoutCoordinates.cliPlacedInWindow(): Boolean {
    if (!isAttached) return false
    val rect = boundsInWindow()
    if (rect.width <= 1f || rect.height <= 1f) return false
    val root = findRootCoordinates().size
    if (root.width <= 0 || root.height <= 0) return false
    return rect.left < root.width && rect.top < root.height && rect.right > 0f && rect.bottom > 0f
}
