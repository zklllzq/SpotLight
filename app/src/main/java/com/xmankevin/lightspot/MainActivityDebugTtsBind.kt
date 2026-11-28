package com.xmankevin.lightspot

import android.content.Context
import androidx.compose.foundation.layout.size
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import com.xmankevin.lightspot.AppContainer



internal fun bindDebugTts(context: Context) {
    val host = com.xmankevin.lightspot.cli.CliHost
    host.bind("debug.tts") { args ->
        val text = args["text"] ?: "这是一段用于自动化测试的端侧播客合成文本。"
        val speakerId = args["speakerId"] ?: "female"
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
            runCatching {
                AppContainer.aiRunners.podcast.synthesizeSpeech(text, speakerId).getOrThrow()
            }
        }
        null
    }
}
