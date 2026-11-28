package com.xmankevin.lightspot.data.prefs

import android.util.Log
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.io.Reader
import java.io.Writer
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import com.xmankevin.lightspot.data.json.stream.JsonStreamWriteEngine
import com.xmankevin.lightspot.data.json.stream.encode
import okhttp3.OkHttpClient
import okhttp3.Request

/** 与 [ImageCacheDataStore] 一致的 URL → 文件名（SHA-256 hex）。 */
internal fun imageUrlCacheFileKey(url: String): String {
    val digest = MessageDigest.getInstance("SHA-256")
    return digest.digest(url.toByteArray(StandardCharsets.UTF_8)).joinToString("") { "%02x".format(it) }
}

/**
 * 导出暂存：将二进制图片流式 Base64 写入 `stagingDir/{hash}`（首行 URL，后续 Base64），
 * 格式与 [ImageCacheDataStore] 单条文件一致，便于流式读出。
 */
internal fun stageExportImageFromBinaryFile(stagingDir: File, url: String, binaryFile: File) {
    if (!stagingDir.exists()) stagingDir.mkdirs()
    val outFile = File(stagingDir, imageUrlCacheFileKey(url))
    outFile.bufferedWriter().use { fileWriter ->
        fileWriter.write(url)
        fileWriter.newLine()
        java.util.Base64.getEncoder().wrap(
            object : OutputStream() {
                override fun write(b: Int) = fileWriter.write(b)
                override fun write(b: ByteArray, off: Int, len: Int) {
                    if (len > 0) {
                        fileWriter.write(String(b, off, len, StandardCharsets.US_ASCII))
                    }
                }
            },
        ).use { encodedOut ->
            binaryFile.inputStream().use { input ->
                input.copyTo(encodedOut, bufferSize = 8192)
            }
        }
    }
}

internal fun exportStagingCacheFile(stagingDir: File, url: String): File? {
    val file = File(stagingDir, imageUrlCacheFileKey(url))
    return file.takeIf { it.isFile && it.length() > 0 }
}

internal fun streamJsonQuotedBase64FromExportStagingFile(writer: Writer, cacheFile: File) {
    cacheFile.bufferedReader().use { reader ->
        reader.readLine()
        streamJsonQuotedBase64FromReader(writer, reader)
    }
}


/** Base64 编码器输出为 ASCII，桥接到 [Writer]（固定小缓冲区，大图也不占堆）。 */
private class AsciiBase64EncoderOutputStream(private val writer: Writer) : OutputStream() {
    override fun write(b: Int) {
        writer.write(b)
    }

    override fun write(b: ByteArray, off: Int, len: Int) {
        if (len <= 0) return
        writer.write(String(b, off, len, StandardCharsets.US_ASCII))
    }
}

private fun Writer.asBase64EncoderOutputStream(): OutputStream = AsciiBase64EncoderOutputStream(this)

/**
 * 将二进制流经标准 Base64 编码后写入 JSON 字符串值（含首尾引号）。
 * 使用 [java.util.Base64.Encoder.wrap]，保证跨 chunk 填充正确，避免分块 encodeToString 拼接错误。
 */
internal fun streamJsonQuotedBase64FromBinaryStream(writer: Writer, input: InputStream) {
    writer.append('"')
    java.util.Base64.getEncoder().wrap(writer.asBase64EncoderOutputStream()).use { encodedOut ->
        input.copyTo(encodedOut)
    }
    writer.append('"')
}

internal fun streamJsonQuotedBase64FromBinaryFile(writer: Writer, file: File) {
    file.inputStream().use { input ->
        streamJsonQuotedBase64FromBinaryStream(writer, input)
    }
}

/** 将已是 Base64 文本流式写入 JSON 字符串（含首尾引号）。 */
internal fun streamJsonQuotedBase64FromReader(writer: Writer, reader: Reader) {
    writer.append('"')
    val buf = CharArray(8192)
    var n = reader.read(buf)
    while (n != -1) {
        writer.write(buf, 0, n)
        n = reader.read(buf)
    }
    writer.append('"')
}

/**
 * 在 [JsonStreamWriteEngine.name] 之后流式写出 JSON 字符串值：先 [jsonValue] 落盘键名（`"key":`），
 * 再向底层 [Writer] 写入带引号的 Base64 正文。
 */
internal fun writeJsonObjectStringValueFromBinaryFile(
    jsonWriter: JsonStreamWriteEngine,
    writer: Writer,
    file: File,
) {
    jsonWriter.jsonValue("")
    streamJsonQuotedBase64FromBinaryFile(writer, file)
}

internal fun writeJsonObjectStringValueFromExportStagingFile(
    jsonWriter: JsonStreamWriteEngine,
    writer: Writer,
    cacheFile: File,
) {
    jsonWriter.jsonValue("")
    streamJsonQuotedBase64FromExportStagingFile(writer, cacheFile)
}

/**
 * HTTP 响应体 → Base64 → JSON 字符串，全程流式，无单图大小上限。
 * 内存占用仅网络/编码缓冲区，适合大图导出。
 */
internal fun streamJsonQuotedBase64FromHttpDownload(
    writer: Writer,
    httpClient: OkHttpClient,
    url: String,
    referer: String? = null,
): Boolean {
    if (!url.startsWith("http", ignoreCase = true)) return false
    return try {
        val builder = Request.Builder().url(url)
        referer?.takeIf { it.isNotBlank() }?.let { builder.header("Referer", it) }
        httpClient.newCall(builder.build()).execute().use { response ->
            if (!response.isSuccessful) return false
            val body = response.body
            body.byteStream().use { input ->
                streamJsonQuotedBase64FromBinaryStream(writer, input)
            }
            true
        }
    } catch (e: Exception) {
        Log.w(TAG_EXPORT, "export download fail url=${url.take(96)} ${e.message}")
        false
    }
}

/**
 * 流式下载到临时文件（供并发下载后串行写入 JSON，或落盘缓存）。
 * 不设单图大小上限；大图靠流式 IO 而非跳过。
 */
internal fun downloadUrlToTempFile(
    httpClient: OkHttpClient,
    url: String,
    referer: String? = null,
): File? {
    if (!url.startsWith("http", ignoreCase = true)) return null
    val temp = File.createTempFile("lightspot_export_img_", ".bin")
    return try {
        val builder = Request.Builder().url(url)
        referer?.takeIf { it.isNotBlank() }?.let { builder.header("Referer", it) }
        httpClient.newCall(builder.build()).execute().use { response ->
            if (!response.isSuccessful) {
                temp.delete()
                return null
            }
            val body = response.body
            body.byteStream().use { input ->
                temp.outputStream().use { out ->
                    input.copyTo(out, bufferSize = 8192)
                }
            }
            if (temp.length() <= 0L) {
                temp.delete()
                null
            } else {
                temp
            }
        }
    } catch (e: Exception) {
        temp.delete()
        Log.w(TAG_EXPORT, "export download fail url=${url.take(96)} ${e.message}")
        null
    }
}
