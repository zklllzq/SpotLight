package com.xmankevin.lightspot.data.llm

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.SourceGuard
import org.junit.Assert.assertFalse
import org.junit.Test

/** Router 禁止再内嵌云端 Channel / ui toast。 */
class CloudTaskQueueGuardTest {

    @Test
    fun routerMustNotContainCloudChannelOrUiToast() {
        val src = SourceGuard.read("data/llm/LlmTaskRouter.kt")
        assertFalse("Router 禁止 kotlinx.coroutines.channels.Channel", src.hasCode("kotlinx.coroutines.channels"))
        assertFalse("Router 禁止 Channel<", src.hasCode("Channel<"))
        assertFalse("Router 禁止 showDisplayToast", src.hasCode("showDisplayToast"))
        assertFalse("Router 禁止 ui.unified import", src.hasCode("import com.xmankevin.lightspot.ui."))
    }

    @Test
    fun cloudTaskQueueFileExistsWithoutAppContainer() {
        val src = SourceGuard.read("data/llm/cloud/CloudTaskQueue.kt")
        assertFalse("CloudTaskQueue 禁止 AppContainer", src.hasCode("AppContainer"))
        assertFalse("CloudTaskQueue 禁止 ui import", src.hasCode("import com.xmankevin.lightspot.ui."))
    }
}
