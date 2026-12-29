---
surface: android-native
visual-preview-enabled: false
req-deliver-change: v15008-detail-optimizations
version-bump-authorized: true
---

## Context

安卓手机上的 1.5.0.08。用户已定：栏目名聚光 / 听见 / 书房；Flash 展示名为 DeepSeek V4.1 Flash，接口 ID 为 `deepseek-flash`；只做刷新状态条，不做底岛变更；旧搜索供应商删除；过线藏光晕但不改时长；回顶先查清再改。

## Goals / Non-Goals

**Goals:**

- 空摘要卡与收起摘要卡同高。
- 资讯首页下拉刷新、状态条、搜索框加宽、去掉刷新钮。
- 三个栏目的名称、关联文案、线性和面性图标。
- 横屏飞回过分割线后隐藏控件光晕。
- 播客全页分享、语速、收藏和续播文字颜色。
- 回顶在超过现有阈值时稳定出现。
- DeepSeek Search/Fetch 公共方法，移除博查与 Serper，更新现有余额。
- Flash 展示名与接口 ID，以及旧档位、旧历史文案的认读。

**Non-Goals:**

- 不改底岛收拢、展开、拖动、玻璃和光晕尺寸。
- 不把搜索框挪走。
- 不改光晕消散时长、按下判定、单帧上限。
- 不新增玻璃采样层，不把玻璃画过分割线。
- 不改 `deepseek-v4-pro`。
- 不改端侧模型档位和争用。

## Decisions

1. 空摘要卡对齐收起高度：空内容区使用与收起内容区相同的高度，使整张卡一致。现在空区是 32dp，收起内容区是 100dp。
2. 下拉刷新调用现有 `HomeViewModel.refresh()` / `cancelRefresh()`。状态条只表达下拉、松手、正在刷新和停止。
3. 栏目名改在 `DefaultBottomToolbarItems` 及所有指这三个栏目的用户可见字符串和命令说明。横屏继续用这一套，不新做栏目列。
4. 过线藏光晕：飞回过程中，控件越过父子级分割线后，不再向现有 `HdrGlowOverlayCoordinator` 送这个光点。时长常量不动。不新建 `HdrGlowOverlayRoot` 或第二块 Surface。
5. 回顶：`LayerBackdropFloatingChromePortal` 在锚点尚未就绪时不登记，之后也不补登记。修法是锚点从没有变成有时补登记一次。滚动过程中不每帧调用 `set`。阈值函数 `shouldShowBackToTopForLazyList` 不改。不新增 Host，不新增采样层，不新增高动态层。
6. Search/Fetch 放在 `data/remote` 的公共方法，不把流水线写进 `LlmTaskRouter`。现有前缀拼接改为调用该方法。博查、Serper 及其工厂分支删除。
7. `DeepSeekModel.V4_FLASH` 改为 `deepseek-flash`，新的展示名改为 `DeepSeek V4.1 Flash`。读取 `cloud_model_capability_*` 时把 `deepseek-v4-flash` 当成 `deepseek-flash`。已经写入推理历史的 `pipelineDescription` 原样展示，不把旧名字替换成新名字。
8. 余额继续走 `LlmSettingsViewModel.queryBalance` 和云端设置页已有展示。

## 架构硬限制

- 玻璃采样只走现有方案 C 与 `GlassSampleSession` 角色。刷新状态条、栏目图标、分享菜单、语速、收藏、摘要卡都不调用 `rememberLayerBackdrop`，不新开采样源。
- 高动态光晕仍只有窗口上现有那一层。藏光晕是停止登记光点，不是再铺一层。
- 栏目图标用矢量。不新建着色器，不改 `UnifiedRuntimeShaderCache` 的构造次数，不改 `SourceLogoCache`。
- 下列实现保持 `aec0bc55` 的行为，本变更不改其键和调用时机：`FeedCoverViewportPrefetch`、`UnifiedSkippableMotion`、速览共用快照、`UnifiedRuntimeShaderCache`、`SourceLogoCache`。下拉刷新仍走现有 `refresh()`，不在滚动每帧重组整表。
- 博查与 Serper 的类、工厂分支和调用一并删除，不留空函数或恒假分支。

## Risks / Trade-offs

- 锚点补登记若每次布局都重挂，可能重播出现动画。登记必须在锚点从无到有时补一次，而不是随滚动反复拆装。
- 推理历史里的模型名是当时的记录。展示时不得替换成新名字。
- 删除博查和 Serper 后，没有 DeepSeek Key 时检索结果为空，生成按现在「没有检索前缀」继续，不新造一套失败页。

## Migration Plan

- 已保存的 Flash 档位 ID 在读取时映射，不要求用户重选。
- 已经写入推理历史的展示名不改文件，展示时也不映射成新名字。
- 版本字段只改 `versionName` 与 `versionCode`。

## Open Questions

无。设备已确认为安卓手机。开发前不出效果图。

## 项目记忆合规

遵守 proposal 中列出的 mem-136、mem-300、mem-080、mem-088、mem-303、mem-178、mem-139、mem-069、mem-306、mem-277、mem-289、mem-090、mem-293、mem-042。回顶修复不改阈值，不把分流提示和回顶拆成两套状态。

## 规格真改动

10 条新增要求，没有修改或删除旧要求。覆盖：下拉刷新与状态条、栏目名、过线藏光晕、播客全页按钮与续播颜色、回顶补登记、DeepSeek 搜索与 Flash 认读、摘要卡同高、命令说明。

## 统一审计报告

只审这次会改到的部分。

- 记忆合规：PASS。方案不改光晕时长、不改玻璃越线、不另做栏目列、不改底岛玻璃叠放、不改回顶阈值。
- 根因：回顶不出现是浮动登记在锚点晚到时没有补上。任务按补登记写，不改阈值。
- 测试：行为任务都有先写失败检查再改实现。版本和文档是核对后修改。
- 效果图：已确认不出。
- VERDICT：可以通过，进入写代码前的确认。
- 2026-11-24 补强：刷新状态条、回顶补登记、过线藏光晕、栏目图标都写明不新增采样层、不新增高动态层，并且不改 `aec0bc55` 的封面预热、列表重组收缩、速览快照、着色器与 logo 缓存。旧搜索供应商删除时不留空分支。
