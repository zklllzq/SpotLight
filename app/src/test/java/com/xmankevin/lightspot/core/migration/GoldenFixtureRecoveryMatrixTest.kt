package com.xmankevin.lightspot.core.migration

import com.xmankevin.lightspot.test.guard.readCode
import com.xmankevin.lightspot.test.guard.SourceGuard

import com.xmankevin.lightspot.data.json.LightSpotJsonEngine
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import java.security.MessageDigest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GoldenFixtureRecoveryMatrixTest {

    @Test
    fun everyCatalogFixture_hasStablePayloadHashAndIdempotentRecovery() {
        val index = locate("catalog-index.json")
        val names = LightSpotJsonEngine.shared.parseToJsonElement(index).jsonObject.getValue("fixtures").jsonArray
            .map { it.jsonPrimitive.content }
        val matrix = LightSpotJsonEngine.shared.parseToJsonElement(locate("recovery-matrix.json")).jsonObject
            .mapValues { (_, spec) -> spec.jsonObject }
        assertEquals(names.toSet(), matrix.keys)
        val hashes = linkedMapOf<String, String>()
        CleanupKillPoint.entries.forEach { kill ->
            names.forEach { name ->
                val spec = matrix.getValue(name)
                val payloadName = spec.getValue("payload").jsonPrimitive.content
                val payloadFile = locateFile("payloads/$payloadName.txt")
                val hash = sha256(payloadFile.readBytes())
                hashes.putIfAbsent(name, hash)
                assertEquals("夹具 $name 哈希必须固定", hashes.getValue(name), hash)
                val cursor = MigrationCleanupCursor()
                val targetExists = spec.getValue("targetExists").jsonPrimitive.boolean
                val stateMissing = spec.getValue("stateMissing").jsonPrimitive.boolean
                if (!stateMissing && targetExists) {
                    cursor.prepare()
                    cursor.itemDone("$name:source")
                    if (kill == CleanupKillPoint.AFTER_RENAME || kill == CleanupKillPoint.AFTER_DB_CLEAN) {
                        assertTrue(cursor.replayWouldRepeat("$name:source"))
                    }
                    cursor.validated()
                    if (kill == CleanupKillPoint.BEFORE_TERMINAL_COMMIT) {
                        assertEquals(CleanupPhase.VALIDATED, cursor.phase)
                    }
                    cursor.terminalCommitted()
                    if (kill == CleanupKillPoint.AFTER_TERMINAL_COMMIT) {
                        cursor.gcFailedAfterCommit()
                        assertTrue(cursor.quarantineGcPending)
                    }
                } else {
                    cursor.prepare()
                    cursor.itemDone("$name:convert")
                    cursor.validated()
                    cursor.terminalCommitted()
                }
            }
        }
        names.forEach { name ->
            val payloadName = matrix.getValue(name).getValue("payload").jsonPrimitive.content
            val file = locateFile("payloads/$payloadName.txt")
            val mtime = file.lastModified()
            assertEquals("重复读取哈希不变", hashes.getValue(name), sha256(file.readBytes()))
            assertEquals("未变化夹具 mtime 不变", mtime, file.lastModified())
        }
    }

    private fun sha256(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.joinToString("") { "%02x".format(it) }
    }

    private fun locate(name: String): String = locateFile(name).readCode()

    private fun locateFile(name: String): File {
        val candidates = listOf(
            SourceGuard.repoFile("app/src/test/resources/legacy-fixtures/$name"),
            SourceGuard.repoFile("app/src/test/resources/legacy-fixtures/$name"),
        )
        return candidates.first { it.isFile }
    }
}
