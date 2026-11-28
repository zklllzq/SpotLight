package com.xmankevin.lightspot.data.prefs

import com.xmankevin.lightspot.data.json.LightSpotJsonEngine
import com.xmankevin.lightspot.data.json.stream.JsonStreamWriteEngine
import kotlinx.serialization.json.jsonObject
import java.io.File
import java.io.StringWriter
import java.nio.file.Files
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ConfigImportStreamStagingTest {

    @Test
    fun stageAndRead_roundTrip() {
        val dir = Files.createTempDirectory("config_import_staging").toFile()
        try {
            stageConfigImportBase64(dir, "key/with/special", "aW1nYmFzZTY0")
            assertEquals("aW1nYmFzZTY0", readStagedConfigImportBase64(dir, "key/with/special"))
            assertNull(readStagedConfigImportBase64(dir, "missing"))
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun decodeStagedBase64ToFile_writesBinary() {
        val dir = Files.createTempDirectory("config_import_staging").toFile()
        val out = File(dir, "out.bin")
        try {
            stageConfigImportBase64(dir, "podcast-1", "dGVzdA==")
            val ok = decodeStagedConfigImportBase64ToFile(dir, "podcast-1", out)
            assertTrue(ok)
            assertEquals("test", out.readBytes().decodeToString())
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun streamJsonQuotedBase64_matchesWholeFileEncoding() {
        val data = ByteArray(10_001) { (it % 251).toByte() }
        val temp = Files.createTempFile("export_bin", ".bin").toFile()
        val sw = StringWriter()
        try {
            temp.writeBytes(data)
            streamJsonQuotedBase64FromBinaryStream(sw, temp.inputStream())
            val quoted = sw.toString()
            assertTrue(quoted.startsWith("\"") && quoted.endsWith("\""))
            val b64 = quoted.substring(1, quoted.length - 1)
            val decoded = java.util.Base64.getDecoder().decode(b64)
            assertArrayEquals(data, decoded)
        } finally {
            temp.delete()
        }
    }

    @Test
    fun stageExportImage_roundTrip_matchesBinary() {
        val dir = Files.createTempDirectory("export_staging").toFile()
        val binary = Files.createTempFile("export_bin", ".dat").toFile()
        try {
            val data = "fake-image-payload".toByteArray()
            binary.writeBytes(data)
            val url = "https://example.com/cover.jpg"
            stageExportImageFromBinaryFile(dir, url, binary)
            val staged = exportStagingCacheFile(dir, url)
            assertTrue(staged != null)
            val sw = StringWriter()
            streamJsonQuotedBase64FromExportStagingFile(sw, staged!!)
            val quoted = sw.toString()
            assertTrue(quoted.startsWith("\"") && quoted.endsWith("\""))
            val decoded = java.util.Base64.getDecoder().decode(quoted.substring(1, quoted.length - 1))
            assertArrayEquals(data, decoded)
        } finally {
            dir.deleteRecursively()
            binary.delete()
        }
    }

    @Test
    fun writeJsonObjectStringValue_emitsValidJsonObject() {
        val temp = Files.createTempFile("export_bin", ".bin").toFile()
        val sw = StringWriter()
        try {
            temp.writeBytes(byteArrayOf(1, 2, 3))
            val jsonWriter = JsonStreamWriteEngine(sw)
            jsonWriter.beginObject()
            jsonWriter.name("https://example.com/a.jpg")
            writeJsonObjectStringValueFromBinaryFile(jsonWriter, sw, temp)
            jsonWriter.endObject()
            jsonWriter.close()
            val parsed = LightSpotJsonEngine.shared.parseToJsonElement(sw.toString()).jsonObject
            assertEquals(1, parsed.size)
            assertTrue("https://example.com/a.jpg" in parsed)
        } finally {
            temp.delete()
        }
    }

    @Test
    fun writeJsonObjectStringValue_allowsMultipleKeysAndEndObject() {
        val temp1 = Files.createTempFile("export_bin1", ".bin").toFile()
        val temp2 = Files.createTempFile("export_bin2", ".bin").toFile()
        val sw = StringWriter()
        try {
            temp1.writeBytes(byteArrayOf(1, 2, 3))
            temp2.writeBytes(byteArrayOf(4, 5))
            val jsonWriter = JsonStreamWriteEngine(sw)
            jsonWriter.beginObject()
            jsonWriter.name("https://example.com/a.jpg")
            writeJsonObjectStringValueFromBinaryFile(jsonWriter, sw, temp1)
            jsonWriter.name("https://example.com/b.jpg")
            writeJsonObjectStringValueFromBinaryFile(jsonWriter, sw, temp2)
            jsonWriter.endObject()
            jsonWriter.close()
            assertTrue(sw.toString().contains("https://example.com/a.jpg"))
            assertTrue(sw.toString().contains("https://example.com/b.jpg"))
        } finally {
            temp1.delete()
            temp2.delete()
        }
    }
}
