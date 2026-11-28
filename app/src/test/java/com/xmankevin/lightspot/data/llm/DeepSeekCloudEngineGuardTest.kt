package com.xmankevin.lightspot.data.llm

import com.xmankevin.lightspot.test.guard.hasText
import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.readCode
import com.xmankevin.lightspot.test.guard.KotlinAst
import com.xmankevin.lightspot.test.guard.SourceGuard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

import com.xmankevin.lightspot.data.llm.engine.invokeCloudLlmForCapability
import com.xmankevin.lightspot.data.llm.engine.runCapabilityPrompt
/**
 * 云端引擎只暴露 chatText / chatJson / getBalance；禁止再长业务方法或业务 prompt。
 */
class DeepSeekCloudEngineGuardTest {

    @Test
    fun publicSuspendApi_isOnlyChatTextChatJsonGetBalance() {
        val src = locate("data/llm/DeepSeekCloudEngine.kt")
        val pattern = Regex(
            """^(?: {0,4})(?:suspend\s+)?fun\s+(chatText|chatJson|getBalance)\s*\(""",
            RegexOption.MULTILINE,
        )
        val named = Regex(
            """^(?: {0,4})suspend\s+fun\s+([A-Za-z_][A-Za-z0-9_]*)\s*\(""",
            RegexOption.MULTILINE,
        ).findAll(src).map { it.groupValues[1] }.toSet()
        val publicSuspend = named.filter { name ->
            val line = src.lineSequence().first { it.hasCode("suspend fun $name(") }
            !line.contains("internal ") && !line.contains("private ")
        }.toSet()
        assertEquals(setOf("chatText", "chatJson", "getBalance"), publicSuspend)
        assertTrue(pattern.findAll(src).count() >= 3)
    }

    @Test
    fun engine_mustNotContainBusinessPromptsOrKitchenNames() {
        val src = locate("data/llm/DeepSeekCloudEngine.kt")
        assertFalse(src.hasText("你是资讯编辑"))
        assertFalse(src.hasCode("generateArticleSummary"))
        assertFalse(src.hasCode("completeCloudPrompt"))
        assertFalse(src.hasCode("generateArticleInsightJson"))
        assertFalse(src.hasCode("abbreviateOrSummarizeToMaxChars"))
        assertFalse(src.hasText("分点列举"))
        assertFalse(src.hasCode("take(8000)"))
    }

    @Test
    fun screensAndHelpers_mustNotImportEngineOrSummaryService() {
        val forbidden = listOf(
            "data.source.SummaryService",
            "data.llm.DeepSeekCloudEngine",
        )
        val paths = listOf(
            "ui/screens",
        )
        val rootCandidates = listOf(
            SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot"),
            File("../app/src/main/java/com/xmankevin/lightspot"),
        )
        val root = rootCandidates.first { it.isDirectory }
        val hits = mutableListOf<String>()
        for (rel in paths) {
            File(root, rel).walkTopDown()
                .filter { it.isFile && it.extension == "kt" }
                .forEach { file ->
                    val text = file.readCode()
                    for (token in forbidden) {
                        if (text.contains(token) || text.hasCode("SummaryService")) {
                            hits += "${file.name}: $token"
                        }
                    }
                }
        }
        val helperHits = listOf(
            "data/llm/aisearch/SearchCoordinator.kt",
            "data/llm/summary/SummaryCoordinator.kt",
            "data/llm/translate/TranslationCoordinator.kt",
            "ui/screens/CloudLlmSettingsScreen.kt",
            "ui/screens/HomeViewModel.kt",
        ).flatMap { rel ->
            val f = File(root, rel)
            if (!f.isFile) return@flatMap emptyList()
            val text = f.readCode()
            buildList {
                if (text.hasCode("SummaryService")) add("$rel SummaryService")
                if (text.hasCode("DeepSeekCloudEngine")) add("$rel DeepSeekCloudEngine")
            }
        }
        assertTrue(
            "Screen/Helper 禁止 import 引擎或 SummaryService：\n${(hits + helperHits).distinct().joinToString("\n")}",
            hits.isEmpty() && helperHits.isEmpty(),
        )
    }

    @Test
    fun chatClients_shareHardCallTimeout_andDoNotRetryTimeouts() {
        val src = locate("data/llm/DeepSeekCloudEngine.kt")
        assertEquals(60_000L, DEEPSEEK_CLOUD_CALL_TIMEOUT_MS)
        assertEquals(2, src.split("callTimeout(DEEPSEEK_CLOUD_CALL_TIMEOUT_MS").size - 1)
        assertTrue(src.hasCode("private val client = OkHttpClient.Builder()"))
        val defaultClient = src.substringAfter("private val client = OkHttpClient.Builder()")
            .substringBefore("private val insightCloudClient")
        assertTrue(defaultClient.hasCode("callTimeout(DEEPSEEK_CLOUD_CALL_TIMEOUT_MS"))
        val insightClient = src.substringAfter("private val insightCloudClient = OkHttpClient.Builder()")
            .substringBefore("internal fun shouldRetryJsonTaskForLength")
        assertTrue(insightClient.hasCode("callTimeout(DEEPSEEK_CLOUD_CALL_TIMEOUT_MS"))
        assertFalse(src.hasCode("triageCloudClient"))
        assertFalse(src.hasCode("CloudLlmTimeout.TRIAGE"))
        val retry = src.let { KotlinAst.functionTail(it, "retryOnTransientNetwork") }
        assertTrue(retry.hasCode("DeepSeekCallGuard.isTimeoutFailure(e)"))
        assertTrue(retry.hasCode("throw e"))
    }

    @Test
    fun invokeCloud_onlyBranchesOnChatTextOrChatJson() {
        val fn = locate("data/llm/engine/LlmCapabilityPrompt.kt")
            .let { KotlinAst.functionTail(it, "invokeCloudLlmForCapability") }
        assertTrue(fn.hasCode("DeepSeekCloudEngine.chatJson"))
        assertTrue(fn.hasCode("DeepSeekCloudEngine.chatText"))
        assertFalse(fn.hasCode("generateArticleSummary"))
        assertFalse(fn.hasCode("completeCloudPrompt"))
        assertFalse(fn.hasCode("generateArticleInsightJson"))
        assertFalse(fn.hasCode("take(8000)"))
        assertFalse(fn.hasText("分点列举"))
    }

    private fun locate(relative: String): String {
        val candidates = listOf(
            SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/$relative"),
            File("../app/src/main/java/com/xmankevin/lightspot/$relative"),
        )
        return candidates.firstOrNull { it.isFile }?.readCode()
            ?: error("找不到 $relative")
    }
}
