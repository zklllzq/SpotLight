package com.xmankevin.lightspot.core.migration

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * RED→GREEN：双代原子快照。实现见 [MigrationVersionStore]。
 *
 * mem：mem-042 不对照 HEAD。
 */
class MigrationVersionStoreTest {

    @Test
    fun commit_writesInactiveSlotThenFlipsActive_afterChecksumVerify() {
        val backend = InMemoryMigrationSlotBackend()
        val store = MigrationVersionStore(
            backend = backend,
            manifestFingerprint = "fp-a",
        )
        val first = samplePayload(lastAppliedVersionCode = 0, completedStepIds = emptySet())
        assertTrue(store.commit(first, runId = "run-1"))
        val loaded = store.load() as MigrationStoreLoad.Ok
        assertEquals(0, loaded.snapshot.payload.lastAppliedVersionCode)
        assertEquals("a", backend.activeSlot)
        assertTrue(backend.slotA.isNotBlank())
        assertTrue(backend.slotB.isBlank())
    }

    @Test
    fun processKill_truncatesInactiveSlot_doesNotFlipActive() {
        val backend = InMemoryMigrationSlotBackend()
        val store = MigrationVersionStore(
            backend = backend,
            manifestFingerprint = "fp-a",
        )
        assertTrue(
            store.commit(
                samplePayload(lastAppliedVersionCode = 0, completedStepIds = setOf("step_a")),
                runId = "run-1",
            ),
        )
        backend.truncateNextWrite = true
        val advanced = store.commit(
            samplePayload(lastAppliedVersionCode = 14807, completedStepIds = setOf("step_a", "step_b")),
            runId = "run-2",
        )
        assertFalse(advanced)
        val loaded = store.load() as MigrationStoreLoad.Ok
        assertEquals(MigrationStoreLoadKind.ACTIVE, loaded.kind)
        assertEquals(setOf("step_a"), loaded.snapshot.payload.completedStepIds)
        assertEquals(0, loaded.snapshot.payload.lastAppliedVersionCode)
    }

    @Test
    fun latestSlotChecksumFails_fallsBackToPreviousGeneration() {
        val backend = InMemoryMigrationSlotBackend()
        val store = MigrationVersionStore(
            backend = backend,
            manifestFingerprint = "fp-a",
        )
        assertTrue(
            store.commit(
                samplePayload(lastAppliedVersionCode = 0, completedStepIds = setOf("step_a")),
                runId = "run-1",
            ),
        )
        assertTrue(
            store.commit(
                samplePayload(lastAppliedVersionCode = 0, completedStepIds = setOf("step_a", "step_b")),
                runId = "run-2",
            ),
        )
        backend.corruptActiveSlot()
        val loaded = store.load() as MigrationStoreLoad.Ok
        assertEquals(MigrationStoreLoadKind.PREVIOUS_GENERATION, loaded.kind)
        assertEquals(setOf("step_a"), loaded.snapshot.payload.completedStepIds)
        assertEquals(0, loaded.snapshot.payload.lastAppliedVersionCode)
    }

    @Test
    fun bothSlotsCorrupt_rebuildsReadOnlyFromCatalog_doesNotAuthorizeCleanup() {
        val backend = InMemoryMigrationSlotBackend()
        backend.slotA = "not-a-snapshot"
        backend.slotB = "also-broken"
        backend.activeSlot = "a"
        val store = MigrationVersionStore(
            backend = backend,
            manifestFingerprint = "fp-a",
            catalogRebuilder = {
                CatalogInspectResult(
                    storesPresent = listOf("lightspot.db"),
                    cleanupAuthorized = false,
                )
            },
        )
        val loaded = store.load()
        assertTrue(loaded is MigrationStoreLoad.RebuildRequired)
        val rebuild = loaded as MigrationStoreLoad.RebuildRequired
        assertEquals(listOf("lightspot.db"), rebuild.catalogInspect.storesPresent)
        assertFalse(rebuild.catalogInspect.cleanupAuthorized)
        assertEquals(0, store.currentPayload().lastAppliedVersionCode)
    }

    @Test
    fun incompatibleCheckpointWithoutUpgrader_failsClosed() {
        val backend = InMemoryMigrationSlotBackend()
        val oldStore = MigrationVersionStore(
            backend = backend,
            stateSchemaVersion = 1,
            manifestFingerprint = "fp-a",
            stepSchemaVersions = mapOf("step_a" to 1),
        )
        assertTrue(
            oldStore.commit(
                samplePayload(
                    lastAppliedVersionCode = 0,
                    completedStepIds = emptySet(),
                    activeStepId = "step_a",
                    checkpoint = "cursor:0",
                ),
                runId = "run-1",
            ),
        )
        val newStore = MigrationVersionStore(
            backend = backend,
            stateSchemaVersion = 1,
            manifestFingerprint = "fp-a",
            stepSchemaVersions = mapOf("step_a" to 2),
            checkpointUpgrader = null,
        )
        val loaded = newStore.load()
        assertTrue(loaded is MigrationStoreLoad.CheckpointIncompatible)
        assertEquals(0, newStore.currentPayload().lastAppliedVersionCode)
    }

    @Test
    fun failedCommit_doesNotAdvanceLastAppliedOrCompletedSteps() {
        val backend = InMemoryMigrationSlotBackend()
        val store = MigrationVersionStore(
            backend = backend,
            manifestFingerprint = "fp-a",
        )
        assertTrue(
            store.commit(
                samplePayload(lastAppliedVersionCode = 0, completedStepIds = setOf("step_a")),
                runId = "run-1",
            ),
        )
        backend.failNextCommit = true
        val ok = store.commit(
            samplePayload(
                lastAppliedVersionCode = 14807,
                completedStepIds = setOf("step_a", "step_b"),
                cleanupPhase = CleanupPhase.TERMINAL_COMMITTED,
            ),
            runId = "run-2",
        )
        assertFalse(ok)
        val loaded = store.load() as MigrationStoreLoad.Ok
        assertEquals(0, loaded.snapshot.payload.lastAppliedVersionCode)
        assertEquals(setOf("step_a"), loaded.snapshot.payload.completedStepIds)
        assertFalse(loaded.snapshot.payload.cleanupPhase == CleanupPhase.TERMINAL_COMMITTED)
    }

    @Test
    fun decodeVerified_acceptsTrailingXmlIndentWhitespace() {
        val backend = InMemoryMigrationSlotBackend()
        val store = MigrationVersionStore(
            backend = backend,
            manifestFingerprint = "fp-a",
        )
        assertTrue(
            store.commit(
                samplePayload(lastAppliedVersionCode = 14807, completedStepIds = setOf("step_a")),
                runId = "run-1",
            ),
        )
        val mutated = backend.slotA + "    "
        val decoded = MigrationVersionStore.decodeVerified(mutated)
        assertEquals(14807, decoded?.payload?.lastAppliedVersionCode)
        assertEquals(setOf("step_a"), decoded?.payload?.completedStepIds)
    }

    @Test
    fun fileBackend_newProcessReadsCommittedLastApplied() {
        val dir = java.io.File.createTempFile("migration-ledger", "").apply {
            delete()
            mkdirs()
        }
        try {
            val first = MigrationVersionStore(
                backend = FileMigrationSlotBackend(dir),
                manifestFingerprint = "fp-a",
            )
            assertTrue(
                first.commit(
                    samplePayload(lastAppliedVersionCode = 14807, completedStepIds = setOf("step_a")),
                    runId = "run-1",
                ),
            )
            val second = MigrationVersionStore(
                backend = FileMigrationSlotBackend(dir),
                manifestFingerprint = "fp-a",
            )
            val loaded = second.load() as MigrationStoreLoad.Ok
            assertEquals(14807, loaded.snapshot.payload.lastAppliedVersionCode)
            assertEquals(setOf("step_a"), loaded.snapshot.payload.completedStepIds)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun bothSlotsCorrupt_watermarkRecoversLastAppliedWithoutAuthorizingCleanup() {
        val backend = InMemoryMigrationSlotBackend()
        backend.slotA = "not-a-snapshot"
        backend.slotB = "also-broken"
        backend.activeSlot = "a"
        val watermark = InMemoryLedgerWatermarkBackend()
        assertTrue(watermark.write(LedgerWatermark(14807, setOf("step_a", "step_b"))))
        val store = MigrationVersionStore(
            backend = backend,
            manifestFingerprint = "fp-a",
            catalogRebuilder = {
                CatalogInspectResult(
                    storesPresent = listOf("lightspot.db"),
                    cleanupAuthorized = false,
                )
            },
            watermarkBackend = watermark,
        )
        val loaded = store.load()
        assertTrue(loaded is MigrationStoreLoad.RebuildRequired)
        assertFalse((loaded as MigrationStoreLoad.RebuildRequired).catalogInspect.cleanupAuthorized)
        val recovered = store.recoveredPayloadFromWatermark()
        assertEquals(14807, recovered?.lastAppliedVersionCode)
        assertEquals(setOf("step_a", "step_b"), recovered?.completedStepIds)
    }

    private fun samplePayload(
        lastAppliedVersionCode: Int,
        completedStepIds: Set<String>,
        activeStepId: String? = null,
        checkpoint: String? = null,
        cleanupPhase: CleanupPhase? = null,
    ) = MigrationPayload(
        lastAppliedVersionCode = lastAppliedVersionCode,
        completedStepIds = completedStepIds,
        activeStepId = activeStepId,
        checkpoint = checkpoint,
        attempt = 1,
        cleanupPhase = cleanupPhase,
    )
}
