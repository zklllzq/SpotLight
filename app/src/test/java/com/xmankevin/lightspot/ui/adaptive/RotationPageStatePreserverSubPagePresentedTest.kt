package com.xmankevin.lightspot.ui.adaptive

import androidx.lifecycle.SavedStateHandle
import com.xmankevin.lightspot.ui.shell.AppShellPageStateStore
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** [RotationPageStatePreserver] 设置 L2 presented 语义：旋转重挂保留 presented；离开子页清 presented；筛选态跨离开保留。 */
class RotationPageStatePreserverSubPagePresentedTest {

    @Before
    fun reset() {
        RotationPageStatePreserver.attach(AppShellPageStateStore(SavedStateHandle()))
        RotationPageStatePreserver.topicSelectedTopic = "全部"
        RotationPageStatePreserver.topicSelectedTags = emptySet()
        RotationPageStatePreserver.readLaterSelectedCategory = "全部"
    }

    @Test
    fun remountSameSubPage_keepsPresented() {
        RotationPageStatePreserver.onOpenSubPageChanged(
            RotationPageStatePreserver.KEY_TOPIC_CLASSIFICATION,
        )
        RotationPageStatePreserver.markPresented(RotationPageStatePreserver.KEY_TOPIC_CLASSIFICATION)
        assertTrue(
            RotationPageStatePreserver.isPresented(RotationPageStatePreserver.KEY_TOPIC_CLASSIFICATION),
        )
        RotationPageStatePreserver.onOpenSubPageChanged(
            RotationPageStatePreserver.KEY_TOPIC_CLASSIFICATION,
        )
        assertTrue(
            RotationPageStatePreserver.isPresented(RotationPageStatePreserver.KEY_TOPIC_CLASSIFICATION),
        )
    }

    @Test
    fun leaveSubPage_clearsPresented() {
        RotationPageStatePreserver.onOpenSubPageChanged(
            RotationPageStatePreserver.KEY_READ_LATER,
        )
        RotationPageStatePreserver.markPresented(RotationPageStatePreserver.KEY_READ_LATER)
        RotationPageStatePreserver.onOpenSubPageChanged(null)
        assertFalse(
            RotationPageStatePreserver.isPresented(RotationPageStatePreserver.KEY_READ_LATER),
        )
    }

    @Test
    fun filterSession_survivesLeave() {
        RotationPageStatePreserver.topicSelectedTopic = "科技"
        RotationPageStatePreserver.topicSelectedTags = setOf("AI")
        RotationPageStatePreserver.readLaterSelectedCategory = "工作"
        RotationPageStatePreserver.onOpenSubPageChanged(
            RotationPageStatePreserver.KEY_TOPIC_CLASSIFICATION,
        )
        RotationPageStatePreserver.onOpenSubPageChanged(null)
        assertTrue(RotationPageStatePreserver.topicSelectedTopic == "科技")
        assertTrue(RotationPageStatePreserver.topicSelectedTags == setOf("AI"))
        assertTrue(RotationPageStatePreserver.readLaterSelectedCategory == "工作")
    }
}
