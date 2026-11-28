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
        val key = remember(id, layer) { id to layer }
        DisposableEffect(key) {
            onDispose {
                CliHitTargets.remove(key.first, key.second)
                CliScreenNodeStore.removePlain(key.first)
            }
        }
        onGloballyPositioned { coords ->
            // 横屏 leftover：右栏子页还在屏幕上，但 LocalPaneActive 为 false（选中的是左栏 TAB）。
            // 只丢掉真正移出窗口的保活层，不能按「未选中」把看得见的返回钮删掉。
            if (!coords.cliPlacedInWindow()) {
                CliHitTargets.remove(key.first, key.second)
                CliScreenNodeStore.remove(key.first)
                return@onGloballyPositioned
            }
            val r = coords.boundsInWindow()
            CliHitTargets.put(key.first, r.left, r.top, r.right, r.bottom, layer = key.second)
            val chain = coords.unclippedBoundsInWindowByCoordinateChain()
            CliScreenNodeStore.put(
                CliScreenNode(
                    id = key.first,
                    kind = "control",
                    meaning = key.first,
                    text = key.first,
                    label = key.first,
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

/** 布局框还落在窗口里。滑出屏幕的保活 TAB 为 false；横屏右栏残留子页为 true。 */
internal fun LayoutCoordinates.cliPlacedInWindow(): Boolean {
    if (!isAttached) return false
    val rect = boundsInWindow()
    if (rect.width <= 1f || rect.height <= 1f) return false
    val root = findRootCoordinates().size
    if (root.width <= 0 || root.height <= 0) return false
    return rect.left < root.width && rect.top < root.height && rect.right > 0f && rect.bottom > 0f
}
