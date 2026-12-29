# Memory Candidates — v14707-glass-pipeline-arch

<!-- Phase 7 增量合并；Phase 1–6 append 单行教训 -->

- [测试与验证] `InteractiveChromePressBlurNoTintOnlyRegressionTest.sourceLock_legitimateFixes_notTintOnly` 期望字符串 `showTagFrosted && !hideVisual` 与现实现 `showChromeOverlays = isInteractive && !hideVisual && applyScale` 语义等价但字面不匹配 → 铁律源码锁须改成语义断言或同步字面 | source: Phase 5 task 1.1 回归 | confidence: high | **已修**：断言改为 `showChromeOverlays = isInteractive && !hideVisual && applyScale`（对齐现实现语义，mem-056 不改生产代码）
- [测试与验证] mem-055 文件 `openspec/knowledge/memory/pitfalls/mem-055-session-1-4-7-03-lessons.md` 被 memory 引用但文件缺失 → memory 索引与实际文件不一致 | source: Phase 5 memory 读取 | confidence: high
- [架构锚点] UnifiedCircleButton transform 用自建 graphicsLayer（无 pivot + disabledIconButtonAlpha(isDark)）与 unifiedInteractiveChromeOuterTransform（按压原点 pivot + 0.45f disabledAlpha）语义不同；Button 改调 Host 须先统一 transform 积木（pivot 开关 + isDark alpha），否则触视觉回归 | source: Phase 5 task 5.4 | confidence: high
- [测试与验证] `UnifiedDialogWidthRegressionTest.locate("MainActivity.kt")` 从 Gradle 测试 CWD 找不到文件（CWD=app/ 时候选路径不含正确位置）→ 须加 `../app/src/...` 回退路径 | source: Phase 5 全量回归 | confidence: high | **已修**
