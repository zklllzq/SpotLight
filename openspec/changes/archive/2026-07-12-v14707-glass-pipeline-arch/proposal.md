## Why

1.4.7.06 液态玻璃/毛玻璃的**视觉采样已正确**，但「谁在谁上面画、谁采谁的背后像素」只散落在注释与十余个 `resolve*` 函数里，未成可测试架构契约。界面变化时的掉帧让正确采样「看起来弱」，而散落补丁与架构互相打架，导致同一问题（顶栏边缘 blur、Tag 按压裁切、弹窗采样、ANR 降视觉）反复回归（mem-085/086/087/088）。

本 change 把组件 z 层级 + B/C 背板采样矩阵固化为可测试契约，再用 `GlassSampleSession` 收敛散落 resolve，并通过采样复用 + UI 保护窗错峰减少掉帧——**不降 blur/形变/玻璃质感**，**不订阅端侧推理状态**。

## What Changes

1. **架构契约固化**：Activity 同窗 z 层级树 + 「消费者→采谁」采样矩阵写入 `liquid-glass-rendering` spec；单测锁矩阵语义（不改 1.4.7.06 已正确行为）。
2. **GlassSampleSession 收敛（L1）**：把 `FrostedChrome.kt` / `LiquidGlassBackdrop.kt` / `UnifiedGlassSurface.kt` 三处十余个 `resolve*` 薄委托为 `GlassSampleRole` + `Session.resolve(consumer, marks)`；保留 B/C 分派与 `LiquidGlassBlurBackendPolicy` 铁律。
3. **场景补全（STOP_2 must-fix）**：
   - B↔C 运行时切换帧的 Session 句柄迁移
   - 嵌套浮层（Dialog 内 Dialog / Panel 内 Dialog）OverlayCapture 二次捕获语义
   - Panel 拖拽 + Tag 按压叠加的角色/z 冲突定义
   - 推理 NPU 同档 + 浮层打开的保护窗策略
   - Article 画廊独立源纳入 Session 角色
   - API 31 液态玻璃开关钳制（MainActivity 与设置 UI 一致）
4. **性能（故事 C）**：扩 `uiPerformanceProtected` 至浮层开关/横滑快滑窗；定义保护窗上限与 PreVec 饥饿退让策略；Session 等价性验证方案。
5. **L4 Host 接线（另 task）**：`UnifiedInteractiveChromeHost` 补齐 Tag ClipEscape / Button hit-visual 分层后接线；本 change 含 task 占位，实现可分批。
6. **版本 bump**：`versionName` 1.4.7.06 → 1.4.7.07（STOP_1 授权）。

## Capabilities

### New Capabilities

无新 capability。本 change 扩展既有玻璃/交互 capability。

### Modified Capabilities

- `liquid-glass-rendering`：新增组件 z 层级契约 + B/C 采样源/消费者矩阵 + GlassSampleSession 角色 + B↔C 切换/嵌套浮层/画廊源/API31 钳制要求
- `ui-component-layering`：新增按压 chrome z 带契约（Menu 94 / Chrome 95 / Dialog 96）+ ClipEscape/Elevate 角色与 Session 的正交关系
- `unified-topbar-frosted-glass`：TopBar 双源（List/MenuSample）+ SecondaryRowHazeCapture 角色入 Session
- `unified-dialog-scroll-fade`：嵌套浮层 OverlayCapture 二次捕获语义
- `unified-panel-scroll-fade`：Panel 跨 VRI Backdrop 注入 + 拖拽期保玻璃 + snapshotFlow 观察范围收窄
- `pre-vectorization-runtime`：UI 保护窗扩窗上限 + PreVec 饥饿退让策略（不反向抢推理）

## Impact

- **代码**：`ui/unified/` 下 `FrostedChrome.kt` / `LiquidGlassBackdrop.kt` / `UnifiedGlassSurface.kt` / `LiquidGlassBackgroundLayer.kt` / `UnifiedInteractiveChrome.kt` / `AdaptiveScaffold.kt` / `TopBarFrostedBackdrop.kt` / `MainActivity.kt` / `UnifiedDialogOverlay.kt` / `UnifiedPanel.kt`；新增 `GlassSampleSession.kt`
- **依赖**：无新增三方依赖（Haze / Kyant backdrop 已在）
- **端侧推理**：不订阅推理状态；仅经 `UiPerformanceCoordinator` 单向让路
- **版本**：1.4.7.06 → 1.4.7.07
- **文档**：README + UPGRADE 刷新（mem-083 全会话摘要）

## 项目记忆合规

| mem | 本 change 遵守 |
|-----|----------------|
| mem-003 B/C 分派 | Session 保留 `LiquidGlassDispatch` + `LiquidGlassBlurBackendPolicy`；禁 C 走 Haze |
| mem-004 chip 边距 | 不改 chip 冻结边距修裁切 |
| mem-067 底栏 Haze | Session 角色保留 BottomBar 优先链；禁根级包底栏 |
| mem-076 ANR 禁降视觉 | 性能只走架构/错峰/采样复用；禁降 blur/形变/tint-only |
| mem-079 Tag 禁 Popup | L4 Host 接线禁回 Popup |
| mem-083 UPGRADE 全摘要 | 文档 Task 覆盖本 change 全主题 |
| mem-084 按压 z 序 | L4 遵循 chip-press / interactive-chrome 规则 |
| mem-086 Tag 按压回归 | 铁律四件套先绿再动按压路径 |
| mem-087 ANR 视觉降级回归 | spec 明禁；回归单测死断言 |
| mem-088 顶栏边缘 blur | 矩阵 §C 锁顶栏上缘采样 |
| mem-089 C 细线禁关 lens | 不为流程度关 lens |
| mem-092 BlurBackendPolicy | L2 保留；Session 不得旁路 |
| mem-093 Backdrop Locals | Session 包装角色保留分离；禁自采样环 |
| mem-095 Dialog 自采环 | 矩阵保留防环 |
| mem-056 TDD 同步 | 改行为同步改单测 |
| mem-057 1.4.7.03 教训 | 实现前读 mem-055 |
