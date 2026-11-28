package com.xmankevin.lightspot.util.audio
import android.media.MediaCodec
import android.media.MediaFormat
import android.os.Build
import android.util.Log
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * PCM 音频编码工具：将原始 PCM 数据编码为各种格式。
 * 默认输入格式：24kHz 16-bit 单声道 PCM（与端侧 TTS 输出匹配）。
 */
object AudioEncoder {
    private const val TAG = "AudioEncoder"
    const val DEFAULT_SAMPLE_RATE = 24000
    private const val DEFAULT_CHANNELS = 1
    private const val DEFAULT_BIT_DEPTH = 16
    const val DEFAULT_AAC_BIT_RATE = 128_000
    const val HARDWARE_AAC_CODEC_NAME = "c2.qti.aac.hw.encoder"
    const val XHE_AAC_CODEC_NAME = "c2.android.xheaac.encoder"

    enum class AacCodecFamily {
        Aac,
        XHeAac,
    }

    data class AacEncoderConfig(
        val sampleRate: Int = DEFAULT_SAMPLE_RATE,
        val channels: Int = DEFAULT_CHANNELS,
        val bitRate: Int = DEFAULT_AAC_BIT_RATE,
        val codecName: String,
        val usedHardware: Boolean,
        val codecFamily: AacCodecFamily = AacCodecFamily.Aac,
        val duplicateMonoToStereo: Boolean = false,
        val fallbackReason: String? = null,
    )

    data class EncodeResult(
        val success: Boolean,
        val codecName: String,
        val channels: Int,
        val usedHardware: Boolean,
        val fallbackReason: String? = null,
        val encodedMonoPcmBytes: Long = 0L,
        /** 写入 muxer 的 AAC 帧数（每帧 1024 采样）。0 表示无输出。 */
        val outFrames: Long = 0L,
        /** 最后一帧的 PTS（us）。结合帧数可核对音频时间轴是否连续。 */
        val lastPtsUs: Long = 0L,
    ) {
        fun toDetailString(): String =
            buildString {
                append("codec=$codecName")
                append(";channels=$channels")
                append(";hw=$usedHardware")
                if (outFrames > 0L) {
                    append(";frames=$outFrames")
                    append(";audioMs=${lastPtsUs / 1000L}")
                }
                fallbackReason?.takeIf { it.isNotBlank() }?.let { append(";fallback=$it") }
            }
    }

    /**
     * SDK 37+ 且 useHardware：xHE-AAC → QTI HW AAC → 软件 AAC；码率固定 [DEFAULT_AAC_BIT_RATE]。
     */
    internal fun encoderPreferenceOrderForSdk(sdkInt: Int, useHardware: Boolean): List<String> {
        if (!useHardware) return listOf(MediaFormat.MIMETYPE_AUDIO_AAC)
        val order = mutableListOf<String>()
        if (sdkInt >= 37) order += XHE_AAC_CODEC_NAME
        order += HARDWARE_AAC_CODEC_NAME
        order += MediaFormat.MIMETYPE_AUDIO_AAC
        return order
    }

    private fun probeCodec(codecName: String): Boolean = try {
        val codec = MediaCodec.createByCodecName(codecName)
        codec.release()
        true
    } catch (_: Exception) {
        false
    }

    /**
     * 解析 AAC 编码器：优先 xHE-AAC（API 37+）→ 硬件 QTI → 软件单声道。
     */
    fun resolveAacEncoder(useHardware: Boolean): AacEncoderConfig {
        if (!useHardware) {
            return AacEncoderConfig(
                codecName = MediaFormat.MIMETYPE_AUDIO_AAC,
                usedHardware = false,
                channels = 1,
                duplicateMonoToStereo = false,
                codecFamily = AacCodecFamily.Aac,
            )
        }
        for (codecName in encoderPreferenceOrderForSdk(Build.VERSION.SDK_INT, useHardware = true)) {
            when (codecName) {
                XHE_AAC_CODEC_NAME -> if (probeCodec(codecName)) {
                    return AacEncoderConfig(
                        codecName = codecName,
                        usedHardware = true,
                        channels = 1,
                        duplicateMonoToStereo = false,
                        codecFamily = AacCodecFamily.XHeAac,
                    )
                }
                HARDWARE_AAC_CODEC_NAME -> if (probeCodec(codecName)) {
                    return AacEncoderConfig(
                        codecName = codecName,
                        usedHardware = true,
                        channels = 1,
                        duplicateMonoToStereo = false,
                        codecFamily = AacCodecFamily.Aac,
                    )
                }
                MediaFormat.MIMETYPE_AUDIO_AAC -> return AacEncoderConfig(
                    codecName = MediaFormat.MIMETYPE_AUDIO_AAC,
                    usedHardware = false,
                    channels = 1,
                    duplicateMonoToStereo = false,
                    codecFamily = AacCodecFamily.Aac,
                    fallbackReason = "hardware_unavailable",
                )
            }
        }
        return AacEncoderConfig(
            codecName = MediaFormat.MIMETYPE_AUDIO_AAC,
            usedHardware = false,
            channels = 1,
            duplicateMonoToStereo = false,
            codecFamily = AacCodecFamily.Aac,
            fallbackReason = "no_codec",
        )
    }

    /**
     * Encode PCM to M4A/AAC using MediaCodec + MediaMuxer.
     * @param pcmData raw PCM bytes (16-bit LE mono)
     * @param outputFile destination .m4a file
     * @param sampleRate sample rate in Hz
     * @return true if successful
     */
    data class StreamingEncoderHandle(
        val encoder: StreamingM4aEncoder,
        val config: AacEncoderConfig,
        /** configure/start 阶段从硬件回退到软件时为 true */
        val runtimeHardwareFallback: Boolean = false,
    )

    /**
     * 打开流式编码器；硬件路径在 configure/start 失败时自动回退软件 mono。
     */
    fun openStreamingM4aEncoder(
        outputFile: File,
        useHardware: Boolean,
        sampleRate: Int = DEFAULT_SAMPLE_RATE,
        bitRate: Int = DEFAULT_AAC_BIT_RATE,
    ): StreamingEncoderHandle {
        val primary = resolveAacEncoder(useHardware).copy(sampleRate = sampleRate, bitRate = bitRate)
        if (!primary.usedHardware) {
            return StreamingEncoderHandle(StreamingM4aEncoder(outputFile, primary), primary)
        }
        return try {
            StreamingEncoderHandle(StreamingM4aEncoder(outputFile, primary), primary)
        } catch (e: Exception) {
            Log.w(TAG, "[播客] 硬件 AAC configure 失败，回退软件: ${e.message}", e)
            val fallback = resolveAacEncoder(false).copy(
                sampleRate = sampleRate,
                bitRate = bitRate,
                fallbackReason = e.message ?: "hardware_configure_failed",
            )
            StreamingEncoderHandle(
                encoder = StreamingM4aEncoder(outputFile, fallback),
                config = fallback,
                runtimeHardwareFallback = true,
            )
        }
    }

    fun encodeToM4a(
        pcmData: ByteArray,
        outputFile: File,
        sampleRate: Int = DEFAULT_SAMPLE_RATE,
        channels: Int = DEFAULT_CHANNELS,
        bitRate: Int = DEFAULT_AAC_BIT_RATE,
        useHardwareAac: Boolean = false,
    ): Boolean {
        return try {
            openStreamingM4aEncoder(outputFile, useHardwareAac, sampleRate, bitRate).encoder.use {
                it.appendPcm(pcmData)
                it.finish().success
            }
        } catch (e: Exception) {
            Log.e(TAG, "[播客] M4A 编码失败: out=${outputFile.absolutePath}", e)
            false
        }
    }

    internal fun duplicateMonoToStereo(monoPcm: ByteArray): ByteArray {
        val n = monoPcm.size / 2
        return ByteArray(monoPcm.size * 2).also { out ->
            var o = 0
            for (i in 0 until n) {
                val lo = monoPcm[i * 2]
                val hi = monoPcm[i * 2 + 1]
                out[o++] = lo
                out[o++] = hi
                out[o++] = lo
                out[o++] = hi
            }
        }
    }

    /**
     * Write PCM data as WAV file (uncompressed).
     */
    /**
     * @param duplicateMonoToStereo 为 true 时：将 16-bit LE 单声道 PCM 复制为 L=R 的立体声再写入。
     * 部分机型对单声道 WAV 经空间音频链路后输出被压成近零（听感「无声」），双声道可避免。
     */
    fun encodeToWav(
        pcmData: ByteArray,
        outputFile: File,
        sampleRate: Int = DEFAULT_SAMPLE_RATE,
        channels: Int = DEFAULT_CHANNELS,
        bitsPerSample: Int = DEFAULT_BIT_DEPTH,
        duplicateMonoToStereo: Boolean = false
    ): Boolean {
        val outChannels = when {
            duplicateMonoToStereo && channels == 1 -> 2
            else -> channels
        }
        val payload: ByteArray = if (duplicateMonoToStereo && channels == 1) {
            duplicateMonoToStereo(pcmData)
        } else {
            pcmData
        }
        Log.i(
            TAG,
            "[播客] encodeToWav: pcmBytes=${pcmData.size}, outChannels=$outChannels, payloadBytes=${payload.size}, out=${outputFile.absolutePath}"
        )
        try {
            val byteRate = sampleRate * outChannels * bitsPerSample / 8
            val blockAlign = outChannels * bitsPerSample / 8
            val dataSize = payload.size
            val totalSize = 36 + dataSize

            FileOutputStream(outputFile).use { fos ->
                val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
                    put("RIFF".toByteArray()); putInt(totalSize)
                    put("WAVE".toByteArray())
                    put("fmt ".toByteArray()); putInt(16)
                    putShort(1); putShort(outChannels.toShort())
                    putInt(sampleRate); putInt(byteRate)
                    putShort(blockAlign.toShort()); putShort(bitsPerSample.toShort())
                    put("data".toByteArray()); putInt(dataSize)
                }
                fos.write(header.array())
                fos.write(payload)
            }
            Log.i(TAG, "[播客] encodeToWav 成功: ${outputFile.absolutePath}")
            return true
        } catch (e: Exception) {
            Log.e(TAG, "[播客] WAV 编码失败: out=${outputFile.absolutePath}", e)
            return false
        }
    }

    /**
     * Calculate duration in milliseconds from PCM data.
     */
    fun pcmDurationMs(
        pcmSize: Int,
        sampleRate: Int = DEFAULT_SAMPLE_RATE,
        channels: Int = DEFAULT_CHANNELS,
        bitsPerSample: Int = DEFAULT_BIT_DEPTH
    ): Long {
        val bytesPerSample = bitsPerSample / 8
        val totalSamples = pcmSize / (channels * bytesPerSample)
        return (totalSamples.toLong() * 1000L) / sampleRate
    }

    fun pcmDurationMsFromMonoBytes(
        monoPcmBytes: Long,
        sampleRate: Int = DEFAULT_SAMPLE_RATE,
    ): Long = pcmDurationMs(monoPcmBytes.toInt().coerceAtLeast(0), sampleRate, channels = 1)
}
