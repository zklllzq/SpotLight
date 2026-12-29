## 1. Unified panel gesture

- [x] 1.1 RED: `UnifiedPanelHandleGestureTest` 覆盖遮罩跟手、把手回弹、正文不驱动收起。
- [x] 1.2 GREEN: `UnifiedPanel.kt` 实现 displayFraction 跟手、nestedScroll 吸收、把手 release 逻辑。
- [x] 1.3 BUILD: `./gradlew :app:testDebugUnitTest --tests UnifiedPanelHandleGestureTest` + `assembleDebug`.

## 2. AI insight batch partial history

- [x] 2.1 RED: `HomeAiInsightBatchLifecycleTest` + `BatchForegroundInferenceHistoryTest`.
- [x] 2.2 GREEN: `BatchForegroundInferenceHistoryWriter` + `HomeViewModel` 取消收尾写历史。
- [x] 2.3 BUILD: focused tests pass.

## 3. Panel coordinator read state

- [x] 3.1 GREEN: `readLinks` 经 PanelCoordinator 喂给 AI 速览范围面板。
- [x] 3.2 BUILD: `PanelCoordinatorViewModelTest` pass.

## 4. Stabilize follow-up (coordinator / prevec / triage queue)

- [x] 4.1 GREEN: 协调器拓扑排序、分流预入队、预向量化状态与测试补齐。
- [x] 4.2 BUILD: `InferenceTaskCoordinatorHomeInboxOrderTest` + integration tests + `assembleDebug`.

## 5. Documentation and delivery

- [x] 5.1 README/UPGRADE 并入 1.4.6.20 段落（无 version bump）。
- [x] 5.2 QA: 用户真机验收遮罩跟手、把手回弹、停止速览出现部分成功历史卡。
- [x] 5.3 req-to-deliver Phase 7: sync, archive, memory, OKF, graphify, commit.
