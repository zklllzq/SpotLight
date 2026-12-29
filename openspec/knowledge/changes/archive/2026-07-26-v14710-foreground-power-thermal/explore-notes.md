---
type: Explore Notes
title: Explore — v14710-foreground-power-thermal
description: Phase 1 探索结论（req-to-deliver）。前台热耗监控 + 架构降耗；plan 基线 前台热耗监控降耗_50bf27c6。
tags: [req-to-deliver, explore, phase-1, power, thermal, liquid-glass]
timestamp: 2026-07-25T12:27:00+08:00
change: v14710-foreground-power-thermal
---

# Explore — v14710-foreground-power-thermal

**plan 基线**：`~/.cursor/plans/前台热耗监控降耗_50bf27c6.plan.md`  
**分支**：`feature/power-thermal-1.4.7.10`（已从 main 拉出）  
**版本授权**：`1.4.7.10` / versionCode `14710`；README + UPGRADE 必刷  
**路径**：explore（openspec-explore；未跑独立 pm-analyst 全文，产品方向已由用户 plan 锁定）  
**graphify_bootstrap**: `exists`（`graphify-out/graph.json` 已存在，跳过 bootstrap）  
**investigator**: `skipped` — 用户 plan 已指明入口模块簇（壳层玻璃 / Boost / 遥测 / HDR / 驻留旁路），且 graphify query 已收敛到同簇；大仓但非「仍糊」。

## 历史记忆核对

| memory | 结论 |
|---|---|
| mem-076 anr-no-degrade-visual | **已核对** — 本需求禁止关 Haze / tint-only / 拆形变；降耗须架构正修 |
| mem-003 / mem-092 liquid-glass B/C | **已核对** — 不改 B↔C 分派；壳层 DirtyGate 不得降 blur 后端 |
| mem-099 glass-sample-session | **已核对** — 冻结角色矩阵；禁止合并 Page/Overlay；单测须锁 resolve |
| mem-100 overlay-capture-stack | **已核对** — 嵌套 overlay 采最内层；DirtyGate 不得挂嵌套 chrome |
| mem-093 backdrop locals | **已核对** — Page/TopBar/Menu/Overlay/Card Local 分离保持 |
| mem-101 ui-performance-protect | **已核对** — 保护窗只让 PreVec；玻璃参数不变；可与壳层 Gate 输入协同，禁 chrome 订推理 |
| mem-059 gradient-card-chrome | **已核对** — 可见卡保持 Card 角色；禁改采页源 |
| mem-117 local-hdr-main-window-sdr | **已核对** — HDR 局部架构不回退整窗；本需求仅 idle/视口回收审计 |
| mem-034 prevec-npu-contention | **已核对** — 不改争用 Policy；仅旁路空转 + 遥测 |
| mem-042 no-rollback-without-head | **已核对** — 实现期禁擅自 restore |
| 流程偏好 | **不适用**（§空） |

## 问题定义

前台运行发烫、耗电异常；液态玻璃、HDR、端侧驻留均可能贡献。目标：

1. release/debug 均可记录电量/温度/关键节点 log，连电脑后批量拉取分析  
2. 大幅度降低前台热耗，且 **不降** 可见玻璃/形变/交互，**不削弱** 端侧驻留/推理质量，**不改错** 组件上组件（glass-on-glass）采样

## 现状锚点（代码）

### 遥测缺口

- `ThermalStateMonitor`：热状态 → `ResourcePressureState`；log 仅 `BuildConfig.DEBUG`  
- `DevicePowerSampling`：瞬时 mW，服务推理阶段，无周期心跳/电池温度%  
- 拉取：`scripts/logcat_release_debug.sh`（UID）可用；缺 Power 专用薄封装与稳定 tag

### 功耗嫌疑

| 簇 | 入口 | 结论 |
|---|---|---|
| 壳层玻璃 | `AdaptiveScaffold` 全页 hazeSource/layerBackdrop；`TopBarFrostedBackdropHost`；`FrostedBarBackgroundLayer` / 底栏 / Rail | 无静止冻结 → 内容失效即重采；**最大 GPU 头** |
| Boost 悬挂 | `NavigationPerfBooster.onNavigationStart`：仅 `articleContentTransition=true` 自动 End；裸 Start 可留 `setSustainedPerformanceMode(true)` | **高收益、零视觉风险** |
| glass-on-glass | `GlassSampleSession` + `GlassSampleSessionEquivalenceTest` / `ResolveUnifiedChromeHazeStateTest` | **冻结不改** resolve 矩阵 |
| HDR | `HdrGlowGLSurfaceView` idle 停 vsync；UltraHdr 在屏持 GL | 审计 + 视口回收；禁 idle teardown GL |
| 端侧 | `OnDeviceModelResidencyController` skip unload；`PreVecRunModeGate` 前台默认 PAUSED | 遥测 + 防 preload 空转；不 unload |

### graphify 摘要

- Query1：壳层 frosted 消费者聚集 `FrostedChrome` / `TopBarFrostedBackdrop` / `AdaptiveScaffold` / Dialog·Panel 玻璃面  
- Query2：`ThermalStateMonitor.register` ↔ `PreVecRunModeGate` / WakeLock 同热·电源邻域  
- Query3：`GlassSampleSession.resolve` ↔ `resolveUnifiedChromeHazeFrom` ↔ `GlassSampleSessionEquivalenceTest`（已有矩阵锁）  
- path NavigationPerfBooster↔MainActivity：图边噪声大；以源码调用点审计为准（Phase 5）

## ASCII 架构（本需求）

```text
[前台 idle]
  ├─ NavigationPerfBooster.sustained? ──修──► 超时/配对 End
  ├─ Shell frost (Top/Bottom/Rail) ──DirtyGate──► 静止复用；滚动/浮层打开 live
  ├─ Nested chrome (Overlay/Card/Menu) ──冻结──► GlassSampleSession 矩阵不动
  ├─ HDR glow idle / UltraHdr viewport ──审计──► 不停 GL 上下文
  └─ LLM residency / PreVec ──遥测+空转旁路──► 不 unload

[PowerThermalTelemetry Log.i tag=LightSpot/Power]
  thermal / battPct / battTempC / powerMw / sustainedBoost / glassDirty / residency / prevecMode
  → UID logcat 拉取
```

## 建议 change / surface

- **change**：`v14710-foreground-power-thermal`  
- **surface**：`mobile-native`（Android；installDebug + manual-qa）  
- **能力面**：power-thermal-telemetry；navigation-boost-lifecycle；shell-glass-dirty-gate；hdr-idle-audit；on-device-bypass-telemetry（不改驻留语义）

## 产品/交付方向（锁定，供 Phase 2/3）

1. 遥测 + 拉取脚本（双变体 `Log.i`）  
2. Boost 超时 End  
3. 壳层 DirtyGate + 离屏不可见源收敛（**禁**改嵌套采样）  
4. HDR 空闲/视口审计  
5. 端侧旁路 log / 空转调度  
6. bump 1.4.7.10 + README/UPGRADE（用户已授权）

## 风险

| 风险 | 影响 | 应对 |
|---|---|---|
| DirtyGate 误挂嵌套 chrome | glass-on-glass 采错 / 跨 VRI | 作用域写死壳层；overlay 打开强制 live；矩阵单测 |
| 壳层冻结与浮层叠错 | 视觉错误 | 浮层打开期间壳层强制 live |
| 「大幅度」预期 vs 驻留热地板 | 用户体感不足 | 遥测先量化；驻留地板不伪装为可卸 |
| 工作区已有未提交改动 | 与本 change 混杂 | Phase 5 前厘相关文件；禁无授权 restore |

## 待确认问题（STOP_1）

1. DirtyGate 实现形态：消费者侧复用上一帧（plan 默认）vs 源侧暂停 invalidation（**等用户选**）。  
2. ~~版本跳号~~ 已定：`1.4.7.10` / `14710`。  
3. ~~surface~~ 已定：`mobile-native`。

## 建议下一 Phase

Phase 2 critic：对照 mem-076/099/100 与 ANR 铁律，审查 DirtyGate 边界与 Boost 超时是否引入转场掉帧风险。
