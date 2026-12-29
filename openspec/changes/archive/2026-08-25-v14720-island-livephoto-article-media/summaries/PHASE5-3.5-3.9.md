# Phase 5 · tasks 3.5–3.9 证据

## RED
- 状态：失败（2 tests）
- 命令：`./gradlew :app:testReleaseUnitTest --tests 'com.xmankevin.lightspot.ui.unified.BottomCapsuleIslandSamplingRegressionTest'`
- 输出：`snappedSlotIndex_roundsToNearestAndClamps` 当时 stub 恒 0；`sourceLock_islandDragSnapsWithUnifiedPreviewHaptic` 无 haptic/drag

## GREEN
- 状态：通过（4 tests）
- 命令：同上
- 输出：`BUILD SUCCESSFUL`

## BUILD
- 状态：通过
- 命令：玻璃五件套 + DialogWidth + Tag 形变；随后 `./gradlew :app:assembleDebug`
- 输出：unit `BUILD SUCCESSFUL` 5s；assembleDebug `BUILD SUCCESSFUL` 9s

## 自检
- 岛 `confineGlowToHostShape=true`；外条 `pressGlow=false` + `suppressPressTransform`
- 编辑胶囊 `PressOnly` 共用 `UnifiedBottomCapsuleIslandOverlay`，无另起磨砂条
