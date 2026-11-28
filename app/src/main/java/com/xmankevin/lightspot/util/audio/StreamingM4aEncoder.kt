package com.xmankevin.lightspot.util.audio

import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.os.Build
import android.util.Log
import java.io.File

private const val TAG = "AudioEncoder"

/**
 * 流式 M4A 编码器：drain-first 主循环，仅 Consumer 线程调用 [appendPcm]/[finish]。
 */
class StreamingM4aEncoder(
    private val outputFile: File,
    private val config: AudioEncoder.AacEncoderConfig,
) : AutoCloseable {
    private data class FeedSegment(val data: ByteArray, var offset: Int = 0)

    private var codec: MediaCodec? = null
    private var muxer: MediaMuxer? = null
    private var trackIndex = -1
    private var muxerStarted = false
    /** 待喂入编码器的 PCM 段（按序），避免 partial 尾巴与整块 merge 导致 OOM。 */
    private val feedQueue = ArrayDeque<FeedSegment>()
    private var inputDone = false
    private var outputDone = false
    private var eosSignaled = false
    private var encodedMonoPcmBytes = 0L
    private var presentationTimeUs = 0L
    private var outFrameCount = 0L
    private var lastOutPtsUs = 0L
    private var finalizedOk = false
    private var closed = false
    private val actualCodecName: String
    private val bytesPerSampleFrame = config.channels * 2
    /** AAC-LC 每帧 1024 采样；非 EOS 时按整帧喂 PCM，硬件路径更稳。 */
    private val inputFrameBytes = 1024 * bytesPerSampleFrame
    private val finishOutputTimeoutUs = 10_000L
    private val finishInputTimeoutUs = 10_000L
    /** finish 排空 feed 时 codec 无进展，加长单次输出 dequeue（us）。 */
    private val stallRecoveryOutputTimeoutUs = 100_000L
    private val appendInputRetryTimeoutUs = 2_000L
    /** finish 阻塞排空的连续无进展上限（仅 EOS 已发、队列已空、等 codec 输出时生效）。 */
    private val finishMaxIdleRounds = 3000
    /** 队列仍有 PCM 时的排空停滞上限（墙钟）；TTS 已结束，仅 consumer 线程，不影响 TTS 轮间耗时。 */
    private val finishPendingFeedStallNs = 300_000_000_000L
    /** append 后非阻塞泵的最大轮次（仅 flush 已就绪帧，不阻塞 TTS）。 */
    private val appendPumpMaxRounds = 48

    init {
        actualCodecName = createCodec()
        Log.i(
            TAG,
            "[播客] StreamingM4aEncoder: codec=$actualCodecName, channels=${config.channels}, " +
                "hw=${config.usedHardware}, out=${outputFile.absolutePath}",
        )
    }

    private fun createCodec(): String {
        val format = MediaFormat.createAudioFormat(
            MediaFormat.MIMETYPE_AUDIO_AAC,
            config.sampleRate,
            config.channels,
        ).apply {
            setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
            setInteger(MediaFormat.KEY_BIT_RATE, config.bitRate)
            setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 65536)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                setInteger(MediaFormat.KEY_PCM_ENCODING, AudioFormat.ENCODING_PCM_16BIT)
            }
        }
        var newCodec: MediaCodec? = null
        var newMuxer: MediaMuxer? = null
        try {
            newCodec = if (config.codecName == MediaFormat.MIMETYPE_AUDIO_AAC) {
                MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
            } else {
                MediaCodec.createByCodecName(config.codecName)
            }
            newCodec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            newCodec.start()
            newMuxer = MediaMuxer(outputFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            codec = newCodec
            muxer = newMuxer
            // 平台 stub 把 getName() 标为非空，但部分实现（如测试影子）会返回 null，故用可空兜底。
            val resolvedName: String? = newCodec.name
            return resolvedName ?: config.codecName
        } catch (e: Exception) {
            // 关键：configure/start/MediaMuxer 任一失败时必须释放已创建的 native 编解码器，
            // 否则实例泄漏，反复失败后耗尽设备编解码器池，后续 create/configure 阻塞卡死。
            runCatching { newCodec?.stop() }
            runCatching { newCodec?.release() }
            runCatching { newMuxer?.release() }
            codec = null
            muxer = null
            throw e
        }
    }

    /** 仅入队 PCM；泵由 [drainAvailableNonBlocking] / [finish] 负责，避免在 append 内阻塞 TTS。 */
    fun appendPcm(monoPcm: ByteArray) {
        check(!closed) { "encoder closed" }
        if (monoPcm.isEmpty()) return
        encodedMonoPcmBytes += monoPcm.size
        val payload = if (config.duplicateMonoToStereo) {
            AudioEncoder.duplicateMonoToStereo(monoPcm)
        } else {
            monoPcm
        }
        enqueueFeedPayload(payload)
    }

    /** 待喂入 MediaCodec 的 PCM 字节数（含队列内所有 segment）。 */
    fun pendingFeedBytes(): Int = totalFeedQueueBytes()

    /**
     * append 后非阻塞 flush：尽可能喂入整帧并写出 AAC，不等待 codec 背压。
     * @return 是否至少有一轮进展
     */
    fun drainAvailableNonBlocking(): Boolean {
        val c = codec ?: return false
        val bufferInfo = MediaCodec.BufferInfo()
        var progressed = false
        var rounds = 0
        while (rounds < appendPumpMaxRounds && canPumpMoreInput()) {
            if (pumpCodecRound(c, bufferInfo, blocking = false, inputTimeoutUs = 0L)) {
                progressed = true
                rounds = 0
            } else {
                rounds++
            }
        }
        return progressed
    }

    /** finish 前排空一轮（阻塞），供编码循环在 TTS 间隙调用。 */
    fun drainOnceBlocking(): Boolean {
        val c = codec ?: return false
        val bufferInfo = MediaCodec.BufferInfo()
        return pumpCodecRound(
            c,
            bufferInfo,
            blocking = true,
            inputTimeoutUs = finishInputTimeoutUs,
            outputTimeoutUs = finishOutputTimeoutUs,
        )
    }

    fun finish(): AudioEncoder.EncodeResult {
        check(!closed) { "encoder closed" }
        if (encodedMonoPcmBytes <= 0L) {
            cleanup(deleteOutput = true)
            return failureResult()
        }
        inputDone = true
        // TTS 已结束：consumer 线程可阻塞排空 feed，不计入 TTS 轮间耗时。
        drainFeedQueueFullyBlocking()
        if (!eosSignaled && totalFeedQueueBytes() == 0) {
            codec?.let { queueEndOfStream(it, finishInputTimeoutUs) }
            eosSignaled = true
        }
        pumpCodecOutputUntilDone()
        val pendingFeed = totalFeedQueueBytes()
        val expectedFrames = encodedMonoPcmBytes / inputFrameBytes
        val success = muxerStarted &&
            (
                outputDone ||
                    (eosSignaled && outFrameCount > 0L && pendingFeed == 0) ||
                    (eosSignaled && outFrameCount >= expectedFrames.coerceAtLeast(1L) * 9L / 10L)
                )
        if (success) {
            Log.i(
                TAG,
                "[播客] StreamingM4aEncoder 成功: outFrames=$outFrameCount expected≈$expectedFrames " +
                    "pendingFeed=$pendingFeed lastPtsUs=$lastOutPtsUs out=${outputFile.absolutePath}",
            )
            finalizedOk = true
            releaseCodecAndMuxer()
        } else {
            Log.e(
                TAG,
                "[播客] StreamingM4aEncoder 失败: muxerStarted=$muxerStarted outputDone=$outputDone " +
                    "eosSignaled=$eosSignaled outFrames=$outFrameCount expected≈$expectedFrames " +
                    "pendingFeed=$pendingFeed encodedMono=${encodedMonoPcmBytes}B",
            )
            cleanup(deleteOutput = true)
        }
        return AudioEncoder.EncodeResult(
            success = success,
            codecName = actualCodecName,
            channels = config.channels,
            usedHardware = config.usedHardware,
            fallbackReason = config.fallbackReason,
            encodedMonoPcmBytes = encodedMonoPcmBytes,
            outFrames = outFrameCount,
            lastPtsUs = lastOutPtsUs,
        )
    }

    override fun close() {
        if (closed) return
        closed = true
        // finish 已成功收尾则保留文件；否则（未编码/失败/异常退出）删除半成品。
        cleanup(deleteOutput = !finalizedOk)
    }

    private fun failureResult() = AudioEncoder.EncodeResult(
        success = false,
        codecName = actualCodecName,
        channels = config.channels,
        usedHardware = config.usedHardware,
        fallbackReason = config.fallbackReason,
        encodedMonoPcmBytes = encodedMonoPcmBytes,
    )

    private fun enqueueFeedPayload(payload: ByteArray) {
        feedQueue.addLast(FeedSegment(payload))
    }

    private fun totalFeedQueueBytes(): Int =
        feedQueue.sumOf { (it.data.size - it.offset).coerceAtLeast(0) }

    private fun compactFeedHeadIfConsumed() {
        while (feedQueue.isNotEmpty()) {
            val head = feedQueue.first()
            if (head.offset < head.data.size) break
            feedQueue.removeFirst()
        }
    }

    /** 队列中是否还能再喂入至少一帧 AAC PCM（含跨段拼接）。 */
    private fun canPumpMoreInput(): Boolean = totalFeedQueueBytes() >= inputFrameBytes

    /** 单轮 drain-first：喂入整帧、写出就绪 AAC；有进展返回 true。 */
    private fun pumpCodecRound(
        c: MediaCodec,
        bufferInfo: MediaCodec.BufferInfo,
        blocking: Boolean,
        inputTimeoutUs: Long,
        outputTimeoutUs: Long = 0L,
    ): Boolean {
        var progressed = false
        while (feedOneInput(c, inputTimeoutUs)) {
            progressed = true
        }
        val outTimeout = if (blocking) outputTimeoutUs else 0L
        while (!outputDone && drainOneOutput(c, bufferInfo, outTimeout)) {
            progressed = true
            if (outputDone) break
        }
        if (blocking && !outputDone && outTimeout > 0L) {
            if (drainOneOutput(c, bufferInfo, outTimeout)) {
                progressed = true
            }
        }
        return progressed
    }

    /** drain-first 泵：finish 阻塞直至 EOS 输出完毕。 */
    private fun pumpCodec(blocking: Boolean) {
        if (blocking) {
            pumpCodecOutputUntilDone()
            return
        }
        pumpCodecInterleaved(blocking = false)
    }

    /**
     * TTS 结束后排空 feed 队列：有 pending PCM 时不触发 finish 空转上限，仅墙钟停滞保护。
     * 禁止在 [appendPcm] 内调用，避免阻塞 TTS producer。
     */
    private fun drainFeedQueueFullyBlocking() {
        val c = codec ?: return
        val bufferInfo = MediaCodec.BufferInfo()
        var lastProgressNs = System.nanoTime()
        while (totalFeedQueueBytes() > 0 && !outputDone) {
            var progressed = false
            // 输出优先：部分软件 AAC 在输入队列满后不再产出，须先排空输出才能继续喂 PCM。
            repeat(12) {
                if (drainOneOutput(c, bufferInfo, 0)) {
                    progressed = true
                    if (outputDone) return
                }
            }
            while (feedOneInput(c, finishInputTimeoutUs)) {
                progressed = true
            }
            repeat(8) {
                if (drainOneOutput(c, bufferInfo, finishOutputTimeoutUs)) {
                    progressed = true
                    if (outputDone) return
                }
            }
            if (!progressed) {
                if (drainOneOutput(c, bufferInfo, stallRecoveryOutputTimeoutUs)) {
                    progressed = true
                    lastProgressNs = System.nanoTime()
                }
            }
            if (progressed) {
                lastProgressNs = System.nanoTime()
            } else if (System.nanoTime() - lastProgressNs >= finishPendingFeedStallNs) {
                Log.w(
                    TAG,
                    "[播客] drainFeedQueue 停滞 ${finishPendingFeedStallNs / 1_000_000_000L}s: " +
                        "pendingFeed=${totalFeedQueueBytes()} outFrames=$outFrameCount",
                )
                break
            }
        }
    }

    /** EOS 已发后等待 muxer 收齐 AAC 输出。 */
    private fun pumpCodecOutputUntilDone() {
        val c = codec ?: return
        val bufferInfo = MediaCodec.BufferInfo()
        var idleRounds = 0
        while (!outputDone) {
            var progressed = false
            while (drainOneOutput(c, bufferInfo, 0)) {
                progressed = true
                if (outputDone) return
            }
            if (totalFeedQueueBytes() > 0) {
                while (feedOneInput(c, finishInputTimeoutUs)) {
                    progressed = true
                }
            } else if (!eosSignaled) {
                if (queueEndOfStream(c, finishInputTimeoutUs)) {
                    eosSignaled = true
                    progressed = true
                }
            }
            if (drainOneOutput(c, bufferInfo, finishOutputTimeoutUs)) {
                progressed = true
                if (outputDone) return
            }
            if (progressed) {
                idleRounds = 0
            } else {
                idleRounds++
                if (idleRounds >= finishMaxIdleRounds) {
                    Log.w(
                        TAG,
                        "[播客] finish 输出排空到达空转上限: outFrames=$outFrameCount " +
                            "pendingFeed=${totalFeedQueueBytes()} eosSignaled=$eosSignaled",
                    )
                    break
                }
            }
        }
    }

    private fun pumpCodecInterleaved(blocking: Boolean) {
        val c = codec ?: return
        val bufferInfo = MediaCodec.BufferInfo()
        val outputTimeoutUs = if (blocking) finishOutputTimeoutUs else 0L
        val inputTimeoutUs = if (blocking) finishInputTimeoutUs else 0L
        var idleRounds = 0
        while (!outputDone) {
            var progressed = false
            while (drainOneOutput(c, bufferInfo, 0)) {
                progressed = true
                if (outputDone) return
            }
            while (feedOneInput(c, inputTimeoutUs)) {
                progressed = true
            }
            val pendingFeed = totalFeedQueueBytes()
            if (inputDone && pendingFeed == 0 && !eosSignaled) {
                if (queueEndOfStream(c, inputTimeoutUs)) {
                    eosSignaled = true
                    progressed = true
                }
            }
            if (blocking) {
                if (drainOneOutput(c, bufferInfo, outputTimeoutUs)) {
                    progressed = true
                    if (outputDone) return
                }
            }
            if (!blocking) {
                if (!progressed) break
            } else if (progressed) {
                idleRounds = 0
            } else {
                idleRounds++
                if (idleRounds >= finishMaxIdleRounds) {
                    Log.w(
                        TAG,
                        "[播客] finish 排空到达空转上限: outFrames=$outFrameCount pendingFeed=$pendingFeed " +
                            "muxerStarted=$muxerStarted eosSignaled=$eosSignaled encodedMono=${encodedMonoPcmBytes}B",
                    )
                    break
                }
            }
        }
    }

    private fun drainOneOutput(
        codec: MediaCodec,
        bufferInfo: MediaCodec.BufferInfo,
        timeoutUs: Long,
    ): Boolean {
        val outputBufIdx = codec.dequeueOutputBuffer(bufferInfo, timeoutUs)
        return when {
            outputBufIdx == MediaCodec.INFO_TRY_AGAIN_LATER -> false
            outputBufIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                val m = muxer ?: return false
                trackIndex = m.addTrack(codec.outputFormat)
                m.start()
                muxerStarted = true
                true
            }
            outputBufIdx >= 0 -> {
                val outputBuf = codec.getOutputBuffer(outputBufIdx)
                if (outputBuf != null) {
                    if (bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0) {
                        bufferInfo.size = 0
                    }
                    if (bufferInfo.size > 0 && muxerStarted) {
                        outputBuf.position(bufferInfo.offset)
                        outputBuf.limit(bufferInfo.offset + bufferInfo.size)
                        // 直接用编码器输出自带的 PTS（来自连续递增的输入 PTS）。
                        // 每个输入缓冲只喂一帧，故每帧 PTS 正确递增，硬件/软件路径一致。
                        muxer?.writeSampleData(trackIndex, outputBuf, bufferInfo)
                        lastOutPtsUs = bufferInfo.presentationTimeUs
                        outFrameCount++
                    }
                }
                codec.releaseOutputBuffer(outputBufIdx, false)
                if (bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) {
                    outputDone = true
                }
                true
            }
            else -> false
        }
    }

    private fun feedOneInput(codec: MediaCodec, timeoutUs: Long): Boolean {
        compactFeedHeadIfConsumed()
        if (feedQueue.isEmpty()) return false
        val totalRemaining = totalFeedQueueBytes()
        if (totalRemaining <= 0) return false
        val inputBufIdx = codec.dequeueInputBuffer(timeoutUs)
        if (inputBufIdx < 0) return false
        val inputBuf = codec.getInputBuffer(inputBufIdx) ?: return false
        // 每个输入缓冲只喂一个 AAC 帧（1024 采样），各自带正确递增 PTS。
        // 可跨 [feedQueue] 段拼接，避免队首不足一帧时阻塞后续 chunk（长脚本 finish 卡死的根因）。
        val frameBytes = when {
            totalRemaining >= inputFrameBytes -> inputFrameBytes
            inputDone -> totalRemaining
            else -> return false
        }
        val size = minOf(frameBytes, inputBuf.remaining())
        if (size <= 0) return false
        var copied = 0
        while (copied < size) {
            val head = feedQueue.first()
            val avail = head.data.size - head.offset
            val toCopy = minOf(avail, size - copied)
            inputBuf.put(head.data, head.offset, toCopy)
            head.offset += toCopy
            copied += toCopy
            compactFeedHeadIfConsumed()
        }
        val pts = presentationTimeUs
        presentationTimeUs += copied.toLong() * 1_000_000L / (config.sampleRate * bytesPerSampleFrame)
        codec.queueInputBuffer(inputBufIdx, 0, copied, pts, 0)
        return true
    }

    private fun queueEndOfStream(codec: MediaCodec, timeoutUs: Long): Boolean {
        val inputBufIdx = codec.dequeueInputBuffer(timeoutUs)
        if (inputBufIdx < 0) return false
        codec.queueInputBuffer(inputBufIdx, 0, 0, presentationTimeUs, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
        return true
    }

    private fun releaseCodecAndMuxer() {
        runCatching { codec?.stop() }
        runCatching { codec?.release() }
        codec = null
        if (muxerStarted) {
            runCatching { muxer?.stop() }
        }
        runCatching { muxer?.release() }
        muxer = null
    }

    private fun cleanup(deleteOutput: Boolean) {
        releaseCodecAndMuxer()
        if (deleteOutput && outputFile.exists()) {
            outputFile.delete()
        }
    }
}
