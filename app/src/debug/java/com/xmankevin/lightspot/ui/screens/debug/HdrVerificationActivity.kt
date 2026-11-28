package com.xmankevin.lightspot.ui.screens.debug

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.viewmodel.compose.viewModel
import com.xmankevin.lightspot.AppContainer
import com.xmankevin.lightspot.ui.adaptive.CandybarOrientationState
import com.xmankevin.lightspot.ui.shell.AppShellNavigationViewModel
import com.xmankevin.lightspot.ui.shell.LightSpotShellRoot
import com.xmankevin.lightspot.ui.theme.LightSpotTheme
import com.xmankevin.lightspot.ui.unified.hdr.HdrGlowOverlayCoordinator

/**
 * 可选 adb / 深链宿主。日常入口须走 ChildPane L3（`pushHdrVerification`，压在 debug_settings 上），
 * 勿从「Debug调试」startActivity 本 Activity，也勿用 openSubPage 顶掉 L2。
 */
class HdrVerificationActivity : ComponentActivity() {

    /** 直板机方向状态：本 Activity 独立一份（验证页图片全屏计数）。 */
    private val candybarOrientation = CandybarOrientationState()

    companion object {
        fun intentFor(context: Context): Intent = Intent(context, HdrVerificationActivity::class.java)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val isHdrCapable = AppContainer.hdrCapabilitiesRepository.isHdrCapable()
        setContent {
            val systemDark = androidx.compose.foundation.isSystemInDarkTheme()
            val hdrDisplayEnabled by AppContainer.hdrDisplaySettingsDataStore.hdrDisplayEnabled
                .collectAsState(initial = true)
            val hdrGlowOverlayCoordinator = remember { HdrGlowOverlayCoordinator() }
            val navVm: AppShellNavigationViewModel = viewModel()
            LightSpotShellRoot(
                hdrDisplayEnabled = hdrDisplayEnabled,
                hdrGlowOverlayCoordinator = hdrGlowOverlayCoordinator,
                paneDrag = navVm.paneDrag,
                candybarOrientation = candybarOrientation,
            ) {
                LightSpotTheme(darkTheme = systemDark) {
                    HdrVerificationScreen(
                        hdrDisplayEnabled = hdrDisplayEnabled,
                        isHdrCapable = isHdrCapable,
                        onBack = { finish() },
                    )
                }
            }
        }
    }
}
