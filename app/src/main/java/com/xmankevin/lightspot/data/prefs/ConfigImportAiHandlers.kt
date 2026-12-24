package com.xmankevin.lightspot.data.prefs

import com.xmankevin.lightspot.data.json.stream.JsonStreamToken
import com.xmankevin.lightspot.data.json.stream.decode
import com.xmankevin.lightspot.data.insight.anomaly.AnomalyAlert
import com.xmankevin.lightspot.data.insight.store.ArticleInsight
import com.xmankevin.lightspot.data.llm.InferenceTaskRecord
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.prefs.core.JsonPreferenceStore

/** AI 类 store：云端 key / 主题分类 / 端侧设置 / 速览 / 向量 / 分流 / 画像 / 推理历史。 */
internal val configImportAiHandlers: List<ConfigImportKeyHandler> = listOf(
    ConfigImportKeyHandler("deepseek_api_key") { jsonReader, _, state, _ ->
        state.deepseekApiKey = jsonReader.nextString()
    },
    ConfigImportKeyHandler("tag_to_topic") { jsonReader, _, state, _ ->
                if (jsonReader.peek() == JsonStreamToken.NULL) {
                    jsonReader.nextNull()
                } else {
                    jsonReader.beginObject()
                    while (jsonReader.hasNext()) {
                        state.importedTagToTopicMap[jsonReader.nextName()] = jsonReader.nextString()
                    }
                    jsonReader.endObject()
                }
    },
    ConfigImportKeyHandler("custom_topics") { jsonReader, _, state, _ ->
                if (jsonReader.peek() == JsonStreamToken.NULL) {
                    jsonReader.nextNull()
                } else {
                    jsonReader.beginArray()
                    while (jsonReader.hasNext()) {
                        state.importedCustomTopicsSet.add(jsonReader.nextString())
                    }
                    jsonReader.endArray()
                }
    },
    ConfigImportKeyHandler("hidden_tags") { jsonReader, _, state, _ ->
                if (jsonReader.peek() == JsonStreamToken.NULL) {
                    jsonReader.nextNull()
                } else {
                    jsonReader.beginArray()
                    while (jsonReader.hasNext()) {
                        state.importedHiddenTagsSet.add(jsonReader.nextString())
                    }
                    jsonReader.endArray()
                }
    },
    ConfigImportKeyHandler("tag_rename_aliases") { jsonReader, _, state, _ ->
                if (jsonReader.peek() == JsonStreamToken.NULL) {
                    jsonReader.nextNull()
                } else {
                    jsonReader.beginObject()
                    while (jsonReader.hasNext()) {
                        state.importedTagRenameAliasesMap[jsonReader.nextName()] = jsonReader.nextString()
                    }
                    jsonReader.endObject()
                }
    },
    ConfigImportKeyHandler("llm_settings") { jsonReader, deps, state, _ ->
        state.importedLlmSettings = jsonReader.decode(ExportedLlmSettings.serializer())
    },
    ConfigImportKeyHandler("vector_store_dim") { jsonReader, _, state, _ ->
        state.importedVectorStoreDim = jsonReader.nextInt()
    },
    ConfigImportKeyHandler("not_interested_vector_store_dim") { jsonReader, _, _, _ ->
        if (jsonReader.peek() == JsonStreamToken.NULL) jsonReader.nextNull() else jsonReader.nextInt()
    },
    ConfigImportKeyHandler("not_interested_vector_store_entries") { jsonReader, deps, _, progress ->
                if (jsonReader.peek() == JsonStreamToken.NULL) {
                    jsonReader.nextNull()
                } else {
                    val niStore = deps.ai.notInterestedVectorStore
                    jsonReader.beginObject()
                    while (jsonReader.hasNext()) {
                        val link = jsonReader.nextName()
                        jsonReader.beginArray()
                        val floats = mutableListOf<Float>()
                        while (jsonReader.hasNext()) {
                            floats.add(jsonReader.nextDouble().toFloat())
                        }
                        jsonReader.endArray()
                        if (niStore != null && niStore.isAvailable() && floats.isNotEmpty()) {
                            val arr = FloatArray(floats.size) { floats[it] }
                            niStore.insert(link, arr)
                        }
                        progress.coStep()
                    }
                    jsonReader.endObject()
                }
    },
    ConfigImportKeyHandler("vector_store_entries") { jsonReader, deps, _, progress ->
                if (jsonReader.peek() == JsonStreamToken.NULL) {
                    jsonReader.nextNull()
                } else {
                    val vectorStore = deps.ai.vectorStore
                    val vectorStoreReady = vectorStore != null && vectorStore.isAvailable()
                    jsonReader.beginObject()
                    while (jsonReader.hasNext()) {
                        val link = jsonReader.nextName()
                        jsonReader.beginArray()
                        val floats = mutableListOf<Float>()
                        while (jsonReader.hasNext()) {
                            floats.add(jsonReader.nextDouble().toFloat())
                        }
                        jsonReader.endArray()
                        if (vectorStoreReady && floats.isNotEmpty()) {
                            val arr = FloatArray(floats.size) { floats[it] }
                            vectorStore.insert(link, arr)
                        }
                        progress.coStep()
                    }
                    jsonReader.endObject()
                }
    },
    ConfigImportKeyHandler("vectorized_links") { jsonReader, deps, _, progress ->
                if (jsonReader.peek() == JsonStreamToken.NULL) jsonReader.nextNull()
                else {
                    jsonReader.beginArray()
                    val batch = mutableSetOf<String>()
                    while (jsonReader.hasNext()) {
                        batch.add(jsonReader.nextString())
                        if (batch.size >= 128) {
                            deps.ai.vectorizedLinksDataStore?.addVectorized(batch)
                            batch.clear()
                            progress.coStep()
                        }
                    }
                    jsonReader.endArray()
                    if (batch.isNotEmpty()) deps.ai.vectorizedLinksDataStore?.addVectorized(batch)
                }
    },
    ConfigImportKeyHandler("enhanced_links") { jsonReader, deps, _, progress ->
                if (jsonReader.peek() == JsonStreamToken.NULL) jsonReader.nextNull()
                else {
                    jsonReader.beginArray()
                    val batch = mutableSetOf<String>()
                    while (jsonReader.hasNext()) {
                        batch.add(jsonReader.nextString())
                        if (batch.size >= 128) {
                            deps.ai.vectorizedLinksDataStore?.addEnhancedLinks(batch)
                            batch.clear()
                            progress.coStep()
                        }
                    }
                    jsonReader.endArray()
                    if (batch.isNotEmpty()) deps.ai.vectorizedLinksDataStore?.addEnhancedLinks(batch)
                }
    },
    ConfigImportKeyHandler("article_insights") { jsonReader, deps, _, progress ->
                if (jsonReader.peek() == JsonStreamToken.NULL) {
                    jsonReader.nextNull()
                } else {
                    jsonReader.beginObject()
                    while (jsonReader.hasNext()) {
                        val link = jsonReader.nextName()
                        val insight: ArticleInsight = jsonReader.decode(ArticleInsight.serializer())
                        if (link.isNotBlank()) {
                            deps.ai.articleInsightDataStore.mergeImported(mapOf(link to insight))
                        }
                        progress.coStep()
                    }
                    jsonReader.endObject()
                }
    },
    ConfigImportKeyHandler("inbox_triage") { jsonReader, deps, state, progress ->
                if (jsonReader.peek() == JsonStreamToken.NULL) jsonReader.nextNull()
                else {
                    jsonReader.beginObject()
                    while (jsonReader.hasNext()) {
                        when (jsonReader.nextName()) {
                            "done_links" -> {
                                if (jsonReader.peek() == JsonStreamToken.NULL) jsonReader.nextNull()
                                else {
                                    jsonReader.beginArray()
                                    while (jsonReader.hasNext()) {
                                        state.inboxDoneLinks.add(jsonReader.nextString())
                                    }
                                    jsonReader.endArray()
                                }
                            }
                            "buckets" -> {
                                if (jsonReader.peek() == JsonStreamToken.NULL) jsonReader.nextNull()
                                else {
                                    val feedListType = JsonPreferenceStore.serializerOf<List<FeedItem>>()
                                    jsonReader.beginObject()
                                    while (jsonReader.hasNext()) {
                                        val bucketName = jsonReader.nextName()
                                        @Suppress("UNCHECKED_CAST")
                                        val items: List<FeedItem> = jsonReader.decode(feedListType)
                                        state.inboxBuckets[bucketName] = items
                                        progress.coStep()
                                    }
                                    jsonReader.endObject()
                                }
                            }
                            "anomaly_alerts" -> {
                                if (jsonReader.peek() == JsonStreamToken.NULL) jsonReader.nextNull()
                                else {
                                    val alertListType = JsonPreferenceStore.serializerOf<List<AnomalyAlert>>()
                                    @Suppress("UNCHECKED_CAST")
                                    val alerts: List<AnomalyAlert> = jsonReader.decode(alertListType)
                                    state.inboxAnomalyAlerts.clear()
                                    state.inboxAnomalyAlerts.addAll(alerts)
                                    progress.coStep()
                                }
                            }
                            "heap_merge_rules" -> {
                                if (jsonReader.peek() == JsonStreamToken.NULL) jsonReader.nextNull()
                                else {
                                    val type = JsonPreferenceStore.serializerOf<List<com.xmankevin.lightspot.data.insight.triage.InboxTriageHeapMergeRule>>()
                                    @Suppress("UNCHECKED_CAST")
                                    val rules: List<com.xmankevin.lightspot.data.insight.triage.InboxTriageHeapMergeRule> =
                                        jsonReader.decode(type)
                                    state.inboxHeapMergeRules = rules
                                    progress.coStep()
                                }
                            }
                            "ignored_surge_topics" -> {
                                if (jsonReader.peek() == JsonStreamToken.NULL) jsonReader.nextNull()
                                else {
                                    val type = JsonPreferenceStore.serializerOf<List<String>>()
                                    @Suppress("UNCHECKED_CAST")
                                    val topics: List<String> = jsonReader.decode(type)
                                    state.inboxIgnoredSurgeTopics = topics
                                    progress.coStep()
                                }
                            }
                            "ignored_surge_seeds" -> {
                                if (jsonReader.peek() == JsonStreamToken.NULL) jsonReader.nextNull()
                                else {
                                    val type = JsonPreferenceStore.serializerOf<Map<String, String>>()
                                    @Suppress("UNCHECKED_CAST")
                                    val seeds: Map<String, String> = jsonReader.decode(type)
                                    state.inboxIgnoredSurgeSeeds = seeds
                                    progress.coStep()
                                }
                            }
                            "followed_heap_titles" -> {
                                if (jsonReader.peek() == JsonStreamToken.NULL) jsonReader.nextNull()
                                else {
                                    val type = JsonPreferenceStore.serializerOf<List<String>>()
                                    @Suppress("UNCHECKED_CAST")
                                    val titles: List<String> = jsonReader.decode(type)
                                    state.inboxFollowedHeapTitles = titles
                                    progress.coStep()
                                }
                            }
                            "member_placements" -> {
                                if (jsonReader.peek() == JsonStreamToken.NULL) jsonReader.nextNull()
                                else {
                                    val type = JsonPreferenceStore.serializerOf<List<com.xmankevin.lightspot.data.insight.triage.InboxTriageMemberPlacement>>()
                                    @Suppress("UNCHECKED_CAST")
                                    val placements: List<com.xmankevin.lightspot.data.insight.triage.InboxTriageMemberPlacement> =
                                        jsonReader.decode(type)
                                    state.inboxMemberPlacements = placements
                                    progress.coStep()
                                }
                            }
                            "locked_heap_titles" -> {
                                if (jsonReader.peek() == JsonStreamToken.NULL) jsonReader.nextNull()
                                else {
                                    val type = JsonPreferenceStore.serializerOf<List<com.xmankevin.lightspot.data.insight.triage.InboxTriageLockedHeapTitle>>()
                                    @Suppress("UNCHECKED_CAST")
                                    val locks: List<com.xmankevin.lightspot.data.insight.triage.InboxTriageLockedHeapTitle> =
                                        jsonReader.decode(type)
                                    state.inboxLockedHeapTitles = locks
                                    progress.coStep()
                                }
                            }
                            "heaps" -> {
                                if (jsonReader.peek() == JsonStreamToken.NULL) jsonReader.nextNull()
                                else {
                                    state.inboxHeaps = jsonReader.decode(JsonPreferenceStore.serializerOf<List<InboxTriageHeapRecord>>())
                                    progress.coStep()
                                }
                            }
                            "home_list_mode" -> {
                                if (jsonReader.peek() == JsonStreamToken.NULL) jsonReader.nextNull()
                                else state.inboxListMode = jsonReader.nextString()
                            }
                            "label_by_link" -> {
                                if (jsonReader.peek() == JsonStreamToken.NULL) jsonReader.nextNull()
                                else {
                                    state.inboxLabelByLink = jsonReader.decode(JsonPreferenceStore.serializerOf<Map<String, String>>())
                                    progress.coStep()
                                }
                            }
                            else -> jsonReader.skipValue()
                        }
                    }
                    jsonReader.endObject()
                }
    },
    ConfigImportKeyHandler("ai_user_profile") { jsonReader, deps, state, _ ->
                if (jsonReader.peek() == JsonStreamToken.NULL) jsonReader.nextNull()
                else state.importedAiUserProfile = jsonReader.decode(ExportedAiUserProfile.serializer())
    },
    ConfigImportKeyHandler("ai_profile_refresh_settings") { jsonReader, deps, state, _ ->
                if (jsonReader.peek() == JsonStreamToken.NULL) jsonReader.nextNull()
                else {
                    state.importedAiProfileRefreshSettings =
                        jsonReader.decode(ExportedAiProfileRefreshSettings.serializer())
                }
    },
    ConfigImportKeyHandler("inference_task_history") { jsonReader, deps, _, progress ->
                if (jsonReader.peek() == JsonStreamToken.NULL) jsonReader.nextNull()
                else {
                    jsonReader.beginArray()
                    while (jsonReader.hasNext()) {
                        val record: InferenceTaskRecord = jsonReader.decode(InferenceTaskRecord.serializer())
                        deps.ai.inferenceTaskHistoryDataStore?.mergeOneForImport(record)
                        progress.coStep()
                    }
                    jsonReader.endArray()
                }
    },
)
