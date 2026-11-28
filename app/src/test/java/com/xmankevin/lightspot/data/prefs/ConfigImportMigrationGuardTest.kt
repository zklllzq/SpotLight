package com.xmankevin.lightspot.data.prefs

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.KotlinAst
import com.xmankevin.lightspot.test.guard.SourceGuard
import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ConfigImportMigrationGuardTest {

    @Test
    fun importFinishesOnlyAfterEngineConvertAndCleanup() {
        val import = readMain("data/prefs/ConfigExportImport.kt")
        assertTrue(import.hasCode("runAfterConfigImport"))
        assertTrue(import.hasCode("convertStoresAfterConfigImport"))
        assertTrue(import.hasCode("ConfigImportStage.CONVERT"))
        assertTrue(import.hasCode("ConfigImportStage.FINISH, 100"))
        val convertFn = import.let { KotlinAst.functionTail(it, "convertStoresAfterConfigImport") }
        val finishIndex = convertFn.indexOf("ConfigImportStage.FINISH, 100")
        val convertIndex = convertFn.indexOf("runAfterConfigImport")
        assertTrue(convertIndex >= 0)
        assertTrue(finishIndex > convertIndex)
        assertTrue(convertFn.hasCode("notifyImportCompleted"))
        val notifyIndex = convertFn.indexOf("notifyImportCompleted")
        assertTrue(notifyIndex in 0 until finishIndex)
    }

    @Test
    fun streamApplyDoesNotClaimImportFinished() {
        val stream = readMain("data/prefs/ConfigExportImportStreamImport.kt")
        assertFalse(
            "写入阶段不得提前报 100%/FINISH",
            stream.hasCode("ConfigImportStage.FINISH"),
        )
        assertTrue(stream.hasCode("ConfigImportStage.APPLY, 89"))
    }

    @Test
    fun importDialogKeepsConvertStage_notUpgradeScreen() {
        val screen = readMain("ui/screens/ConfigImportExportScreen.kt")
        assertFalse(screen.hasCode("DatabaseUpgradeScreen"))
        val progress = readMain("data/prefs/ConfigImportProgress.kt")
        assertTrue(progress.hasCode("CONVERT(\"转换数据库\")"))
        val engine = readMain("core/migration/VersionAwareMigrationEngine.kt")
        assertTrue(engine.hasCode("CONFIG_IMPORT"))
        assertTrue(engine.hasCode("planForConfigImport"))
        assertTrue(engine.hasCode("exposeUpgradeChrome"))
    }

    private fun readMain(relative: String): String = SourceGuard.read(relative)

}
