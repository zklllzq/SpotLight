package com.xmankevin.lightspot.cli

data class CliDispatchContext(
    val warm: CliWarmState,
    val confirmed: Boolean = false,
    val featureEnabled: Boolean = true,
    val hasRequiredContent: Boolean = true,
    val humanInterrupted: Boolean = false,
    val keyguardLocked: Boolean = false,
    val needsUnlock: Boolean = false,
    val wired: Boolean = false,
    val assignRouteOnly: Boolean = false,
    val scrollTeleport: Boolean = false,
    val bodyTruncated: Boolean = false,
    val handshake: Boolean = false,
)

object CliDispatchRules {
    fun evaluate(entry: CliCatalogEntry, ctx: CliDispatchContext): CliCommandColumn {
        if (!ctx.handshake && !CliWarmPolicy.canDispatch(ctx.warm)) {
            return CliCommandColumn(CliCommandOutcome.WARM_TIMEOUT, arrived = false, reason = "首页未可点或页面逻辑未接上")
        }
        if (ctx.humanInterrupted) {
            return CliCommandColumn(CliCommandOutcome.INTERRUPTED, arrived = false, reason = "人手打断或来电")
        }
        if (ctx.keyguardLocked && ctx.needsUnlock) {
            return CliCommandColumn(CliCommandOutcome.FAILURE, arrived = false, reason = "锁屏，未解锁")
        }
        if (entry.featureGate != null && !ctx.featureEnabled) {
            return CliCommandColumn(
                CliCommandOutcome.UNAVAILABLE,
                arrived = false,
                reason = featureUnavailableReason(entry.featureGate),
            )
        }
        if (entry.destructive && !ctx.confirmed) {
            return CliCommandColumn(CliCommandOutcome.FAILURE, arrived = false, reason = "破坏性命令未确认")
        }
        if (entry.needsContent && !ctx.hasRequiredContent) {
            return CliCommandColumn(CliCommandOutcome.MISSING_CONTENT, arrived = false, reason = "缺少真实内容")
        }
        if (ctx.bodyTruncated) {
            return CliCommandColumn(CliCommandOutcome.FAILURE, arrived = false, reason = "禁止截断正文")
        }
        if (ctx.assignRouteOnly) {
            return CliCommandColumn(CliCommandOutcome.FAILURE, arrived = false, reason = "禁止只改页码")
        }
        if (ctx.scrollTeleport) {
            return CliCommandColumn(CliCommandOutcome.FAILURE, arrived = false, reason = "禁止瞬移冒充滑动")
        }
        if (!ctx.handshake && !ctx.wired) {
            return CliCommandColumn(CliCommandOutcome.FAILURE, arrived = false, reason = "未接线")
        }
        return CliCommandColumn(CliCommandOutcome.SUCCESS, arrived = true)
    }

    fun featureUnavailableReason(gate: String): String = when (gate) {
        "candybar_phone" -> "这台是平板或折叠大屏，不显示直板机横屏开关"
        else -> "这台没有这项：$gate"
    }
}
