package com.xmankevin.lightspot.data.llm.inboxtriage
import android.content.Context
import android.util.Log
import com.xmankevin.lightspot.data.prefs.InboxTriageHeapRecord
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

import com.xmankevin.lightspot.data.llm.orchestration.InferenceExecutionGraph
/** Release 私有 filesDir 拉不到；诊断写到可 adb pull 的外部 files。 */
internal const val InboxTriageReleaseDiagFileName = "triage_parse_diag.log"
internal const val InboxTriageReleaseHeapsFileName = "inbox_triage_last_heaps.txt"

internal fun inboxTriageParseDiag(message: String) {
    Log.w("LightSpot/TriageParseDiag", message)
    appendInboxTriageReleaseDiag(message)
}

/** 云端分流单批的原文与解析结果对照；[inputCounts] 是本次分流的输入规模。 */
internal fun logCloudTriageBatchParse(
    label: String,
    body: String,
    parsed: Map<Int, String>,
    batchSize: Int,
    inputCounts: String,
) {
    runCatching {
        val rawHead = body.lineSequence().take(8).joinToString("\n") { it }
        val now = parsed.values.count { it == "NOW" }
        val later = parsed.values.count { it == "LATER" }
        val skip = parsed.values.count { it == "SKIP" }
        Log.w(
            "LightSpot/TriageParseDiag",
            "$label raw len=${body.length} lines=${body.lines().size} batchSize=$batchSize $inputCounts " +
                "byIndex=${parsed.size} now=$now later=$later skip=$skip " +
                "fallback=${parsed.isEmpty()} digestLike=${looksLikeCloudTriageDigestOrNonFormat(body)} " +
                "rawHead=\n$rawHead",
        )
    }
}

internal fun writeInboxTriageReleaseHeapsDump(
    context: Context,
    heaps: List<InboxTriageHeapRecord>,
) {
    runCatching {
        val summary = "namedHeaps=${heaps.size} inNamed=${heaps.sumOf { it.members.size }}" +
            heaps.take(40).joinToString("") { rec -> " | ${rec.title}:${rec.members.size}" }
        appendInboxTriageReleaseDiag(summary)
        writeInboxTriageReleaseFile(
            context,
            InboxTriageReleaseHeapsFileName,
            buildString {
                appendLine(summary)
                heaps.forEach { rec ->
                    appendLine("${rec.heapId}\t${rec.title}\t${rec.members.size}")
                }
            },
        )
    }
}

private fun appendInboxTriageReleaseDiag(message: String) {
    runCatching {
        val ctx = InferenceExecutionGraph.runtime?.appContext ?: return@runCatching
        val ts = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US).format(Date())
        appendInboxTriageReleaseFile(ctx, InboxTriageReleaseDiagFileName, "$ts $message\n")
    }
}

private fun writeInboxTriageReleaseFile(context: Context, name: String, contents: String) {
    val dir = context.getExternalFilesDir(null) ?: return
    File(dir, name).writeText(contents)
}

private fun appendInboxTriageReleaseFile(context: Context, name: String, line: String) {
    val dir = context.getExternalFilesDir(null) ?: return
    val f = File(dir, name)
    f.appendText(line)
    if (f.length() > 256_000L) {
        val kept = f.readLines().takeLast(400).joinToString("\n")
        f.writeText(kept + "\n")
    }
}
