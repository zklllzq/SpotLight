package com.xmankevin.lightspot.debug

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.util.Log
import com.xmankevin.lightspot.AppContainer
import com.xmankevin.lightspot.native.SystemTtsService
import com.xmankevin.lightspot.util.audio.AudioEncoder
import com.xmankevin.lightspot.util.video.ActiveVideoPlayerCoordinator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.io.File

/**
 * 非仪器化自动化测试用的广播接收器。
 * - [ACTION_DEBUG_TTS]：端侧播客 TTS，导出到 Download/debug_tts.m4a。
 * - [ACTION_DEBUG_SYSTEM_TTS_PREGEN]：仅走系统 [SystemTtsService]（内部为 synthesizeToFile 预生成），用于验证 OEM 引擎是否支持提前合成。
 */
class DebugTtsReceiver : BroadcastReceiver() {
    companion object {
        private const val TAG = "DebugTtsReceiver"
        const val ACTION_DEBUG_TTS = "com.xmankevin.lightspot.action.DEBUG_TTS"
        const val ACTION_DEBUG_SYSTEM_TTS_PREGEN = "com.xmankevin.lightspot.action.DEBUG_SYSTEM_TTS_PREGEN"
        const val ACTION_DEBUG_EXPORT_INFERENCE_LOG = "com.xmankevin.lightspot.action.DEBUG_EXPORT_INFERENCE_LOG"
        /** manual-qa：模拟内嵌视频 owner，配合切后台验证 ON_STOP → coordinator release。 */
        const val ACTION_QA_ARM_EMBEDDED_VIDEO = "com.xmankevin.lightspot.action.QA_ARM_EMBEDDED_VIDEO"
    }

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_DEBUG_SYSTEM_TTS_PREGEN -> onSystemTtsPregen(context, intent)
            ACTION_DEBUG_TTS -> onDebugTts(context, intent)
            ACTION_DEBUG_EXPORT_INFERENCE_LOG -> onExportInferenceLog(context)
            ACTION_QA_ARM_EMBEDDED_VIDEO -> onQaArmEmbeddedVideo()
            else -> return
        }
    }

    private fun onQaArmEmbeddedVideo() {
        ActiveVideoPlayerCoordinator.acquire("qa-manual-embedded") {
            Log.i(TAG, "QA_EMBEDDED_VIDEO_RELEASE_CALLBACK")
        }
        Log.i(TAG, "QA_EMBEDDED_VIDEO_ARMED")
    }

    private fun onExportInferenceLog(context: Context) {
        CoroutineScope(Dispatchers.IO).launch {
            val result = DebugSessionZipExporter.exportRecent24h(context.applicationContext)
            if (result.ok) {
                Log.i(TAG, "DEBUG_EXPORT_INFERENCE_LOG_OK file=${result.fileName} ${result.message}")
            } else {
                Log.w(TAG, "DEBUG_EXPORT_INFERENCE_LOG_FAIL ${result.message}")
            }
        }
    }

    private fun onSystemTtsPregen(context: Context, intent: Intent) {
        val text = intent.getStringExtra("text") ?: "系统TTS预生成测试，中文短句。"
        val appCtx = context.applicationContext
        val preferred = Settings.Secure.getString(appCtx.contentResolver, "tts_default_synth")?.trim().orEmpty()
        Log.i(TAG, "收到 DEBUG_SYSTEM_TTS_PREGEN: tts_default_synth=$preferred text.len=${text.length}")
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val result = SystemTtsService.synthesize(appCtx, text, speedMultiplier = 1.0f)
                if (result != null) {
                    Log.i(
                        TAG,
                        "SYSTEM_TTS_PREGEN_OK pcmBytes=${result.pcm.size} sampleRate=${result.sampleRate} " +
                            "(synthesizeToFile 路径成功，引擎与设置一致见 SystemTtsService / tts_default_synth)",
                    )
                } else {
                    Log.e(
                        TAG,
                        "SYSTEM_TTS_PREGEN_FAIL result=null (init/synthesizeToFile/读 WAV 失败，详见 SystemTtsService 日志)",
                    )
                }
            } catch (e: Exception) {
                Log.e(TAG, "SYSTEM_TTS_PREGEN_FAIL exception", e)
            }
        }
    }

    private fun onDebugTts(context: Context, intent: Intent) {
        val text = intent.getStringExtra("text") ?: "这是一段用于自动化测试的端侧播客合成文本。"
        val speakerId = intent.getStringExtra("speakerId") ?: "female"

        Log.i(TAG, "收到 DEBUG_TTS 广播: text=$text, speakerId=$speakerId")

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val runner = AppContainer.aiRunners.podcast
                Log.i(TAG, "开始端侧合成...")
                val result = runner.synthesizeSpeech(text, speakerId).getOrThrow()

                val pcm = result.pcm
                val sampleRate = result.sampleRate
                Log.i(TAG, "合成成功: pcmBytes=${pcm.size}, sampleRate=$sampleRate")

                val downloadDir = android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_DOWNLOADS)
                val m4aFile = File(downloadDir, "debug_tts.m4a")

                Log.i(TAG, "开始编码 M4A: ${m4aFile.absolutePath}")
                val ok = AudioEncoder.encodeToM4a(pcm, m4aFile, sampleRate = sampleRate)

                if (ok) {
                    Log.i(TAG, "DEBUG_TTS_SUCCESS: ${m4aFile.absolutePath}")
                } else {
                    Log.e(TAG, "DEBUG_TTS_FAILED: 编码 M4A 失败")
                }
            } catch (e: Exception) {
                Log.e(TAG, "DEBUG_TTS_FAILED: 异常", e)
            }
        }
    }
}
