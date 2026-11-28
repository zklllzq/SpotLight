package com.xmankevin.lightspot.core.migration

import java.security.MessageDigest

const val MIGRATION_STATE_SCHEMA_VERSION = 1

enum class CleanupPhase {
    CLEANUP_PREPARED,
    ITEM_DONE,
    VALIDATED,
    TERMINAL_COMMITTED,
}

enum class MigrationStoreLoadKind {
    ACTIVE,
    PREVIOUS_GENERATION,
}

data class CatalogInspectResult(
    val storesPresent: List<String> = emptyList(),
    val cleanupAuthorized: Boolean = false,
)

data class MigrationPayload(
    val lastAppliedVersionCode: Int = 0,
    val completedStepIds: Set<String> = emptySet(),
    val activeStepId: String? = null,
    val checkpoint: String? = null,
    val attempt: Int = 0,
    val lastFailure: String? = null,
    val runId: String? = null,
    val targetVersion: Int = 0,
    val cleanupPhase: CleanupPhase? = null,
    val cleanupCursor: String? = null,
    val writerLeaseRunId: String? = null,
    val writerStopped: Boolean = false,
)

data class MigrationSnapshot(
    val stateSchemaVersion: Int,
    val generation: Long,
    val manifestFingerprint: String,
    val stepSchemaVersions: Map<String, Int>,
    val payload: MigrationPayload,
)

sealed class MigrationStoreLoad {
    data class Ok(
        val snapshot: MigrationSnapshot,
        val kind: MigrationStoreLoadKind,
    ) : MigrationStoreLoad()

    data class RebuildRequired(
        val catalogInspect: CatalogInspectResult,
    ) : MigrationStoreLoad()

    data class CheckpointIncompatible(
        val reason: String,
    ) : MigrationStoreLoad()
}

interface MigrationSlotBackend {
    fun readActiveSlotName(): String?
    fun readSlot(slot: String): String?
    fun writeSlot(slot: String, encoded: String): Boolean
    fun writeActiveSlotName(slot: String): Boolean
}

data class LedgerWatermark(
    val lastAppliedVersionCode: Int = 0,
    val completedStepIds: Set<String> = emptySet(),
)

interface LedgerWatermarkBackend {
    fun read(): LedgerWatermark?
    fun write(watermark: LedgerWatermark): Boolean
}

object NoOpLedgerWatermarkBackend : LedgerWatermarkBackend {
    override fun read(): LedgerWatermark? = null
    override fun write(watermark: LedgerWatermark): Boolean = true
}

class MigrationVersionStore(
    private val backend: MigrationSlotBackend,
    private val stateSchemaVersion: Int = MIGRATION_STATE_SCHEMA_VERSION,
    private val manifestFingerprint: String,
    private val stepSchemaVersions: Map<String, Int> = emptyMap(),
    private val checkpointUpgrader: ((MigrationSnapshot) -> MigrationSnapshot?)? = null,
    private val catalogRebuilder: () -> CatalogInspectResult = { CatalogInspectResult() },
    private val watermarkBackend: LedgerWatermarkBackend = NoOpLedgerWatermarkBackend,
) {
    @Volatile
    private var cached: MigrationSnapshot? = null

    fun currentPayload(): MigrationPayload = cached?.payload ?: MigrationPayload()

    fun recoveredPayloadFromWatermark(): MigrationPayload? {
        val watermark = watermarkBackend.read() ?: return null
        if (watermark.lastAppliedVersionCode <= 0 && watermark.completedStepIds.isEmpty()) {
            return null
        }
        return MigrationPayload(
            lastAppliedVersionCode = watermark.lastAppliedVersionCode,
            completedStepIds = watermark.completedStepIds,
            writerStopped = true,
            cleanupPhase = if (watermark.lastAppliedVersionCode > 0) {
                CleanupPhase.TERMINAL_COMMITTED
            } else {
                null
            },
        )
    }

    fun load(): MigrationStoreLoad {
        val activeName = backend.readActiveSlotName()
        val activeDecoded = activeName?.let { decodeVerified(backend.readSlot(it)) }
        if (activeDecoded != null) {
            return finishLoad(activeDecoded, MigrationStoreLoadKind.ACTIVE)
        }
        val previousName = opposite(activeName)
        val previousDecoded = previousName?.let { decodeVerified(backend.readSlot(it)) }
        if (previousDecoded != null) {
            return finishLoad(previousDecoded, MigrationStoreLoadKind.PREVIOUS_GENERATION)
        }
        val other = if (activeName == "a") "b" else "a"
        val otherDecoded = decodeVerified(backend.readSlot(other))
        if (otherDecoded != null) {
            return finishLoad(otherDecoded, MigrationStoreLoadKind.PREVIOUS_GENERATION)
        }
        cached = null
        return MigrationStoreLoad.RebuildRequired(catalogRebuilder())
    }

    fun commit(payload: MigrationPayload, runId: String): Boolean {
        val previous = when (val loaded = load()) {
            is MigrationStoreLoad.Ok -> loaded.snapshot
            is MigrationStoreLoad.RebuildRequired,
            is MigrationStoreLoad.CheckpointIncompatible,
            -> null
        }
        if (previous != null) {
            val compatibility = checkCompatibility(previous)
            if (compatibility != null) {
                cached = previous.copy(payload = previous.payload)
                return false
            }
        }
        val snapshot = MigrationSnapshot(
            stateSchemaVersion = stateSchemaVersion,
            generation = (previous?.generation ?: 0L) + 1L,
            manifestFingerprint = manifestFingerprint,
            stepSchemaVersions = stepSchemaVersions,
            payload = payload.copy(runId = runId),
        )
        val encoded = encode(snapshot)
        val inactive = inactiveSlotName(backend.readActiveSlotName())
        if (!backend.writeSlot(inactive, encoded)) return false
        val verified = decodeVerified(backend.readSlot(inactive))
        if (verified == null || verified.generation != snapshot.generation) {
            return false
        }
        if (!backend.writeActiveSlotName(inactive)) return false
        cached = verified
        persistWatermark(payload)
        return true
    }

    private fun persistWatermark(payload: MigrationPayload) {
        val existing = watermarkBackend.read()
        val lastApplied = maxOf(payload.lastAppliedVersionCode, existing?.lastAppliedVersionCode ?: 0)
        val completed = payload.completedStepIds + (existing?.completedStepIds ?: emptySet())
        watermarkBackend.write(
            LedgerWatermark(
                lastAppliedVersionCode = lastApplied,
                completedStepIds = completed,
            ),
        )
    }

    private fun finishLoad(
        snapshot: MigrationSnapshot,
        kind: MigrationStoreLoadKind,
    ): MigrationStoreLoad {
        val upgraded = if (snapshot.stateSchemaVersion != stateSchemaVersion) {
            checkpointUpgrader?.invoke(snapshot)
        } else {
            snapshot
        }
        if (upgraded == null && snapshot.stateSchemaVersion != stateSchemaVersion) {
            cached = null
            return MigrationStoreLoad.CheckpointIncompatible(
                "stateSchemaVersion ${snapshot.stateSchemaVersion} 无法升级到 $stateSchemaVersion",
            )
        }
        val candidate = upgraded ?: snapshot
        val incompatibility = checkCompatibility(candidate)
        if (incompatibility != null) {
            cached = null
            return incompatibility
        }
        cached = candidate
        persistWatermark(candidate.payload)
        return MigrationStoreLoad.Ok(candidate, kind)
    }

    private fun checkCompatibility(snapshot: MigrationSnapshot): MigrationStoreLoad.CheckpointIncompatible? {
        if (snapshot.stateSchemaVersion != stateSchemaVersion && checkpointUpgrader == null) {
            return MigrationStoreLoad.CheckpointIncompatible("无 checkpoint 升级器")
        }
        for ((stepId, currentVer) in stepSchemaVersions) {
            val persisted = snapshot.stepSchemaVersions[stepId] ?: continue
            if (persisted != currentVer) {
                if (checkpointUpgrader == null) {
                    return MigrationStoreLoad.CheckpointIncompatible(
                        "step $stepId schema $persisted 与当前 $currentVer 不兼容",
                    )
                }
                val upgraded = checkpointUpgrader.invoke(snapshot)
                    ?: return MigrationStoreLoad.CheckpointIncompatible("step $stepId 升级失败")
                if (upgraded.stepSchemaVersions[stepId] != currentVer) {
                    return MigrationStoreLoad.CheckpointIncompatible("step $stepId 升级后仍不兼容")
                }
            }
        }
        return null
    }

    companion object {
        fun opposite(slot: String?): String? = when (slot) {
            "a" -> "b"
            "b" -> "a"
            else -> null
        }

        fun inactiveSlotName(active: String?): String = when (active) {
            "a" -> "b"
            "b" -> "a"
            else -> "a"
        }

        fun encode(snapshot: MigrationSnapshot): String {
            val payload = canonicalPayload(snapshot.payload)
            val meta = buildString {
                appendLine("LSMS1")
                appendLine("stateSchemaVersion=${snapshot.stateSchemaVersion}")
                appendLine("generation=${snapshot.generation}")
                appendLine("manifestFingerprint=${snapshot.manifestFingerprint}")
                appendLine("stepSchemaVersions=${canonicalMap(snapshot.stepSchemaVersions)}")
            }
            val checksum = sha256(meta + payload)
            return meta + "checksum=$checksum\n--payload--\n" + payload
        }

        fun decodeVerified(raw: String?): MigrationSnapshot? {
            if (raw.isNullOrBlank()) return null
            // ColorOS/部分 XML 序列化会在 </string> 前写入缩进空格，这些空白会进字符串。
            val normalized = trimTrailingXmlIndent(raw)
            val parts = normalized.split("\n--payload--\n", limit = 2)
            if (parts.size != 2) return null
            val metaLines = parts[0].lineSequence().filter { it.isNotBlank() }.toList()
            if (metaLines.firstOrNull() != "LSMS1") return null
            val fields = metaLines.drop(1).associate { line ->
                val idx = line.indexOf('=')
                if (idx <= 0) return null
                line.substring(0, idx) to line.substring(idx + 1)
            }
            val checksum = fields["checksum"] ?: return null
            val metaWithoutChecksum = buildString {
                appendLine("LSMS1")
                appendLine("stateSchemaVersion=${fields["stateSchemaVersion"]}")
                appendLine("generation=${fields["generation"]}")
                appendLine("manifestFingerprint=${fields["manifestFingerprint"]}")
                appendLine("stepSchemaVersions=${fields["stepSchemaVersions"]}")
            }
            val payloadRaw = trimTrailingXmlIndent(parts[1])
            if (sha256(metaWithoutChecksum + payloadRaw) != checksum) return null
            val payload = parsePayload(payloadRaw) ?: return null
            return MigrationSnapshot(
                stateSchemaVersion = fields["stateSchemaVersion"]?.toIntOrNull() ?: return null,
                generation = fields["generation"]?.toLongOrNull() ?: return null,
                manifestFingerprint = fields["manifestFingerprint"] ?: return null,
                stepSchemaVersions = parseMap(fields["stepSchemaVersions"].orEmpty()),
                payload = payload,
            )
        }

        private fun canonicalPayload(payload: MigrationPayload): String = buildString {
            appendLine("lastAppliedVersionCode=${payload.lastAppliedVersionCode}")
            appendLine("completedStepIds=${payload.completedStepIds.sorted().joinToString(",")}")
            appendLine("activeStepId=${payload.activeStepId.orEmpty()}")
            appendLine("checkpoint=${payload.checkpoint.orEmpty()}")
            appendLine("attempt=${payload.attempt}")
            appendLine("lastFailure=${payload.lastFailure.orEmpty()}")
            appendLine("runId=${payload.runId.orEmpty()}")
            appendLine("targetVersion=${payload.targetVersion}")
            appendLine("cleanupPhase=${payload.cleanupPhase?.name.orEmpty()}")
            appendLine("cleanupCursor=${payload.cleanupCursor.orEmpty()}")
            appendLine("writerLeaseRunId=${payload.writerLeaseRunId.orEmpty()}")
            appendLine("writerStopped=${payload.writerStopped}")
        }

        private fun parsePayload(raw: String): MigrationPayload? {
            val fields = raw.lineSequence().filter { it.isNotBlank() }.associate { line ->
                val idx = line.indexOf('=')
                if (idx <= 0) return null
                line.substring(0, idx) to line.substring(idx + 1)
            }
            return MigrationPayload(
                lastAppliedVersionCode = fields["lastAppliedVersionCode"]?.toIntOrNull() ?: 0,
                completedStepIds = fields["completedStepIds"].orEmpty()
                    .split(',')
                    .map { it.trim() }
                    .filter { it.isNotBlank() }
                    .toSet(),
                activeStepId = fields["activeStepId"]?.takeIf { it.isNotBlank() },
                checkpoint = fields["checkpoint"]?.takeIf { it.isNotBlank() },
                attempt = fields["attempt"]?.toIntOrNull() ?: 0,
                lastFailure = fields["lastFailure"]?.takeIf { it.isNotBlank() },
                runId = fields["runId"]?.takeIf { it.isNotBlank() },
                targetVersion = fields["targetVersion"]?.toIntOrNull() ?: 0,
                cleanupPhase = fields["cleanupPhase"]?.takeIf { it.isNotBlank() }?.let {
                    runCatching { CleanupPhase.valueOf(it) }.getOrNull()
                },
                cleanupCursor = fields["cleanupCursor"]?.takeIf { it.isNotBlank() },
                writerLeaseRunId = fields["writerLeaseRunId"]?.takeIf { it.isNotBlank() },
                writerStopped = fields["writerStopped"]?.toBooleanStrictOrNull() ?: false,
            )
        }

        private fun canonicalMap(map: Map<String, Int>): String =
            map.entries.sortedBy { it.key }.joinToString(";") { "${it.key}:${it.value}" }

        private fun parseMap(raw: String): Map<String, Int> {
            if (raw.isBlank()) return emptyMap()
            return raw.split(';').mapNotNull { part ->
                val idx = part.indexOf(':')
                if (idx <= 0) return@mapNotNull null
                val key = part.substring(0, idx)
                val value = part.substring(idx + 1).toIntOrNull() ?: return@mapNotNull null
                key to value
            }.toMap()
        }

        private fun trimTrailingXmlIndent(value: String): String =
            value.trimEnd { it == ' ' || it == '\t' }

        private fun sha256(value: String): String {
            val digest = MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8))
            return digest.joinToString("") { b -> "%02x".format(b) }
        }
    }
}
