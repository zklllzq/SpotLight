## Why

应用当前顶栏/底栏/横屏左栏使用 Haze 毛玻璃效果（API 31+），视觉质感与 iOS 26 液态玻璃（real-time lensing + Fresnel specular + adaptive tint）存在显著差距。同时 minSdk 26 维持了大量 API≤30 降级分支，增加渲染管线复杂度；「资讯缓存」设置页命名与入口位置已不符合其承载内容；「我的习惯」页面三组别卡片未完全遵循统一组件规范。本 change 将毛玻璃升级为液态玻璃（方案 B Haze 增强为默认 / 方案 C AGSL 真液态玻璃为可开关高阶模式），抬 minSdk 至 31 简化渲染管线，重构「更多设置」入口与「我的习惯」卡片规范，并以 1.4.7.01 发版。

## What Changes

- **液态玻璃渲染管线升级**：
  - 方案 B（默认）：Haze 多层 tint（基色 + 顶部白高光）+ rim light Canvas 边缘高光 + blurRadius 20→28dp + noiseFactor 0.15→0.06
  - 方案 C（开关开 + API 33+）：AGSL `RuntimeShader` + `RenderEffect.createRuntimeShaderEffect` 单 pass 完成 blur + lensing（UV remap 边缘向内 warp）+ Fresnel specular + rim light，以 iOS 26 液态玻璃视觉特征为目标
  - 新建 `LiquidGlassBackgroundLayer` 统一渲染入口，`FrostedBarBackgroundLayer` 委托给它，9 个现有调用点零改动
  - 新建 `LiquidGlassRenderer` 通用渲染器（RenderEffect 按 params key 缓存，动画期间零重建，inputScale 降采样）
  - 全局开关 `LocalLiquidGlassEnabled` CompositionLocal，应用根 Composable 树顶层注入
- **液态玻璃开关 + DataStore**：
  - 新建 `LiquidGlassSettingsDataStore`（`liquid_glass_enabled`，**默认 false**）
  - 「更多设置」页内新增「视觉效果」组 + `UnifiedSwitch`（仅 API 33+ 显示，副标题含"可能影响性能"说明）
  - 纳入个人配置导入导出（`ExportedConfig.liquidGlassEnabled: Boolean? = null` + `?.let` 写回，**CONFIG_VERSION 保持 1**）；跨 API 导入语义：31-32 尊重 true 值但走方案 B（无影响）
- **minSdk 26 → 31**：**BREAKING** — 删除 frosted 相关 7 处 API 31 降级分支 + 非 frosted 的 `< S` 早退；API≤30 设备无法升级
- **资讯缓存页 → 更多设置页**：
  - `FeedCacheSettingsScreen` → `MoreSettingsScreen`，标题「资讯缓存」→「更多设置」，路由 key `feed_cache`→`more_settings`
  - 入口从「资讯关注」组别移除，加到「其他工具」组别最下方，icon 改 `Icons.Outlined.Tune`
- **「我的习惯」页面卡片规范化**：三组别（关注主题/关注标签/近期阅读）从 `UnifiedCardContainer` + 卡片内自定义 Row 标题 拆为 `UnifiedSectionLabel` 组标签 + `UnifiedCard` 内容卡；内部标签继续用 `UnifiedTag`（已满足）；近期阅读列表项点击用 `UnifiedCard(onClick = {})` 空点击 + 内部 `Column.clickable` 保留逐项点击
- **版本号 1.4.7.01**：`versionCode 14622→14701` / `versionName "1.4.6.22"→"1.4.7.01"`（用户明示授权）
- **死代码清理**：删除 `TopBarFrostedHorizontalPlate`（FrostedChrome.kt:228-247，无调用方）
- **文档刷新**：README 首部版本行 + UPGRADE 新 1.4.7.01 块（含 minSdk 31 迁移说明、液态玻璃开关说明、卡片规范化说明）

## Capabilities

### New Capabilities

- `liquid-glass-rendering`: 液态玻璃渲染管线 — 方案 B（Haze 增强）+ 方案 C（AGSL 真液态玻璃）+ 全局开关 `LocalLiquidGlassEnabled` + 统一入口 `LiquidGlassBackgroundLayer` + 通用渲染器 `LiquidGlassRenderer`（RenderEffect 缓存/降采样/单 pass）+ 推理期间不降级 + 静态不重算功耗控制

### Modified Capabilities

- `unified-topbar-frosted-glass`: 毛玻璃 → 液态玻璃；删除 API≤30 降级分支（minSdk 31）；样式参数升级（blurRadius 28dp / noiseFactor 0.06 / 多层 tint / rim light）；`FrostedBarBackgroundLayer` 委托给 `LiquidGlassBackgroundLayer`
- `config-import-export`: 新增 `liquid_glass_enabled` 布尔字段纳入导入导出；`CONFIG_VERSION` 保持 1；范式 A（`Boolean? = null` + `?.let` 写回）；跨 API 导入语义（31-32 尊重 true 但走方案 B）
- `ui-component-layering`: 新增 `LiquidGlassBackgroundLayer` 统一渲染入口层 + `LocalLiquidGlassEnabled` 全局 CompositionLocal；「我的习惯」页面三组别卡片规范化（`UnifiedSectionLabel` + `UnifiedCard` 拆分）

## Impact

**构建配置**：
- `app/build.gradle.kts`：`minSdk 26→31`、`versionCode 14622→14701`、`versionName "1.4.6.22"→"1.4.7.01"`

**渲染管线（unified 层）**：
- 改：`FrostedChrome.kt`（applyFrostedBarStyle→applyLiquidGlassBarStyle + rim light + 删降级分支 + 删 TopBarFrostedHorizontalPlate）、`UnifiedTopBar.kt`、`UnifiedBottomToolbar.kt`、`UnifiedNavigationRail.kt`、`AdaptiveScaffold.kt`、`TopBarFrostedBackdrop.kt`、`HorizontalScrollFade.kt`、`UnifiedPanelBlur.kt`
- 新建：`LiquidGlassBackgroundLayer.kt`、`LiquidGlassRenderer.kt`、`LocalLiquidGlassEnabled.kt`、`res/raw/liquid_glass.agsl`

**DataStore + 配置导入导出**：
- 新建：`LiquidGlassSettingsDataStore.kt`
- 改：`ConfigExportImport.kt`、`ConfigExportImportStreamImport.kt`、`ConfigImportExportScreen.kt`、`AppContainer.kt`

**设置页面**：
- 重命名：`FeedCacheSettingsScreen.kt`→`MoreSettingsScreen.kt`
- 改：`SettingsScreen.kt`（入口迁移）、`LightSpotHomeTabPagerLayers.kt`、`MainActivity.kt`（路由分发）

**「我的习惯」页面**：
- 改：`MyAiProfileScreen.kt`（三组别卡片重构）

**MainActivity 顶层注入**：
- 改：`MainActivity.kt`（`CompositionLocalProvider(LocalLiquidGlassEnabled provides ...)` 顶层注入）

**文档**：
- `README.md`（首部版本行）、`UPGRADE.md`（新 1.4.7.01 块）

**测试**：
- 新建：`ConfigExportImportLiquidGlassRoundTripTest.kt`（配置导入导出往返 + 旧包缺字段不覆盖）

**依赖**：
- Haze 1.6.10（保持，方案 B 用）；AGSL/RuntimeShader（API 33+ 系统内置，无新依赖）

## 项目记忆合规

- **mem-003 topbar-frosted-glass**（high）：本 change 删除 API≤30 降级分支，与 memory「TopBar 毛玻璃仅 API 31+，API≤30 保持 primaryContainer 纯色不得半透明回退」一致；minSdk 31 后降级分支不存在，Phase 7 将 supersedes 更新该条目
- **mem-004 chip-layout-margins**（high）：本 change 不动 `unified-components.mdc` 冻结数值（16/8/6/40/10.dp）；rim light Canvas 仅在 `FrostedBarBackgroundLayer` 内 `matchParentSize` 叠加，不改 chip 行 `contentPadding`/`Spacer`/行高
- **mem-010 llm-prompt-quality**（high）：本 change 推理期间**不降级**液态玻璃，不缩短 LLM 输入换 NPU/GPU 性能；靠 AGSL 单 pass + 降采样 + 静态不重算 + RenderEffect 缓存控制 GPU 占用；主 LLM 推理后端为 MNN（CPU/OpenCL/Vulkan 按设备自动选），Embedding 为 NPU/OpenCL，AGSL 在 GPU 合成单元与推理错峰
- **mem-001 unified-dialog-fade**（high）：本 change 不动 UnifiedDialog 长内容渐隐；未来 UnifiedDialog 接入液态玻璃时复用 `LocalLiquidGlassEnabled` + `LiquidGlassRenderer`，须遵守 `VerticalScrollWithFadeEdge`
- **mem-015 unified-panel-gesture**（high）：本 change 不动统一面板手势；未来 UnifiedPanel 接入液态玻璃时复用全局开关，须遵守把手回弹/正文滚动不驱动收起
- **mem-018/029 foreground-task-lease / capability-userstop**：不适用（本 change 不动前台任务租约/能力生命周期）
