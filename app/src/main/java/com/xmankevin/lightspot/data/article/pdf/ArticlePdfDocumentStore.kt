package com.xmankevin.lightspot.data.article.pdf

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import android.os.SystemClock
import android.util.Log
import androidx.core.content.FileProvider
import androidx.pdf.ExperimentalPdfApi
import androidx.pdf.PdfDocument
import androidx.pdf.SandboxedPdfLoader
import com.xmankevin.lightspot.data.article.ARTICLE_BROWSER_USER_AGENT
import com.xmankevin.lightspot.data.article.withDefaultWebHeaders
import com.xmankevin.lightspot.data.article.withWafTokenCookie
import com.xmankevin.lightspot.util.coroutines.runCatchingCancellable
import com.xmankevin.lightspot.util.hash.sha256Hex
import com.xmankevin.lightspot.util.network.UrlOriginUtil
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * 将文章 PDF 下载到应用私有目录 `files/article_pdf`（与其它资讯数据一样不被系统回收，由清理流程按收藏与资讯列表管理），
 * 经 FileProvider 交给 [androidx.pdf.SandboxedPdfLoader]。
 * 不经浏览器通道，避免 tip「渲染原网页」后秒失败。文件头不是 `%PDF` 的响应（登录页、错误页）不落盘。
 */
object ArticlePdfDocumentStore {
    /** 沙箱连接成功后还要等待首屏，沿用打开文档的超时预算。 */
    internal const val FirstContentTimeoutMs = OPEN_TIMEOUT_MS
    private const val TAG = "ArticleContentEngine"
    private const val DIR = "article_pdf"
    private val PDF_MAGIC = "%PDF".toByteArray(Charsets.US_ASCII)
    private val downloads = Array(16) { Mutex() }

    private val client by lazy {
        OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .addInterceptor { chain ->
                chain.proceed(withWafTokenCookie(withDefaultWebHeaders(chain.request())))
            }
            .build()
    }

    suspend fun ensureContentUri(
        context: Context,
        articleUrl: String,
        ioDispatcher: CoroutineDispatcher,
        onCacheChecked: ((Boolean) -> Unit)? = null,
    ): Uri? = withContext(ioDispatcher) { ensureLocalUri(context, articleUrl, onCacheChecked) }

    /** 读者和收藏任务可同时请求同一份文件，下载与发布只进行一次。调用者在 IO 上。 */
    internal suspend fun ensureLocalUri(
        context: Context,
        articleUrl: String,
        onCacheChecked: ((Boolean) -> Unit)? = null,
    ): Uri? {
        // 已发布的原件直接用，不排在同一分段锁里别的链接的下载后面。
        runCatchingCancellable {
            val file = cachePath(context, articleUrl)
            if (hasPdfMagic(file)) uriFor(context, file) else null
        }.getOrNull()?.let { uri ->
            onCacheChecked?.invoke(true)
            return uri
        }
        return downloads[articleUrl.hashCode() and downloads.lastIndex].withLock {
            runCatchingCancellable {
                val file = fileFor(context, articleUrl)
                // 等锁期间收藏任务可能已下载完，或系统已回收文件。以实际下载前的检查为准。
                val cached = hasPdfMagic(file)
                onCacheChecked?.invoke(cached)
                if (!cached) downloadTo(file, articleUrl)
                uriFor(context, file)
            }.onFailure { e ->
                Log.w(TAG, "pdf ensureContentUri failed url=$articleUrl: ${e.message}")
            }.getOrNull()
        }
    }

    /** 开篇只查已发布的原件，不建目录、不等下载锁，也不按 URL 后缀推断。 */
    suspend fun isCached(context: Context, articleUrl: String, ioDispatcher: CoroutineDispatcher): Boolean =
        withContext(ioDispatcher) {
            runCatchingCancellable { hasPdfMagic(cachePath(context, articleUrl)) }
                .onFailure { Log.w(TAG, "pdf cache probe failed: ${it.message}") }
                .getOrDefault(false)
        }

    internal fun uriFor(context: Context, file: File): Uri =
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)

    private fun dir(context: Context): File = File(context.filesDir, DIR)

    private fun cachePath(context: Context, articleUrl: String): File =
        File(dir(context), "${sha16(articleUrl)}.pdf")

    internal fun fileFor(context: Context, articleUrl: String): File =
        cachePath(context, articleUrl).also { it.parentFile?.mkdirs() }

    /** 译本与页索引以原件的链接哈希开头，按链接清理时能连同原件一起找到。 */
    internal fun editionFile(original: File, id: String): File =
        File(original.parentFile, "${original.nameWithoutExtension}.$id$PDF_EDITION_SUFFIX")

    /** 删除这些链接的原件、译本、页索引与未完成的下载。只在 IO 调用。 */
    fun deleteForLinks(context: Context, links: Collection<String>): Int {
        if (links.isEmpty()) return 0
        val stems = links.mapTo(HashSet()) { sha16(it) }
        return deleteWhere(context) { it.stem() in stems }
    }

    /**
     * 译本与页索引成对替换、删除都持这把锁，清理不会落在「索引已写、译本未改名」之间。
     * 只包同步文件操作，锁内不得挂起。
     */
    internal val editionFiles = Any()

    /**
     * 清理译文缓存：删全部译本与页索引，保留原件。正在排版的临时文件归发布任务所有，
     * 由它发布或删除；崩溃残留由 [pruneUnreferenced] 超龄清扫。只在 IO 调用。
     */
    fun deleteAllEditions(context: Context): Int =
        deleteWhere(context) { PDF_EDITION_SUFFIX in it.name }

    /** 手动清理资讯缓存：原件与译本一并删除。只在 IO 调用。 */
    fun deleteAll(context: Context): Int = deleteWhere(context) { true }

    /**
     * 后台清扫：不在 [keepLinks]（收藏、资讯列表、稍后读）里、且早于 [cutoffMs] 的文件删除。
     * 刚下载的文件可能来自搜索等不在列表里的入口，按修改时间留到超龄再删。只在 IO 调用。
     */
    fun pruneUnreferenced(context: Context, keepLinks: Collection<String>, cutoffMs: Long): Int {
        val keep = keepLinks.mapTo(HashSet()) { sha16(it) }
        return deleteWhere(context) { it.stem() !in keep && it.lastModified() < cutoffMs }
    }

    /**
     * 旧版放在系统缓存目录的原件搬进应用私有目录；已存在的同名文件不覆盖。旧译本的文件名不带链接哈希，
     * 新版按新名字找不到它们，搬过去只会成为孤儿，随旧目录一起删除，需要时重新翻译。返回搬入个数。只在 IO 调用。
     */
    fun moveLegacyCache(context: Context): Int {
        val legacy = File(context.cacheDir, DIR)
        val files = legacy.listFiles() ?: return 0
        val target = dir(context).also { it.mkdirs() }
        var moved = 0
        for (file in files) {
            if (!file.isFile || !LEGACY_ORIGINAL.matches(file.name)) continue
            val dest = File(target, file.name)
            if (!dest.exists() && file.renameTo(dest)) moved++
        }
        legacy.deleteRecursively()
        Log.i(TAG, "pdf legacy cache moved=$moved of ${files.size}")
        return moved
    }

    internal fun hasLegacyCache(context: Context): Boolean =
        File(context.cacheDir, DIR).listFiles()?.isNotEmpty() == true

    private fun deleteWhere(context: Context, match: (File) -> Boolean): Int {
        var deleted = 0
        synchronized(editionFiles) {
            dir(context).listFiles()?.forEach { file ->
                if (file.isFile && match(file) && file.delete()) deleted++
            }
        }
        if (deleted > 0) Log.i(TAG, "pdf files deleted=$deleted")
        return deleted
    }

    private fun File.stem(): String = name.substringBefore('.')

    /**
     * 经沙箱服务打开已缓存的 PDF。库内绑定服务后无超时地等连接，这里限时并把开始、成功、失败、取消与
     * 久等未返回都写进会话日志；超时按打开失败交给文章页的失败提示。
     */
    @OptIn(ExperimentalPdfApi::class)
    suspend fun openDocument(context: Context, uri: Uri): PdfDocument? = coroutineScope {
        val startMs = SystemClock.elapsedRealtime()
        val serviceDeclared = runCatching {
            context.packageManager.getServiceInfo(ComponentName(context, PDF_SERVICE_CLASS), 0)
        }.isSuccess
        Log.i(TAG, "pdf open start serviceDeclared=$serviceDeclared uri=$uri")
        val slowLog = launch {
            delay(OPEN_SLOW_LOG_MS)
            Log.w(TAG, "pdf open still waiting ms=$OPEN_SLOW_LOG_MS uri=$uri")
        }
        try {
            runCatchingCancellable {
                withTimeoutOrNull(OPEN_TIMEOUT_MS) { SandboxedPdfLoader(context).openDocument(uri) }
                    ?: error("sandbox service not connected within ${OPEN_TIMEOUT_MS}ms")
            }
                .onSuccess {
                    Log.i(TAG, "pdf open ok pages=${it.pageCount} ms=${SystemClock.elapsedRealtime() - startMs}")
                }
                .onFailure { e ->
                    Log.w(TAG, "pdf open failed ms=${SystemClock.elapsedRealtime() - startMs}: $e")
                }
                .getOrNull()
        } catch (e: CancellationException) {
            Log.i(TAG, "pdf open cancelled ms=${SystemClock.elapsedRealtime() - startMs}")
            throw e
        } finally {
            slowLog.cancel()
        }
    }

    fun logFirstContentDrawn(uri: Uri) {
        Log.i(TAG, "pdf first content drawn uri=$uri")
    }

    private fun downloadTo(target: File, articleUrl: String) {
        val downloadUrl = articleFileDownloadUrl(articleUrl)
        val origin = UrlOriginUtil.urlOrigin(downloadUrl)
        val request = Request.Builder().url(downloadUrl).apply {
            header("Accept", "application/pdf,*/*")
            if (origin != null) {
                addHeader("Referer", origin)
                header("User-Agent", ARTICLE_BROWSER_USER_AGENT)
            }
        }.build()
        val tmp = File(target.parentFile, "${target.name}.tmp.${System.nanoTime()}")
        try {
            client.newCall(request).execute().use { response ->
                check(response.isSuccessful) { "http ${response.code}" }
                response.body.byteStream().use { input ->
                    tmp.outputStream().use { output -> input.copyTo(output) }
                }
            }
            check(hasPdfMagic(tmp)) { "not a pdf bytes=${tmp.length()}" }
            check(tmp.renameTo(target)) { "rename failed" }
            Log.i(TAG, "pdf downloaded bytes=${target.length()} url=$downloadUrl")
        } finally {
            tmp.delete()
        }
    }

    internal fun hasPdfMagic(file: File): Boolean {
        if (!file.isFile || file.length() < PDF_MAGIC.size) return false
        val head = ByteArray(PDF_MAGIC.size)
        val read = file.inputStream().use { it.read(head) }
        return read == PDF_MAGIC.size && head.contentEquals(PDF_MAGIC)
    }

    private fun sha16(s: String): String = sha256Hex(s).take(16)
}

internal const val PDF_EDITION_SUFFIX = ".translated.pdf"
private val LEGACY_ORIGINAL = Regex("""[0-9a-f]{16}\.pdf""")
internal const val PDF_EDITION_TMP_PREFIX = "translation-"
private const val PDF_SERVICE_CLASS = "androidx.pdf.service.PdfDocumentServiceImpl"
private const val OPEN_SLOW_LOG_MS = 10_000L
private const val OPEN_TIMEOUT_MS = 30_000L

private val GITHUB_BLOB = Regex("""^(https?://github\.com/[^/]+/[^/]+)/blob/(.+)$""", RegexOption.IGNORE_CASE)
private val GITLAB_BLOB = Regex("""^(https?://[^/]*gitlab[^/]*/.+?)/-/blob/(.+)$""", RegexOption.IGNORE_CASE)

/** 代码托管站的文件预览页是网页，原始文件在 raw 路径下；其它链接原样返回。 */
internal fun articleFileDownloadUrl(articleUrl: String): String {
    GITHUB_BLOB.matchEntire(articleUrl)?.let { return "${it.groupValues[1]}/raw/${it.groupValues[2]}" }
    GITLAB_BLOB.matchEntire(articleUrl)?.let { return "${it.groupValues[1]}/-/raw/${it.groupValues[2]}" }
    return articleUrl
}
