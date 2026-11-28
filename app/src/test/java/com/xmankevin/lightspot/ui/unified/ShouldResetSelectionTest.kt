package com.xmankevin.lightspot.ui.unified

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** [shouldResetSelection] settle gate：数据未 settled 不重置；settled 后无效 key 才重置。 */
class ShouldResetSelectionTest {

    @Test
    fun dataNotSettled_neverReset() {
        assertFalse(shouldResetSelection("科技", emptySet(), dataSettled = false))
        assertFalse(shouldResetSelection("无效", emptySet(), dataSettled = false, defaultValue = "全部"))
    }

    @Test
    fun dataSettled_validKey_noReset() {
        assertFalse(shouldResetSelection("科技", setOf("科技", "生活"), dataSettled = true, defaultValue = "全部"))
    }

    @Test
    fun dataSettled_invalidKey_reset() {
        assertTrue(shouldResetSelection("已删主题", setOf("科技", "生活"), dataSettled = true, defaultValue = "全部"))
    }

    @Test
    fun dataSettled_defaultValue_noReset() {
        assertFalse(shouldResetSelection("全部", setOf("科技"), dataSettled = true, defaultValue = "全部"))
    }

    @Test
    fun nullSelected_neverReset() {
        assertFalse(shouldResetSelection(null, setOf("科技"), dataSettled = true, defaultValue = "全部"))
    }

    @Test
    fun dataSettled_nullDefault_invalidKey_reset() {
        assertTrue(shouldResetSelection("已删", setOf("科技"), dataSettled = true, defaultValue = null))
    }
}
