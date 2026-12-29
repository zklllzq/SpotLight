# Phase 5 · tasks 3.1–3.4 证据

## RED
- 状态：失败（2 tests）
- 命令：`./gradlew :app:testReleaseUnitTest --tests 'com.xmankevin.lightspot.ui.unified.BottomCapsuleIslandSamplingRegressionTest'`
- 输出：`sourceLock_solutionCIslandUsesRememberCombinedBackdrop_notHazeLayer` IllegalStateException（无 `UnifiedBottomCapsuleIsland.kt`）；`sourceLock_outerBarSuppressesPanelOuterTransform` AssertionError（tuning 无 `suppressPressTransform = true`）

## GREEN
- 状态：通过
- 命令：同上
- 输出：`BUILD SUCCESSFUL` 9s，2 tests

## BUILD
- 状态：通过
- 命令：`./gradlew :app:assembleDebug`
- 输出：`BUILD SUCCESSFUL` 9s；仅既有 CompareArrows deprecation warning

## 自检
- mem-067：外条仍 `FrostedBarBackgroundLayer` + `preferPageContentBackdrop`；隐藏行兄弟 `layerBackdrop`，岛非其子孙
- mem-092：方案 C `rememberCombinedBackdrop(页, 隐藏层)`
- mem-076：未关 Haze / 未 tint-only / 岛 Host 仍 OuterTransform
