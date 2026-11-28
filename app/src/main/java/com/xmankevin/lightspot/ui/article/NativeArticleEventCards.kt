package com.xmankevin.lightspot.ui.article
import com.xmankevin.lightspot.ui.unified.icon.AppIconStore as Icons

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xmankevin.lightspot.data.model.ArticleBlock
import com.xmankevin.lightspot.ui.unified.UnifiedCapsuleButton
import com.xmankevin.lightspot.data.ithome.IthomeEventDetail
import com.xmankevin.lightspot.data.ithome.IthomeEventTimeFormatter
import com.xmankevin.lightspot.data.ithome.IthomeLiveInfo
import com.xmankevin.lightspot.util.calendar.IthomeEventCalendarHelper
import android.content.Intent
import android.net.Uri
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.ui.platform.LocalContext
import com.xmankevin.lightspot.ui.unified.UnifiedCard
import com.xmankevin.lightspot.ui.unified.UnifiedCardGroupPosition
import com.xmankevin.lightspot.ui.business.UnifiedImage
import com.xmankevin.lightspot.ui.business.media.LocalArticleMedia
import androidx.compose.ui.zIndex
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

@Composable
internal fun EventCardBlockView(
    block: ArticleBlock.EventCardBlock,
    modifier: Modifier = Modifier,
    onOpenExternalUrl: ((String) -> Unit)? = null,
) {
    val context = LocalContext.current
    val repo = LocalArticleMedia.current.ithomeEventRepository()
    var detail by remember(block.eventId) { mutableStateOf<IthomeEventDetail?>(null) }
    var live by remember(block.eventId) { mutableStateOf<IthomeLiveInfo?>(null) }
    var loadFailed by remember(block.eventId) { mutableStateOf(false) }
    var loading by remember(block.eventId) { mutableStateOf(true) }

    val detailUrl = "https://img.ithome.com/app/calendar/event_detail.html?id=${block.eventId}"

    LaunchedEffect(block.eventId) {
        loading = true
        loadFailed = false
        detail = null
        live = null
        val fetched = repo.fetchEvent(block.eventId)
        if (fetched == null) {
            loadFailed = true
            loading = false
            return@LaunchedEffect
        }
        detail = fetched
        if (fetched.newsId > 0) {
            live = repo.fetchLive(fetched.newsId)
        }
        loading = false
    }

    fun openUrl(url: String) {
        if (onOpenExternalUrl != null) {
            onOpenExternalUrl.invoke(url)
        } else {
            runCatching {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
            }
        }
    }

    UnifiedCard(
        onClick = { openUrl(detailUrl) },
        modifier = modifier.padding(vertical = 8.dp),
        groupPosition = UnifiedCardGroupPosition.Single,
    ) {
        when {
            loading -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(120.dp)
                        .padding(12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(28.dp))
                }
            }
            loadFailed || detail == null -> {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                ) {
                    Text(
                        text = block.iframeTitle?.takeIf { it.isNotBlank() } ?: "IT 之家日程",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "点击查看详情",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            else -> {
                val event = detail!!
                val timeLines = IthomeEventTimeFormatter.formatTimeLines(
                    instant = event.startInstant,
                    timeZoneValue = event.timeZoneValue,
                    timeNotDecided = event.timeNotDecided,
                    title = event.title,
                )
                val alertColor = MaterialTheme.colorScheme.error
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                ) {
                    EventCardMetaRow(label = "事件：", value = event.title)
                    Spacer(Modifier.height(6.dp))
                    EventCardMetaRow(label = "地点：", value = event.displayPlace)
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Bottom,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            EventCardMetaRow(label = "时间：", value = timeLines.primaryLine)
                            timeLines.beijingSuffix?.let { suffix ->
                                Text(
                                    text = suffix,
                                    fontSize = 9.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            timeLines.localSuffix?.let { local ->
                                Text(
                                    text = local,
                                    fontSize = 9.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        if (!event.isOutOfDate) {
                            UnifiedCapsuleButton(
                                onClick = { IthomeEventCalendarHelper.openCalendarForEvent(context, event) },
                                icon = Icons.Default.Notifications,
                                text = "提醒我",
                                modifier = Modifier
                                    .padding(start = 8.dp)
                                    .zIndex(1f),
                                containerColor = alertColor,
                                borderColor = alertColor,
                                iconTint = MaterialTheme.colorScheme.onError,
                                textColor = MaterialTheme.colorScheme.onError,
                            )
                        }
                    }
                    live?.liveLabel()?.let { label ->
                        val newsId = live!!.newsId
                        Spacer(Modifier.height(14.dp))
                        UnifiedCapsuleButton(
                            onClick = {
                                openUrl("https://live.ithome.com/item/$newsId.htm")
                            },
                            icon = Icons.Default.LiveTv,
                            text = label,
                            modifier = Modifier
                                .align(Alignment.CenterHorizontally)
                                .zIndex(1f),
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            borderColor = MaterialTheme.colorScheme.primaryContainer,
                            textColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun EventCardMetaRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = label,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
    }
}

/** 作者卡片：头像、名称、简介，样式参考资讯卡片，放在正文末尾。 */
@Composable
internal fun AuthorCardBlockView(
    block: ArticleBlock.AuthorCardBlock,
    modifier: Modifier = Modifier
) {
    UnifiedCard(
        onClick = {},
        modifier = modifier.padding(vertical = 8.dp),
        groupPosition = UnifiedCardGroupPosition.Single
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (block.avatarUrl != null) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(24.dp))
                ) {
                    UnifiedImage(
                        model = block.avatarUrl,
                        contentDescription = block.name,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop,
                        enableDataUriCache = false
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = block.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (!block.bio.isNullOrBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = block.bio,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
internal fun UnsupportedBlockView(block: ArticleBlock.UnsupportedBlock, modifier: Modifier = Modifier) {
    UnifiedCard(
        modifier = modifier.padding(vertical = 8.dp),
        onClick = {}
    ) {
        Text(
            text = "暂不支持的内容",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(12.dp)
        )
    }
}
