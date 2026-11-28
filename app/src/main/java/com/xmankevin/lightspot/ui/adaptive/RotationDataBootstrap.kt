package com.xmankevin.lightspot.ui.adaptive

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import kotlinx.coroutines.flow.Flow

/**
 * 旋转重挂数据 bootstrap —— 避免页面 Flow 空初值闪空态。
 *
 * 横竖屏切换重挂时，页面 Flow 在首次发射前 UI 会拿到空初值（emptyList / emptyMap / null），
 * 表现为「整段闪没再出现」。本工具收编各 Screen 私有 bootstrap object 模式：
 * - [RotationBootstrapHolder] 进程级缓存上次 Flow 发射值
 * - [collectAsStateWithBootstrap] 返回 `State<T?>`（发射前为 null），并同步更新 holder
 * - 读路径：`val data = loaded ?: holder.lastValue`（重挂首帧用 holder 兜底）
 *
 * **非目标**：不持久化（杀进程清空）；不替代 DataStore 真值（holder 仅缓存最近一次发射）。
 */
class RotationBootstrapHolder<T : Any>(initial: T) {
    @Volatile
    var lastValue: T = initial
        internal set

    internal fun cache(value: T) {
        lastValue = value
    }
}

/**
 * 更新 holder 缓存的核心逻辑（抽离 Composable 便于单测）。
 *
 * [shouldCache] 默认始终缓存；列表/Map 场景传 `{ it.isNotEmpty() }` 避免空值覆盖好缓存。
 */
internal fun <T : Any> applyBootstrapCache(
    holder: RotationBootstrapHolder<T>,
    value: T,
    shouldCache: (T) -> Boolean = { true },
) {
    if (shouldCache(value)) holder.cache(value)
}

/**
 * 收集 [Flow] 并 bootstrap 到 [holder]；重挂首帧用 [RotationBootstrapHolder.lastValue] 兜底。
 *
 * 返回 `State<T?>`：Flow 首次发射前为 `null`，发射后为最新值。
 * 读路径示例：`val all = loaded ?: holder.lastValue`。
 *
 * @param shouldCache 命中缓存条件；列表/Map 传 `{ it.isNotEmpty() }` 避免空值覆盖好缓存
 */
@Composable
fun <T : Any> Flow<T>.collectAsStateWithBootstrap(
    holder: RotationBootstrapHolder<T>,
    shouldCache: (T) -> Boolean = { true },
): State<T?> = produceState<T?>(initialValue = null) {
    collect {
        value = it
        applyBootstrapCache(holder, it, shouldCache)
    }
}
