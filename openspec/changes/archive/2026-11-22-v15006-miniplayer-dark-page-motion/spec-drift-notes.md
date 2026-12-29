# Spec Drift Notes

行格式（Phase 5 追加）：

- [ADDED|MODIFIED|REMOVED|RENAMED] capability/<name> · 一句话变更 | source: Phase5|Phase6 task/QA | ref: <文件或模块>
- [MODIFIED] capability/hdr-display · 进度环不再画进高动态层；倒计时环用错误色，圆内图标不改红 | source: Phase5 | ref: UnifiedMiniPlayerBead.kt
- [MODIFIED] capability/interactive-chrome-glow · 返回按钮光晕保持 640 毫秒并沉到父栏下；弹窗和面板仍用更快一档 | source: Phase5 | ref: InteractiveChromeGlowNavigationGate.kt
- [MODIFIED] capability/bottom-capsule-island · 播放器只跟底板左缘平移，自身不缩放；双击先暂停，倒计时走完才真正停止 | source: Phase5 | ref: BottomCapsulePlateStore
- [MODIFIED] capability/podcast-fullscreen-presentation · 展开和收起都是 900 毫秒且不得倒放曲线；卡片路径不套迷你播放器溶解 | source: Phase5 | ref: FluxFrameMotionPolicy.kt
