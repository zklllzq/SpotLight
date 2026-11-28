package com.xmankevin.lightspot.data.insight.triage

import com.xmankevin.lightspot.data.insight.profile.AiProfileReadingFactsWriter
import com.xmankevin.lightspot.data.prefs.InboxTriageDataStore

/** 可跳过的资讯被收藏，或生成了文章播客，就升为现在读并记入画像阅读习惯。 */
object SkipToNowPolicy {
    suspend fun apply(
        inbox: InboxTriageDataStore,
        writer: AiProfileReadingFactsWriter,
        link: String,
        title: String,
        source: String,
    ) {
        if (!inbox.promoteSkipToNow(link)) return
        writer.recordPromotedNow(link, title, source)
    }
}
