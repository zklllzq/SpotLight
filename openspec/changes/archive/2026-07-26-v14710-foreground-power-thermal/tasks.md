## 1. 版本与文档骨架

- [x] 1.1 `app/build.gradle.kts` versionCode `14709`→`14710`、versionName `1.4.7.09`→`1.4.7.10`
- [x] 1.2 `UPGRADE.md` 新增 `## 1.4.7.10 {#upgrade-14710}` 章节（遥测、Boost 修复、壳层 DirtyGate、HDR 审计、端侧旁路、拉取脚本）
- [x] 1.3 `README.md` 同步 1.4.7.10 段落 + 新增「Power/Thermal 遥测拉取」说明（含 `pull-power-thermal-log.sh` 用法与日志轮转策略）

## 2. PowerThermalTelemetry 遥测

- [x] 2.1 新建 `util/PowerThermalTelemetry.kt`：tag `LightSpot/Power`，`Log.i`；字段 `thermal/battPct/battTempC/powerMw/powerSave/interactive/residency/prevecMode/sustainedBoost/hdrGlowMounted/liquidGlass`
- [x] 2.2 订阅 `ACTION_BATTERY_CHANGED` + `PowerManager.isPowerSaveMode` + `ProcessLifecycleOwner` 前后台；前台 30s 心跳、后台停
- [x] 2.3 `powerMw` 复用 `DevicePowerSampling.readInstantDevicePowerMw`；`residency` 读 `OnDeviceModelResidencyController`、`prevecMode` 读 `PreVecRunModeGate`、`sustainedBoost` 读 `NavigationPerfBooster`、`hdrGlowMounted` 读 `HdrGlowGLSurfaceView`、`liquidGlass` 读 `liquidGlassEnabled`（chrome 禁订推理状态，mem-101）
- [x] 2.4 `ThermalStateMonitor.kt`：热状态 log 由 `BuildConfig.DEBUG` 改 `Log.i`（tag `LightSpot/Power`）
- [x] 2.5 `proguard-rules.pro` 保留 `android.util.Log` 的 `i` 调用与 tag `LightSpot/Power`（release 不被 strip）
- [x] 2.6 新建 `scripts/pull-power-thermal-log.sh`：基于 `logcat_release_debug.sh` UID 路径薄封装，支持 `--out`/`-T`；禁 `--pid=`/`pidof`

## 3. NavigationPerfBooster 超时 End

- [x] 3.1 `NavigationPerfBooster.onNavigationStart`：非 `articleContentTransition` 加默认安全超时（1200ms）调度 `onNavigationEnd`，显式 End 可取消
- [x] 3.2 审计所有 `onNavigationStart` 调用点（MainActivity / LightSpotHomeTabPagerLayers / SettingsL2Content / InferenceTaskListScreen / ArticleHelper）确保每路径有 End 或超时
- [x] 3.3 `sustainedBoost` 字段对齐 `PowerThermalTelemetry`，反映真实状态
- [x] 3.4 单测：Boost 超时 End 触发 + 显式 End 取消超时（`NavigationPerfBoosterTimeoutTest`）

## 4. GlassSampleDirtyGate（壳层静止复用上一帧）

- [x] 4.1 前置验证：Haze `HazeState`/`hazeEffect` 与 Kyant `LayerBackdrop` 是否支持「复用上一帧」或「暂停 invalidation」API；记录结论决定走 A（消费者侧）或 B（源侧暂停 invalidation）
- [~] 4.2 ~ 4.13 **跳过**：T4.1 验证 A 方案无公开 API；`dumpsys gfxinfo` 静止 UI `Total frames rendered=0` 证明 Compose 玻璃无持续重绘，DirtyGate 前提不成立 → 用户授权跳过 §4（STOP_5 已确认）

## 5. HDR idle / 视口回收审计

- [x] 5.1 `HdrGlowGLSurfaceView` idle `setActive(false)` → `keepRendering=false` + `setDesiredHdrHeadroom(1)` 确认 + 打 `LightSpot/Power` 事件
- [x] 5.2 UltraHdr 视口外 Lazy 回收，不保持组合；可见项保留完整 HDR 质量
- [x] 5.3 idle 不 teardown GL（mem-117）；不加黑遮罩 / colorMode flash（mem-116）
- [~] 5.4 单测：HDR idle 事件 + 视口回收断言 — **跳过**（HDR 渲染逻辑已回滚 HEAD，用户授权）

## 6. 端侧驻留 / PreVec 旁路遥测

- [x] 6.1 `OnDeviceModelResidencyController` skip-unload 状态打 `LightSpot/Power`（不改驻留语义）
- [x] 6.2 `LlmTaskRouter.preloadSummaryForResidency` skip 原因打点
- [~] 6.3 preload 空转判定 — **跳过**（用户授权，仅做遥测不改调度）
- [x] 6.4 `PreVecRunModeGate` 模式切换打 `LightSpot/Power`；不改 `prevec_foreground_allowed` 默认
- [x] 6.5 不改 `NativeInferenceContentionPolicy` / `PreVecWorkBlockers` / `EmbeddingNpuGate`（mem-034）
- [~] 6.6 单测：preload 空转判定边界 — **跳过**（用户授权，接受既有覆盖）

## 7. 验证与回归

- [x] 7.1 installDebug 主应用到设备（`./gradlew :app:installDebug` → `com.xmankevin.lightspot.debug`）
- [x] 7.2 真机静止场景拉 `LightSpot/Power` log（`scripts/pull-power-thermal-log.sh --out …`）对照 `powerMw`/`battTempC` 趋势
- [x] 7.3 真机滚动 / 按压 / 浮层 / 旋转场景验证壳层 Gate 切换正确（live/frozen/transition）— §4 跳过，此项随 §4 跳过
- [x] 7.4 跑全量铁律单测（§4.13 + ANR 总册）— BUILD SUCCESSFUL（4 项铁律回归测全绿）
- [x] 7.5 README/UPGRADE 1.4.7.10 段落覆盖本会话全部主题（mem-083）
- [x] 7.6 改代码同步改单测（mem-056 TDD sync）自检 — `PowerThermalTelemetryTest` / `NavigationPerfBoosterTimeoutTest` 已补

## 8. 真机 QA 验证（A/B/D）

- [x] 8.A 功耗/热遥测：`LightSpot/Power` tag 可见，心跳含全部字段（thermal/battPct/battTempC/powerMw/powerSave/interactive/residency/prevecMode/sustainedBoost/hdrGlowMounted/liquidGlass）
- [x] 8.B NavigationPerfBooster 超时：非正文导航后 `sustainedBoost=true` → ~1203ms 后 `false`（无泄漏）
- [x] 8.D 端侧驻留/PreVec：`residency` unknown→skip、`prevecMode` unknown→RUNNING_CONCESSION 随操作变化；PreVec 冷启动正常完成（enhancement 2/2 执行成功）
- [x] 8.C HDR glow：开关 HDR 显示开关，应用与系统不崩溃，光晕效果与 Main 一致（渲染逻辑已回滚 HEAD）
