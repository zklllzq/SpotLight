package com.xmankevin.lightspot.ui.components

import com.xmankevin.lightspot.ui.unified.LayeredBackHandler
import android.app.Application
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 行为守卫：[LayeredBackHandler] 的「让位」语义必须落到 [androidx.activity.OnBackPressedDispatcher] 的实际消费行为上。
 *
 * 不依赖 instrumentation/compose-ui-test 包：用 Robolectric 在真实 [ComponentActivity] 上 setContent，
 * 直接驱动其 onBackPressedDispatcher 断言两态消费结果（符合设备自动化测试限制）。
 * 用桩 [Application] 绕过真实 Application.onCreate（其会启动播客 MediaSession 绑定，与本测试无关且在 Robolectric 下报错）。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class)
class LayeredBackHandlerBehaviorTest {

    private fun composeLayeredBackHandler(
        enabled: Boolean,
        coveredByUpperLayer: Boolean,
        onBack: () -> Unit,
    ): ComponentActivity {
        val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        activity.setContent {
            LayeredBackHandler(enabled = enabled, coveredByUpperLayer = coveredByUpperLayer, onBack = onBack)
        }
        shadowOf(Looper.getMainLooper()).idle()
        return activity
    }

    @Test
    fun notCovered_consumesBackAndInvokesCallback() {
        var fired = 0
        val activity = composeLayeredBackHandler(enabled = true, coveredByUpperLayer = false) { fired++ }
        val dispatcher = activity.onBackPressedDispatcher
        assertTrue("未被覆盖时应消费返回键", dispatcher.hasEnabledCallbacks())
        dispatcher.onBackPressed()
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals("未被覆盖时返回应触发 onBack 一次", 1, fired)
    }

    @Test
    fun coveredByUpperLayer_yieldsBackAndDoesNotInvokeCallback() {
        var fired = 0
        val activity = composeLayeredBackHandler(enabled = true, coveredByUpperLayer = true) { fired++ }
        val dispatcher = activity.onBackPressedDispatcher
        assertFalse("被上层覆盖时应让位、不消费返回键", dispatcher.hasEnabledCallbacks())
        dispatcher.onBackPressed()
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals("被上层覆盖时不得触发本层 onBack", 0, fired)
    }

    @Test
    fun disabled_yieldsBackRegardlessOfCover() {
        var fired = 0
        val activity = composeLayeredBackHandler(enabled = false, coveredByUpperLayer = false) { fired++ }
        val dispatcher = activity.onBackPressedDispatcher
        assertFalse("enabled=false 时不消费返回键", dispatcher.hasEnabledCallbacks())
        dispatcher.onBackPressed()
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(0, fired)
    }
}
