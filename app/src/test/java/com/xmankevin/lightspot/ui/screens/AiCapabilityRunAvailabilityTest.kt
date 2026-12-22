package com.xmankevin.lightspot.ui.screens

import com.xmankevin.lightspot.data.prefs.AiCapability
import com.xmankevin.lightspot.data.prefs.AiCapabilityRunAvailability
import com.xmankevin.lightspot.data.prefs.ModelChoice
import com.xmankevin.lightspot.data.prefs.aiCapabilityCanEnable
import com.xmankevin.lightspot.data.prefs.aiCapabilityChoiceAllowed
import com.xmankevin.lightspot.data.prefs.aiCapabilityChoiceBlockMessage
import com.xmankevin.lightspot.data.prefs.aiCapabilityEnableBlockedMessage
import com.xmankevin.lightspot.test.guard.SourceGuard
import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.hasText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AiCapabilityRunAvailabilityTest {
    private val none = AiCapabilityRunAvailability(
        deepSeekReady = false,
        volcReady = false,
        mainReady = false,
        embedReady = false,
    )

    @Test
    fun nothingConfiguredCannotEnable() {
        assertFalse(aiCapabilityCanEnable("multi", none))
        assertFalse(aiCapabilityCanEnable("podcast", none))
        assertFalse(aiCapabilityCanEnable("semantic_search", none))
    }

    @Test
    fun deepSeekMissingBlocksCloudModes() {
        val ready = none.copy(mainReady = true, embedReady = true, volcReady = true)
        assertTrue(aiCapabilityChoiceAllowed("multi", ModelChoice.ALWAYS_ON_DEVICE, ready))
        assertFalse(aiCapabilityChoiceAllowed("multi", ModelChoice.ON_DEVICE_WHEN_OFFLINE, ready))
        assertFalse(aiCapabilityChoiceAllowed("multi", ModelChoice.CLOUD_ONLY, ready))
        assertFalse(aiCapabilityChoiceAllowed("podcast", ModelChoice.CLOUD_TEXT_SYSTEM_TTS, ready))
    }

    @Test
    fun podcastCloudVoiceNeedsVolcAccount() {
        val deepSeekAndMain = none.copy(deepSeekReady = true, mainReady = true)
        assertTrue(aiCapabilityChoiceAllowed("podcast", ModelChoice.CLOUD_TEXT_SYSTEM_TTS, deepSeekAndMain))
        assertTrue(aiCapabilityChoiceAllowed("podcast", ModelChoice.ALWAYS_ON_DEVICE, deepSeekAndMain))
        assertFalse(aiCapabilityChoiceAllowed("podcast", ModelChoice.CLOUD_ONLY, deepSeekAndMain))
        assertFalse(aiCapabilityChoiceAllowed("podcast", ModelChoice.ON_DEVICE_WHEN_OFFLINE, deepSeekAndMain))
        assertEquals(
            "需要先配置豆包账号",
            aiCapabilityChoiceBlockMessage("podcast", ModelChoice.CLOUD_ONLY, deepSeekAndMain),
        )
        val volcOnly = none.copy(volcReady = true)
        assertTrue(aiCapabilityChoiceAllowed("podcast", ModelChoice.CLOUD_ONLY, volcOnly))
        assertNull(aiCapabilityChoiceBlockMessage("podcast", ModelChoice.CLOUD_ONLY, volcOnly))
        assertFalse(aiCapabilityChoiceAllowed("podcast", ModelChoice.CLOUD_TEXT_SYSTEM_TTS, volcOnly))
        assertEquals(
            "需要先配置 DeepSeek 密钥",
            aiCapabilityChoiceBlockMessage("podcast", ModelChoice.CLOUD_TEXT_SYSTEM_TTS, volcOnly),
        )
    }

    @Test
    fun searchUsesEmbeddingNotMain() {
        val embedOnly = none.copy(embedReady = true)
        assertTrue(aiCapabilityChoiceAllowed("semantic_search", ModelChoice.ALWAYS_ON_DEVICE, embedOnly))
        assertFalse(aiCapabilityChoiceAllowed("multi", ModelChoice.ALWAYS_ON_DEVICE, embedOnly))
        assertNull(aiCapabilityChoiceBlockMessage("semantic_search", ModelChoice.ALWAYS_ON_DEVICE, embedOnly))
        assertEquals(
            "需要先导入 Embedding 模型",
            aiCapabilityChoiceBlockMessage("semantic_search", ModelChoice.ALWAYS_ON_DEVICE, none),
        )
        val mainOnly = none.copy(mainReady = true)
        assertEquals(
            "需要先配置 DeepSeek 密钥，或导入 Embedding 模型",
            aiCapabilityEnableBlockedMessage("semantic_search"),
        )
        assertFalse(aiCapabilityCanEnable("semantic_search", mainOnly))
        assertEquals(
            "需要先配置 DeepSeek 密钥，或导入 Main 模型",
            aiCapabilityEnableBlockedMessage("multi"),
        )
        assertTrue(aiCapabilityCanEnable("multi", mainOnly))
        assertEquals(
            "需要先配置豆包账号或 DeepSeek 密钥，或导入 Main 模型",
            aiCapabilityEnableBlockedMessage("podcast"),
        )
        assertEquals(
            "需要先导入 Main 模型",
            aiCapabilityChoiceBlockMessage("multi", ModelChoice.ALWAYS_ON_DEVICE, none),
        )
    }

    @Test
    fun mergedGroupSwitchHasNoMixedChoice() {
        val unread = LlmSettingsUiState()
        assertEquals(ModelChoice.DISABLED, groupSwitchChoice(unread, "topic_follow"))
        val partial = LlmSettingsUiState(
            capabilityChoices = mapOf(
                AiCapability.TOPIC_TIMELINE.key to ModelChoice.CLOUD_ONLY,
            ),
        )
        assertEquals(ModelChoice.CLOUD_ONLY, groupSwitchChoice(partial, "topic_follow"))
        val on = LlmSettingsUiState(
            capabilityChoices = mapOf(
                AiCapability.TOPIC_TIMELINE.key to ModelChoice.CLOUD_ONLY,
                AiCapability.TOPIC_DISAGREEMENT.key to ModelChoice.CLOUD_ONLY,
                AiCapability.TOPIC_MISSING_PERSPECTIVE.key to ModelChoice.CLOUD_ONLY,
                AiCapability.TOPIC_WATCHLIST_ANALYSIS.key to ModelChoice.CLOUD_ONLY,
            ),
        )
        assertEquals(ModelChoice.CLOUD_ONLY, groupSwitchChoice(on, "topic_follow"))
        val rows = SourceGuard.read("ui/screens/AiCapabilitySettingsRows.kt")
        assertFalse(rows.hasText("混合配置（按子能力）"))
        val viewModel = SourceGuard.read("ui/screens/LlmSettingsViewModel.kt")
        assertFalse(viewModel.hasText("混合配置（按子能力）"))
        assertFalse(viewModel.hasCode("AiCapability.entries.filter { !it.experimental }"))
    }

    @Test
    fun settingsPageKeepsOnlyCloudAndMainTipsAndLetsChoiceItemsStayTappable() {
        val screen = SourceGuard.read("ui/screens/AiCapabilitySettingsScreen.kt")
        assertTrue(screen.hasText("先配置 DeepSeek 密钥，或导入端侧 Main 模型，才能打开 AI 能力。"))
        assertTrue(screen.hasText("还没有 DeepSeek 密钥时，只能使用已导入的端侧 Main 模型。"))
        assertTrue(screen.hasText("还没有端侧 Main 模型时，只能使用已配置的 DeepSeek 密钥。"))
        assertFalse(screen.hasText("先配置云端密钥"))
        assertFalse(screen.hasText("还没有云端密钥时"))
        assertFalse(screen.hasText("AI 搜索走端侧时，需要已导入的 Embedding 模型。"))
        assertFalse(screen.hasText("AI 播客还需要配置火山引擎账号。"))
        assertFalse(screen.hasCode("aiCapabilityChoiceAllowed"))
        assertTrue(screen.hasCode("viewModel.setModelChoice(item.id, ModelChoice.ALWAYS_ON_DEVICE)"))
        assertTrue(screen.hasCode("viewModel.setModelChoice(item.id, ModelChoice.CLOUD_ONLY)"))
        assertTrue(screen.hasCode("capabilitySwitchEpoch"))
        val viewModel = SourceGuard.read("ui/screens/LlmSettingsViewModel.kt")
        assertTrue(viewModel.hasCode("toastMessage = aiCapabilityEnableBlockedMessage(id)"))
        assertFalse(viewModel.hasText("需要先配置云端账号或导入端侧模型"))
        val uiState = SourceGuard.read("ui/screens/LlmSettingsUiState.kt")
        assertTrue(uiState.hasCode("mainReady = summaryDeployed"))
        assertFalse(uiState.hasCode("summaryDeployed || summaryMainLiteDeployed"))
        val coordinator = SourceGuard.read("data/prefs/AiCapabilityRunModeCoordinator.kt")
        assertFalse(coordinator.hasCode("isMainLiteDeployed"))
        assertTrue(screen.hasCode("showDisplayToast"))
    }
}
