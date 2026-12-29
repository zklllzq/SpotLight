---
surface: android-native
req-deliver-change: v14710-foreground-power-thermal
version-bump-authorized: true
visual-preview-enabled: false
---

## Context

前台运行发烫、耗电异常。当前 `ThermalStateMonitor` log 仅 `BuildConfig.DEBUG` 可见，`DevicePowerSampling` 只服务推理阶段，无周期电量/温度心跳；release 无法批量拉取分析。功耗主因未量化，但 plan/explore 已定位三大嫌疑：壳层玻璃静止时仍每帧重采（最大 GPU 头）、`NavigationPerfBooster` sustained boost 悬挂（高收益零视觉风险）、HDR/端侧驻留的热地板（次要或可旁路）。

约束（用户铁律 + memory）：
- 不降可见 blur/lens/形变/HDR；不拆 Tag 按压形变；不按压 tint-only（mem-076/087）
- 不改 `GlassSampleSession` 角色矩阵；不合并 Page/Overlay/Card 源（mem-099/100/093）
- 不卸载驻留、不降推理质量、不改 NPU 争用 Policy（mem-034/117）
- 旋转不得用冻结帧拉伸顶闪（mem-105/106/112）
- 推理保护窗只让 PreVec，玻璃参数不变（mem-101）

## Goals / Non-Goals

**Goals:**
- release/debug 均可拉的电量·温度·关键节点遥测 + UID 拉取脚本
- 修复 `NavigationPerfBooster` sustained boost 悬挂
- 壳层 frosted 消费者静止时复用上一帧采样，降 GPU 耗电；可见效果零改动
- HDR idle/视口回收审计 + 遥测打点
- 端侧驻留/PreVec 状态对齐遥测；仅修无 pending 且非首任务预热期的 preload 重复调度
- bump `1.4.7.10` / `14710` + README/UPGRADE

**Non-Goals:**
- 不卸载驻留、不降推理质量、不改 NPU/OpenCL 争用 Policy
- 不改 `GlassSampleSession` 角色矩阵 / `resolveUnifiedChromeHazeFrom` 角色解析
- 不对嵌套 chrome（overlay/Card/Menu 子 chrome）挂 DirtyGate
- 不新增可见 UI 元素（本 change 无视觉设计变更）
- 不引入新三方库

## Decisions

### D1: 遥测走 `Log.i` tag `LightSpot/Power`，不套 `BuildConfig.DEBUG`

**选择**：统一 `Log.i`，release/debug 均可见。
**理由**：用户要求双变体可拉；现有 `ThermalStateMonitor` 仅 DEBUG 是缺口。
**替代**：Timber/自建落盘 — 拒绝（引入新依赖；release 落盘无先例）。
**ProGuard**：须在 `proguard-rules.pro` 保留 `android.util.Log` 的 `i` 调用与 tag（核配置，T7）。

### D2: 心跳 30s + 变更即时，前后台 `ProcessLifecycleOwner` 控制启停

**选择**：前台 30s `Handler.postDelayed` 心跳；后台停；变更（热/电/省电/前后台）即时一条。
**理由**：30s 足够看趋势又不刷屏；后台停避免监控本身耗电。
**替代**：JobScheduler/WorkManager — 拒绝（过重，且本需求只在前台）。

### D3: `GlassSampleDirtyGate` 消费者侧优先，库不支持则回退源侧

**选择**（STOP_1 决策 `accept-consumer-with-b-fallback`）：先在壳层 frosted 消费者侧实现「复用上一帧」；若 Haze/Backdrop 库不暴露该 API，回退到源侧暂停 invalidation 传播。
**理由**：消费者侧更局部、风险小；源侧改动面大。
**前置验证**（T2 must-fix）：Phase 5 实现前先查 Haze `HazeState`/`hazeEffect` 与 Kyant `LayerBackdrop` 是否支持「复用上一帧」或「暂停 invalidation」。

### D4: DirtyGate 作用域写死壳层；嵌套 chrome 一律不挂

**壳层定义**（T11）：顶栏条 / 底栏 / Rail / 页级边渐隐 **主体**。其上的按钮/标签/chip/菜单一律算嵌套，不挂 Gate。
**理由**：mem-099/100 要求不改 glass-on-glass 矩阵；壳层与嵌套边界必须写死防误触。

### D5: DirtyGate 强制 live 的触发条件

- 滚动中（`isScrollInProgress`）
- 壳层按压（elevate/deform）
- 任一 overlay 打开或动画中
- 旋转 remount 期间（且禁用冻结帧作拉伸遮罩，mem-105/106/112）
- 首帧（无上一帧可复用）
- 浮层关闭后过渡窗（N ms/帧）再回 frozen，防闪旧帧（T5）

### D6: 省电/热状态升级时壳层更激进冻结（T3）

`isPowerSaveMode=true` 或 `thermal >= MODERATE` 时，壳层 Gate 用更激进冻结策略（仍不改 blur/lens/形变）。

### D7: `NavigationPerfBooster` 非正文 Start 默认超时 End

**选择**：非 `articleContentTransition` 的 `onNavigationStart` 加默认安全超时（800–1500ms）调度 `onNavigationEnd`；显式 `onNavigationEnd` 可取消。
**理由**：防 `setSustainedPerformanceMode(true)` 悬挂；正文路径保留既有手动/超时双路径。
**调用点审计**：MainActivity / LightSpotHomeTabPagerLayers / SettingsL2Content / InferenceTaskListScreen / ArticleHelper。

### D8: HDR 审计仅打点 + 视口回收，不 teardown GL

`HdrGlowGLSurfaceView` idle 打 `active` 事件；UltraHdr 视口外 Lazy 回收；idle 不 teardown GL（mem-117，teardown 致系统崩溃）；不得加黑遮罩（mem-116）。

### D9: 端侧仅遥测 + preload 空转判定（T8）

**preload 空转判定**：仅修「无 pending 用户任务 AND 非首任务预热期 AND 近期已 preload」的重复调度。首任务预热期与有 pending 任务的 preload 不动，护驻留首任务延迟。
**不改**：驻留 skip-unload 真值语义、`NativeInferenceContentionPolicy`、`prevec_foreground_allowed` 默认。

### D10: 推理保护窗协同（T10）

`UiPerformanceCoordinator.uiPerformanceProtected` 期间，壳层 DirtyGate 不得改 blur/lens/形变参数，仅可复用上一帧。chrome 禁订推理状态（mem-101）。

## Risks / Trade-offs

- **[R1] Haze/Backdrop 库不支持消费者侧复用上一帧** → 回退 D3 B 方案（源侧暂停 invalidation）；改动面变大但可见效果仍不变。前置 T2 验证。
- **[R2] DirtyGate 误挂嵌套 chrome** → 作用域写死 D4；单测锁 `GlassSampleSessionEquivalenceTest` 绿；新增 DirtyGate 作用域单测。
- **[R3] 浮层关闭闪旧帧** → D5 过渡窗；T5 在 Phase 5 验证。
- **[R4] 旋转期间冻结帧被误用拉伸** → D5 旋转强制 live + 铁律写死；mem-105/106/112 单测。
- **[R5] release ProGuard 删 Log.i** → D1 核 proguard-rules.pro；T7 验证。
- **[R6] 心跳本身耗电** → D2 后台停 + 30s 节流；可接受。
- **[R7] preload 空转判定伤驻留首任务** → D9 判定标准写死「无 pending AND 非首任务预热期」；T8 验证。
- **[R8] Boost 超时引入转场掉帧** → D7 超时取 800–1500ms 与现有非正文窗口量级一致；Phase 5 真机验。
- **[R9] 「大幅度降耗」上限受驻留热地板限制** → 预期管理：遥测先量化（T1），驻留不卸则热地板不降；用户已确认不削弱驻留。

## Migration Plan

1. 拉分支 `feature/power-thermal-1.4.7.10`（已拉）
2. bump `app/build.gradle.kts` versionCode `14709`→`14710`、versionName `1.4.7.09`→`1.4.7.10`
3. 写 README/UPGRADE `## 1.4.7.10 {#upgrade-14710}` 骨架
4. 实现 §1 遥测（PowerThermalTelemetry + ThermalStateMonitor 改 Log.i + pull 脚本）
5. 实现 §2.1 Boost 超时 End + 调用点审计
6. 前置 T2 验证 Haze/Backdrop API → 实现 §2.2 DirtyGate（A 或 B）
7. 实现 §2.3 HDR 审计 + §2.4 端侧旁路
8. 同步改单测（mem-056 TDD sync）
9. installDebug + manual-qa
10. 回滚策略：本 change 为新增 + 局部修改，无数据迁移；回滚 = revert 本分支 commits（需用户授权）

## Open Questions

- T2: Haze/Backdrop 是否支持「复用上一帧」API — **已验证（2026-07-26）**：Haze 2.0 `HazeState`/`hazeEffect` 与 Kyant `LayerBackdrop` 均不暴露「复用上一帧」公开 API；blur 每帧由 GraphicsLayer + RenderEffect 合成，源 GraphicsLayer 未 invalidate 时 GPU 层天然缓存。A 方案（消费者侧复用上一帧）无公开 API 落地；回退 B 方案（源侧暂停 invalidation），但需先真机量化确认静止时是否真在重采（T1）。
- T1: 真机量化主因 — Phase 5 前拉一次 `LightSpot/Power` log/power profile
- T5: 浮层关闭过渡窗具体 N ms/帧 — Phase 5 真机调
- T6: 首帧「有上一帧」判定阈值 — 实现时定
