package com.xmankevin.lightspot.data.ithome
import android.util.LruCache
import com.xmankevin.lightspot.data.json.asBooleanOrNull
import com.xmankevin.lightspot.data.json.asIntOrNull
import com.xmankevin.lightspot.data.json.asStringOrNull
import com.xmankevin.lightspot.data.json.parseJsonObjectOrNull
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.time.Instant
import java.util.concurrent.TimeUnit

data class IthomeEventDetail(
    val eventId: Int,
    val title: String,
    val eventPlace: String,
    val startInstant: Instant,
    val timeZoneValue: Int,
    val timeNotDecided: Boolean,
    val newsId: Int,
    val link: String?,
) {
    val isOutOfDate: Boolean get() = startInstant.isBefore(Instant.now())
    val displayPlace: String get() = eventPlace.ifBlank { "线上" }
}

data class IthomeLiveInfo(
    val newsId: Int,
    val newsState: Int,
    val title: String?,
) {
    fun liveLabel(): String? = when (newsState) {
        2 -> "正在直播中"
        3 -> "直播全程回顾"
        else -> if (newsId > 0) "直播预告" else null
    }
}

class IthomeEventRepository {

    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .addInterceptor { chain ->
            chain.proceed(
                chain.request().newBuilder()
                    .addHeader("User-Agent", "Mozilla/5.0 (Linux; Android 14) LightSpot/1.0")
                    .addHeader("Accept", "application/json")
                    .build()
            )
        }
        .build()

    private val eventCache = LruCache<Int, IthomeEventDetail>(32)
    private val liveCache = LruCache<Int, IthomeLiveInfo>(16)

    suspend fun fetchEvent(eventId: Int): IthomeEventDetail? = withContext(Dispatchers.IO) {
        eventCache.get(eventId)?.let { return@withContext it }
        val url = "https://napi.ithome.com/api/newsevent?eventid=$eventId"
        val body = httpGet(url) ?: return@withContext null
        parseEventJson(body, eventId)?.also { eventCache.put(eventId, it) }
    }

    suspend fun fetchLive(newsId: Int): IthomeLiveInfo? = withContext(Dispatchers.IO) {
        if (newsId <= 0) return@withContext null
        liveCache.get(newsId)?.let { return@withContext it }
        val url = "https://live.ithome.com/newsinfo/getnewsinfo?newsid=$newsId"
        val body = httpGet(url) ?: return@withContext null
        parseLiveJson(body, newsId)?.also { liveCache.put(newsId, it) }
    }

    private fun httpGet(url: String): String? = runCatching {
        client.newCall(Request.Builder().url(url).get().build()).execute().use { resp ->
            if (!resp.isSuccessful) return@runCatching null
            resp.body.string()
        }
    }.getOrNull()

    internal fun parseEventJson(json: String, fallbackId: Int): IthomeEventDetail? = runCatching {
        val root = parseJsonObjectOrNull(json) ?: return@runCatching null
        val id = root["ID"].asIntOrNull() ?: fallbackId
        val title = root["Title"].asStringOrNull()?.trim().orEmpty()
        if (title.isEmpty()) return@runCatching null
        val place = root["EventPlace"].asStringOrNull()?.trim().orEmpty()
        val timeRaw = root["RealTimeNew"].asStringOrNull()?.trim().orEmpty()
        val instant = runCatching { Instant.parse(timeRaw) }.getOrNull() ?: return@runCatching null
        IthomeEventDetail(
            eventId = id,
            title = title,
            eventPlace = place,
            startInstant = instant,
            timeZoneValue = root["TimeZone"].asIntOrNull() ?: 64,
            timeNotDecided = root["TimeNotdecided"].asBooleanOrNull() == true,
            newsId = root["NewsId"].asIntOrNull() ?: 0,
            link = root["Link"].asStringOrNull(),
        )
    }.getOrNull()

    internal fun parseLiveJson(json: String, newsId: Int): IthomeLiveInfo? = runCatching {
        val root = parseJsonObjectOrNull(json) ?: return@runCatching null
        if (root["success"].asBooleanOrNull() == false) return@runCatching null
        val state = root["NewsState"].asIntOrNull() ?: 0
        IthomeLiveInfo(
            newsId = newsId,
            newsState = state,
            title = root["NewsTitle"].asStringOrNull(),
        )
    }.getOrNull()
}
