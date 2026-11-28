package com.xmankevin.lightspot.ui.adaptive

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.SourceGuard
import android.content.pm.ActivityInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import com.xmankevin.lightspot.test.guard.KotlinAst
import org.jetbrains.kotlin.psi.KtProperty

/**
 * 直板机锁竖屏；仅图片全屏放开 SENSOR。平板 / 折叠大屏不锁。
 * 1.4.9.03：策略为纯函数 [CandybarOrientationPolicy]，状态由 Activity 持有的 [CandybarOrientationState] 承载。
 */
class CandybarPortraitLockGuardTest {

    @Test
    fun candybarPhone_lockedPortrait_whenNotImageFullscreen() {
        assertTrue(isCandybarPhone(shortestWindowDp = 412, isHingeSeparating = false))
        assertEquals(
            ActivityInfo.SCREEN_ORIENTATION_PORTRAIT,
            resolveCandybarRequestedOrientation(
                isCandybarPhone = true,
                imageFullscreenActive = false,
            ),
        )
    }

    @Test
    fun candybarPhone_sensor_onlyWhenImageFullscreen() {
        assertEquals(
            ActivityInfo.SCREEN_ORIENTATION_SENSOR,
            resolveCandybarRequestedOrientation(
                isCandybarPhone = true,
                imageFullscreenActive = true,
            ),
        )
    }

    @Test
    fun tabletOrUnfolded_neverLocksPortrait() {
        assertFalse(isCandybarPhone(shortestWindowDp = 800, isHingeSeparating = false))
        assertEquals(
            ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED,
            resolveCandybarRequestedOrientation(
                isCandybarPhone = false,
                imageFullscreenActive = false,
            ),
        )
        assertEquals(
            ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED,
            resolveCandybarRequestedOrientation(
                isCandybarPhone = false,
                imageFullscreenActive = true,
            ),
        )
    }

    @Test
    fun hingeSeparating_notCandybar() {
        assertFalse(isCandybarPhone(shortestWindowDp = 360, isHingeSeparating = true))
    }

    @Test
    fun landscapeSwitch_onlyOnCandybarPhone() {
        assertTrue(shouldShowCandybarLandscapeSwitch(412, isHingeSeparating = false))
        assertFalse(shouldShowCandybarLandscapeSwitch(800, isHingeSeparating = false))
        assertFalse(shouldShowCandybarLandscapeSwitch(360, isHingeSeparating = true))
    }

    @Test
    fun candybarPhone_forceLandscapeUi_allowsSensorNotForcedLandscape() {
        assertEquals(
            ActivityInfo.SCREEN_ORIENTATION_SENSOR,
            resolveCandybarRequestedOrientation(
                isCandybarPhone = true,
                imageFullscreenActive = false,
                forceLandscapeUi = true,
            ),
        )
    }

    @Test
    fun candybarPhone_forceLandscapeUi_stillSensorWhenImageFullscreen() {
        assertEquals(
            ActivityInfo.SCREEN_ORIENTATION_SENSOR,
            resolveCandybarRequestedOrientation(
                isCandybarPhone = true,
                imageFullscreenActive = true,
                forceLandscapeUi = true,
            ),
        )
    }

    @Test
    fun policy_isPure_returnsTargetOnlyWhenDiffersFromCurrent() {
        assertEquals(
            ActivityInfo.SCREEN_ORIENTATION_PORTRAIT,
            CandybarOrientationPolicy.resolve(
                currentRequestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED,
                shortestWindowDp = 412,
            ),
        )
        assertNull(
            "已是目标方向时不得重复写 requestedOrientation",
            CandybarOrientationPolicy.resolve(
                currentRequestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT,
                shortestWindowDp = 412,
            ),
        )
        assertEquals(
            ActivityInfo.SCREEN_ORIENTATION_SENSOR,
            CandybarOrientationPolicy.resolve(
                currentRequestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT,
                shortestWindowDp = 412,
                imageFullscreenActive = true,
            ),
        )
        assertEquals(
            ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED,
            CandybarOrientationPolicy.resolve(
                currentRequestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT,
                shortestWindowDp = 800,
            ),
        )
    }

    @Test
    fun policyObject_holdsNoMutableState_andGlobalLockObjectIsGone() {
        val source = SourceGuard.readExact("ui/adaptive/CandybarPortraitLock.kt")
        assertFalse("进程级 CandybarPortraitLock object 须删除", source.hasCode("object CandybarPortraitLock"))
        val policy = source.substringAfter("object CandybarOrientationPolicy")
            .substringBefore("class CandybarOrientationState")
        assertFalse("策略 object 不得持任何 var 状态", Regex("""\bvar\s""").containsMatchIn(policy))
        assertFalse(policy.hasCode("AtomicInteger"))
        assertTrue("状态类须为可实例化 class，由 Activity 持有", source.hasCode("class CandybarOrientationState"))
        assertTrue(source.hasCode("val LocalCandybarOrientation = staticCompositionLocalOf<CandybarOrientationState>"))
        val effect = source.substringAfter("fun CandybarImageFullscreenOrientationEffect")
        assertTrue("图片全屏效果须经 Local 取 Activity 级状态", effect.hasCode("LocalCandybarOrientation.current"))
        val offenders = SourceGuard.relativePaths { _, text -> text.hasCode("CandybarPortraitLock.") }
        assertTrue("main 不得再调用进程级 CandybarPortraitLock：$offenders", offenders.isEmpty())
        val root = SourceGuard.readExact("ui/shell/LightSpotShellRoot.kt")
        assertEquals(
            "LightSpotShellRoot 两条 Provide 分支都须下发 LocalCandybarOrientation",
            2,
            Regex("""LocalCandybarOrientation provides candybarOrientation""").findAll(root).count(),
        )
    }

    @Test
    fun mainActivity_syncsLockOnCreateAndAdaptiveChange() {
        val source = readProjectFile("src/main/java/com/xmankevin/lightspot/MainActivity.kt")
        assertTrue(
            "MainActivity 须持有 CandybarOrientationState 实例",
            source.hasCode("internal val candybarOrientation = com.xmankevin.lightspot.ui.adaptive.CandybarOrientationState()"),
        )
        assertTrue(
            "MainActivity onCreate 须 candybarOrientation.sync，直板机默认锁竖屏",
            source.hasCode("candybarOrientation.sync(this)"),
        )
        assertTrue(
            "折叠展开后须按短边再 sync，避免内屏仍锁竖屏",
            source.hasCode("candybarOrientation.sync(") &&
                source.hasCode("shortestWindowDp = adaptiveInfo.shortestWindowDp"),
        )
        assertTrue(
            "Debug 直板机横屏父子级须 setForceLandscapeUi 后再 sync",
            source.hasCode("candybarOrientation.setForceLandscapeUi("),
        )
        assertTrue(
            "组合期须从 LocalCandybarOrientation 取 Activity 级状态",
            source.hasCode("LocalCandybarOrientation.current"),
        )
        assertTrue(
            "CLI 须跟窗口短边/铰链同步直板机判定",
            source.hasCode("CliHost.isCandybarPhone"),
        )
    }

    @Test
    fun imageFullscreenHost_acquiresSensorOnCandybar() {
        val host = readProjectFile(
            "src/main/java/com/xmankevin/lightspot/ui/screens/ArticleFullscreenGallery.kt",
        )
        assertTrue(
            "图片全屏 Host 须挂 CandybarImageFullscreenOrientationEffect",
            host.hasCode("CandybarImageFullscreenOrientationEffect()"),
        )
    }

    @Test
    fun webVideoFullscreen_doesNotUnlockCandybarPhone() {
        val source = readProjectFile(
            "src/main/java/com/xmankevin/lightspot/ui/business/UnifiedWebVideoPlayer.kt",
        )
        val showCustom = source.let { KotlinAst.functionTail(it, "onShowCustomView") }
        assertTrue(
            "Web 视频全屏不得在直板机上 SCREEN_ORIENTATION_SENSOR（仅图片全屏例外）",
            showCustom.hasCode("isCandybarPhone(") &&
                showCustom.hasCode("if (!candybar)"),
        )
        assertTrue(showCustom.hasCode("SCREEN_ORIENTATION_SENSOR"))
    }

    @Test
    fun videoPlayerActivity_syncsCandybarLock() {
        val file = KotlinAst.parseMain("ui/VideoPlayerActivity.kt")
        assertTrue(
            "VideoPlayerActivity 直板机须锁竖屏，不属于图片全屏例外",
            KotlinAst.dotChains(file).any { it.startsWith("candybarOrientation.sync(") },
        )
        val prop = KotlinAst.collect<KtProperty>(file).firstOrNull { it.name == "candybarOrientation" }
        assertTrue(
            "VideoPlayerActivity 须自持一份 CandybarOrientationState",
            prop != null && KotlinAst.isPrivateOrProtected(prop) &&
                prop.initializer?.text?.filterNot(Char::isWhitespace)?.endsWith("CandybarOrientationState()") == true,
        )
    }

    private fun readProjectFile(relative: String): String {
        val rel = relative
            .removePrefix("app/src/main/java/com/xmankevin/lightspot/")
            .removePrefix("src/main/java/com/xmankevin/lightspot/")
        return SourceGuard.read(rel)
    }
}
