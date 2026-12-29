## Why

前台运行时设备发烫、耗电异常，影响用户长时间使用体验与设备健康。液态玻璃静止时仍每帧重采、`NavigationPerfBooster` sustained boost 悬挂、HDR 与端侧驻留的热贡献均可能为主因，但当前**无 release/debug 均可拉的电量·温度·关键节点遥测**，无法量化归因；且壳层玻璃在界面静止时仍持续重采，是可降但未被治理的前台 GPU 耗电源。本 change 在**不降可见玻璃/形变/HDR 效果、不削弱端侧驻留与推理质量、不改错组件上组件（glass-on-glass）采样矩阵**的前提下，补齐遥测并架构级降低前台热耗。

## What Changes

- 新增 `PowerThermalTelemetry`：release/debug 均可见的 `Log.i`（tag `LightSpot/Power`），聚合热状态、电量百分比、电池温度、瞬时功率、省电模式、前后台、驻留/PreVec 模式、sustained boost、HDR glow 挂载、液态玻璃开关等字段；变更即时 + 前台 30s 心跳；`ACTION_BATTERY_CHANGED`/`PowerManager.isPowerSaveMode`/`ProcessLifecycleOwner` 订阅
- 扩展 `ThermalStateMonitor`：热状态 log 由 `BuildConfig.DEBUG` 改为 `Log.i`（release 也可见）
- 新增 `scripts/pull-power-thermal-log.sh`：基于 `logcat_release_debug.sh` 的 UID 路径薄封装，支持 `--out`/时间窗
- 修复 `NavigationPerfBooster` 悬挂：非 `articleContentTransition` 的 `onNavigationStart` 增加默认安全超时 `onNavigationEnd`（可被显式 End 取消）；审计所有裸 `Start` 调用点配对
- 新增 `GlassSampleDirtyGate`：**仅壳层**消费者（顶栏条、底栏/Rail、页级边渐隐）在静止且源无 invalidation 时复用上一帧采样；滚动/按压/浮层打开/动画期间强制 live；浮层关闭后过渡再冻结；首帧强制 live；旋转期间强制 live 且不得用冻结帧作拉伸遮罩
- 离屏不可见源收敛：竖屏 overlay `active=false`、离屏 Gallery 不注册第二套源；可见卡保持 Card 角色与既有 resolve
- HDR 审计：确认 `HdrGlowGLSurfaceView` idle `keepRendering=false` + headroom 1 并打点；UltraHdr 视口外不组合；禁止 idle teardown GL
- 端侧旁路遥测：`OnDeviceModelResidencyController` skip-unload / `LlmTaskRouter.preloadSummaryForResidency` skip 原因 / `PreVecRunModeGate` 模式切换对齐 `LightSpot/Power` tag；仅修无 pending 且非首任务预热期的 preload 重复调度
- **版本号更新**：`versionName` `1.4.7.09` → `1.4.7.10`，`versionCode` `14709` → `14710`（用户已授权）
- **README 与 UPGRADE 刷新**：新增 `## 1.4.7.10 {#upgrade-14710}` 章节

## Capabilities

### New Capabilities

- `power-thermal-telemetry`: 前台电量·温度·关键节点遥测与批量拉取；release/debug 双变体 `Log.i`；心跳与变更即时事件；UID logcat 拉取脚本

### Modified Capabilities

- `liquid-glass-rendering`: 壳层 frosted 消费者新增「静止 dirty 复用上一帧」渲染策略（DirtyGate），不改 blur/lens/形变参数与 glass-on-glass 采样矩阵
- `unified-topbar-frosted-glass`: 顶栏 frosted 消费者接入 DirtyGate 输入（滚动/按压/浮层状态）
- `hdr-display`: HDR glow idle 状态遥测打点；UltraHdr 视口外不组合；idle 不 teardown GL
- `on-device-mnn-inference`: 驻留 skip-unload / preload skip 原因对齐 Power 遥测；仅修无 pending 且非首任务预热期的 preload 重复调度，不卸载驻留
- `pre-vectorization-runtime`: PreVec 模式切换对齐 Power 遥测；不改争用 Policy 与前台默认 PAUSED
- `app-architecture-snapshot`: `NavigationPerfBooster` 非正文 Start 默认安全超时 End，防 sustained boost 悬挂

## Impact

- 新增文件：`app/src/main/java/com/xmankevin/lightspot/util/PowerThermalTelemetry.kt`、`scripts/pull-power-thermal-log.sh`、`app/src/main/java/com/xmankevin/lightspot/ui/unified/GlassSampleDirtyGate.kt`（或壳层 frosted 内挂）
- 修改文件：`ThermalStateMonitor.kt`、`NavigationPerfBooster.kt`、`AppContainer.kt`、`AdaptiveScaffold.kt`/`TopBarFrostedBackdrop.kt`/`FrostedChrome.kt`（壳层 Gate 接入）、`HdrGlowGLSurfaceView.kt`、`OnDeviceModelResidencyController.kt`、`LlmTaskRouter.kt`、`PreVecRunModeGate.kt`、`app/build.gradle.kts`、`README.md`、`UPGRADE.md`
- 依赖：复用 `BatteryManager`/`PowerManager`/`ProcessLifecycleOwner`；不引入新三方库
- 风险：DirtyGate 须不触 glass-on-glass 矩阵（mem-099/100）；Boost 超时须不引入转场掉帧；ProGuard 须保留 `Log.i`

## 项目记忆合规

本 change 触达以下 memory 条目并遵守：

- **mem-076/087** anr-no-degrade-visual：DirtyGate 不得变关 Haze / tint-only / 拆形变 / 降 blur；本 change 仅复用上一帧，blur/lens/形变参数零改动
- **mem-099** glass-sample-session：冻结 `GlassSampleRole` resolve 矩阵；禁止合并 Page/Overlay/Card；DirtyGate 仅挂壳层消费者侧
- **mem-100** overlay-capture-stack：嵌套 Dialog/Panel 采最内层背板；DirtyGate 不挂嵌套 chrome
- **mem-093** backdrop locals：Page/TopBar/Menu/Overlay/Card Backdrop Local 分离保持
- **mem-101** ui-performance-protect：推理保护窗期间 Gate 不得改 blur/lens/形变参数，仅可复用上一帧；chrome 禁订推理状态
- **mem-059** gradient-card-chrome：可见卡保持 Card 角色与既有 resolve；禁改采页源
- **mem-117** local-hdr-main-window-sdr：HDR 不回退整窗；本 change 仅 idle/视口回收审计
- **mem-034** prevec-npu-contention：不改争用 Policy；仅旁路空转 + 遥测
- **mem-042** no-rollback-without-head：实现期禁擅自 restore
- **mem-056** tdd-sync：改代码同步改单测
- **mem-083** upgrade-full-session-summary：README/UPGRADE 须覆盖本会话全部主题
- **mem-116** no-unauthorized-colormode-flash：HDR 审计不得擅自加黑遮罩
- **mem-105/106/112** rotation：DirtyGate 旋转期间强制 live + 不得用冻结帧拉伸顶闪
- **mem-077/078/085** dialog-width/scroll：DirtyGate 不得为躲裁切改弹窗尺寸
- **mem-081** panel-drag-keep-liquid-glass：面板拖拽期不得降级玻璃

## surface

`android-native`（installDebug + manual-qa）
