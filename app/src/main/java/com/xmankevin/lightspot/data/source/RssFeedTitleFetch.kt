package com.xmankevin.lightspot.data.source

import okhttp3.OkHttpClient
import okhttp3.Request
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.StringReader

/** RSS 设置页添加订阅源时拉取 feed 的 `<title>`（首个非空 title 文本）；任何失败返回 null。 */
internal object RssFeedTitleFetch {
    fun fetchFeedTitle(client: OkHttpClient, url: String): String? {
        return try {
            val req = Request.Builder().url(url)
                .addHeader("User-Agent", "LightSpot/1.0 (Android; Tech News Aggregator)")
                .build()
            val body = client.newCall(req).execute().body.string()
            titleFromDocument(body)
        } catch (_: Exception) {
            null
        }
    }

    fun titleFromDocument(body: String): String? {
        return try {
            if (body.trimStart().startsWith("{")) return RssJsonFeedEngine.title(body)
            val factory = XmlPullParserFactory.newInstance()
            factory.isNamespaceAware = true
            val parser = factory.newPullParser()
            parser.setInput(StringReader(body))
            var eventType = parser.eventType
            var tag = ""
            while (eventType != XmlPullParser.END_DOCUMENT) {
                when (eventType) {
                    XmlPullParser.START_TAG -> tag = parser.name
                    XmlPullParser.TEXT -> {
                        if ((tag.equals("title", true)) && parser.text.trim().isNotBlank()) {
                            return parser.text.trim()
                        }
                    }
                    XmlPullParser.END_TAG -> tag = ""
                    else -> {}
                }
                eventType = parser.next()
            }
            null
        } catch (_: Exception) {
            null
        }
    }
}
