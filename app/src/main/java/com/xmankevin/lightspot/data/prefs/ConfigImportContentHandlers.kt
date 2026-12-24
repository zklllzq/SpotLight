package com.xmankevin.lightspot.data.prefs

import android.util.Base64
import com.xmankevin.lightspot.data.json.stream.JsonStreamToken
import com.xmankevin.lightspot.data.json.stream.decode
import com.xmankevin.lightspot.data.image.ArticleVideoCoverCacheKeys
import com.xmankevin.lightspot.data.insight.store.ReadLaterEntry
import com.xmankevin.lightspot.data.model.ArticleBlockJson
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.prefs.core.JsonPreferenceStore
import com.xmankevin.lightspot.util.article.ArticleBlockSidecarPersistence

/** 内容类 store：RSS / 收藏 / 已读 / 展示偏好 / 稍后读 / 不感兴趣 / 收藏媒体侧车 / 显示开关。 */
internal val configImportContentHandlers: List<ConfigImportKeyHandler> = listOf(
    ConfigImportKeyHandler("app_usage_duration_ms") { jsonReader, _, state, _ ->
        if (jsonReader.peek() == JsonStreamToken.NULL) jsonReader.nextNull()
        else state.importedAppUsageDurationMs = jsonReader.nextLong()
    },
    ConfigImportKeyHandler("rss_sources") { jsonReader, deps, state, _ ->
                if (jsonReader.peek() == JsonStreamToken.NULL) {
                    jsonReader.nextNull()
                } else {
                    jsonReader.beginArray()
                    while (jsonReader.hasNext()) {
                        val entry: RssSourceEntry = jsonReader.decode(RssSourceEntry.serializer())
                        state.rssSourcesList.add(entry)
                    }
                    jsonReader.endArray()
                }
    },
    ConfigImportKeyHandler("favorite_links") { jsonReader, _, state, _ ->
                if (jsonReader.peek() == JsonStreamToken.NULL) {
                    jsonReader.nextNull()
                } else {
                    jsonReader.beginArray()
                    while (jsonReader.hasNext()) {
                        state.favoriteLinksMutable.add(jsonReader.nextString())
                    }
                    jsonReader.endArray()
                }
    },
    ConfigImportKeyHandler("favorite_articles") { jsonReader, deps, state, progress ->
                if (jsonReader.peek() == JsonStreamToken.NULL) {
                    jsonReader.nextNull()
                } else {
                    jsonReader.beginArray()
                    while (jsonReader.hasNext()) {
                        val art: ExportedFavoriteArticle = jsonReader.decode(ExportedFavoriteArticle.serializer())
                        importFavoriteArticleDuringStream(art, state, deps, progress)
                    }
                    jsonReader.endArray()
                }
    },
    ConfigImportKeyHandler("image_cache_data") { jsonReader, deps, state, progress ->
                if (jsonReader.peek() == JsonStreamToken.NULL) {
                    jsonReader.nextNull()
                } else {
                    jsonReader.beginObject()
                    while (jsonReader.hasNext()) {
                        val url = jsonReader.nextName()
                        val b64 = jsonReader.nextString()
                        state.hadImageData = true
                        state.importedImageCacheUrls.add(url)
                        deps.content.imageCacheDataStore.set(url, b64)
                        progress.coStep()
                    }
                    jsonReader.endObject()
                }
    },
    ConfigImportKeyHandler("favorite_auto_summaries") { jsonReader, deps, _, _ ->
                if (jsonReader.peek() == JsonStreamToken.NULL) {
                    jsonReader.nextNull()
                } else {
                    jsonReader.beginObject()
                    while (jsonReader.hasNext()) {
                        val link = jsonReader.nextName()
                        val exported: ExportedFavoriteAutoSummary = jsonReader.decode(ExportedFavoriteAutoSummary.serializer())
                        deps.content.favoriteAutoSummaryDataStore.set(
                            link,
                            FavoriteAutoSummaryEntry(
                                oneLineSummary = exported.oneLineSummary,
                                tags = exported.tags,
                                generatedAt = exported.generatedAt,
                                lastFailureType = exported.lastFailureType
                            )
                        )
                    }
                    jsonReader.endObject()
                }
    },
    ConfigImportKeyHandler("search_history") { jsonReader, deps, _, progress ->
                if (jsonReader.peek() == JsonStreamToken.NULL) {
                    jsonReader.nextNull()
                } else {
                    jsonReader.beginArray()
                    val batch = mutableListOf<SearchHistoryEntry>()
                    while (jsonReader.hasNext()) {
                        val exported: ExportedSearchHistoryEntry = jsonReader.decode(ExportedSearchHistoryEntry.serializer())
                        batch.add(SearchHistoryEntry(exported.keyword, exported.timestamp))
                        if (batch.size >= 64) {
                            deps.content.searchHistoryDataStore.mergeForImport(batch)
                            batch.clear()
                            progress.coStep()
                        }
                    }
                    jsonReader.endArray()
                    if (batch.isNotEmpty()) deps.content.searchHistoryDataStore.mergeForImport(batch)
                }
    },
    ConfigImportKeyHandler("show_original_by_link") { jsonReader, _, state, _ ->
                if (jsonReader.peek() == JsonStreamToken.NULL) {
                    jsonReader.nextNull()
                } else {
                    jsonReader.beginObject()
                    while (jsonReader.hasNext()) {
                        state.showOriginalByLinkMap[jsonReader.nextName()] = jsonReader.nextBoolean()
                    }
                    jsonReader.endObject()
                }
    },
    ConfigImportKeyHandler("article_auto_cache_mode") { jsonReader, _, state, _ ->
                if (jsonReader.peek() == JsonStreamToken.NULL) {
                    jsonReader.nextNull()
                } else {
                    state.importedArticleAutoCacheMode = jsonReader.nextString()
                }
    },
    ConfigImportKeyHandler("liquid_glass_enabled") { jsonReader, _, state, _ ->
                if (jsonReader.peek() == JsonStreamToken.NULL) {
                    jsonReader.nextNull()
                } else {
                    state.importedLiquidGlassEnabled = jsonReader.nextBoolean()
                }
    },
    ConfigImportKeyHandler("hdr_display_enabled") { jsonReader, _, state, _ ->
                if (jsonReader.peek() == JsonStreamToken.NULL) {
                    jsonReader.nextNull()
                } else {
                    state.importedHdrDisplayEnabled = jsonReader.nextBoolean()
                }
    },
    ConfigImportKeyHandler("read_later") { jsonReader, deps, state, progress ->
                if (jsonReader.peek() == JsonStreamToken.NULL) jsonReader.nextNull()
                else {
                    jsonReader.beginObject()
                    while (jsonReader.hasNext()) {
                        when (jsonReader.nextName()) {
                            "entries" -> {
                                if (jsonReader.peek() == JsonStreamToken.NULL) jsonReader.nextNull()
                                else {
                                    jsonReader.beginObject()
                                    while (jsonReader.hasNext()) {
                                        val link = jsonReader.nextName()
                                        val entry: ReadLaterEntry = jsonReader.decode(ReadLaterEntry.serializer())
                                        state.readLaterEntries[link] = entry
                                        progress.coStep()
                                    }
                                    jsonReader.endObject()
                                }
                            }
                            "ordered_links" -> {
                                if (jsonReader.peek() == JsonStreamToken.NULL) jsonReader.nextNull()
                                else {
                                    jsonReader.beginArray()
                                    val links = mutableListOf<String>()
                                    while (jsonReader.hasNext()) {
                                        links.add(jsonReader.nextString())
                                    }
                                    jsonReader.endArray()
                                    state.readLaterOrderedLinks = links
                                }
                            }
                            "last_organize_at" -> state.readLaterLastOrganizeAt = jsonReader.nextLong()
                            else -> jsonReader.skipValue()
                        }
                    }
                    jsonReader.endObject()
                }
    },
    ConfigImportKeyHandler("not_interested") { jsonReader, deps, _, progress ->
                if (jsonReader.peek() == JsonStreamToken.NULL) jsonReader.nextNull()
                else {
                    jsonReader.beginObject()
                    while (jsonReader.hasNext()) {
                        val link = jsonReader.nextName()
                        val ts = jsonReader.nextLong()
                        deps.content.notInterestedDataStore?.mergeTimestampsForImport(mapOf(link to ts))
                        progress.coStep()
                    }
                    jsonReader.endObject()
                }
    },
    ConfigImportKeyHandler("not_interested_entries") { jsonReader, deps, _, progress ->
                if (jsonReader.peek() == JsonStreamToken.NULL) jsonReader.nextNull()
                else {
                    jsonReader.beginObject()
                    while (jsonReader.hasNext()) {
                        val link = jsonReader.nextName()
                        val exported: ExportedNotInterestedEntry = jsonReader.decode(ExportedNotInterestedEntry.serializer())
                        deps.content.notInterestedDataStore?.mergeEntriesForImport(
                            mapOf(link to exported.toEntry(link)),
                        )
                        progress.coStep()
                    }
                    jsonReader.endObject()
                }
    },
    ConfigImportKeyHandler("not_interested_feed_snapshots") { jsonReader, deps, state, progress ->
                if (jsonReader.peek() == JsonStreamToken.NULL) jsonReader.nextNull()
                else {
                    val mapType = JsonPreferenceStore.serializerOf<Map<String, FeedItem>>()
                    @Suppress("UNCHECKED_CAST")
                    val map: Map<String, FeedItem> = jsonReader.decode(mapType)
                    state.notInterestedFeedSnapshots.putAll(map)
                    map.values.forEach { item ->
                        collectFavoriteImageUrlsFromFeedItems(listOf(item)).forEach { url ->
                            state.importedNotInterestedFeedImageUrls.add(url)
                        }
                    }
                    progress.coStep()
                }
    },
    ConfigImportKeyHandler("read_links") { jsonReader, deps, _, progress ->
                if (jsonReader.peek() == JsonStreamToken.NULL) jsonReader.nextNull()
                else {
                    jsonReader.beginObject()
                    while (jsonReader.hasNext()) {
                        val link = jsonReader.nextName()
                        val ts = jsonReader.nextLong()
                        deps.content.readLinksDataStore.mergeLinksForImport(mapOf(link to ts))
                        progress.coStep()
                    }
                    jsonReader.endObject()
                }
    },
    ConfigImportKeyHandler("favorite_article_block_cache") { jsonReader, deps, state, progress ->
                if (jsonReader.peek() == JsonStreamToken.NULL) jsonReader.nextNull()
                else {
                    jsonReader.beginObject()
                    while (jsonReader.hasNext()) {
                        val link = jsonReader.nextName()
                        val exported: ExportedArticleBlockCacheEntry = jsonReader.decode(ExportedArticleBlockCacheEntry.serializer())
                        if (!state.isLinkInImportPackage(link)) continue
                        deps.content.feedRepository.saveArticleBlockCache(link, exported.toEntry())
                        val blocks = runCatching { ArticleBlockJson.fromJson(exported.blockJson) }.getOrNull().orEmpty()
                        state.allowedSidecarKeysFromBlockCache.addAll(
                            ArticleBlockSidecarPersistence.collectSidecarKeys(blocks),
                        )
                        progress.coStep()
                    }
                    jsonReader.endObject()
                }
    },
    ConfigImportKeyHandler("favorite_svg_sidecar_data") { jsonReader, deps, _, progress ->
                if (jsonReader.peek() == JsonStreamToken.NULL) jsonReader.nextNull()
                else {
                    val stagingDir = configImportStagingDir(deps.context, CONFIG_IMPORT_SVG_SIDECAR_STAGING)
                    jsonReader.beginObject()
                    while (jsonReader.hasNext()) {
                        val key = jsonReader.nextName()
                        val b64 = jsonReader.nextString()
                        stageConfigImportBase64(stagingDir, key, b64)
                        progress.coStep()
                    }
                    jsonReader.endObject()
                }
    },
    ConfigImportKeyHandler("svg_raster_cache_data") { jsonReader, deps, _, progress ->
                if (jsonReader.peek() == JsonStreamToken.NULL) jsonReader.nextNull()
                else {
                    val rasterCache = deps.content.feedRepository.svgRasterCache()
                    jsonReader.beginObject()
                    while (jsonReader.hasNext()) {
                        val key = jsonReader.nextName()
                        val b64 = jsonReader.nextString()
                        runCatching {
                            val bytes = Base64.decode(b64, Base64.NO_WRAP)
                            if (bytes.isNotEmpty()) rasterCache.importEntry(key, bytes)
                        }
                        progress.coStep()
                    }
                    jsonReader.endObject()
                }
    },
    ConfigImportKeyHandler("favorite_video_cover_cache") { jsonReader, deps, state, progress ->
                if (jsonReader.peek() == JsonStreamToken.NULL) jsonReader.nextNull()
                else {
                    jsonReader.beginObject()
                    while (jsonReader.hasNext()) {
                        val link = jsonReader.nextName()
                        val exported: ExportedVideoCoverCacheEntry = jsonReader.decode(ExportedVideoCoverCacheEntry.serializer())
                        if (!state.isLinkInImportPackage(link)) continue
                        deps.content.feedRepository.saveArticleVideoCoverCache(link, exported.toEntry())
                        exported.covers.forEach { cover ->
                            state.allowedVideoCoverDiskKeysFromImport += ArticleVideoCoverCacheKeys.diskKey(
                                link,
                                cover.blockKey,
                                cover.coverUrl,
                            )
                        }
                        progress.coStep()
                    }
                    jsonReader.endObject()
                }
    },
    ConfigImportKeyHandler("video_cover_image_cache_data") { jsonReader, deps, _, progress ->
                if (jsonReader.peek() == JsonStreamToken.NULL) jsonReader.nextNull()
                else {
                    val stagingDir = configImportStagingDir(deps.context, CONFIG_IMPORT_VIDEO_COVER_IMAGE_STAGING)
                    jsonReader.beginObject()
                    while (jsonReader.hasNext()) {
                        val diskKey = jsonReader.nextName()
                        val b64 = jsonReader.nextString()
                        stageConfigImportBase64(stagingDir, diskKey, b64)
                        progress.coStep()
                    }
                    jsonReader.endObject()
                }
    },
)
