package com.xmankevin.lightspot.cli

/** 命令栏结果，与观察栏分开。 */
enum class CliCommandOutcome {
    SUCCESS,
    FAILURE,
    UNAVAILABLE,
    INTERRUPTED,
    MISSING_CONTENT,
    WARM_TIMEOUT,
}

data class CliCommandColumn(
    val outcome: CliCommandOutcome,
    val arrived: Boolean? = null,
    val reason: String? = null,
)

data class CliLogsObserve(
    val complete: Boolean,
    val pumpAttached: Boolean,
    val lineCount: Int,
    val note: String? = null,
)

data class CliUiObserve(
    val route: String?,
    val visible: Boolean,
    val summary: String,
    val hitCount: Int = 0,
    val hits: List<String> = emptyList(),
    val hitLayer: String? = null,
    val left: String? = null,
    val right: String? = null,
    val leftover: Boolean = false,
    val screen: List<CliScreenNode> = emptyList(),
)

data class CliPersistObserve(
    val changed: Boolean,
    val summary: String,
)

enum class CliGlassSampleState {
    PRESENT,
    NOT_YET_SAMPLED,
    CLAIMED_SAMPLING_BUT_EMPTY,
}

data class CliRuntimeObserve(
    val wallClockMs: Long?,
    val jankCount: Int?,
    val glass: CliGlassSampleState,
    val captureInterference: Boolean,
    val hdrWindow: String? = null,
    val hdrLayer: String? = null,
    val note: String? = null,
)

data class CliQueueObserve(
    val timeline: String,
    val anomalies: List<String>,
)

data class CliEnvObserve(
    val processForeground: Boolean?,
    val activityResumed: Boolean?,
    val screenOn: Boolean?,
    val keyguardLocked: Boolean?,
    val uiInteractive: Boolean?,
    val darkTheme: Boolean?,
    val coldStart: Boolean?,
    val candybarPhone: Boolean? = null,
)

data class CliObserveSnapshot(
    val logs: CliLogsObserve = CliLogsObserve(complete = false, pumpAttached = false, lineCount = 0, note = "empty"),
    val ui: CliUiObserve = CliUiObserve(route = null, visible = false, summary = "empty"),
    val persist: CliPersistObserve = CliPersistObserve(changed = false, summary = "empty"),
    val runtime: CliRuntimeObserve = CliRuntimeObserve(
        wallClockMs = null,
        jankCount = null,
        glass = CliGlassSampleState.NOT_YET_SAMPLED,
        captureInterference = false,
        note = "empty",
    ),
    val queue: CliQueueObserve? = null,
    val env: CliEnvObserve? = null,
) {
    fun columnsPresent(): Boolean =
        ui.summary.isNotBlank() &&
            persist.summary.isNotBlank() &&
            !runtime.note.isNullOrBlank() &&
            runtime.note != "empty" &&
            ui.summary != "empty" &&
            persist.summary != "empty"
}

data class CliEnvelope(
    val commandId: String,
    val name: String,
    val command: CliCommandColumn,
    val observe: CliObserveSnapshot,
    /** handbook / catalog / how / serial 的说明；普通发令为 null。 */
    val guide: Map<String, Any?>? = null,
)

data class CliCatalogEntry(
    val id: String,
    val portraitChain: String,
    val landscapeChain: String,
    val needsContent: Boolean = false,
    val destructive: Boolean = false,
    val featureGate: String? = null,
    /** 面：window / left / right / overlay。按前缀推断，新命令可继承。 */
    val pane: String = "window",
)

object CliResults {
    fun success(commandId: String, name: String, observe: CliObserveSnapshot, arrived: Boolean = true): CliEnvelope =
        CliEnvelope(commandId, name, CliCommandColumn(CliCommandOutcome.SUCCESS, arrived = arrived), observe)

    fun failure(commandId: String, name: String, reason: String, observe: CliObserveSnapshot, arrived: Boolean = false): CliEnvelope =
        CliEnvelope(commandId, name, CliCommandColumn(CliCommandOutcome.FAILURE, arrived = arrived, reason = reason), observe)

    fun unavailable(commandId: String, name: String, reason: String, observe: CliObserveSnapshot): CliEnvelope =
        CliEnvelope(commandId, name, CliCommandColumn(CliCommandOutcome.UNAVAILABLE, arrived = false, reason = reason), observe)

    fun interrupted(commandId: String, name: String, reason: String, observe: CliObserveSnapshot): CliEnvelope =
        CliEnvelope(commandId, name, CliCommandColumn(CliCommandOutcome.INTERRUPTED, arrived = false, reason = reason), observe)

    fun missingContent(commandId: String, name: String, reason: String, observe: CliObserveSnapshot): CliEnvelope =
        CliEnvelope(commandId, name, CliCommandColumn(CliCommandOutcome.MISSING_CONTENT, arrived = false, reason = reason), observe)

    fun warmTimeout(commandId: String, name: String, reason: String, observe: CliObserveSnapshot): CliEnvelope =
        CliEnvelope(commandId, name, CliCommandColumn(CliCommandOutcome.WARM_TIMEOUT, arrived = false, reason = reason), observe)
}
