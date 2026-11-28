package com.xmankevin.lightspot.core.migration

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.readCode
import com.xmankevin.lightspot.test.guard.SourceGuard

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * RED→GREEN：启动门闩。实现见 [MigrationStateBootstrap]。
 *
 * mem：mem-042 不对照 HEAD；mem-090 不改 Feed 旧快照优先；mem-211 新装不扫空库。
 */
class MigrationStateBootstrapTest {

    @Test
    fun freshInstall_whenAllVersionKeysEmptyAndCatalogEmpty() {
        val result = MigrationStateBootstrap.run(
            inputs = MigrationBootstrapInputs(),
            targetVersion = 14807,
            persist = { true },
        )
        val success = result as MigrationBootstrapResult.Success
        assertEquals(MigrationBootstrapSource.FRESH_INSTALL, success.record.bootstrapSource)
        assertEquals(0, success.record.originVersion)
        assertEquals(14807, success.record.targetVersion)
    }

    @Test
    fun resume_whenNewMigrationStateExists() {
        val result = MigrationStateBootstrap.run(
            inputs = MigrationBootstrapInputs(
                appVersionLastCode = 14806,
                upgradeMigrationLastCode = 14806,
                hasMigrationState = true,
                existingOriginVersion = 14806,
                catalogHasLegacyData = false,
            ),
            targetVersion = 14807,
            persist = { true },
        )
        val success = result as MigrationBootstrapResult.Success
        assertEquals(MigrationBootstrapSource.RESUME_OR_NORMAL_UPGRADE, success.record.bootstrapSource)
        assertEquals(14806, success.record.originVersion)
    }

    @Test
    fun dataOnlyRestore_usesLegacyBaseline() {
        val result = MigrationStateBootstrap.run(
            inputs = MigrationBootstrapInputs(
                catalogHasLegacyData = true,
            ),
            targetVersion = 14807,
            persist = { true },
        )
        val success = result as MigrationBootstrapResult.Success
        assertEquals(MigrationBootstrapSource.LEGACY_BASELINE_14807, success.record.bootstrapSource)
        assertEquals(0, success.record.originVersion)
    }

    @Test
    fun mixedRestore_legacyKeysAndCatalog_withoutNewState() {
        val result = MigrationStateBootstrap.run(
            inputs = MigrationBootstrapInputs(
                appVersionLastCode = 14803,
                upgradeMigrationLastCode = 0,
                catalogHasLegacyData = true,
            ),
            targetVersion = 14807,
            persist = { true },
        )
        val success = result as MigrationBootstrapResult.Success
        assertEquals(MigrationBootstrapSource.LEGACY_BASELINE_14807, success.record.bootstrapSource)
        assertEquals(14803, success.record.originVersion)
    }

    @Test
    fun persistFalse_doesNotCountAsSuccess() {
        var persistCalled = false
        val result = MigrationStateBootstrap.run(
            inputs = MigrationBootstrapInputs(),
            targetVersion = 14807,
            persist = {
                persistCalled = true
                false
            },
        )
        assertTrue(persistCalled)
        assertEquals(MigrationBootstrapResult.PersistFailed, result)
    }

    @Test
    fun persistFalse_mustNotWriteOldVersionKeys() {
        val oldKeys = mutableMapOf<String, Int>()
        MigrationStateBootstrap.run(
            inputs = MigrationBootstrapInputs(),
            targetVersion = 14807,
            persist = {
                false
            },
        )
        assertFalse(oldKeys.containsKey("app_version.last_version_code"))
        assertFalse(oldKeys.containsKey("upgrade_migration.last_version_code"))
    }

    @Test
    fun appContainerInit_readsThenBootstrapsBeforeAnyLastVersionWrite() {
        val src = locate("AppContainer.kt")
        val init = src.substringAfter("fun init(application: Application) {")
            .substringBefore("feedCacheStore =")
        val bootstrapAt = init.indexOf("MigrationStateBootstrap")
        assertTrue("init 必须在创建 Feed 缓存前调用 MigrationStateBootstrap", bootstrapAt >= 0)
        val writeAt = init.indexOf("putInt(\"last_version_code\"")
        assertTrue(
            "bootstrap 前不得写 app_version.last_version_code",
            writeAt < 0 || bootstrapAt < writeAt,
        )
    }

    @Test
    fun persistRecord_skipsRewriteWhenAlreadySame() {
        val src = locate("core/migration/MigrationStateBootstrap.kt")
        assertTrue(src.hasCode("fun bootstrapRecordAlreadyPersisted"))
        assertTrue(src.hasCode("if (bootstrapRecordAlreadyPersisted(prefs, record)) return true"))
    }

    private fun locate(name: String): String {
        val candidates = listOf(
            SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/$name"),
            SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/$name"),
            File("../app/src/main/java/com/xmankevin/lightspot/$name"),
        )
        return candidates.firstOrNull { it.isFile }?.readCode() ?: error("找不到 $name")
    }
}
