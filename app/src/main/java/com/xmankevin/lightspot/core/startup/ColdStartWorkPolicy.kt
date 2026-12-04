package com.xmankevin.lightspot.core.startup

/**
 * 冷启动「何时跑」：纯策略，零 IO。
 *
 * 本文件的 Splash 指启动遮罩：系统启动层（透明图标）只盖到品牌启动页（ColdStartBrandSplash）首次组合，
 * 之后由品牌启动页盖到首页首帧。
 * 首页树必须在 Splash 底下完成首帧布局（顶栏高度、摘要/列表默认位置），
 * 禁止先放行 Splash 再挂空壳/整树，否则用户会看到内容先画在错误 y 再下移。
 * prune（整表重写）与预向量化开工仍须让开首帧。
 */
object ColdStartWorkPolicy {

    /** 首页就绪路径禁止 prune：会整表 saveItems，挡工厂 peek / 首帧。 */
    fun shouldPruneFeedCacheOnHomeReadyPath(): Boolean = false

    /**
     * Application.init 里 [PreVecScheduler.startMainLoop] 不得在 StartupGate 前
     * 同步 [ensureRunning]；须等 Activity 已 resumed（发生在 markReady 之后）。
     */
    fun shouldEnsurePreVecRunningBeforeStartupReady(): Boolean = false

    /**
     * 首页树首帧路径禁止再走一遍整表 JSON（[loadFullFeedAfterHomeFirstFrame]）。
     * Splash 只读完整日期序的 24 条前缀 + sidecar；整表仍在首帧之后。
     * 首帧后同一条 IO：先清过期，再同步写 24 前缀；禁止另起 prune 与 persist 并行。
     */
    fun shouldLoadFullFeedCacheBeforeHomeFirstFrame(): Boolean = false

    /**
     * 首页树必须等 Feed peek **以及** 分流快照（含异常组）和已读签名齐再挂。
     * Splash 覆盖空等待帧，用户看不到空 Box。禁止把未热的 inbox 当空列表先上屏再闪入异常组。
     * 无资讯缓存时没有可就位的组，空 peek 一旦就绪就必须进树，禁止再等 inbox / 整表 JSON。
     * 列表筛选不得作为本闸：筛选预载叠进首屏 peek 的并行 IO，墙钟取 max，禁止再挡 Splash。
     */
    fun shouldAttachHomeTree(
        surfaceIsHome: Boolean,
        feedPeekReady: Boolean,
        inboxPeekReady: Boolean,
        signaturesPeekReady: Boolean,
        inboxLayoutInFeedPeek: Boolean = false,
        feedEmpty: Boolean = false,
    ): Boolean {
        if (!surfaceIsHome || !feedPeekReady) return false
        if (feedEmpty) return true
        return inboxLayoutInFeedPeek || (inboxPeekReady && signaturesPeekReady)
    }

    /** 磁盘没有资讯前缀时仍须发布空 peek，否则 Splash 永远不放行。 */
    fun shouldPublishEmptyFirstScreenWhenCacheMissing(): Boolean = true

    /**
     * 完整 sidecar 已在时不得省略未分类。
     * 仅当「算组用的资讯本身仍是 24 条预览」才省略 leftover。
     */
    fun shouldOmitUncategorizedLeftoverOnColdStartPeek(
        withinStableWindow: Boolean,
        uiItemCount: Int = Int.MAX_VALUE,
        completeItemCount: Int = Int.MAX_VALUE,
    ): Boolean = withinStableWindow &&
        uiItemCount in 1..firstScreenPeekItemLimit() &&
        completeItemCount in 1..firstScreenPeekItemLimit()

    /**
     * 组序何时可以整表重排：新资讯、新分流、合并/忽略、关注、个人配置导入。
     * 更换分组不走整表重排：只把排序键变了的组插回 sortNamedTopicHeaps 的位置。
     * 列表模式切换只换普通/AI 列表，不重排组序，也不把已关注组抬到时间档最前。
     * 来源/日期/状态筛选只改当前屏幕，不改组序，也不写进冷启动快照。
     * 冷启动 24→整表、静默窗结束、上滑，都不是重排理由。禁止底下补组冒充正确排序。
     * 冻结的是组 ID 顺序，不是组内资讯；组内成员与异常证据必须完整当前集。
     */
    fun shouldReorderHomeHeaps(explicitEvent: Boolean): Boolean = explicitEvent

    /**
     * 冷启动恢复：按已持久化的完整组序组装。禁止用首屏 24 条再 sortNamedTopicHeaps。
     */
    fun shouldPreservePersistedHeapRecordOrder(explicitReorderEvent: Boolean): Boolean =
        !explicitReorderEvent

    /**
     * 超过这个组数才当成快照串了资讯条。
     * 113 组是已保存的分流结果，不能再按 80 丢掉，否则冷启动组列表是空的，要等切换/筛选才出现。
     */
    fun maxPersistedInboxHeapRecords(): Int = 240

    fun shouldTrustPersistedHeapRecords(count: Int): Boolean =
        count in 1..maxPersistedInboxHeapRecords()

    /**
     * 预热签名里的条数已经大于屏幕上的条数时，24 条日期前缀还不是整表。
     * 签名仍是 "0" 时禁止抢跑磁盘整表，避免把已坐好的首屏换成另一份缓存。
     */
    fun feedUiCoversWarmedCache(uiCount: Int, warmedSignature: String): Boolean {
        if (uiCount <= 0) return false
        val completeCount = fullItemCountFromSignature(warmedSignature)
        if (completeCount > uiCount) return false
        return true
    }

    /**
     * 首屏 AI 组必须钉上每组全部成员和异常组全部证据。
     * 钉进 inbox 快照 sidecar，禁止替换日期前缀 `feed.items`。
     */
    fun shouldPinCompleteInboxHeapMembersOnFirstScreen(): Boolean = true

    /** 资讯列表仍是日期分组；分流组成员不得顶替 feed.items。 */
    fun shouldKeepDatePeekItemsSeparateFromHeapPayload(): Boolean = true

    /**
     * 快照组序仅当仍是同一次分流时才能沿用。
     * 增量/全量分流后 key 或组 ID 变了，必须用 DataStore 最新组重坐，禁止冷启动回刷新前。
     * [ignoreHeapIds] 用于忽略「未分类」：sidecar 有 leftover、DataStore 没有时仍沿用已坐好的命名组序。
     */
    fun shouldKeepSnapshotSeatedHeapOrder(): Boolean = true

    fun shouldReuseSnapshotSeatedHeapRecords(
        snapshotTriageKey: String?,
        storeTriageKey: String?,
        snapshotHeapIds: List<String>,
        storeHeapIds: List<String>,
        ignoreHeapIds: Set<String> = emptySet(),
    ): Boolean {
        if (!shouldKeepSnapshotSeatedHeapOrder()) return false
        val snap = snapshotHeapIds.filter { it !in ignoreHeapIds }
        val store = storeHeapIds.filter { it !in ignoreHeapIds }
        if (store.isEmpty()) return snap.isNotEmpty()
        if (snap.isEmpty()) return false
        if (!storeTriageKey.isNullOrEmpty() && snapshotTriageKey != storeTriageKey) return false
        return snap.toSet() == store.toSet()
    }

    /** [FeedCacheWarmupCoordinator.buildSignature] 前缀条数；解析失败当 0。 */
    fun fullItemCountFromSignature(signature: String): Int =
        signature.substringBefore(':').toIntOrNull()?.takeIf { it > 0 } ?: 0

    /**
     * 已发布的首屏 peek（含 24 条日期前缀 + 完整分流 sidecar）一律合法。
     * 禁止用条数对比挡 Splash，也禁止据此再读整表 JSON。
     */
    fun isIncompletePeekFirstScreen(): Boolean = false

    fun isOversizedFirstScreenForPaint(groupedItemCount: Int): Boolean =
        groupedItemCount > firstScreenPeekItemLimit()

    /**
     * 落盘前先按完整资讯坐好日期分组，再切 [firstScreenPeekItemLimit] 条前缀。
     * Splash 只读这份前缀；禁止把整表写进首屏 JSON。
     */
    fun shouldSliceFirstScreenSnapshotToPeekLimit(): Boolean = true

    /**
     * 点已读后这一组必须从已上屏序里拿掉。
     * 普通议题组即使下一帧暂时算不出来也要留着；已读异常组不得被冻回列表。
     */
    fun shouldDropSeatedAnomalyHeap(
        isAnomaly: Boolean,
        presentInNext: Boolean,
        anomalySignature: String?,
        readSignatures: Set<String>,
        ignored: Boolean = false,
    ): Boolean {
        if (presentInNext || !isAnomaly) return false
        if (ignored) return true
        val signature = anomalySignature?.trim().orEmpty()
        return signature.isNotEmpty() && signature in readSignatures
    }

    /**
     * 组序锚点滚动：冷启动恢复的组序不得 animateScrollToItem。
     * 仅筛选/模式/新资讯/分流/搜索导致组序变化时才允许。
     */
    fun shouldAnimateHeapScrollAnchor(
        withinColdStartLock: Boolean,
        previousHeapIds: List<String>,
        nextHeapIds: List<String>,
    ): Boolean {
        if (withinColdStartLock || previousHeapIds.isEmpty()) return false
        if (nextHeapIds.take(previousHeapIds.size) == previousHeapIds) return false
        return true
    }

    /**
     * 首帧跳过 placement 须撑过静默窗 + 一次弹簧 settle，避免完整列表进场 /
     * 补组时对已回收的摘要与 AI 组留下位移。
     */
    fun homeFeedPlacementFreezeMs(remainingStableMs: Long, minAppearSkipMs: Long): Long =
        maxOf(minAppearSkipMs, remainingStableMs + HOME_FEED_PLACEMENT_FREEZE_AFTER_STABLE_MS)

    fun shouldDeferFullFeedFlushWhileScrolling(): Boolean = true

    /**
     * 手指按下、跟手、惯性未停：禁止把 24→整表写进 Compose（任何一次划动都算）。
     * 空闲后必须把完整资讯写进 LazyColumn，由列表虚拟化，禁止分页。
     */
    fun shouldHoldFullFeedUiReplace(pointerOrScrollBusy: Boolean): Boolean =
        shouldDeferFullFeedFlushWhileScrolling() && pointerOrScrollBusy

    /**
     * 磁盘整表灌入 LazyColumn：只让开首帧保护窗和跟手/惯性。
     * 1s 资讯静默窗只挡网络 refresh 整表替换，不挡空闲时把完整资讯写入列表；
     * 否则首次上滑会在松手才灌九百条，掉帧。
     */
    fun shouldDeferDiskFeedHydration(
        uiPerformanceProtected: Boolean,
        pointerOrScrollBusy: Boolean,
    ): Boolean = uiPerformanceProtected || shouldHoldFullFeedUiReplace(pointerOrScrollBusy)

    /**
     * `feed_cache_flow` / refresh 副作用不得旁路 [articleAutoCacheFirstForegroundDelayMs]。
     * 到点后走 RuntimeScheduler.triggerNow（划动忙时再让开）。
     */
    fun shouldAcceptFeedMutationAutoCache(processUptimeMs: Long): Boolean =
        processUptimeMs >= articleAutoCacheFirstForegroundDelayMs()

    /**
     * 冷启动自动刷新：只让开 logo→界面过渡，不挡 Displayed。
     * 3.5s 会让首页先干等再拉网；网络与首帧无争，UI 整表替换仍走静默窗 / hold。
     */
    fun autoRefreshOnLaunchDelayMs(): Long = 400L

    /**
     * Activity resumed 后预向量化 ensureRunning 再等这一段，并须等列表空闲。
     * 与 autoRefresh 错开，避免和首次上滑抢 CPU/GPU。
     */
    fun preVecEnsureRunningAfterActivityResumedDelayMs(): Long = 4_500L

    fun remainingPreVecEnsureDelayMs(processUptimeMs: Long): Long =
        (preVecEnsureRunningAfterActivityResumedDelayMs() - processUptimeMs).coerceAtLeast(0L)

    fun shouldWaitHomeFeedIdleBeforePreVecEnsureRunning(): Boolean = true

    /**
     * AI 速览批量调度（挑待生成、读正文判阈值）让开冷启动前段：它的分配会在首屏刚画完时触发主线程等 GC。
     * 只推迟挑选与起 worker，不丢触发；分流 handoff 同样等到点后再合并。
     */
    fun aiInsightScheduleAfterProcessStartMs(): Long = 2_000L

    fun remainingAiInsightScheduleDelayMs(processUptimeMs: Long): Long =
        (aiInsightScheduleAfterProcessStartMs() - processUptimeMs).coerceAtLeast(0L)

    /**
     * 向量检索索引（主向量 / 不感兴趣）主动整份读入让开冷启动前段与首次上滑；早于预向量化续跑。
     * 期间若有检索，检索自身会先按需读入，结果不受影响。
     */
    fun packedVectorHydrateAfterProcessStartMs(): Long = 3_000L

    fun remainingPackedVectorHydrateDelayMs(processUptimeMs: Long): Long =
        (packedVectorHydrateAfterProcessStartMs() - processUptimeMs).coerceAtLeast(0L)

    /** Feed 卡展示副本孤儿清扫要扫整个目录，与正文预缓存同样让开首屏与首次上滑。 */
    fun displayCopyOrphanSweepAfterProcessStartMs(): Long = articleAutoCacheFirstForegroundDelayMs()

    fun remainingDisplayCopyOrphanSweepDelayMs(processUptimeMs: Long): Long =
        (displayCopyOrphanSweepAfterProcessStartMs() - processUptimeMs).coerceAtLeast(0L)

    /** 首屏 inbox 预载不得在首帧前写快照；persist 由首帧后整表路径唯一负责。 */
    fun shouldPersistFirstScreenSnapshotDuringInboxPreload(): Boolean = false

    /** 正文预缓存：冷启动第一次进前台让开首屏；之后划动忙时同样让开。 */
    fun articleAutoCacheFirstForegroundDelayMs(): Long = 8_000L

    fun shouldDeferArticleAutoCacheWhileListBusy(): Boolean = true

    /**
     * 资讯 TAB 空闲后预挂设置层，把首次切 TAB 的 first_compose 挪出点击当帧。
     * 不得在 Displayed / 首页首帧预挂。禁止 skip-C 预绘（卡高收成 0）。
     * 禁止离屏 rasterize / drawLayer 进首页 Backdrop（会采进首页玻璃，且已证实消不掉切 TAB 开头卡顿）。
     * 延迟须晚于 Displayed，且短于用户首次切 TAB（约 1.5s）。
     * 禁止用本开关预挂播客（[PodcastPlaybackController.connect]）。
     */
    fun shouldIdleKeepAliveSettingsTabLayer(): Boolean = true

    fun idleKeepAliveSettingsTabDeferFrames(): Int = 8

    fun idleKeepAliveSettingsTabDelayMs(): Long = 500L

    private const val HOME_FEED_PLACEMENT_FREEZE_AFTER_STABLE_MS = 400L

    /**
     * 系统启动层只剩透明图标 + 品牌底色，与品牌启动页同色，系统淡出看不出来，由系统在首帧后自行移除。
     * 禁止 [androidx.core.splashscreen.SplashScreen.setOnExitAnimationListener]：移除改由主线程回调驱动，
     * 首页在品牌页底下构建时主线程忙，启动层会多盖一两秒（debug 实测约 1.9 秒）。
     */
    fun shouldSkipSplashExitTransition(): Boolean = false

    /**
     * 无完整快照时从磁盘缓存前缀探测的上限，也用于识别「24 条预览冒充整表」。
     * 禁止把这个数字写成用户可见列表的持久化条数。
     */
    fun firstScreenPeekItemLimit(): Int = 24

    /**
     * Splash 底下先发布首屏日期前缀（完整排序后的前 24 条），再进首页树。
     * 整表 JSON 仍在首帧之后。禁止把整表挡在 Splash 前。
     */
    fun shouldPublishFirstScreenPeekBeforeFullCache(): Boolean = true
}
