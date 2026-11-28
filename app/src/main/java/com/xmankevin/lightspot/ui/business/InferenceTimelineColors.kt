package com.xmankevin.lightspot.ui.business

import androidx.compose.ui.graphics.Color
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

/**
 * 推理时间轴阶段调色板与图例分行（v14810 优化2/3）。
 * 12 色；同时间轴内按阶段名稳定分配（hash 优选槽位，冲突顺延），两两可区分；失败档仍由调用方覆盖 error 色。
 */
val InferenceTimelineStagePalette: List<Color> = listOf(
    Color(0xFF673AB7), // 深紫
    Color(0xFF2196F3), // 蓝
    Color(0xFF4CAF50), // 绿
    Color(0xFFFF9800), // 橙
    Color(0xFF795548), // 棕
    Color(0xFF9C27B0), // 紫
    Color(0xFF03A9F4), // 浅蓝
    Color(0xFF00BCD4), // 青
    Color(0xFF8BC34A), // 黄绿
    Color(0xFFFFC107), // 琥珀
    Color(0xFFE91E63), // 品红
    Color(0xFF009688), //  teal
)

/** 按阶段名稳定分配颜色：同名同色；同时间轴内不同名尽量不同槽（冲突顺延到空槽）。 */
fun assignTimelineStageColors(
    labels: List<String>,
    palette: List<Color> = InferenceTimelineStagePalette,
): List<Color> {
    val byLabel = HashMap<String, Color>()
    val taken = HashSet<Int>()
    return labels.map { label ->
        byLabel.getOrPut(label) {
            var slot = Math.floorMod(label.hashCode(), palette.size)
            var guard = 0
            while (slot in taken && guard < palette.size) {
                slot = (slot + 1) % palette.size
                guard++
            }
            taken += slot
            palette[slot]
        }
    }
}

/** 图例每行最多条目数：按可用宽度与每项最小宽度估算。 */
fun timelineLegendMaxItemsPerRow(
    availableWidthDp: Float,
    minItemWidthDp: Float = 72f,
    hardCap: Int = 6,
): Int {
    if (availableWidthDp <= 0f) return 1
    return min(hardCap, max(1, (availableWidthDp / minItemWidthDp).toInt()))
}

/** 将 count 个图例项切成均衡的多行（每行 ≤ maxPerRow），返回每行条目数。 */
fun chunkTimelineLegend(count: Int, maxPerRow: Int): List<Int> {
    if (count <= 0) return emptyList()
    val perRow = maxPerRow.coerceAtLeast(1)
    if (count <= perRow) return listOf(count)
    val rows = ceil(count.toDouble() / perRow).toInt()
    val base = count / rows
    val extra = count % rows
    return List(rows) { index -> base + if (index < extra) 1 else 0 }
}
