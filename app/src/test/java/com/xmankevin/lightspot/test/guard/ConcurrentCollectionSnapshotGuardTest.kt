package com.xmankevin.lightspot.test.guard

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Kotlin `toSet()` / `toMap()` / `toList()` 在 size==1 时 `iterator().next()`，
 * 与 ConcurrentHashMap / newKeySet 并发 remove 会 NoSuchElementException，Release 闪退。
 * 快照必须走 [com.xmankevin.lightspot.util.concurrent.ConcurrentSnapshot]。
 */
class ConcurrentCollectionSnapshotGuardTest {

    @Test
    fun newKeySetFields_doNotUseKotlinToSet() {
        val offenders = mutableListOf<String>()
        for (file in SourceGuard.listMainKotlin()) {
            val src = file.readCode()
            if (!src.hasCode("ConcurrentHashMap.newKeySet")) continue
            for (ident in fieldIdentsAssignedTo(src, "ConcurrentHashMap.newKeySet")) {
                for (forbidden in listOf(".toSet(", ".toList(", ".toMutableSet(", ".toMutableList(")) {
                    val needle = "$ident$forbidden"
                    if (src.contains(needle)) {
                        offenders += "${relOf(file)}: $needle"
                    }
                }
            }
        }
        assertTrue(
            "ConcurrentHashMap.newKeySet 快照须走 snapshotConcurrentSet，禁止 Kotlin toSet/toList：$offenders",
            offenders.isEmpty(),
        )
    }

    @Test
    fun concurrentHashMapFields_doNotUseKotlinCopyFastPath() {
        val offenders = mutableListOf<String>()
        for (file in SourceGuard.listMainKotlin()) {
            val src = file.readCode()
            if (!src.hasCode("ConcurrentHashMap<")) continue
            for (ident in fieldIdentsAssignedTo(src, "ConcurrentHashMap<")) {
                if (ident == "newKeySet") continue
                for (forbidden in listOf(
                    ".toMap(",
                    ".keys.toSet(",
                    ".keys.toList(",
                    ".values.toSet(",
                    ".values.toList(",
                )) {
                    val needle = "$ident$forbidden"
                    if (src.contains(needle)) {
                        offenders += "${relOf(file)}: $needle"
                    }
                }
            }
        }
        assertTrue(
            "ConcurrentHashMap 快照须走 snapshotConcurrentMap/Keys/Values，禁止 Kotlin toMap/keys.toSet：$offenders",
            offenders.isEmpty(),
        )
    }

    private fun fieldIdentsAssignedTo(src: String, assignedExpr: String): Set<String> {
        val idents = mutableSetOf<String>()
        var from = 0
        while (true) {
            val at = src.indexOf(assignedExpr, from)
            if (at < 0) break
            val windowStart = (at - 220).coerceAtLeast(0)
            val window = src.substring(windowStart, at)
            val match = FIELD_IDENT.find(window)
            val ident = match?.groupValues?.get(1)
            if (!ident.isNullOrBlank()) idents += ident
            from = at + assignedExpr.length
        }
        return idents
    }

    private fun relOf(file: File): String =
        file.relativeTo(SourceGuard.mainJavaRoot()).path.replace('\\', '/')

    private companion object {
        val FIELD_IDENT = Regex("""(?:val|var)\s+(\w+)\s*(?::[^=]+)?\s*=\s*(?:java\.util\.concurrent\.)?\s*$""")
    }
}
