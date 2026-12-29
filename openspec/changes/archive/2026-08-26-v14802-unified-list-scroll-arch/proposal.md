# Proposal: v14802-unified-list-scroll-arch

## Why

竖屏资讯 / 设置 / 播客列表滑动体感一顿一顿：设置主列表仍裸 `LazyColumn`（无 FastScrolling/卡池），三条列表会话分叉，且 Tab 壳仍每帧写无效 `toolbarVisibleState`。要在 **1.4.8.02** 把列表滚动收敛到统一会话契约并收编已落地的 DirectDraw/播客池/离屏 Home，**不**动密度、**不**降顶栏玻璃全精度跟手（2B）。

## What Changes

- **新建统一入口** `ProvideUnifiedListScroll`（`ui/unified/`）：必选 FastScrolling 会话；方案 C 可选卡池；**禁止**滑动起停打 `setUiPerformanceProtected`；卡片 skip-motion 仅跟 FastScrolling + programmatic/overlay/pane-drag（禁止慢滑翻整表 card motion）。
- **资讯 / 播客**：现有 `ProvideNewsFeedListScroll` / `ProvidePodcastListScroll` 改为薄封装调用统一入口（保留资讯 BackToTop Lite 等会话参数）。
- **设置主列表**：`SettingsScreen` LazyColumn 外包统一入口 + 方案 C 卡池。
- **设置子页 Lazy**：`SettingsSubpageLazyScaffold` 的 `ProvideFastScrolling` 换统一入口。
- **非 Lazy 设置子页**（STOP_1 `accept-assumption`）：`SettingsSubpageScaffold`（Column+`verticalScroll`）挂轻量滚动桥，与 Lazy 会话语义对齐；失败时不得假滚动态拖垮玻璃调度。
- **Tab 壳**：收敛 `MainActivity` `handleToolbarScrollByDy` / `toolbarVisibleState` 无效写读（改前全仓确认无订阅方）；底栏继续走现有 `portraitBottomTabScrollVisible`，本轮不恢复 scroll-hide 底栏。
- **收编会话 WIP**（STOP_1）：`HomeSnapshotDrawMode.DirectDraw`、播客卡池/恒 snap、`composeHomeTabLayer` 离屏卸树 — **同一 diff**，各自守卫/验收。
- **版本**：`1.4.8.02` / `14802`；README + UPGRADE 新块。
- **明确不做**：顶栏玻璃 hold/降采样/tint-only；关 Haze；拆按压形变；滑动关可见卡内 glass。
- **STOP_5 修订**：大屏 `sw>600` 密度冻结为 A/B 中点 ≈0.938（纳入本 change；取代原 1B「完全不动密度」）。
- **成功标准话术（STOP_2 must-fix）**：交付叙事为「对齐列表滚动会话 + 补齐设置路径 + 收编 WIP」；**不承诺**「消除所有顿感」（2B 顶栏全精度成本保留为地板）。
- **BREAKING**：无对外 API；设置主列表滚动会话与卡池行为对内变更。

## Capabilities

### New Capabilities

- `unified-list-scroll`：统一列表滚动会话契约（FastScrolling、卡池门控、禁保护窗、禁慢滑整表 motion、非 Lazy 桥、Settings/资讯/播客接入面）。

### Modified Capabilities

- `ui-component-layering`：可滚动主列表/设置 Lazy 壳须经统一入口；禁止 Screen 再裸挂分叉 FastScrolling 作为长期模式。
- `liquid-glass-rendering`：列表卡池 **方案 C 建池 / 方案 B 短路不建池**；滚动期禁止以性能为由关可见 glass / tint-only。
- `android-build-toolchain`：版本钉点 1.4.8.02 / 14802。
- `feed-cover-coordination`：资讯滚动会话改动不得破坏冷启动稳定窗（仅 defer 列表全量替换，不 defer 后台 fetch）。

## Impact

| 域 | 主文件 |
|----|--------|
| 统一滚动 | 新 `ProvideUnifiedListScroll`（或升格 FastScrolling）；`NewsFeedListScroll.kt`；`PodcastListScroll.kt`；`SettingsSubpageScaffold.kt` |
| 设置 | `SettingsScreen.kt` |
| Tab 壳 / 快照 | `MainActivity.kt`；`LightSpotHomeTabPagerLayers.kt`；`HomeSnapshotDrawMode.kt`（收编） |
| 单测 | 统一入口/Settings 守卫；既有 DirectDraw/播客/overlay hold；ANR 四件套 |
| 文档 | `README.md`；`UPGRADE.md` |

## 项目记忆合规

| 条目 | disposition（STOP_2） | 遵守方式 |
|------|----------------------|----------|
| mem-076 ANR 禁降视觉/动效 | must-fix | proposal/design/tasks 写死禁去 Haze/tint-only/拆形变；ANR 四件套门禁 |
| mem-101 uiPerformanceProtected | must-fix | 统一入口禁止列表滑动打保护窗；守卫单测 |
| mem-067 底栏 haze | must-fix | 只清 dead toolbar state；不改底栏 haze 架构 |
| mem-099/100 玻璃采样 | must-fix | 不旁路 GlassSampleSession/Policy；不双采；顶栏 2B 不改采样频率 |
| mem-007 冷启 feed | must-fix | 不改 refresh/defer 契约；manual-qa 含冷启后滑资讯 |
| mem-078 弹窗滚动按压 | must-fix | 本 change **不改** Dialog 滚动/按压路径；tasks 自检「未触碰」 |
| mem-080 blur 跨 pane | accept-risk | 本轮不改 blur 边界；横屏抽测即可 |
| 1B/2B 用户锁 | — | 不动密度；顶栏全精度跟手 |

无用户 override memory。surface：STOP_1 `mobile-native` → STOP_3 须映射 **`android-native`**（Ask）。
