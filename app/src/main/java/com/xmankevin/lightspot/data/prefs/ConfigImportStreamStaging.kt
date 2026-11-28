package com.xmankevin.lightspot.data.prefs

import android.content.Context
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.io.InputStreamReader
import java.security.MessageDigest
import java.util.Base64
import kotlin.text.Charsets.UTF_8

internal const val CONFIG_IMPORT_STAGING_ROOT = "config_import_staging"
internal const val CONFIG_IMPORT_PODCAST_AUDIO_STAGING = "podcast_audio_b64"
internal const val CONFIG_IMPORT_SVG_SIDECAR_STAGING = "svg_sidecar"
internal const val CONFIG_IMPORT_VIDEO_COVER_IMAGE_STAGING = "video_cover_image"

internal fun configImportStagingDir(context: Context, subdir: String): File =
    File(context.cacheDir, "$CONFIG_IMPORT_STAGING_ROOT/$subdir")

internal fun configImportStagingFile(stagingDir: File, key: String): File =
    File(stagingDir, stagingKeyHash(key))

internal fun stageConfigImportBase64(stagingDir: File, key: String, base64: String) {
    stagingDir.mkdirs()
    configImportStagingFile(stagingDir, key).writeText("$key\n$base64")
}

internal fun readStagedConfigImportBase64(stagingDir: File, key: String): String? {
    val file = configImportStagingFile(stagingDir, key)
    if (!file.exists()) return null
    return readStagedConfigImportBase64File(file)
}

/** 从暂存文件流式 Base64 解码写入目标文件（跳过首行 key），避免整段 byte[] 进堆。 */
internal fun decodeStagedConfigImportBase64ToFile(stagingDir: File, key: String, targetFile: File): Boolean {
    val staged = configImportStagingFile(stagingDir, key)
    if (!staged.isFile) return false
    return decodeConfigImportStagedBase64FileToFile(staged, targetFile)
}

internal fun decodeConfigImportStagedBase64FileToFile(stagedFile: File, targetFile: File): Boolean {
    return runCatching {
        stagedFile.inputStream().use { input ->
            skipStagedKeyLine(input)
            targetFile.parentFile?.mkdirs()
            Base64.getDecoder().wrap(input).use { decodedIn ->
                FileOutputStream(targetFile).use { out ->
                    val buf = ByteArray(8192)
                    var n = decodedIn.read(buf)
                    while (n > 0) {
                        out.write(buf, 0, n)
                        n = decodedIn.read(buf)
                    }
                }
            }
        }
        targetFile.length() > 0L
    }.getOrDefault(false)
}

/** 流式解码暂存 Base64 为 UTF-8 文本（SVG sidecar 等），避免先读整段 Base64 字符串。 */
internal fun readStagedConfigImportBase64AsUtf8(stagedFile: File): String? {
    if (!stagedFile.isFile) return null
    return runCatching {
        stagedFile.inputStream().use { input ->
            skipStagedKeyLine(input)
            Base64.getDecoder().wrap(input).use { decodedIn ->
                InputStreamReader(decodedIn, UTF_8).use { reader -> reader.readText() }
            }
        }
    }.getOrNull()?.takeIf { it.isNotEmpty() }
}

internal suspend fun forEachStagedConfigImportBase64(
    stagingDir: File,
    allowedKeys: Set<String>?,
    onEntry: suspend (key: String, base64: String) -> Unit,
) {
    if (!stagingDir.isDirectory) return
    for (file in stagingDir.listFiles().orEmpty()) {
        if (!file.isFile) continue
        file.bufferedReader().use { reader ->
            val key = reader.readLine() ?: return@use
            if (allowedKeys != null && key !in allowedKeys) return@use
            val b64 = reader.readText()
            if (b64.isNotEmpty()) onEntry(key, b64)
        }
    }
}

internal suspend fun forEachStagedConfigImportUtf8File(
    stagingDir: File,
    allowedKeys: Set<String>?,
    onEntry: suspend (key: String, markup: String) -> Unit,
) {
    if (!stagingDir.isDirectory) return
    for (file in stagingDir.listFiles().orEmpty()) {
        if (!file.isFile) continue
        val keyLine = file.bufferedReader().use { it.readLine() } ?: continue
        if (allowedKeys != null && keyLine !in allowedKeys) continue
        val markup = readStagedConfigImportBase64AsUtf8(file) ?: continue
        onEntry(keyLine, markup)
    }
}

internal fun deleteConfigImportStaging(context: Context) {
    File(context.cacheDir, CONFIG_IMPORT_STAGING_ROOT).deleteRecursively()
}

private fun readStagedConfigImportBase64File(file: File): String? {
    return file.bufferedReader().use { reader ->
        reader.readLine()
        reader.readText().takeIf { it.isNotEmpty() }
    }
}

private fun skipStagedKeyLine(input: InputStream) {
    var b = input.read()
    while (b != -1 && b != '\n'.code) {
        b = input.read()
    }
}

private fun stagingKeyHash(key: String): String {
    val digest = MessageDigest.getInstance("SHA-256")
    return digest.digest(key.toByteArray()).joinToString("") { "%02x".format(it) }
}
