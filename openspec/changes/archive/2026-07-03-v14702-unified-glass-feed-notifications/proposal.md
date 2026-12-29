## Why

1.4.7.01 已建立 `LiquidGlassBackgroundLayer` 与 Haze 2.0 方案 B 统一渲染入口，但液态玻璃开关尚未驱动渲染分派，且按钮/标签/输入/提示/回到顶部等 unified 组件未接入同一架构。同时资讯页回顶、Feed 刷新/筛选动效、推理 FGS 横幅通知、以及 per-capability 云端 DeepSeek 档位配置存在明确体验缺陷。本 change 以 **1.4.7.02** 一次性修复并扩展 glass 架构，为后续方案 C 全局切换预留开关分派。

## What Changes

- **统一组件 glass 扩展（需求 1）**：
  - `UnifiedIconButton` / `UnifiedCapsuleButton` / `UnifiedCircleButton` / `UnifiedBackToTop` / `UnifiedTip` / `UnifiedTag` / `UnifiedSearchField` / `UnifiedFormField` 接入 `LiquidGlassBackgroundLayer`（与顶栏相同 Haze 采样链）
  - **`LocalLiquidGlassEnabled` 接线**：1.4.7.02 **开/关均渲染方案 B**（视觉相同）；架构分派预留 **未来开=C / 关=B**
  - 范围：**顶栏/Feed 浮层/页面 chrome 内**；Dialog/Panel 内组件 **不在本版范围**（无 hazeSource 时走现有 solid 降级，proposal 明确）
  - 设置页文案更新：说明当前均为增强毛玻璃，后续升级液态玻璃
- **顶栏背板 scroll 联动（需求 8）**：
  - 内容未滚入顶栏区域时 **隐藏** frosted 背板；滚入后 **显示**，带过渡动画
  - chip 渐隐 mask **与背板同步**隐藏/显示
  - **移除 L 形 chrome 定义**：回归 **独立** `UnifiedTopBar` + `UnifiedNavigationRail`；**页面背景 haze 采样链不变**
  - `UnifiedTopBar` refactor 消除内联 duplicate Haze，统一走 `LiquidGlassBackgroundLayer`
- **推理任务通知静默化（需求 2）**：
  - `InferenceService` channel 降为 `IMPORTANCE_LOW`，移除 heads-up/banner；通知中心 + 锁屏可见，无声音/振动
- **资讯内容页回顶修复（需求 3/4）**：
  - 移除回顶后多余 slide-down / placement 动画
  - 一次 `scrollToItem(0, offset=0)` 到 **真顶**（`firstVisibleItemIndex==0 && scrollOffset==0`）
- **Feed 刷新及时性（需求 5）**：
  - 用户手动刷新 **绕过** 冷启动稳定窗 defer
  - pending flush **事件驱动**；减少 items→sections 异步空窗
- **Feed 筛选动效（需求 6）**：
  - Lazy key 稳定化（去掉 `filterKey` 前缀）
  - 引入 Feed motion policy，与推理任务列表 **同规格**（320ms newEnter / 520ms groupMove）
- **AI 能力云端 DeepSeek 档位（需求 7）**：
  - 每 capability 可选 DeepSeek V4 Flash / Pro（样式对齐端侧档位 picker）
  - **移除** `modelIdForAiProfileCloudRefresh` 等 trigger 默认；**统一 follow** AI 能力管理中的档位设置
  - `ExportedLlmSettings.capability_cloud_models` 纯加法；**CONFIG_VERSION 保持 1**
- **版本号 1.4.7.02**：`versionCode 14701→14702` / `versionName "1.4.7.01"→"1.4.7.02"`
- **文档刷新**：README + UPGRADE 新 1.4.7.02 块

## Capabilities

### New Capabilities

（无 — 均扩展既有 capability）

### Modified Capabilities

- `liquid-glass-rendering`: 开关驱动渲染分派架构（1.4.7.02 开/关均 B；未来开 C 关 B）；扩展至 unified 交互组件；设置页文案
- `unified-topbar-frosted-glass`: scroll 联动背板显隐 + 渐隐同步；移除 L 形 chrome；顶栏 refactor 至 `LiquidGlassBackgroundLayer`
- `ui-component-layering`: unified 按钮/标签/输入/提示/回顶 glass 接入范围与降级规则
- `feed-refresh-visibility`: 手动刷新 bypass 稳定窗；prompt flush；sections 更新及时性
- `inference-task-list-ui`: Feed 筛选动效对齐规格（cross-reference motion policy）
- `article-content-rendering`: 回顶 one-shot + 去除多余动画
- `ai-task-orchestration`: 推理 FGS 通知静默化（IMPORTANCE_LOW）
- `config-import-export`: `capability_cloud_models` 字段；CONFIG_VERSION 不变
- `ai-profile-settings`: per-capability 云端 DeepSeek 档位 UI + 移除 trigger 默认路由

## Impact

**UI unified 层**：`LiquidGlassBackgroundLayer.kt`、`FrostedChrome.kt`、`UnifiedTopBar.kt`、`UnifiedButton.kt`、`UnifiedTag.kt`、`UnifiedTip.kt`、`UnifiedTextField.kt`、`TopBarFrostedBackdrop.kt`、`AdaptiveScaffold.kt`（移除 L 形）

**Screens**：`HomeScreen.kt`、`HomeViewModel.kt`、`ArticleScreen.kt`、`ArticleBlockList.kt`、`AiCapabilitySettingsScreen.kt`、`MoreSettingsScreen.kt`

**Services**：`InferenceService.kt`

**Data/Routing**：`DeepSeekModel.kt`、`OnDeviceLlmDataStore.kt`、`LlmTaskRouter.kt`、`ConfigExportImport.kt`、`ConfigExportImportStreamImport.kt`

**Tests**：回顶行为、Feed motion key、配置 round-trip、通知 channel importance

## 项目记忆合规

- **mem-003/039**（high）：接线 `LocalLiquidGlassEnabled`；1.4.7.02 开/关均 B；未来 C 分派同一开关；子树禁止覆盖 provides
- **mem-004**（high）：glass 仅 `matchParentSize` 背景层；**禁止**改 chip 冻结边距/行高
- **mem-040**（high）：不引入方案 C / 自研 AGSL；1.4.7.02 仍 Haze 2.0 方案 B
- **mem-013/007/011**（high）：Feed 手动刷新 bypass 稳定窗；有筛选时同步 computeSections；pending flush 事件驱动
- **mem-033**（high）：Feed stable key 须防 duplicate link crash
- **mem-010**（high）：需求 7 仅改云端 model 路由，不缩短 LLM 输入
