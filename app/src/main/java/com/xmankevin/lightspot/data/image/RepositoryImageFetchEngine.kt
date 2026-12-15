package com.xmankevin.lightspot.data.image

import coil3.ImageLoader
import coil3.Uri
import coil3.decode.DataSource
import coil3.decode.ImageSource
import coil3.fetch.FetchResult
import coil3.fetch.Fetcher
import coil3.fetch.SourceFetchResult
import coil3.request.Options
import com.xmankevin.lightspot.util.perf.PerfTrace
import okio.FileSystem
import okio.buffer
import okio.source

/**
 * http(s) 图在 Coil 磁盘未命中、Repository 已落库时，直接流式读 Repository 原字节，不走网络。
 *
 * Coil 磁盘是有上限的 LRU（正文原图单张可达数十 MB，一篇多图文章就能把它挤满），
 * Repository 才是已缓存媒体的真相源；只靠「先灌回 Coil 磁盘再展示」会在灌回后被挤掉，
 * 离线 504、在线静默重下。磁盘命中时让后续网络 fetcher 读盘，本 fetcher 不参与。
 */
class RepositoryImageFetchEngine(
    private val repository: ImageCacheRepository,
    private val url: String,
) : Fetcher {

    override suspend fun fetch(): FetchResult? = PerfTrace.asyncSection("RepositoryImageFetchEngine.fetch") {
        val stream = repository.openDecodedStreamSync(url) ?: return null
        SourceFetchResult(
            source = ImageSource(stream.source().buffer(), FileSystem.SYSTEM),
            mimeType = null,
            dataSource = DataSource.DISK,
        )
    }

    class Factory(
        private val repository: () -> ImageCacheRepository?,
    ) : Fetcher.Factory<Uri> {
        override fun create(data: Uri, options: Options, imageLoader: ImageLoader): Fetcher? {
            val scheme = data.scheme ?: return null
            if (!scheme.equals("http", ignoreCase = true) && !scheme.equals("https", ignoreCase = true)) {
                return null
            }
            if (!options.diskCachePolicy.readEnabled) return null
            val url = data.toString()
            val repo = repository() ?: return null
            if (!repo.existsSync(url)) return null
            val diskKey = options.diskCacheKey ?: url
            imageLoader.diskCache?.openSnapshot(diskKey)?.use { return null }
            return RepositoryImageFetchEngine(repo, url)
        }
    }
}
