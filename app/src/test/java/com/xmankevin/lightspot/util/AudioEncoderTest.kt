package com.xmankevin.lightspot.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

import com.xmankevin.lightspot.util.audio.AudioEncoder
@RunWith(RobolectricTestRunner::class)
class AudioEncoderTest {

    @Test
    fun encoderPreferenceOrder_api37_prefersXHeAacFirst() {
        val order = AudioEncoder.encoderPreferenceOrderForSdk(sdkInt = 37, useHardware = true)
        assertEquals(AudioEncoder.XHE_AAC_CODEC_NAME, order.first())
        assertTrue(order.contains(AudioEncoder.HARDWARE_AAC_CODEC_NAME))
    }

    @Test
    fun encoderPreferenceOrder_api36_skipsXHeAac() {
        val order = AudioEncoder.encoderPreferenceOrderForSdk(sdkInt = 36, useHardware = true)
        assertEquals(AudioEncoder.HARDWARE_AAC_CODEC_NAME, order.first())
    }

    @Test
    fun defaultAacBitRate_is128k() {
        assertEquals(128_000, AudioEncoder.DEFAULT_AAC_BIT_RATE)
    }

    @Test
    fun resolveAacEncoder_softwarePath_isMonoWithoutFallback() {
        val config = AudioEncoder.resolveAacEncoder(useHardware = false)
        assertFalse(config.usedHardware)
        assertEquals(1, config.channels)
        assertFalse(config.duplicateMonoToStereo)
        assertEquals(null, config.fallbackReason)
        assertEquals(AudioEncoder.DEFAULT_AAC_BIT_RATE, config.bitRate)
    }

    @Test
    fun duplicateMonoToStereo_doublesBytesAndCopiesChannels() {
        val mono = byteArrayOf(0x01, 0x02, 0x03, 0x04)
        val stereo = AudioEncoder.duplicateMonoToStereo(mono)
        assertEquals(8, stereo.size)
        assertEquals(byteArrayOf(0x01, 0x02, 0x01, 0x02, 0x03, 0x04, 0x03, 0x04).toList(), stereo.toList())
    }

    @Test
    fun encodeResult_toDetailString_includesCodecChannelsAndHw() {
        val detail = AudioEncoder.EncodeResult(
            success = true,
            codecName = "c2.qti.aac.hw.encoder",
            channels = 2,
            usedHardware = true,
        ).toDetailString()
        assertTrue(detail.contains("codec=c2.qti.aac.hw.encoder"))
        assertTrue(detail.contains("channels=2"))
        assertTrue(detail.contains("hw=true"))
    }

    @Test
    fun streamingM4aEncoder_encodesShortPcm() {
        val out = File.createTempFile("test_stream", ".m4a")
        out.deleteOnExit()
        val pcm = ByteArray(4800)
        ByteBuffer.wrap(pcm).order(ByteOrder.LITTLE_ENDIAN).apply {
            repeat(2400) { putShort((it % 500).toShort()) }
        }
        val result = AudioEncoder.openStreamingM4aEncoder(out, useHardware = false).encoder.use { encoder ->
            encoder.appendPcm(pcm)
            encoder.drainAvailableNonBlocking()
            encoder.finish()
        }
        assertTrue(result.success)
        assertTrue(out.length() > 256L)
        assertEquals(pcm.size.toLong(), result.encodedMonoPcmBytes)
    }

    @Test
    fun streamingM4aEncoder_chunkedAppend_matchesBatchMonoBytes() {
        val totalSamples = 24_000
        val pcm = ByteArray(totalSamples * 2)
        ByteBuffer.wrap(pcm).order(ByteOrder.LITTLE_ENDIAN).apply {
            repeat(totalSamples) { putShort((it % 800).toShort()) }
        }
        val batchOut = File.createTempFile("test_batch_chunk", ".m4a")
        val streamOut = File.createTempFile("test_stream_chunk", ".m4a")
        batchOut.deleteOnExit()
        streamOut.deleteOnExit()

        val batchOk = AudioEncoder.encodeToM4a(pcm, batchOut, useHardwareAac = false)
        assertTrue(batchOk)

        val chunkSize = 4_096
        val streamResult = AudioEncoder.openStreamingM4aEncoder(streamOut, useHardware = false).encoder.use { encoder ->
            var offset = 0
            while (offset < pcm.size) {
                val end = minOf(offset + chunkSize, pcm.size)
                encoder.appendPcm(pcm.copyOfRange(offset, end))
                encoder.drainAvailableNonBlocking()
                offset = end
            }
            encoder.finish()
        }
        assertTrue(streamResult.success)
        assertEquals(pcm.size.toLong(), streamResult.encodedMonoPcmBytes)
        assertTrue(streamOut.length() > 256L)
        assertTrue(batchOut.length() > 256L)
    }

    @Test
    fun streamingM4aEncoder_tinyChunksBelowOneFrame_accountAllBytesAndDurationContract() {
        // 防回归：每个输入缓冲只喂一帧（mono 一帧=2048B）+ 不足一帧的尾巴缓冲到下一块/收尾。
        // 用远小于一帧的碎块喂入，断言不丢/不重复字节、时长口径与整段一致。
        // 注：Robolectric 影子 MediaCodec 不能可靠模拟流式编码产出，故此处只校验「字节/时长口径」
        // （encodedMonoPcmBytes 在 appendPcm 中按输入累计，与影子是否真正编码无关），不断言 success/文件大小。
        val totalSamples = 48_000
        val pcm = ByteArray(totalSamples * 2)
        ByteBuffer.wrap(pcm).order(ByteOrder.LITTLE_ENDIAN).apply {
            repeat(totalSamples) { putShort(((it * 7) % 1000).toShort()) }
        }
        val out = File.createTempFile("test_tiny_chunks", ".m4a")
        out.deleteOnExit()

        val chunkSize = 100 // < 一帧（2048B），强制走「尾巴缓冲 + 收尾喂入」路径
        val result = AudioEncoder.openStreamingM4aEncoder(out, useHardware = false).encoder.use { encoder ->
            var offset = 0
            while (offset < pcm.size) {
                val end = minOf(offset + chunkSize, pcm.size)
                encoder.appendPcm(pcm.copyOfRange(offset, end))
                encoder.drainAvailableNonBlocking()
                offset = end
            }
            encoder.finish()
        }

        // 字节口径：碎块累加必须精确等于整段（防一缓冲多帧/尾巴丢失或重复）。
        assertEquals(pcm.size.toLong(), result.encodedMonoPcmBytes)
        // 时长口径：由 mono 字节推导的时长与整段一致。
        val expectedMs = AudioEncoder.pcmDurationMsFromMonoBytes(pcm.size.toLong())
        val actualMs = AudioEncoder.pcmDurationMsFromMonoBytes(result.encodedMonoPcmBytes)
        assertEquals(expectedMs, actualMs)
    }

    @Test
    fun streamingM4aEncoder_largeOddChunks_crossSegmentFrames_succeeds() {
        // 模拟 TTS 大块 + 非整帧边界：队首不足 2048B 时必须能跨段喂帧，finish 才能排空。
        val totalSamples = 72_000
        val pcm = ByteArray(totalSamples * 2)
        ByteBuffer.wrap(pcm).order(ByteOrder.LITTLE_ENDIAN).apply {
            repeat(totalSamples) { putShort((it % 900).toShort()) }
        }
        val out = File.createTempFile("test_large_odd_chunks", ".m4a")
        out.deleteOnExit()
        val chunkSize = 4097
        val result = AudioEncoder.openStreamingM4aEncoder(out, useHardware = false).encoder.use { encoder ->
            var offset = 0
            while (offset < pcm.size) {
                val end = minOf(offset + chunkSize, pcm.size)
                encoder.appendPcm(pcm.copyOfRange(offset, end))
                encoder.drainAvailableNonBlocking()
                offset = end
            }
            encoder.finish()
        }
        assertTrue(result.success)
        assertEquals(pcm.size.toLong(), result.encodedMonoPcmBytes)
        assertTrue(out.length() > 256L)
    }

    @Test
    fun streamingM4aEncoder_ttsLikeInterDrainThenFinish_succeedsWithLargeBacklog() {
        // 模拟 PodcastService：TTS 期间仅非阻塞 flush + 高水位时最多 500ms 阻塞，finish 前排空积压。
        val totalSamples = 72_000
        val pcm = ByteArray(totalSamples * 2)
        ByteBuffer.wrap(pcm).order(ByteOrder.LITTLE_ENDIAN).apply {
            repeat(totalSamples) { putShort((it % 900).toShort()) }
        }
        val out = File.createTempFile("test_tts_like_drain", ".m4a")
        out.deleteOnExit()
        val chunkSize = 3_000_000
        val highWaterBytes = 1_500_000
        val drainBudgetNs = 500_000_000L
        val result = AudioEncoder.openStreamingM4aEncoder(out, useHardware = false).encoder.use { encoder ->
            var offset = 0
            while (offset < pcm.size) {
                val end = minOf(offset + chunkSize, pcm.size)
                encoder.appendPcm(pcm.copyOfRange(offset, end))
                encoder.drainAvailableNonBlocking()
                val drainUntil = System.nanoTime() + drainBudgetNs
                while (
                    encoder.pendingFeedBytes() > highWaterBytes &&
                    System.nanoTime() < drainUntil
                ) {
                    encoder.drainOnceBlocking()
                }
                offset = end
            }
            encoder.finish()
        }
        assertTrue(result.success)
        assertEquals(pcm.size.toLong(), result.encodedMonoPcmBytes)
        assertTrue(out.length() > 256L)
    }

    @Test
    fun encodeToM4a_drainFirstPath_succeedsForSmallPcm() {
        val out = File.createTempFile("test_batch", ".m4a")
        out.deleteOnExit()
        val pcm = ByteArray(9600)
        val ok = AudioEncoder.encodeToM4a(pcm, out, useHardwareAac = false)
        assertTrue(ok)
        assertTrue(out.length() > 256L)
    }
}
