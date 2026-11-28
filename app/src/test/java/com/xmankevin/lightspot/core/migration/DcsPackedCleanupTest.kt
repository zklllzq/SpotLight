package com.xmankevin.lightspot.core.migration

import com.xmankevin.lightspot.test.guard.hasText
import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.readCode
import com.xmankevin.lightspot.test.guard.SourceGuard

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class DcsMigrationNoOpWriteTest {

    @Test
    fun matchingFormatterSchemaAndFingerprint_doesNotRequireWork() {
        val probe = DcsDirtyProbe.probe(
            currentFormatterVersion = 2,
            storedFormatterVersion = 2,
            currentSchemaVersion = 1,
            storedSchemaVersion = 1,
            expectedFingerprint = "abc",
            storedFingerprint = "abc",
        )
        assertFalse(probe.requiresWork)
    }

    @Test
    fun missingStoredFormatter_requiresWork() {
        val probe = DcsDirtyProbe.probe(
            currentFormatterVersion = 2,
            storedFormatterVersion = null,
            currentSchemaVersion = 1,
            storedSchemaVersion = null,
            expectedFingerprint = "abc",
            storedFingerprint = null,
        )
        assertTrue(probe.requiresWork)
        assertTrue(probe.formatterDirty)
    }

    @Test
    fun absentSidecar_sameVersionWindow_doesNotRequireWork() {
        val probe = DcsDirtyProbe.probe(
            currentFormatterVersion = 2,
            storedFormatterVersion = null,
            currentSchemaVersion = 1,
            storedSchemaVersion = null,
            expectedFingerprint = "abc",
            storedFingerprint = null,
            absentCountsAsDirty = false,
        )
        assertFalse(probe.requiresWork)
        assertFalse(probe.formatterDirty)
        assertFalse(probe.schemaDirty)
        assertFalse(probe.fingerprintDirty)
    }

    @Test
    fun dirtyFingerprint_requiresWork() {
        val probe = DcsDirtyProbe.probe(
            currentFormatterVersion = 2,
            storedFormatterVersion = 2,
            currentSchemaVersion = 1,
            storedSchemaVersion = 1,
            expectedFingerprint = "abc",
            storedFingerprint = "old",
        )
        assertTrue(probe.requiresWork)
        assertTrue(probe.fingerprintDirty)
    }

    @Test
    fun factory_dcsStepInspectsDirtyProbeNotUnconditionalRewrite() {
        val src = SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/core/migration/LightSpotMigrationFactory.kt")
            .let { if (it.isFile) it else File("../app/src/main/java/com/xmankevin/lightspot/core/migration/LightSpotMigrationFactory.kt") }
            .readCode()
        assertTrue(src.hasText("dcs_sidecars_v14807"))
        assertTrue(src.hasCode("countDirtyDcs"))
        assertTrue(src.hasCode("context.fromVersion"))
        assertFalse(src.hasCode("FeedDisplayCopySidecarSync.persistAll"))
        // 脏检 / 重写实现已按所有权搬到 LightSpotDcsSidecarRefresh，锚点跟结构走
        val refresh = SourceGuard.read("core/migration/LightSpotDcsSidecarRefresh.kt")
        assertTrue(refresh.hasCode("DcsDirtyProbe.probe"))
        assertTrue(refresh.hasCode("countDirtyDcs"))
        assertTrue(refresh.hasCode("sidecarNeedsPersist"))
        assertTrue(refresh.hasCode("absentCountsAsDirty"))
        assertTrue(refresh.hasCode("dcsTreatAbsentAsDirty"))
        assertFalse(refresh.hasCode("FeedDisplayCopySidecarSync.persistAll"))
        assertTrue(refresh.hasCode("persistFromFeedItem"))
    }
}

class PackedIndexSkipWhenValidTest {

    @Test
    fun validPacked_doesNotRebuild() {
        val probe = PackedIndexValidity.probe(
            packedFormat = "v1",
            expectedFormat = "v1",
            storedDim = 768,
            expectedDim = 768,
            storedRows = 10,
            expectedRows = 10,
            snapshotHash = "s1",
            expectedSnapshotHash = "s1",
        )
        assertFalse(probe.requiresRebuild)
    }

    @Test
    fun dimensionMismatch_rebuilds() {
        val probe = PackedIndexValidity.probe(
            packedFormat = "v1",
            expectedFormat = "v1",
            storedDim = 512,
            expectedDim = 768,
            storedRows = 10,
            expectedRows = 10,
            snapshotHash = "s1",
            expectedSnapshotHash = "s1",
        )
        assertTrue(probe.requiresRebuild)
        assertFalse(probe.dimensionOk)
    }

    @Test
    fun factory_packedStepUsesValidityProbe() {
        val factory = SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/core/migration/LightSpotMigrationFactory.kt")
            .let { if (it.isFile) it else File("../app/src/main/java/com/xmankevin/lightspot/core/migration/LightSpotMigrationFactory.kt") }
            .readCode()
        assertTrue(factory.hasCode("packedIndexesNeedRebuildForUpgrade"))
        val store = SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/data/llm/prevec/SqliteVectorStore.kt")
            .let { if (it.isFile) it else File("../app/src/main/java/com/xmankevin/lightspot/data/llm/prevec/SqliteVectorStore.kt") }
            .readCode()
        assertTrue(store.hasCode("packedNeedsRebuildForUpgrade"))
        assertTrue(store.hasCode("PackedIndexValidity.probe"))
    }
}

class MigrationCleanupOrderingTest {

    @Test
    fun killPoints_doNotReplayCompletedDestructiveActions() {
        val cursor = MigrationCleanupCursor()
        cursor.prepare()
        cursor.itemDone("rename:lightspot.db")
        assertTrue(cursor.replayWouldRepeat("rename:lightspot.db"))
        assertFalse(cursor.replayWouldRepeat("rename:other"))
        cursor.validated()
        cursor.terminalCommitted()
        cursor.gcFailedAfterCommit()
        assertEquals(CleanupPhase.TERMINAL_COMMITTED, cursor.phase)
        assertTrue(cursor.quarantineGcPending)
    }

    @Test
    fun factory_isolatesBeforeTerminalCommitThenGc() {
        val factory = SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/core/migration/LightSpotMigrationFactory.kt")
            .let { if (it.isFile) it else File("../app/src/main/java/com/xmankevin/lightspot/core/migration/LightSpotMigrationFactory.kt") }
            .readCode()
        assertTrue(factory.hasCode("isolateLegacyRoomDatabase"))
        assertTrue(factory.hasCode("MigrationQuarantine.isolateFile"))
        assertTrue(factory.hasCode("gcAfterCommit"))
        assertFalse(factory.hasCode("deleteLegacyRoomDatabaseAfterValidation"))
        val engine = SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/core/migration/VersionAwareMigrationEngine.kt")
            .let { if (it.isFile) it else File("../app/src/main/java/com/xmankevin/lightspot/core/migration/VersionAwareMigrationEngine.kt") }
            .readCode()
        val success = engine.substringAfter("emitMigration(\"terminal_committed\"")
        assertTrue(success.hasCode("gcAfterCommit"))
        assertTrue(success.hasCode("onTerminalGc()"))
        assertTrue(factory.hasCode("isolationSpaceBudgetBytes"))
        assertTrue(factory.hasCode("availableBytes"))
        assertTrue(factory.hasCode("spaceBudgetBytes"))
    }

    private fun assertEquals(expected: CleanupPhase, actual: CleanupPhase?) {
        org.junit.Assert.assertEquals(expected, actual)
    }
}
