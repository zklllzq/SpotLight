package com.xmankevin.lightspot.ui.business.feed

import androidx.compose.foundation.Image
import com.xmankevin.lightspot.ui.unified.icon.UnifiedIcon
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import com.xmankevin.lightspot.ui.unified.icon.AppIconStore as Icons
import androidx.compose.material3.Card
import com.xmankevin.lightspot.data.image.scheduleImageCachePersistFromCoil
import com.xmankevin.lightspot.ui.unified.UnifiedCircleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.tween
import androidx.compose.runtime.remember
import android.graphics.Bitmap
import com.xmankevin.lightspot.data.image.FeedCoverImageCacheKeys
import com.xmankevin.lightspot.util.image.FeedCoverLoadCoordinator
import com.xmankevin.lightspot.data.image.ImageCachePersistPolicy
import java.io.File
import com.xmankevin.lightspot.ui.unified.LocalListScrollSignals
import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.Snapshot
import kotlinx.coroutines.flow.first
import com.xmankevin.lightspot.ui.screens.home.LocalFeedBackToTopLitePresentation
import com.xmankevin.lightspot.ui.screens.home.shouldDeferFeedCoverResolve
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.xmankevin.lightspot.data.article.SummaryOnlyArticlePolicy
import com.xmankevin.lightspot.R
import com.xmankevin.lightspot.data.model.FeedItem
import coil3.compose.AsyncImage
import coil3.network.NetworkHeaders
import coil3.network.httpHeaders
import coil3.request.ImageRequest
import coil3.request.bitmapConfig
import com.xmankevin.lightspot.ui.unified.DisplayText
import com.xmankevin.lightspot.ui.unified.display.displayCopyForUi
import com.xmankevin.lightspot.util.display.DisplayTextKind
import com.xmankevin.lightspot.util.network.UrlOriginUtil
private val SummaryExpandDuration = 300
private val SummaryExpandEasing = FastOutSlowInEasing
private val SummaryTapScale = 0.95f

private val CardRadius = 20.dp
private val ImageRadius = 16.dp

/** 封面 Coil 解码边长；[FeedCoverViewportPrefetch] 必须同值，否则内存缓存尺寸校验不命中。 */
internal val FeedCardCoverDecodeSize = 76.dp

/**
 * 滑动状态变化时封面的显示目标：跳过淡入（滑动 / 快滑 / 已缓存）一律直接显示；
 * 已不推迟解析时按 L1 是否命中决定（未命中则等加载成功再淡入）；仍推迟且不跳过时保持原值。
 */
internal fun feedCoverRevealTargetOnScrollSignal(
    skipCrossfade: Boolean,
    deferResolve: Boolean,
    l1Resolved: Boolean,
    current: Boolean,
): Boolean = when {
    skipCrossfade -> true
    !deferResolve -> l1Resolved
    else -> current
}

/** 三.2：已读卡片标题/副标题淡化的透明度（资讯/搜索/不感兴趣列表）。 */
private const val ReadDimAlpha = 0.45f

@Composable
private fun SummaryExpandButton(
    expanded: Boolean,
    onExpandChange: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) SummaryTapScale else 1f,
        animationSpec = tween(150),
        label = "tapScale"
    )
    val rotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = tween(SummaryExpandDuration, easing = SummaryExpandEasing),
        label = "arrowRotation"
    )
    UnifiedCircleButton(
        onClick = onExpandChange,
        icon = Icons.Default.ExpandMore,
        contentDescription = if (expanded) "收起" else "展开",
        iconRotationZ = rotation,
        modifier = Modifier
            .size(32.dp)
            .scale(scale),
        cliId = "home.summary.expand",
    )
}


/** 资讯列表 DCS 格式化文案读取口；由列表宿主在子树内 provide，卡片经 [rememberForLink] 按 link 订阅。 */
val LocalFeedDisplayCopy = staticCompositionLocalOf { FeedDisplayCopySource.Empty }

/** 全树只订一次 [SummaryOnlyArticlePolicy.failedLinks]，禁止每张 FeedCard collectAsState。 */
val LocalSummaryOnlyFailedLinks = compositionLocalOf { emptySet<String>() }

/**
 * 资讯卡片封面：订阅 [FeedCoverLoadCoordinator]，与 Coil / ImageCache 共用 URL 级缓存，
 * 实现一处加载成功或刷新后处处更新。
 *
 * Repository 解析仅在 LaunchedEffect 异步进行；composition 禁止 [ImageCacheDataStore.getSync]。
 */
@Composable
internal fun FeedCardCoverImage(
    item: FeedItem,
    primaryCoverUrl: String?,
    logoFallback: String?,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    // 滑动状态只在副作用 / 绘制里读：滑动起停不得让屏上整批封面重组。
    val scrollSignals = LocalListScrollSignals.current
    val litePresentationState = rememberUpdatedState(LocalFeedBackToTopLitePresentation.current)
    val deferCoverResolve: () -> Boolean = remember(scrollSignals) {
        {
            shouldDeferFeedCoverResolve(
                litePresentation = litePresentationState.value,
                listScrollInProgress = scrollSignals.isListScrollInProgress,
            )
        }
    }
    val coverUi by FeedCoverLoadCoordinator.coverUrlUiStateFlow(primaryCoverUrl)
        .collectAsStateWithLifecycle(initialValue = FeedCoverLoadCoordinator.coverUrlUiState(primaryCoverUrl))
    val coverLoadEpoch = coverUi.loadEpoch
    val coverLoadFailed = coverUi.coverLoadFailed
    val useLogoAsPrimary = primaryCoverUrl == null || coverLoadFailed
    LaunchedEffect(primaryCoverUrl, coverUi.permanentlyFailed) {
        val url = primaryCoverUrl ?: return@LaunchedEffect
        if (coverUi.permanentlyFailed) return@LaunchedEffect
        while (true) {
            val snap = FeedCoverLoadCoordinator.snapshot.value
            val normalized = url.trim()
            val state = snap.failedStates[normalized] ?: break
            val waitMs = FeedCoverLoadCoordinator.backoffDelayMs(state.attemptCount) -
                (System.currentTimeMillis() - state.lastAttemptAtMs)
            if (waitMs <= 0L) {
                FeedCoverLoadCoordinator.onCoverVisible(url)
                break
            }
            kotlinx.coroutines.delay(waitMs.coerceAtMost(60_000L))
        }
    }
    val displayUrlOrPath = if (useLogoAsPrimary) logoFallback else primaryCoverUrl
    // 本地绝对路径交给 Coil 当 File；不在组合阶段查盘，文件不存在时与传字符串一样走加载失败回落。
    val displayModel: Any? = remember(displayUrlOrPath) {
        displayUrlOrPath?.let { s -> if (s.startsWith("/")) File(s) else s }
    }
    val isNetworkUrl = displayUrlOrPath != null &&
        (displayUrlOrPath.startsWith("http://") || displayUrlOrPath.startsWith("https://"))
    var resolvedDisplayModel by remember(displayUrlOrPath) {
        mutableStateOf<Any?>(
            when {
                displayUrlOrPath == null -> null
                !isNetworkUrl -> displayModel
                else -> FeedCoverLoadCoordinator.resolveInitialCoverModel(displayUrlOrPath)
            },
        )
    }
    // v14810 bug5+QA 回归修正：仓库检查期间 network 禁网但 Coil 盘/内存照常显示（不等 IO、不黑块）；
    // 检查完成且仓库未命中后才放行网络
    var repositoryCheckPending by remember(displayUrlOrPath) {
        mutableStateOf(
            isNetworkUrl && FeedCoverLoadCoordinator.peekL1ResolvedModel(displayUrlOrPath) == null,
        )
    }
    var coilWarmedFromRepository by remember(displayUrlOrPath) { mutableStateOf(false) }
    LaunchedEffect(displayUrlOrPath, coverLoadEpoch, deferCoverResolve) {
        snapshotFlow { deferCoverResolve() }.first { !it }
        if (displayUrlOrPath != null && isNetworkUrl) {
            val sizePx = with(density) { FeedCardCoverDecodeSize.roundToPx() }
            resolvedDisplayModel = FeedCoverLoadCoordinator.resolveCoverModelAsync(displayUrlOrPath) { url ->
                val warmed = FeedCoverDependencies.warmFeedCoverCoilFromRepository(
                    context.applicationContext,
                    url,
                    sizePx,
                )
                if (warmed) {
                    coilWarmedFromRepository = true
                    FeedCoverLoadCoordinator.notifyRepositoryCoverWarmed(url)
                }
                url
            }
            repositoryCheckPending = false
        } else {
            resolvedDisplayModel = displayModel
            coilWarmedFromRepository = false
            repositoryCheckPending = false
        }
    }
    val l1Resolved = displayUrlOrPath?.let { FeedCoverLoadCoordinator.peekL1ResolvedModel(it) }
    if (resolvedDisplayModel != null) {
        val resolvedIsHttp = resolvedDisplayModel is String && (resolvedDisplayModel as String).startsWith("http")
        val crossfadeSkippedByCoverState = coverUi.skipCoverCrossfade(useLogoAsPrimary) || l1Resolved != null
        val crossfadeSkippedByCoverStateLatest = rememberUpdatedState(crossfadeSkippedByCoverState)
        val skipCoverCrossfade: () -> Boolean = remember(deferCoverResolve, scrollSignals) {
            {
                crossfadeSkippedByCoverStateLatest.value ||
                    deferCoverResolve() ||
                    scrollSignals.isFastScrolling
            }
        }
        var coverRetryWithReferer by remember(primaryCoverUrl, coverLoadEpoch) { mutableStateOf(false) }
        // Coil3 默认 model 相等委托不比较 networkCachePolicy/httpHeaders：pending 期禁网 miss 后
        // 放行网络不会自动重发请求；须记录 miss，待放行后用 key 重建 painter 强制重发
        var pendingCoverMissed by remember(displayUrlOrPath) { mutableStateOf(false) }
        var coverRevealTarget by remember(primaryCoverUrl, coverLoadEpoch) {
            mutableStateOf(Snapshot.withoutReadObservation { skipCoverCrossfade() })
        }
        val coverAlpha = remember(primaryCoverUrl, coverLoadEpoch) {
            Animatable(if (Snapshot.withoutReadObservation { coverRevealTarget }) 1f else 0f)
        }
        LaunchedEffect(displayUrlOrPath, coverLoadEpoch, skipCoverCrossfade) {
            snapshotFlow { skipCoverCrossfade() to deferCoverResolve() }.collect { (skipNow, deferNow) ->
                if (!deferNow && displayUrlOrPath != null && isNetworkUrl) {
                    FeedCoverLoadCoordinator.peekL1ResolvedModel(displayUrlOrPath)?.let {
                        resolvedDisplayModel = it
                    }
                }
                coverRevealTarget = feedCoverRevealTargetOnScrollSignal(
                    skipCrossfade = skipNow,
                    deferResolve = deferNow,
                    l1Resolved = displayUrlOrPath?.let { FeedCoverLoadCoordinator.peekL1ResolvedModel(it) != null } == true,
                    current = coverRevealTarget,
                )
                // 跳过期间直接到终值：停手时不会从半程淡入值回落闪一下。
                if (skipNow) coverAlpha.snapTo(1f)
            }
        }
        LaunchedEffect(coverRevealTarget, coverAlpha) {
            val target = if (coverRevealTarget) 1f else 0f
            if (skipCoverCrossfade()) {
                coverAlpha.snapTo(target)
            } else {
                coverAlpha.animateTo(
                    target,
                    tween(FeedCoverLoadCoordinator.COVER_CROSSFADE_MS, easing = FastOutSlowInEasing),
                )
            }
        }
        val httpCover = primaryCoverUrl?.takeIf { it.startsWith("http://") || it.startsWith("https://") }
        val cacheKey = if (httpCover != null) {
            FeedCoverImageCacheKeys.forHttpCoverUrl(httpCover)
        } else {
            FeedCoverImageCacheKeys.forNonHttpDisplay(item.link, displayUrlOrPath)
        }
        val requestBuilder = ImageRequest.Builder(context)
            .data(resolvedDisplayModel)
            .memoryCacheKey(cacheKey)
            .diskCacheKey(cacheKey)
            .apply {
                if (coverRetryWithReferer && resolvedIsHttp) {
                    val referer = UrlOriginUtil.urlOrigin(item.link)
                    if (referer != null) {
                        httpHeaders(
                            NetworkHeaders.Builder()
                                .set("Referer", referer)
                                .set(
                                    "User-Agent",
                                    "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36",
                                )
                                .build(),
                        )
                    }
                }
            }
            .listener(
                onSuccess = { _, _ ->
                    coverRevealTarget = true
                    if (resolvedIsHttp && primaryCoverUrl != null) {
                        // v14810 bug5：网络成功 ≠ 仓库命中；repositoryCached 由 persist 落盘完成标记
                        FeedCoverLoadCoordinator.notifyCoverNetworkLoadSucceeded(primaryCoverUrl)
                        scheduleImageCachePersistFromCoil(context, primaryCoverUrl, cacheKey)
                    }
                },
                onError = { _, _ ->
                    val coverUrl = primaryCoverUrl
                    @Suppress("USELESS_CAST", "SENSELESS_COMPARISON")
                    if (!useLogoAsPrimary && coverUrl != null) {
                        // v14810：仓库检查 pending 期的禁网 miss 不算失败（检查完成后会重组放行网络）；
                        // 但 Coil 不会因 networkCachePolicy 翻转重发请求，须记录 miss 供放行后重建 painter
                        if (repositoryCheckPending) {
                            pendingCoverMissed = true
                            return@listener
                        }
                        val wasDataUri =
                            (resolvedDisplayModel as? String)?.startsWith("data:") == true
                        when {
                            wasDataUri -> resolvedDisplayModel = coverUrl
                            !coverRetryWithReferer && resolvedIsHttp &&
                                UrlOriginUtil.urlOrigin(item.link) != null -> coverRetryWithReferer = true
                            else -> FeedCoverLoadCoordinator.notifyCoverFailed(coverUrl)
                        }
                    }
                },
            )
        val disableNetwork = ImageCachePersistPolicy.shouldDisableNetworkForFeedCoverDisplay(
            repositoryCached = coverUi.repositoryCached,
            coilWarmedFromRepository = coilWarmedFromRepository,
            // 仓库检查未完成：禁网（防竞态联网），但 Coil 盘/内存命中照常显示
            repositoryCheckPending = repositoryCheckPending,
        )
        val request = (if (resolvedIsHttp) {
            requestBuilder
                .memoryCachePolicy(coil3.request.CachePolicy.ENABLED)
                .diskCachePolicy(coil3.request.CachePolicy.ENABLED)
                .networkCachePolicy(
                    if (disableNetwork) {
                        coil3.request.CachePolicy.DISABLED
                    } else {
                        coil3.request.CachePolicy.ENABLED
                    },
                )
        } else {
            requestBuilder
                .memoryCachePolicy(coil3.request.CachePolicy.ENABLED)
                .diskCachePolicy(coil3.request.CachePolicy.ENABLED)
                .networkCachePolicy(coil3.request.CachePolicy.DISABLED)
        })
            .size(
                coil3.size.Size(
                    with(density) { FeedCardCoverDecodeSize.roundToPx() },
                    with(density) { FeedCardCoverDecodeSize.roundToPx() },
                ),
            )
            .bitmapConfig(android.graphics.Bitmap.Config.RGB_565)
            .build()
        // Coil3 默认相等委托不含 networkCachePolicy/httpHeaders：仅改策略或头不会重发请求。
        // pending miss 放行后（1）与 Referer 重试（2）必须重建 painter 才会真正执行新请求；
        // 盘/内存命中已显示时不重建（revision 0 不变），避免可见封面闪烁。
        val coverRequestRevision = when {
            coverRetryWithReferer -> 2
            pendingCoverMissed && !repositoryCheckPending -> 1
            else -> 0
        }
        key(coverRequestRevision) {
            AsyncImage(
                model = request,
                contentDescription = null,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        alpha = if (useLogoAsPrimary && !coverRevealTarget) {
                            1f
                        } else {
                            (if (skipCoverCrossfade()) 1f else coverAlpha.value).coerceAtLeast(0.01f)
                        }
                    },
                contentScale = ContentScale.Crop,
            )
        }
    } else {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.surfaceVariant),
        )
    }
}

/** 资讯列表卡片副标题行（与「AI 速览」同位置/样式，可复用于不感兴趣理由等）。 */
internal data class FeedCardMetaPreview(
    val label: String,
    val body: String,
    val icon: ImageVector,
)

@Composable
internal fun FeedCardMetaPreviewLine(
    preview: FeedCardMetaPreview,
    readContentAlpha: Float,
    modifier: Modifier = Modifier,
) {
    if (preview.body.isBlank()) return
    val labelColor = MaterialTheme.colorScheme.primary
    val bodyColor = MaterialTheme.colorScheme.onSurfaceVariant
    val labelStyle = MaterialTheme.typography.labelSmall
    val iconSlot = labelStyle.fontSize
    val inline = remember(preview.label, preview.icon, labelColor) {
        mapOf(
            "feedCardMetaIcon" to InlineTextContent(
                Placeholder(
                    width = iconSlot,
                    height = iconSlot,
                    placeholderVerticalAlign = PlaceholderVerticalAlign.Center,
                ),
            ) {
                UnifiedIcon(
                    image = preview.icon,
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    tint = labelColor,
                )
            },
        )
    }
    Text(
        text = buildAnnotatedString {
            appendInlineContent("feedCardMetaIcon", "\uFFFC")
            append(" ")
            withStyle(SpanStyle(color = labelColor, fontWeight = FontWeight.Bold)) {
                append(preview.label)
            }
            append(" ")
            withStyle(SpanStyle(color = bodyColor)) {
                append(displayCopyForUi(preview.body, DisplayTextKind.Description))
            }
        },
        style = labelStyle,
        inlineContent = inline,
        maxLines = 3,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer { alpha = readContentAlpha },
    )
}

