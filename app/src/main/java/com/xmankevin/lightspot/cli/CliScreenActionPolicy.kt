package com.xmankevin.lightspot.cli

object CliScreenActionPolicy {
    fun run(verb: String, args: Map<String, String>): String? {
        if ("x" in args || "y" in args) return "不准传坐标"
        val frame = CliWindowFrame.capture() ?: return CliFinger.Unwired
        val visual = pick(args, frame.width.toFloat(), frame.height.toFloat()) ?: return "屏上没有这个"
        val node = enclosingControl(visual, frame.width.toFloat(), frame.height.toFloat())
        if (!node.tappable && verb != "ui.type") return "这个不能点：${visual.meaning}"
        val cx = (visual.left + visual.right) / 2f
        val cy = (visual.top + visual.bottom) / 2f
        return when (verb) {
            "ui.tap", "ui.toggle" -> CliFinger.tapClick(node.id, cx, cy)
            "ui.double_tap" -> CliFinger.doublePressPoint(cx, cy)
            "ui.long_press" -> CliFinger.pressPoint(cx, cy, CliFinger.LongPressHoldMs)
            "ui.type" -> {
                CliFinger.tapClick(node.id, cx, cy)?.let { return it }
                CliFinger.typeIntoFocus(args["text"].orEmpty())
            }
            "ui.swipe", "ui.slide" -> {
                val (dx, dy) = delta(args["direction"]) ?: return "方向只能是上下左右"
                CliFinger.dragPoint(cx, cy, cx + dx, cy + dy, fling = verb == "ui.swipe")
            }
            else -> CliFinger.Unwired
        }
    }

    fun pick(args: Map<String, String>, width: Float, height: Float): CliScreenNode? {
        val id = args["id"]
        val text = args["text"]
        val meaning = args["meaning"]
        val label = args["label"]
        return CliScreenNodeStore.onScreen(width, height).firstOrNull { node ->
            (id == null || node.id == id) &&
                (text == null || text in node.text) &&
                (meaning == null || meaning in node.meaning) &&
                (label == null || label in node.label)
        }
    }

    private fun delta(direction: String?): Pair<Float, Float>? = when (direction) {
        "left" -> -180f to 0f
        "right" -> 180f to 0f
        "up" -> 0f to -180f
        "down" -> 0f to 180f
        else -> null
    }

    fun enclosingControl(node: CliScreenNode, width: Float, height: Float): CliScreenNode {
        if (node.tappable) return node
        val centerX = (node.left + node.right) / 2f
        val centerY = (node.top + node.bottom) / 2f
        return CliScreenNodeStore.onScreen(width, height)
            .filter { control ->
                control.tappable &&
                    centerX >= control.left &&
                    centerX <= control.right &&
                    centerY >= control.top &&
                    centerY <= control.bottom
            }
            .minByOrNull { control ->
                (control.right - control.left) * (control.bottom - control.top)
            }
            ?: node
    }
}
