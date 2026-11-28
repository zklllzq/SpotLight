package com.xmankevin.lightspot.ui.unified.icon

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * 听见、书房的栏目图标。系统图标的描边和填充几乎一样，这里分开画：
 * 没选中是线条，选中是实心。
 */
internal val TabHearOutlineIcon: ImageVector by lazy { hearOutline() }
internal val TabHearFilledIcon: ImageVector by lazy { hearFilled() }
internal val TabStudyOutlineIcon: ImageVector by lazy { studyOutline() }
internal val TabStudyFilledIcon: ImageVector by lazy { studyFilled() }

private fun hearOutline(): ImageVector = icon("TabHearOutline") {
    path(
        fill = SolidColor(Color.Black),
        fillAlpha = 0f,
        stroke = SolidColor(Color.Black),
        strokeLineWidth = 1.7f,
        strokeLineCap = StrokeCap.Round,
    ) {
        // 和实心同一组五根条：中心和高低一致，只留线条。
        barLine(4.3f, 8.4f, 15.6f)
        barLine(8.5f, 4.6f, 19.4f)
        barLine(12.7f, 2.4f, 21.6f)
        barLine(16.9f, 6.2f, 17.8f)
        barLine(21.1f, 9.2f, 14.8f)
    }
}

private fun hearFilled(): ImageVector = icon("TabHearFilled") {
    path(fill = SolidColor(Color.Black)) {
        capsule(3.1f, 8.4f, 5.5f, 15.6f)
        capsule(7.3f, 4.6f, 9.7f, 19.4f)
        capsule(11.5f, 2.4f, 13.9f, 21.6f)
        capsule(15.7f, 6.2f, 18.1f, 17.8f)
        capsule(19.9f, 9.2f, 22.3f, 14.8f)
    }
}

private fun studyOutline(): ImageVector = icon("TabStudyOutline") {
    path(
        fill = SolidColor(Color.Black),
        fillAlpha = 0f,
        stroke = SolidColor(Color.Black),
        strokeLineWidth = 1.6f,
        strokeLineCap = StrokeCap.Round,
        strokeLineJoin = StrokeJoin.Round,
    ) {
        moveTo(3f, 6.4f)
        lineTo(11.2f, 8.4f)
        lineTo(11.2f, 19.4f)
        lineTo(3.6f, 17.6f)
        close()
        moveTo(12.8f, 8.4f)
        lineTo(21f, 6.4f)
        lineTo(20.4f, 17.6f)
        lineTo(12.8f, 19.4f)
        close()
        moveTo(5.2f, 10.2f)
        lineTo(9.4f, 11.1f)
        moveTo(5.4f, 13f)
        lineTo(9.4f, 13.8f)
        moveTo(14.6f, 11.1f)
        lineTo(18.8f, 10.2f)
        moveTo(14.6f, 13.8f)
        lineTo(18.6f, 13f)
    }
}

private fun studyFilled(): ImageVector = icon("TabStudyFilled") {
    path(
        fill = SolidColor(Color.Black),
        pathFillType = PathFillType.EvenOdd,
    ) {
        moveTo(2.6f, 6.2f)
        lineTo(11.1f, 8.2f)
        lineTo(11.1f, 19.6f)
        lineTo(3.2f, 17.8f)
        close()
        moveTo(12.9f, 8.2f)
        lineTo(21.4f, 6.2f)
        lineTo(20.8f, 17.8f)
        lineTo(12.9f, 19.6f)
        close()
        slit(5.2f, 10.2f, 9.4f, 11.1f)
        slit(5.4f, 13f, 9.4f, 13.8f)
        slit(14.6f, 11.1f, 18.8f, 10.2f)
        slit(14.6f, 13.8f, 18.6f, 13f)
    }
}

private fun icon(name: String, block: ImageVector.Builder.() -> Unit): ImageVector =
    ImageVector.Builder(
        name = name,
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply(block).build()

private fun androidx.compose.ui.graphics.vector.PathBuilder.barLine(
    x: Float,
    top: Float,
    bottom: Float,
) {
    moveTo(x, top)
    lineTo(x, bottom)
}

private fun androidx.compose.ui.graphics.vector.PathBuilder.slit(
    x1: Float,
    y1: Float,
    x2: Float,
    y2: Float,
) {
    val dx = x2 - x1
    val dy = y2 - y1
    val length = kotlin.math.sqrt(dx * dx + dy * dy).coerceAtLeast(0.01f)
    val half = 0.62f
    val nx = -dy / length * half
    val ny = dx / length * half
    moveTo(x1 + nx, y1 + ny)
    lineTo(x2 + nx, y2 + ny)
    lineTo(x2 - nx, y2 - ny)
    lineTo(x1 - nx, y1 - ny)
    close()
}

private fun androidx.compose.ui.graphics.vector.PathBuilder.capsule(
    left: Float,
    top: Float,
    right: Float,
    bottom: Float,
) {
    val radius = (right - left) / 2f
    val k = radius * 0.552f
    val mid = (left + right) / 2f
    moveTo(left, top + radius)
    lineTo(left, bottom - radius)
    curveTo(left, bottom - radius + k, mid - k, bottom, mid, bottom)
    curveTo(mid + k, bottom, right, bottom - radius + k, right, bottom - radius)
    lineTo(right, top + radius)
    curveTo(right, top + radius - k, mid + k, top, mid, top)
    curveTo(mid - k, top, left, top + radius - k, left, top + radius)
    close()
}
