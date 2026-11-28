package com.xmankevin.lightspot.data.llm.inference
import android.util.Log
import org.json.JSONObject

import com.xmankevin.lightspot.data.llm.orchestration.InferenceTaskExecutionLogCapture
/**
 * 端侧推理性能采样：任务完成时写入执行日志；Release 亦打一条 `Log.i`（tokens_s 等）供 logcat 分析。
 */
object InferencePerfLogger {

    private const val TAG = "InferencePerf"

    private data class Sample(
        val e2eMs: Long,
        val ttftMs: Double,
        val tokensPerSec: Double,
        val prefillUs: Long,
        val decodeUs: Long,
        val genSeqLen: Int
    )

    private val samplesByKey = mutableMapOf<String, MutableList<Sample>>()
    private const val MAX_SAMPLES_PER_KEY = 50
    private const val PERCENTILE_SAMPLE_THRESHOLD = 5

    /**
     * 记录一次端侧推理样本并打日志。
     * @param taskId 任务 ID
     * @param taskType 任务类型（每日摘要、翻译等）
     * @param backend 后端（如 GPU (OpenCL)、CPU）
     * @param e2eMs 端到端耗时（毫秒）
     * @param contextJson 上次 generate 后的 getLastContextJson()，可为空（仅记录 e2e）
     */
    fun logSample(
        taskId: String,
        taskType: String,
        backend: String,
        e2eMs: Long,
        contextJson: String?
    ) {
        var ttftMs = 0.0
        var tokensPerSec = 0.0
        var prefillUs = 0L
        var decodeUs = 0L
        var genSeqLen = 0

        if (!contextJson.isNullOrBlank()) {
            try {
                val obj = JSONObject(contextJson)
                prefillUs = obj.optLong("prefill_us", 0L)
                decodeUs = obj.optLong("decode_us", 0L)
                genSeqLen = obj.optInt("gen_seq_len", 0)
                ttftMs = prefillUs / 1000.0
                tokensPerSec = if (decodeUs > 0 && genSeqLen > 0) {
                    genSeqLen / (decodeUs / 1_000_000.0)
                } else 0.0
            } catch (_: Exception) {
                // 解析失败仅记录 e2e
            }
        }

        val message =
            "e2e_ms=$e2eMs ttft_ms=${"%.2f".format(ttftMs)} tokens_s=${"%.2f".format(tokensPerSec)} " +
                "prefill_us=$prefillUs decode_us=$decodeUs gen_seq_len=$genSeqLen " +
                "taskType=$taskType backend=$backend taskId=$taskId"
        InferenceTaskExecutionLogCapture.append(taskId, Log.DEBUG, TAG, message)
        Log.i(TAG, message)
        if (com.xmankevin.lightspot.BuildConfig.DEBUG) {
            Log.d(TAG, message)
        }

        val key = "${taskType}_$backend"
        val sample = Sample(e2eMs, ttftMs, tokensPerSec, prefillUs, decodeUs, genSeqLen)
        synchronized(samplesByKey) {
            val list = samplesByKey.getOrPut(key) { mutableListOf() }
            list.add(sample)
            if (list.size > MAX_SAMPLES_PER_KEY) list.removeAt(0)
            if (list.size >= PERCENTILE_SAMPLE_THRESHOLD) {
                logPercentiles(key, taskType, backend, list)
            }
        }
    }

    private fun logPercentiles(key: String, taskType: String, backend: String, list: List<Sample>) {
        val n = list.size
        val e2e = list.map { it.e2eMs }.sorted()
        val ttft = list.map { it.ttftMs }.sorted()
        val tps = list.map { it.tokensPerSec }.sorted()
        val p50 = { sorted: List<Double> -> sorted[(n * 50 / 100).coerceAtMost(n - 1)] }
        val p95 = { sorted: List<Double> -> sorted[(n * 95 / 100).coerceAtMost(n - 1)] }
        val p50Long = { sorted: List<Long> -> sorted[(n * 50 / 100).coerceAtMost(n - 1)] }
        val p95Long = { sorted: List<Long> -> sorted[(n * 95 / 100).coerceAtMost(n - 1)] }
        Log.d(
            TAG,
            "P50/P95 (n=$n) taskType=$taskType backend=$backend " +
                "e2e_ms_p50=${p50Long(e2e)} e2e_ms_p95=${p95Long(e2e)} " +
                "ttft_ms_p50=${"%.2f".format(p50(ttft))} ttft_ms_p95=${"%.2f".format(p95(ttft))} " +
                "tokens_s_p50=${"%.2f".format(p50(tps))} tokens_s_p95=${"%.2f".format(p95(tps))}"
        )
    }
}
