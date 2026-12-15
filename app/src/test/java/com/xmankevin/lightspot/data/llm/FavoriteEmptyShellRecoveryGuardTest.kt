package com.xmankevin.lightspot.data.llm

import com.xmankevin.lightspot.test.guard.KotlinAst
import com.xmankevin.lightspot.test.guard.hasText
import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.readCode
import com.xmankevin.lightspot.test.guard.SourceGuard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

import com.xmankevin.lightspot.data.llm.aiprofile.AiProfileRunner
import com.xmankevin.lightspot.data.llm.aisearch.SemanticSearchRunner
import com.xmankevin.lightspot.data.llm.articleinsight.ArticleInsightRunner
import com.xmankevin.lightspot.data.llm.engine.generateOnDeviceWithEmptyShellRecovery
import com.xmankevin.lightspot.data.llm.engine.runCapabilityPrompt
import com.xmankevin.lightspot.data.llm.favoritesummary.FavoriteEmptyShellRecoveryPolicy
import com.xmankevin.lightspot.data.llm.favoritesummary.QUERY_EXPANSION_TIMEOUT_MS
class FavoriteEmptyShellRecoveryGuardTest {

    private val mainJava = listOf(SourceGuard.repoFile("app/src/main/java"), SourceGuard.repoFile("app/src/main/java")).first { it.isDirectory }
    private val mainCpp = listOf(SourceGuard.repoFile("app/src/main/cpp"), SourceGuard.repoFile("app/src/main/cpp")).first { it.isDirectory }

    @Test
    fun resetMustWipeKvOnAllBackendsNotOnlyNpu() {
        val jni = mainCpp.resolve("mnn_jni.cpp").readCode()
        assertTrue(jni.contains("wipeLlmSessionKeepWeights"))
        assertTrue(jni.contains("post-warmup session wiped"))
        val resetFn = jni.substringAfter("Java_com_xmankevin_lightspot_native_MnnNative_resetLlmSessionNative")
            .substringBefore("Java_com_xmankevin_lightspot_native_MnnNative_loadModelNative")
        assertFalse(
            "reset 不得再只对 QNN/NeuroPilot 清 KV",
            resetFn.contains("mnn_qnn") && resetFn.contains("setKVCacheInfo"),
        )
        assertTrue(resetFn.contains("wipeLlmSessionKeepWeights"))
        val wipeFn = jni.substringAfter("static size_t wipeLlmSessionKeepWeights")
            .substringBefore("JNIEXPORT void JNICALL")
        assertTrue("wipe 必须把 MNN 没清的 prompt_len 等计数归零", wipeFn.contains("zeroLlmContextCounters"))
        assertTrue(jni.contains("ctx->prompt_len = 0"))
        assertTrue("wipe 必须打 hist 方便对账", wipeFn.contains("hist=%zu drop=%zu"))
        assertTrue(jni.contains("post-warmup session wiped (weights kept) hist=%zu"))
        assertTrue(resetFn.contains("wiped=1 hist=%zu"))
    }

    @Test
    fun favoriteRouterMustNotSkipCheapRetryOnEmptyShell() {
        val router = mainJava.resolve("com/xmankevin/lightspot/data/llm/engine/LlmOnDeviceGenerate.kt").readCode()
        val facade = mainJava.resolve("com/xmankevin/lightspot/data/llm/LlmTaskRouter.kt").readCode()
        assertTrue(router.hasCode("FavoriteEmptyShellRecoveryPolicy"))
        assertTrue(router.hasText("empty-shell cheap retry once"))
        assertFalse(
            "空壳不得再跳过同会话再生成",
            router.hasCode("OpenCL empty/refusal raw, skip same-backend"),
        )
        assertTrue(
            "解析失败再生成须改阶段，不能停在加载模型中",
            router.hasText("生成中（重新生成）"),
        )
        assertTrue(
            "重装与否须看同会话再生成后的最近一次原文，不得用首次空壳钉死跳过",
            router.hasCode("shouldSkipExpensiveReloadAfterCheapRetry"),
        )
        assertTrue(
            router.hasText("cheap retry produced non-empty raw, continue forced-tier reload"),
        )
        assertTrue(
            "速览 / 画像须走同一套空壳恢复，不得只收藏一句话有",
            router.hasCode("generateOnDeviceWithEmptyShellRecovery"),
        )
        val insight = mainJava.resolve("com/xmankevin/lightspot/data/llm/articleinsight/ArticleInsightRunner.kt").readCode()
        val profile = mainJava.resolve("com/xmankevin/lightspot/data/llm/aiprofile/AiProfileRunner.kt").readCode()
        assertTrue(insight.hasCode("suspend fun generateArticleInsight"))
        assertTrue(profile.hasText("generateAiUserProfileReaderSummary") || profile.hasCode("internal suspend fun generateReaderSummary"))
        assertTrue(
            "画像端侧须在 Runner 调空壳恢复，不得只靠 runCapabilityPrompt 特判",
            profile.hasCode("generateOnDeviceWithEmptyShellRecovery"),
        )
        val capabilityPrompt = mainJava.resolve("com/xmankevin/lightspot/data/llm/engine/LlmCapabilityPrompt.kt").readCode()
            .substringAfter("internal suspend fun runCapabilityPrompt")
            .substringBefore("val cloudMaxTokens")
        assertFalse(
            "runCapabilityPrompt 不得再特判分流加载",
            capabilityPrompt.hasCode("ensureEngineLoadedForInboxTriage"),
        )
        assertFalse(
            "runCapabilityPrompt 不得再特判画像空壳恢复",
            capabilityPrompt.hasCode("generateOnDeviceWithEmptyShellRecovery"),
        )
        assertTrue(
            "搜索扩词墙钟须为 30 秒",
            facade.hasCode("QUERY_EXPANSION_TIMEOUT_MS") ||
                mainJava.resolve("com/xmankevin/lightspot/data/llm/aisearch/SemanticSearchRunner.kt")
                    .readCode()
                    .hasCode("QUERY_EXPANSION_TIMEOUT_MS"),
        )
        assertEquals(30_000L, QUERY_EXPANSION_TIMEOUT_MS)
        assertFalse(
            "扩词不得再写死 8 秒",
            Regex("""timeoutMs\s*=\s*8_000L""").containsMatchIn(facade),
        )
    }

    @Test
    fun favoriteSummary_instructionEchoUnderForcedTier_allowsCpuOnce() {
        val runner = mainJava
            .resolve("com/xmankevin/lightspot/data/llm/favoritesummary/FavoriteSummaryRunner.kt")
            .readCode()
        assertTrue(runner.hasCode("isFavoriteInstructionEchoRaw"))
        assertTrue(
            "解析出标签后仍须拦住提示词回声，不得报成功",
            KotlinAst.functionTail(runner, "treatFavoriteOneLineParseSuccess").hasCode("isFavoriteInstructionEchoRaw"),
        )
        val generate = KotlinAst.functionTail(runner, "generateFavoriteOneLineSummaryAndTags")
        assertFalse(
            "强制档不得卸载后去走会被拒绝的 CPU 加载",
            generate.hasText("allow CPU once for instruction-echo/empty-shell under forced tier"),
        )
        assertTrue(generate.hasCode("ForcedBackendStrictLoadPolicy.allowsCpuParseRetry(fl)"))
        assertTrue(generate.hasCode("favoriteRetryPromptAfterEcho("))
        val repair = mainJava
            .resolve("com/xmankevin/lightspot/data/llm/favoritesummary/FavoriteJsonRepair.kt")
            .readCode()
        assertTrue(
            "转义字段边界须还原成含摘要闭合引号的 \",\"标签\":",
            repair.hasText("\",\"\$1\":") || repair.hasCode("\"\",\"\$1\":\""),
        )
    }
}
