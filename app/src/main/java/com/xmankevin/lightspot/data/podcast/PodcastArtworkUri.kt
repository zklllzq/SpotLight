package com.xmankevin.lightspot.data.podcast

import android.content.Context
import android.net.Uri
import com.xmankevin.lightspot.data.prefs.PodcastEntry
import com.xmankevin.lightspot.data.prefs.PodcastType

/** 根据播客类型解析系统媒体控制专辑图：文章播客用封面或来源 icon，每日/话题用应用图标。 */
fun resolvePodcastArtworkUri(context: Context, entry: PodcastEntry): Uri? {
    return when (entry.type) {
        PodcastType.ARTICLE -> {
            entry.articleImageUrl?.let { Uri.parse(it) }
                ?: entry.articleSourceIconUrl?.let { Uri.parse(it) }
        }
        PodcastType.DAILY, PodcastType.TOPIC -> {
            val resId = context.resources.getIdentifier("ic_launcher", "mipmap", context.packageName)
            if (resId != 0) Uri.parse("android.resource://${context.packageName}/$resId") else null
        }
    }
}
