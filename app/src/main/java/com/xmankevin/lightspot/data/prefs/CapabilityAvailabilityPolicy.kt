package com.xmankevin.lightspot.data.prefs

/**
 * 配置「从有效变为无效」时是否把能力行写成 DISABLED（纯函数，可单测）。
 *
 * 仅 from-has-to-empty：首个快照不判（mem-143，DataStore 未就绪时的默认值不得制造首帧闪关）。
 */
object CapabilityAvailabilityPolicy {

    data class Snapshot(
        val deepSeekKeyPresent: Boolean,
        val volcReady: Boolean,
        val mainDeployed: Boolean,
        val embedDeployed: Boolean,
    )

    fun toRunAvailability(snapshot: Snapshot): AiCapabilityRunAvailability =
        AiCapabilityRunAvailability(
            deepSeekReady = snapshot.deepSeekKeyPresent,
            volcReady = snapshot.volcReady,
            mainReady = snapshot.mainDeployed,
            embedReady = snapshot.embedDeployed,
        )

    /**
     * @return 需要强制写成 [ModelChoice.DISABLED] 的能力 key 列表：当前 choice 非 DISABLED，
     * 在 [previous] 下合法、在 [current] 下不再合法。
     */
    fun capabilitiesToForceDisable(
        previous: Snapshot?,
        current: Snapshot,
        currentChoiceByCapabilityKey: Map<String, String>,
    ): List<String> {
        if (previous == null || previous == current) return emptyList()
        val prevAvail = toRunAvailability(previous)
        val curAvail = toRunAvailability(current)
        return AiCapability.entries.mapNotNull { cap ->
            val choice = currentChoiceByCapabilityKey[cap.key] ?: return@mapNotNull null
            if (choice == ModelChoice.DISABLED) return@mapNotNull null
            val rowId = aiCapabilityReconcileRowId(cap.key)
            val wasAllowed = aiCapabilityChoiceAllowed(rowId, choice, prevAvail)
            val stillAllowed = aiCapabilityChoiceAllowed(rowId, choice, curAvail)
            if (wasAllowed && !stillAllowed) cap.key else null
        }
    }
}
