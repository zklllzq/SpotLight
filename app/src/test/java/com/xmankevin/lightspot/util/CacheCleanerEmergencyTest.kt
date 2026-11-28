package com.xmankevin.lightspot.util

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

import com.xmankevin.lightspot.util.cleanup.CacheCleaner
class CacheCleanerEmergencyTest {

    @Test
    fun `cleanDirectory deletes old cache files but keeps excluded runtime dirs`() {
        val root = Files.createTempDirectory("lightspot_cache_cleaner_").toFile()
        try {
            val oldRegularFile = File(root, "old.tmp").apply {
                writeText("old")
                setLastModified(System.currentTimeMillis() - 10L * 24 * 60 * 60 * 1000)
            }
            val recentRegularFile = File(root, "recent.tmp").apply {
                writeText("recent")
                setLastModified(System.currentTimeMillis())
            }
            val excludedDir = File(root, "mnn_data").apply { mkdirs() }
            val excludedOldFile = File(excludedDir, "old_mmap.bin").apply {
                writeText("mmap")
                setLastModified(System.currentTimeMillis() - 10L * 24 * 60 * 60 * 1000)
            }

            invokeCleanDirectory(root, System.currentTimeMillis() - 7L * 24 * 60 * 60 * 1000)

            assertFalse(oldRegularFile.exists())
            assertTrue(recentRegularFile.exists())
            assertTrue(excludedOldFile.exists())
        } finally {
            root.deleteRecursively()
        }
    }

    private fun invokeCleanDirectory(dir: File, cutoffMs: Long) {
        val method = CacheCleaner::class.java.getDeclaredMethod("cleanDirectory", File::class.java, Long::class.javaPrimitiveType)
        method.isAccessible = true
        method.invoke(CacheCleaner, dir, cutoffMs)
    }
}
