package com.xmankevin.lightspot.util

import com.xmankevin.lightspot.test.guard.hasText
import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.readCode
import com.xmankevin.lightspot.test.guard.KotlinAst
import com.xmankevin.lightspot.test.guard.SourceGuard

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class UpgradeMigrationDcsGuardTest {

    @Test
    fun dcsAndPacked_liveInVersionAwareSteps_notOldManager() {
        val factory = locate("core/migration/LightSpotMigrationFactory.kt")
        assertTrue(factory.hasText("dcs_formatter_v2_refreshed"))
        assertTrue(factory.hasCode("refreshDisplayCopySidecarsV2"))
        assertTrue(factory.hasText("packed_vector_index_v1"))
        assertTrue(factory.hasCode("rebuildPackedVectorIndexesForUpgrade"))
        assertFalse("禁止为凑进度人为延迟启动", factory.hasCode("UpgradeMigrationMinVisibleMs"))
        assertFalse(factory.hasCode("delay(250)"))
        val store = locate("data/llm/prevec/SqliteVectorStore.kt")
        val open = store.let { KotlinAst.functionTail(it, "ensureOpen") }
        assertFalse("打开库不得全量打包", open.hasCode("rebuildPackedIndex("))
        assertTrue(store.hasCode("rebuildPackedIndexForUpgrade"))
        assertTrue(store.hasCode("hydratePackedIndexAfterFirstFrame"))
        assertTrue(store.hasText("CREATE TABLE IF NOT EXISTS vec_packed"))
        assertTrue(store.hasCode("persistPacked("))
        assertTrue(store.hasCode("loadPacked("))
        assertTrue(store.hasCode("if (packedReady) {"))
    }

    @Test
    fun newInstall_engineSkipsStorageSteps() {
        val engine = locate("core/migration/VersionAwareMigrationEngine.kt")
        assertTrue(engine.hasCode("FRESH_INSTALL"))
        assertTrue(engine.hasCode("NothingToDo"))
        assertFalse(engine.hasCode("refreshDisplayCopySidecarsV2"))
    }

    @Test
    fun progressDialog_usesUnifiedDialogShell() {
        val src = locate("ui/unified/UnifiedDialog.kt")
        assertFalse("零调用的 UnifiedProgressDialog 已删除，勿回归", src.hasCode("fun UnifiedProgressDialog("))
        val importExport = src.substringAfter("fun UnifiedImportExportProgressDialog(")
            .substringBefore("private val UnifiedDialogProgressTrackHorizontalPadding")
        assertTrue(importExport.hasCode("showDismissButton = false"))
        assertTrue(importExport.hasCode("UnifiedDialog("))
        assertTrue(importExport.hasCode("UnifiedDialogProgressTrack("))
        val track = src.substringAfter("fun UnifiedDialogProgressTrack(")
        assertTrue(track.hasCode("Column("))
        assertTrue(track.hasCode("LinearProgressIndicator("))
        assertTrue(track.hasCode("maxLines = 1"))
        assertTrue(track.hasCode("offset"))
        assertFalse("进度数字禁止与条并排 Row", track.hasCode("Arrangement.SpaceBetween"))
    }

    private fun locate(rel: String): String = listOf(
        SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/$rel"),
        File("../app/src/main/java/com/xmankevin/lightspot/$rel"),
    ).firstOrNull { it.isFile }?.readCode() ?: error("找不到 $rel")
}
