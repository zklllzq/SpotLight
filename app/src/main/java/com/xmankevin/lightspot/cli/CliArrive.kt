package com.xmankevin.lightspot.cli

data class CliArriveInput(
    val settleElapsedMs: Long,
    val settleRequiredMs: Long,
    val routeMatches: Boolean,
    val uiVisible: Boolean,
)

object CliArrive {
    fun arrived(input: CliArriveInput): Boolean =
        input.settleElapsedMs >= input.settleRequiredMs &&
            input.routeMatches &&
            input.uiVisible
}
