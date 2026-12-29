---
type: Explore Notes
title: Explore — v14711-hdr-glow-cplus
description: Phase 1 探索结论（req-to-deliver）。HDR 按压光晕从 per-component 改全局单例 overlay + 多光晕渲染。
tags: [req-to-deliver, explore, phase-1]
timestamp: 2026-07-26T22:51:00+08:00
change: v14711-hdr-glow-cplus
---

## 需求与背景

**用户本轮明确诉求**：HDR glow 反复 setup 根因架构根治；不影响任何视觉/动效/交互效果；大幅度降耗、降功耗、降发热。

**已确认方案**（Ask 轮）：C+ 全局单例 overlay + 多光晕渲染 + onGloballyPositioned 窗口坐标转换 + 方案 A（size=0x0 defer setup）并入。

**版本**：1.4.7.11（versionCode 14711），用户本轮明示授权 bump。
**分支**：`feature/v14711-hdr-glow-cplus`（从当前 HEAD 拉，名可改）。
**文档**：README + UPGRADE 同步刷新（用户本轮明示）。
**Plan**：`/Users/kevincheung/.cursor/plans/hdr_glow_c+_全局_overlay_8b5efdcd.plan.md`。

## 根因（代码核对）

1. `HdrGlowOverlaySurfaceView`（`ui/unified/hdr/HdrGlowOverlaySurfaceView.kt`）是 per-component `AndroidView`，每个按压组件实例各挂一个 `HdrGlowGLSurfaceView`。
2. 每个实例首次按压 `setActive(true)` → `setup()`（`HdrGlowGLSurfaceView.kt:174-193`）创建 `GLRenderer` + `GLFrameBufferRenderer` + EGL context + HardwareBuffer，是重 GPU 操作。按压不同按钮累积 N 份 GL 资源。
3. `UnifiedInteractiveChrome.kt:1102-1106` `hdrGlowSurfaceMounted` 置 true 后永不重置，View 壳常驻。
4. `HdrGlowGLSurfaceView.kt:95-102` size=0x0 时仍 `setup()`，`pickHdrBufferFormat` 用 `coerceAtLeast(1)` 兜底成 1x1 废品 buffer；`onSizeChanged` line 216 `if (glowRenderer == null) setup()` 跳过重建 → 实际渲染走 1x1 废品 frame buffer。
5. idle 不 teardown GL（避免空闲 teardown→再 setup 触发 snapalloc bug 拖垮 vendor display allocator → 系统崩溃，见 `HdrGlowGLSurfaceView.kt:20-27` 注释）。

## 调用链与迁移面

**`UnifiedInteractiveChromePressGlow` 挂载点**（HDR 路径入口，`UnifiedInteractiveChrome.kt:1027-1262`）：
- 内部 line 1180-1195 调 `HdrGlowOverlaySurfaceView` AndroidView。
- 调用方：`UnifiedInteractiveChromeOverlays`（line 998）封装 `PressGlow`；`UnifiedInteractiveChromeOverlays` 调用方 7 处（`UnifiedInteractiveChrome.kt` 1596/1696/1800/1882 + `UnifiedTag.kt` 515/547/559）。
- `UnifiedButton.kt` 453（圆形）/685（胶囊）直接调 `UnifiedInteractiveChromePressGlow`，不经 Overlays。

**收敛结论**：C+ 迁移核心在 `UnifiedInteractiveChromePressGlow` 一处（line 1087-1195 HDR 分支），把 `HdrGlowOverlaySurfaceView` AndroidView 替换为 `LocalHdrGlowOverlayCoordinator` register/update/unregister + `onGloballyPositioned` 窗口坐标。所有 9 个上游调用方自动迁移。

**SDR fallback**（line 1196-1261 Canvas 画光晕）不动。

## C+ 架构

```mermaid
flowchart LR
    subgraph compose [Compose 树]
        MainActivity[MainActivity 顶层] --> LocalHdr[LocalHdrDisplayEnabled provides]
        LocalHdr --> OverlayRoot[HdrGlowOverlayRoot AndroidView 单例]
        LocalHdr --> Btn[UnifiedButton/Tag/Circle/Capsule]
        Btn --> Coord[LocalHdrGlowOverlayCoordinator]
        Coord -.register/update/unregister.-> OverlayRoot
    end
    subgraph gl [GL 单例]
        SurfaceView[HdrGlowGLSurfaceView 单例] --> Renderer[HdrGlowGLRenderer 多光晕]
        Renderer --> DrawN["glDrawArrays × N additive blend"]
    end
    OverlayRoot --> SurfaceView
```

## 关键文件清单

| 动作 | 文件 |
|------|------|
| 新建 | `ui/unified/hdr/HdrGlowOverlayCoordinator.kt`（Coordinator + Local + GlowPointParams） |
| 新建 | `ui/unified/hdr/HdrGlowOverlayRoot.kt`（全局 Composable，订阅 coordinator） |
| 改 | `ui/unified/hdr/HdrGlowGLRenderer.kt`（`onDrawFrame` 改 `List<GlowPointParams>` 循环 draw） |
| 改 | `ui/unified/hdr/HdrGlowGLSurfaceView.kt`（`setGlowPoints` + setActive 外部驱动 + size=0x0 defer setup） |
| 改 | `ui/unified/UnifiedInteractiveChrome.kt:1087-1195`（移除 AndroidView，改 coordinator + onGloballyPositioned） |
| 改 | `MainActivity.kt:318` 附近（挂 HdrGlowOverlayRoot + provides LocalHdrGlowOverlayCoordinator） |
| 改 | `util/PowerThermalTelemetry.kt:113`（调用点从 setActive 移到 HdrGlowOverlayRoot 挂载） |
| 删 | `ui/unified/hdr/HdrGlowOverlaySurfaceView.kt`（per-component AndroidView factory） |
| 改 | `app/build.gradle.kts:217-218`（versionCode 14711 / versionName 1.4.7.11） |
| 改 | `UPGRADE.md`（顶部当前版本 + 新增 1.4.7.11 章节） |
| 改 | `README.md`（顶部版本段） |

## 历史记忆核对

| mem | 核对 |
|-----|------|
| mem-070 按压形变/光晕物理须 UnifiedInteractiveChromePhysics + State；禁旁路 | 已核对：C+ 不动 Physics/State，只改光晕渲染载体（AndroidView→全局 overlay），state 字段（isFingerDown/glowCenterNormalized/releaseRippleOrigin/releaseAnimProgress/contentSizePx）全保留 |
| mem-076 ANR 禁止降视觉/降动效（Haze/Tag 形变/按压 tint-only） | 已核对：C+ 保留完整 HDR 光晕 + 形变 + 松手外扩弥散 + 淡化，仅改 GL 资源数 N→1，不降任何视觉效果 |
| mem-079 可交互 UnifiedTag 必须接 UnifiedInteractiveChrome；禁 Popup 双图层 | 已核对：C+ 不动 UnifiedTag 与 UnifiedInteractiveChrome 接线，只改 PressGlow 内部 HDR 载体 |
| mem-084 按压态层级须高于相邻组件 | 已核对：全局 overlay ZOrderOnTop，光晕仍在最上层，zIndex 语义保留 |
| mem-086 Tag 按压裁切/无回弹/横滑回归 | 已核对：C+ 不动 chip 边距铁律值，不动 Tag 形变/回弹 |
| mem-098 ANR/弹窗宽度/Tag 形变/方案 C 后端须有 *RegressionTest 死断言 | 已核对：plan 已列 4 项现有回归 + 4 项新增测试 |
| mem-114 per-layer HDR GLES | 已核对：C+ 仍走 SurfaceView.setDesiredHdrHeadroom + GLES 输出 peak>1，shader 源码不动 |
| mem-117 主窗口保持 SDR；HDR 仅局部 | 已核对：C+ 全局 overlay 仍是局部 SurfaceView，不动 MainActivity 窗口 colorMode |
| mem-115 HDR POC/验收须用 debug HdrVerificationActivity | 已核对：QA 阶段须在 HdrVerificationActivity 内嵌样本验证多光晕 |
| mem-004 chip 边距铁律 | 不适用：C+ 不动 chip 边距 |
| mem-116 禁止擅自加 colorMode 切换黑遮罩 | 不适用：C+ 不动 colorMode |
| mem-118 glass-on-glass 采样角色矩阵 | 不适用：C+ 不动 GlassSampleSession |

## 风险与验证

| 风险 | 缓解 |
|------|------|
| 多按压点 GL 混合顺序 | additive blending 可交换，与 per-component 视觉一致 |
| 坐标转换精度 | onGloballyPositioned positionInWindow 亚像素精度 |
| ZOrderOnTop 与 Compose 层级 | SurfaceView 独立于 Compose 层级，全局 overlay 不影响 Compose |
| 全局 overlay 生命周期 | 跟 Activity，Compose 重组不反复 setup/teardown；onRelease 仅 Activity 销毁时 |
| 多按压点同时按 | 当前 per-component 天然支持，C+ 须验证多光晕渲染正确 |
| 视觉零差异回归 | 必须跑全量回归 + 真机肉眼对比按压光晕位置/大小/动画 |
| setup 时序崩溃 | 方案 A defer 是延后非反复，onSizeChanged size>0 时 setup，不触发 snapalloc bug |

## 待决策项

1. **change-name 确认**：当前用 `v14711-hdr-glow-cplus`（从分支名 + plan 名推导）。是否采用此名，或改用 `v14711-hdr-glow-global-overlay`？
2. **视觉审阅开关**：本需求有 UI（按压光晕），但属"载体迁移不改视觉"类。是否开启 Phase 3～4 mockup 链视觉审阅？默认 opt-out（因视觉零差异是核心约束，mockup 反而易引入偏差）。
3. **路径选择**：explore / analyst / 先后。本需求 plan 已含完整方案与根因，建议纯 explore（不再 analyst）。

## 查阅包

- Plan：`/Users/kevincheung/.cursor/plans/hdr_glow_c+_全局_overlay_8b5efdcd.plan.md`
- 代码：`HdrGlowGLSurfaceView.kt`、`HdrGlowOverlaySurfaceView.kt`、`HdrGlowGLRenderer.kt`、`UnifiedInteractiveChrome.kt`、`UnifiedButton.kt`、`MainActivity.kt:318`、`PowerThermalTelemetry.kt:113`、`app/build.gradle.kts:217-218`、`UPGRADE.md`、`README.md`
- Memory：`openspec/project-memory.md` §边界与禁区/架构锚点/流程偏好
- graphify：`graphify query` 已收敛到 HdrGlow* + UnifiedInteractiveChrome + UnifiedButton 节点群
