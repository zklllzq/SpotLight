package com.xmankevin.lightspot.ui.unified
import com.xmankevin.lightspot.ui.unified.icon.AppIconStore as Icons

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.xmankevin.lightspot.ui.theme.LocalCardPanelBackground
import com.xmankevin.lightspot.ui.theme.opaqueEntryFill
import com.xmankevin.lightspot.ui.unified.field.positionInWindowByCoordinateChain
import com.xmankevin.lightspot.ui.unified.observe.unifiedHitIf
import com.xmankevin.lightspot.util.display.DisplayTextKind
import kotlin.math.abs
import kotlin.math.min
import kotlinx.coroutines.flow.collectLatest

internal val EvidenceRailWidth = 18.dp
private val EvidenceRailGap = 10.dp
private val EvidenceDotSize = 8.dp
internal val EvidenceCardGap = 12.dp
private val EvidenceLineWidth = 2.dp
/**
 * 比 primaryContainer 更离开卡片底，暗色才不会发黑。
 * 亮色停在白卡片和来源标签之间，避免太浅或和标签糊成一块。
 */
private const val EvidenceLeadWashLight = 0.13f
private const val EvidenceLeadWashDark = 0.40f
private const val EvidenceReadDimAlpha = 0.45f

/** 证据链上一张卡。打开时用 [anchorKey] 记下这一张，不跟同链接的资讯卡共用落点。 */
@Immutable
data class EvidenceChainCardModel(
    val whenLabel: String,
    val title: String,
    val site: String,
    val link: String,
    val emphasizeDot: Boolean,
    val showJump: Boolean,
    val openInBrowser: Boolean,
    val anchorKey: String,
    val cliId: String?,
    val extraCliId: String? = null,
    val bucketLabel: String = "",
    val dimmed: Boolean = false,
    val favorited: Boolean = false,
    val hasPodcast: Boolean = false,
    /** 与列表项 key 相同；时间轴按它登记圆点。空则不报点。 */
    val motionKey: String = "",
)

internal data class EvidenceChainDot(
    val x: Float,
    val y: Float,
    val color: Color,
)

/** 一条证据链在列表外登记的卡 key（不含折叠按钮）。 */
data class EvidenceChainLineRegistration(
    val heapId: String,
    val keys: List<String>,
)

/** 时间轴画在列表项外面。终点用入场时长延伸或收缩，不跟卡片的列表位移弹簧走。 */
internal class EvidenceChainLineStore {
    val dots = mutableStateMapOf<String, EvidenceChainDot>()
    val order = mutableStateMapOf<String, List<String>>()
    private val lengthState = mutableStateMapOf<String, Float>()
    private val stickyStart = mutableStateMapOf<String, Offset>()
    private val slotHeights = HashMap<String, Float>()
    private val endpoints = HashMap<String, String?>()
    private val ready = HashSet<String>()
    var origin by mutableStateOf(Offset.Zero)
    var placed by mutableStateOf(false)
    var spine by mutableStateOf(Color.Unspecified)

    fun report(key: String, x: Float, y: Float, color: Color, height: Float = 0f) {
        val old = dots[key]
        if (old == null || old.x != x || old.y != y || old.color != color) {
            dots[key] = EvidenceChainDot(x, y, color)
        }
        if (height > 1f) {
            slotHeights[key] = height
        }
    }

    fun setOrder(heapId: String, keys: List<String>) {
        if (keys.isEmpty()) {
            clear(heapId)
            return
        }
        order[heapId] = keys
        val live = order.values.flatten().toHashSet()
        dots.keys.filter { it !in live }.forEach { dots.remove(it) }
    }

    fun length(heapId: String): Float? = lengthState[heapId]

    fun publishLength(heapId: String, length: Float) {
        if (lengthState[heapId] != length) {
            lengthState[heapId] = length
        }
    }

    fun rememberStart(heapId: String, x: Float, y: Float) {
        stickyStart[heapId] = Offset(x, y)
    }

    fun start(heapId: String): Offset? = stickyStart[heapId]

    fun averageSlotHeight(): Float {
        val values = slotHeights.values
        if (values.isEmpty()) return 0f
        return values.sum() / values.size
    }

    /**
     * 从登记首卡累加到登记末卡。末卡已测用真值；未测用已记高度（缺的用均值），
     * 宁可略短，也不用「槽距 × 段数」往末点外冲。
     */
    fun spanToRegisteredLast(
        keys: List<String>,
        firstKey: String,
        firstY: Float,
        gapPx: Float,
        fallbackHeight: Float,
    ): Pair<Float, String> {
        val registeredLast = keys.last()
        val lastDot = dots[registeredLast]
        if (lastDot != null) {
            return (lastDot.y - firstY).coerceAtLeast(0f) to registeredLast
        }
        val startIdx = keys.indexOf(firstKey).coerceAtLeast(0)
        if (startIdx >= keys.lastIndex) {
            return 0f to registeredLast
        }
        val avg = averageSlotHeight().takeIf { it > 1f } ?: fallbackHeight
        var span = 0f
        for (i in startIdx until keys.lastIndex) {
            val h0 = slotHeights[keys[i]] ?: avg
            val h1 = slotHeights[keys[i + 1]] ?: avg
            span += (h0 + h1) / 2f + gapPx
        }
        return span.coerceAtLeast(0f) to "pending:$registeredLast:${keys.size}"
    }

    fun clear(heapId: String) {
        order.remove(heapId)
        lengthState.remove(heapId)
        stickyStart.remove(heapId)
        endpoints.remove(heapId)
        ready.remove(heapId)
        val live = order.values.flatten().toHashSet()
        dots.keys.filter { it !in live }.forEach { dots.remove(it) }
    }

    /**
     * 端点换卡：用入场时长延伸/收缩。
     * 同一端点：只许跟长或持平，禁止因列表位移瞬时缩一截。
     */
    suspend fun approach(heapId: String, target: Float, endpoint: String?) {
        val changed = endpoints[heapId] != endpoint
        endpoints[heapId] = endpoint
        if (!ready.contains(heapId)) {
            publishLength(heapId, target)
            ready.add(heapId)
            return
        }
        if (!changed) {
            val current = lengthState[heapId] ?: target
            if (target + 0.5f < current) return
            publishLength(heapId, target)
            return
        }
        val from = lengthState[heapId] ?: target
        if (abs(from - target) < 0.5f) {
            publishLength(heapId, target)
            return
        }
        val anim = Animatable(from)
        anim.animateTo(
            target,
            tween(CardListSoftEnterFadeMs, easing = FastOutSlowInEasing),
        ) {
            publishLength(heapId, value)
        }
    }
}

internal val LocalEvidenceChainLineBoard = staticCompositionLocalOf { EvidenceChainLineStore() }

@Composable
internal fun EvidenceChainLineHost(
    modifier: Modifier = Modifier,
    listState: LazyListState? = null,
    chains: List<EvidenceChainLineRegistration> = emptyList(),
    content: @Composable () -> Unit,
) {
    val board = remember { EvidenceChainLineStore() }
    val spine = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
    // 滚动只在绘制阶段读圆点坐标与可见项，不得让宿主（连同整列）每帧重组。
    SideEffect {
        board.spine = spine
    }
    CompositionLocalProvider(LocalEvidenceChainLineBoard provides board) {
        chains.forEach { chain ->
            key(chain.heapId) {
                EvidenceChainLineDriver(heapId = chain.heapId, keys = chain.keys)
            }
        }
        Box(
            modifier
                .onGloballyPositioned {
                    board.origin = it.positionInWindowByCoordinateChain()
                    board.placed = true
                }
                .drawEvidenceChainLines(board, listState),
        ) {
            content()
        }
    }
}

/**
 * 挂在列表外：滑出视口不会清掉时间轴。只在登记消失时清理。
 *
 * 必须等登记首卡测到才推进（禁止用「已测的中间卡」当起点，否则新增时会先缩再伸）。
 * 末卡未测时按已记高度累加估算，展开立刻往下长；末卡测到后夹到真末点，不许画出圆点外。
 */
@Composable
internal fun EvidenceChainLineDriver(
    heapId: String,
    keys: List<String>,
) {
    val board = LocalEvidenceChainLineBoard.current
    val gapPx = with(LocalDensity.current) { EvidenceCardGap.toPx() }
    val fallbackHeight = with(LocalDensity.current) { 72.dp.toPx() }
    SideEffect {
        board.setOrder(heapId, keys)
    }
    LaunchedEffect(heapId, keys, gapPx, fallbackHeight) {
        snapshotFlow {
            if (keys.isEmpty()) return@snapshotFlow null
            val firstKey = keys.first()
            val first = board.dots[firstKey] ?: return@snapshotFlow null
            if (keys.size < 2) {
                return@snapshotFlow EvidenceLineTarget(
                    length = 0f,
                    startX = first.x,
                    startY = first.y,
                    endpoint = keys.last(),
                )
            }
            val (span, endpoint) = board.spanToRegisteredLast(
                keys = keys,
                firstKey = firstKey,
                firstY = first.y,
                gapPx = gapPx,
                fallbackHeight = fallbackHeight,
            )
            EvidenceLineTarget(
                length = span,
                startX = first.x,
                startY = first.y,
                endpoint = endpoint,
            )
        }.collectLatest { target ->
            if (target == null) return@collectLatest
            board.rememberStart(heapId, target.startX, target.startY)
            board.approach(heapId, target.length, target.endpoint)
        }
    }
    DisposableEffect(heapId) {
        onDispose { board.clear(heapId) }
    }
}

private data class EvidenceLineTarget(
    val length: Float,
    val startX: Float,
    val startY: Float,
    val endpoint: String?,
)

internal fun Modifier.drawEvidenceChainLines(
    board: EvidenceChainLineStore,
    listState: LazyListState?,
): Modifier = drawWithContent {
    drawContent()
    val origin = board.origin
    val spine = board.spine
    if (!board.placed || spine == Color.Unspecified) return@drawWithContent
    val visibleKeys = listState?.layoutInfo?.visibleItemsInfo
        ?.mapNotNull { it.key as? String }
        ?.toHashSet()
    val stroke = EvidenceLineWidth.toPx()
    clipRect(0f, 0f, size.width, size.height) {
        for ((heapId, keys) in board.order) {
            if (keys.isEmpty()) continue
            if (visibleKeys != null && keys.none { it in visibleKeys }) continue
            val firstDot = keys.firstOrNull()?.let { board.dots[it] }
            val sticky = board.start(heapId)
            val startX = firstDot?.x ?: sticky?.x ?: continue
            val startY = firstDot?.y ?: sticky?.y ?: continue
            val x = startX - origin.x
            val y0 = startY - origin.y
            val length = board.length(heapId) ?: 0f
            // 末点已测时，画线不得超出真末圆点（估算偏长时直接夹住）。
            val lastDot = keys.lastOrNull()?.let { board.dots[it] }
            val capped = if (lastDot != null) {
                min(length, (lastDot.y - startY).coerceAtLeast(0f))
            } else {
                length
            }
            if (keys.size >= 2 && capped > 0.5f) {
                drawLine(spine, Offset(x, y0), Offset(x, y0 + capped), stroke, StrokeCap.Butt)
            }
        }
    }
}

@Composable
internal fun EvidenceChainListCard(
    model: EvidenceChainCardModel,
    lead: Boolean,
    onOpen: (EvidenceChainCardModel) -> Unit,
    onBrowse: (EvidenceChainCardModel) -> Unit,
    modifier: Modifier = Modifier,
    cardModifier: Modifier = Modifier,
) {
    val primary = MaterialTheme.colorScheme.primary
    val panel = LocalCardPanelBackground.current
    val leadColor = if (lead) {
        opaqueEntryFill(
            primary.copy(alpha = if (panel.luminance() < 0.5f) EvidenceLeadWashDark else EvidenceLeadWashLight),
            panel,
        )
    } else {
        null
    }
    val dotColor = if (model.emphasizeDot) primary else MaterialTheme.colorScheme.onSurfaceVariant
    val board = LocalEvidenceChainLineBoard.current
    val railHalfPx = with(LocalDensity.current) { EvidenceRailWidth.toPx() / 2f }
    Row(
        modifier
            .fillMaxWidth()
            .onGloballyPositioned { coords ->
                if (model.motionKey.isEmpty()) return@onGloballyPositioned
                val top = coords.positionInWindowByCoordinateChain()
                board.report(
                    key = model.motionKey,
                    x = top.x + railHalfPx,
                    y = top.y + coords.size.height / 2f,
                    color = dotColor,
                    height = coords.size.height.toFloat(),
                )
            },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.width(EvidenceRailWidth),
            contentAlignment = Alignment.Center,
        ) {
            // 圆点画在卡上，跟列表项一起滚，避免列表外图层生命周期闪没。
            Box(
                Modifier
                    .size(EvidenceDotSize)
                    .background(dotColor, CircleShape),
            )
        }
        EvidenceStation(
            model = model,
            leadColor = leadColor,
            onOpen = onOpen,
            onBrowse = onBrowse,
            modifier = Modifier
                .weight(1f)
                .padding(start = EvidenceRailGap),
            cardModifier = cardModifier,
        )
    }
}

@Composable
private fun EvidenceStation(
    model: EvidenceChainCardModel,
    leadColor: Color?,
    onOpen: (EvidenceChainCardModel) -> Unit,
    onBrowse: (EvidenceChainCardModel) -> Unit,
    modifier: Modifier = Modifier,
    cardModifier: Modifier = Modifier,
) {
    UnifiedCardGradientSelectionBorder(
        selected = false,
        modifier = modifier,
    ) {
        UnifiedCard(
            onClick = {
                when {
                    model.showJump -> {
                        FluxGrowOriginStore.openedArticleLink = model.link
                        onOpen(model)
                    }
                    model.openInBrowser -> onBrowse(model)
                }
            },
            modifier = cardModifier
                .fillMaxWidth()
                .unifiedHitIf(model.extraCliId),
            cliId = model.cliId,
            anchorKey = model.anchorKey,
            containerColor = leadColor,
        ) {
            if (model.showJump || model.openInBrowser) {
                UnifiedCardRow(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    leading = {
                        EvidenceChainCopy(
                            whenLabel = model.whenLabel,
                            title = model.title,
                            site = model.site,
                            dimmed = model.dimmed,
                            bucketLabel = model.bucketLabel,
                            favorited = model.favorited,
                            hasPodcast = model.hasPodcast,
                        )
                    },
                    trailing = {
                        Icon(
                            imageVector = if (model.showJump) {
                                Icons.AutoMirrored.Filled.KeyboardArrowRight
                            } else {
                                Icons.AutoMirrored.Filled.OpenInNew
                            },
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    },
                )
            } else {
                EvidenceChainCopy(
                    whenLabel = model.whenLabel,
                    title = model.title,
                    site = model.site,
                    dimmed = model.dimmed,
                    bucketLabel = model.bucketLabel,
                    favorited = model.favorited,
                    hasPodcast = model.hasPodcast,
                    modifier = Modifier.padding(16.dp),
                )
            }
        }
    }
}

@Composable
internal fun EvidenceChainFoldButton(
    expanded: Boolean,
    hiddenCount: Int,
    onClick: () -> Unit,
    cliId: String?,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(
                start = EvidenceRailWidth + EvidenceRailGap,
                bottom = SectionGroupGap,
            ),
        horizontalArrangement = Arrangement.Start,
    ) {
        UnifiedCapsuleButton(
            onClick = onClick,
            icon = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
            text = if (expanded) "收起" else "展开其余 $hiddenCount 条",
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            cliId = cliId,
        )
    }
}

@Composable
private fun EvidenceChainCopy(
    whenLabel: String,
    title: String,
    site: String,
    modifier: Modifier = Modifier,
    dimmed: Boolean = false,
    bucketLabel: String = "",
    favorited: Boolean = false,
    hasPodcast: Boolean = false,
) {
    val showSite = site.isNotBlank()
    val timeLabel = whenLabel.trim()
    val showStatus = bucketLabel.isNotBlank() || favorited || hasPodcast
    Column(modifier.fillMaxWidth()) {
        if (title.isNotBlank()) {
            DisplayText(
                text = title,
                kind = DisplayTextKind.Title,
                precomputed = true,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface.copy(
                    alpha = if (dimmed) EvidenceReadDimAlpha else 1f,
                ),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (showSite || timeLabel.isNotBlank()) {
            Row(
                Modifier.padding(top = if (title.isNotBlank()) 6.dp else 0.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (showSite) {
                    UnifiedTag(
                        text = site,
                        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.9f),
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
                if (timeLabel.isNotBlank()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            Icons.Default.AccessTime,
                            contentDescription = null,
                            modifier = Modifier.size(12.dp),
                            tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
                        )
                        DisplayText(
                            text = timeLabel,
                            kind = DisplayTextKind.Tag,
                            precomputed = true,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
                        )
                    }
                }
            }
        }
        if (showStatus) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp),
                horizontalArrangement = Arrangement.End,
            ) {
                ReadFavoriteTags(
                    isFavorited = favorited,
                    isHasPodcast = hasPodcast,
                    leadingTag = bucketLabel,
                )
            }
        }
    }
}
