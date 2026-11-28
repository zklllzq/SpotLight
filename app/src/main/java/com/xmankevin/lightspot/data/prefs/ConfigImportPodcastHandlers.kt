package com.xmankevin.lightspot.data.prefs

import com.xmankevin.lightspot.data.json.stream.JsonStreamToken
import com.xmankevin.lightspot.data.json.stream.decode

/** 播客类 store：设置 / 模型选择 / 火山 key / 收藏播客 / 播客音频 Base64。 */
internal val configImportPodcastHandlers: List<ConfigImportKeyHandler> = listOf(
    ConfigImportKeyHandler("podcast_settings") { jsonReader, deps, state, _ ->
        state.importedPodcastSettings = jsonReader.decode(ExportedPodcastSettings.serializer())
    },
    ConfigImportKeyHandler("model_choice_podcast") { jsonReader, _, state, _ ->
        state.importedModelChoicePodcast = jsonReader.nextString()
    },
    ConfigImportKeyHandler("model_choice_podcast_tts") { jsonReader, _, state, _ ->
        state.importedModelChoicePodcastTts = jsonReader.nextString()
    },
    ConfigImportKeyHandler("volc_engine_api_key") { jsonReader, _, state, _ ->
        state.importedVolcEngineApiKey = jsonReader.nextString()
    },
    ConfigImportKeyHandler("volc_engine_app_id") { jsonReader, _, state, _ ->
        state.importedVolcEngineAppId = jsonReader.nextString()
    },
    ConfigImportKeyHandler("volc_engine_access_key") { jsonReader, _, state, _ ->
        state.importedVolcEngineAccessKey = jsonReader.nextString()
    },
    ConfigImportKeyHandler("volc_engine_instance_id") { jsonReader, _, state, _ ->
        state.importedVolcEngineInstanceId = jsonReader.nextString()
    },
    ConfigImportKeyHandler("favorite_podcasts") { jsonReader, deps, state, progress ->
                if (jsonReader.peek() == JsonStreamToken.NULL) {
                    jsonReader.nextNull()
                } else {
                    jsonReader.beginArray()
                    while (jsonReader.hasNext()) {
                        val entry: PodcastEntry = jsonReader.decode(PodcastEntry.serializer())
                        deps.podcast.podcastDataStore.save(entry)
                        entry.audioFilePath?.takeIf { it.isNotBlank() }?.let { rel ->
                            state.importedFavoritePodcastAudioPaths[entry.id] = rel
                        }
                        progress.coStep()
                    }
                    jsonReader.endArray()
                }
    },
    ConfigImportKeyHandler("podcast_audio_b64") { jsonReader, deps, state, progress ->
                if (jsonReader.peek() == JsonStreamToken.NULL) {
                    jsonReader.nextNull()
                } else {
                    val stagingDir = configImportStagingDir(deps.context, CONFIG_IMPORT_PODCAST_AUDIO_STAGING)
                    jsonReader.beginObject()
                    while (jsonReader.hasNext()) {
                        val id = jsonReader.nextName()
                        val b64 = jsonReader.nextString()
                        stageConfigImportBase64(stagingDir, id, b64)
                        state.stagedPodcastAudioIds.add(id)
                        progress.coStep()
                    }
                    jsonReader.endObject()
                }
    },
)
