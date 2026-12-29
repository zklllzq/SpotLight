## Why

设置 Tab L2/L3/L4 在横竖屏切换时整页 remount，页面内状态（筛选选中、Tag 行 scroll、Flow 空初值、列表首帧重排、顶栏背板闪）反复丢失；现有 `SettingsSubPageRemountMemory` 与各 Screen 私有 bootstrap 补丁不可测试、不可复用。需在**不动父子级路由架构**前提下，用层级无关通用机制收编并覆盖 L2/L3/L4（播客全屏除外），交付 **1.4.7.08**。

## What Changes

- 新增 **RotationPageStatePreserver**（机制 A）：进程级 pageKey 状态包；`SettingsSubPageRemountMemory` / `ArticleHeavyContentGateMemory` 内部委托，API 保留
- 新增 **RotationDataBootstrap**（机制 B）：`collectAsStateWithBootstrap` + DataStore `lastValue`
- 新增 **shouldResetSelection** settle gate（机制 C）+ 单测
- **重挂首帧动画抑制**（机制 D）：presented 命中时子树 `LocalHomeFeedSkipInitialListAnimations`；去 MyAiProfile 480ms 特例；Local 作用域仅 L2/L3 子树
- **scroll hoist**（机制 E）：L2 Tag 行 saveable；播客 Tab 文章 scroll 统一 `podcast:article_pane` namespace
- **所有 L2** 至少接入 D；四页痛点全量 A–E；L3 推理详情 bootstrap+presented
- **横屏 L2** 设置子页改为 Push slide（STOP_2 `stop2-d-s4` must-fix），仅改 `PaneNavDirection`，不动 BackHandler/子栈
- **L2 进入动画**（PortraitForegroundPageCaptureHost active 路径）纳入本 change 交付（STOP_2 `stop2-d-s5`）
- **不**延长 `beginFreeze` 等待时长（STOP_2 A2 用户决策：不允许旋转迟滞）
- 版本 **1.4.7.08** / 14708；README + UPGRADE §1.4.7.08

## Capabilities

### New Capabilities

- `rotation-page-state-preserve`: L2/L3/L4 旋转 remount 后页面内状态（筛选/scroll/presented/bootstrap/列表首帧抑制）保留契约；Preserver/Bootstrap/settle gate 行为与验收

### Modified Capabilities

- `app-architecture-snapshot`: 增补 adaptive 旋转状态保留、横屏 L2 Push 转场、Preserver 与 HeavyContentGate 委托等价性要求

## Impact

- **代码**：`ui/adaptive/`（Preserver、Bootstrap、AdaptivePaneScrollStates）；`ui/unified/UnifiedListAnimations.kt`；L2 Screens（全量 D，四页 A–E）；`InferenceTaskDetailPane`；`LightSpotHomeTabPagerLayers.kt`（横屏 L2 Push）；`PortraitForegroundPageCaptureHost.kt`（已修动画，纳入交付）
- **测试**：gate / preserver / bootstrap 单测；Preserver↔HeavyContentGate 等价回归；铁律四件套仍须绿
- **文档**：README、UPGRADE 1.4.7.08（mem-083 全会话摘要）
- **排除**：播客全屏 `expandedPodcastEntry`；**不**改 freeze 时长；**不** movableContentOf / 不合并横竖屏树

## 项目记忆合规

| mem | 遵守方式 |
|-----|----------|
| mem-004 chip 边距 | E 仅 hoist scroll，不改 padding/margin |
| mem-042 无授权回滚 | 收编委托，禁止 restore 整文件 |
| mem-056 TDD | gate/preserver/bootstrap 同 task 单测 |
| mem-076 ANR 禁降视觉 | 不延长 freeze；不降 blur/形变 |
| mem-083 UPGRADE | §1.4.7.08 覆盖五机制+横屏 L2+Host 动画 |
| mem-086 Tag 回归 | D 机制 Local 仅 L2/L3 子树 provides |
