package com.xmankevin.lightspot.data.image

import com.xmankevin.lightspot.data.image.FeedCoverImageCacheKeys.forHttpCoverUrl

/**
 * 控制哪些 Coil 磁盘条目可流式拷贝进 Repository。
 * 正文 preview 键（带宽解码）落盘会导致 Cached/全屏读 Repository 发糊，须禁止。
 */
object ImageCachePersistPolicy {

    fun isArticlePreviewDiskCacheKey(diskCacheKey: String): Boolean =
        ArticleImageCacheKeys.isPreviewDiskCacheKey(diskCacheKey)

    fun isFeedCoverDiskCacheKey(diskCacheKey: String, url: String): Boolean =
        diskCacheKey == forHttpCoverUrl(url)

    /** @return true 才允许 [scheduleImageCachePersistFromCoil] 写入 Repository */
    fun shouldPersistCoilDiskToRepository(url: String, diskCacheKey: String): Boolean {
        if (url.isBlank() || diskCacheKey.isBlank()) return false
        if (isArticlePreviewDiskCacheKey(diskCacheKey)) return false
        // 视频封面像素只允许落到 lightspot-video-cover://；禁止用 mp4/http coverUrl 污染 Repository
        if (ArticleVideoCoverCacheKeys.isVideoCoverDiskCacheKey(diskCacheKey)) {
            return ArticleVideoCoverCacheKeys.isRepositoryUrl(url)
        }
        return true
    }

    /**
     * Coil 落库候选键：请求键若是 preview 则跳过，仍尝试 full 与原始 URL。
     * preview 解码结果禁止写入 Repository；full/URL 才是原字节。
     */
    fun coilDiskPersistKeyCandidates(url: String, requestedDiskCacheKey: String): List<String> {
        if (url.isBlank()) return emptyList()
        val keys = LinkedHashSet<String>()
        fun addIfPersistable(key: String) {
            if (shouldPersistCoilDiskToRepository(url, key)) keys.add(key)
        }
        addIfPersistable(requestedDiskCacheKey)
        addIfPersistable(ArticleImageCacheKeys.full(url))
        addIfPersistable(FeedCoverImageCacheKeys.forHttpCoverUrl(url))
        addIfPersistable(url)
        return keys.toList()
    }

    /**
     * 正文栏宽展示 **禁止** 解析 Repository data URI。
     * Main 行为：Coil 走 http URL + preview/full 磁盘键。
     * 分支曾对 http 全开 → 每图把数 MB Base64 塞进 Compose/Coil → young GC 数百 MB、滑动卡死。
     * 实况/HDR 原件请走 [LivePhotoOriginalBytes] / Coil full 磁盘，禁止展示路径吃 Repository。
     */
    fun shouldResolveRepositoryForArticlePreviewDisplay(url: String): Boolean = false

    /** 资讯列表封面可解析 Repository 原字节（离线封面）；与正文展示门控分离。 */
    fun shouldResolveRepositoryForFeedCoverDisplay(url: String): Boolean =
        shouldResolveRepositoryForHttpImageDisplay(url)

    /**
     * Repository 已命中或已灌入 Coil disk 时，Feed 封面请求必须禁网（mem-005/006）。
     * 仍走 http URL + 共用 diskCacheKey，禁止 data URI 进 Compose。
     * v14810 QA 修正：仓库检查进行中（pending）也禁网——Coil 盘/内存命中照常显示，
     * 检查完成且未命中后由调用方重组放行网络；onError 在 pending 期不得标失败。
     */
    fun shouldDisableNetworkForFeedCoverDisplay(
        repositoryCached: Boolean,
        coilWarmedFromRepository: Boolean,
        repositoryCheckPending: Boolean = false,
    ): Boolean = repositoryCached || coilWarmedFromRepository || repositoryCheckPending

    fun shouldResolveRepositoryForHttpImageDisplay(url: String): Boolean {
        if (url.isBlank()) return false
        return url.startsWith("http://", ignoreCase = true) ||
            url.startsWith("https://", ignoreCase = true)
    }
}
