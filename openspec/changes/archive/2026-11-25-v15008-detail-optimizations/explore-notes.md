---
type: Explore Notes
title: Explore — v15008-detail-optimizations
description: Phase 1 探索结论（req-to-deliver）。1.5.0.08 细节优化。
tags: [req-to-deliver, explore, phase-1]
timestamp: 2026-11-24T02:55:00+08:00
change: v15008-detail-optimizations
---

# 探索笔记 — 1.5.0.08 细节优化

graphify_bootstrap: exists。`graphify-out/graph.json` 已在。query「首页刷新 / 摘要卡 / 回顶 / 播客全页 / 光晕 / DeepSeek」落到 README、UPGRADE 和设置子页路由，没有收敛到实现文件。

investigator: skipped。本会话没有 cavecrew-investigator。query 未落到代码，改用直接读源码。

版本：`app/build.gradle.kts` 现在是 `1.5.0.07` / `15007`。调用写明改为 `1.5.0.08` / `15008`。本关不改版本字段。README 与 UPGRADE 留到实现阶段。

## 九条现状

1. **摘要卡高度**  
   `SummaryCard.kt`：有正文且收起时内容区高 `SummaryContentCollapsedHeight = 100.dp`；没有生成内容时用 `SummaryContentEmptyHeight = 32.dp` 的空盒子。底栏 `SummaryCardFooter` 两种情况都会画。整张卡的高度差主要来自这块内容区（100 对 32）。目标是整张卡在「没内容」时与「有内容且收起」一样高。

2. **资讯首页刷新**  
   刷新圆钮在 `HomeScreenSearchRow.kt`，搜索框右侧，`cliId = home.refresh`，点下去走 `viewModel.refresh()` / `cancelRefresh()`。搜索框暂时留在原处，右侧少这颗钮之后把宽度补上。下拉刷新还没有这条入口；命令目录里 `home.refresh` 的说明已经写成「首页下拉刷新」。自动刷新（打开、回前台）仍在 `HomeScreen.kt`。设计稿 v3 首页写的是：拿掉刷新钮，顶上往下拉刷新，状态条写「下拉刷新 / 松手刷新 / 正在刷新」。稿子还把搜索挪进光球；本条明确搜索框维持原位置，只加宽。

3. **三个栏目的名字和图标**  
   `BottomToolbarTabRow.kt` 的 `DefaultBottomToolbarItems`：资讯（`Article` 线/面）、播客（`PodcastIcons` 线/面）、设置（`Settings` 线/面）。设计稿 v3「已定的二十二项」写的是显示名 **聚光 / 听见 / 书房**，路由标识不变。调用原文括号是空的。线性和面性都要换；没有现成标准图标就自绘。

4. **横屏子栏飞回时的光晕**  
   子栏返回、控件往父栏/左栏飞时，原子栏上正在显示的按压光晕要在越过父子级分割线之后隐藏。记忆约束：普通点击光晕消散仍是 640ms、淡入 2.2，禁止为这个场景把光晕全局改短（mem-136）。光晕显隐只跟手指按下走（mem-178），消散单帧最多 16ms（mem-139）。玻璃层禁止画过分割线去修贴边模糊（mem-080、mem-088）。这条只藏越过分割线之后的那层光晕，不动模糊采样层。

5. **播客全页按钮**  
   `PodcastFullScreen.kt` 顶栏「更多」菜单里现在有收藏、分享文本、分享音频。`PodcastFullScreenPlaybackControls.kt` 语速是文案「语速 Nx」。`CliProductSurface` 已有 `podcast.player.share_text`、`podcast.player.share_audio`、`podcast.player.speed`。要做的是入口搬家：分享和语速同一排，间距用组件规范里已有的间距；语速改成语速图标加数值；分享点开统一菜单，两项仍调用现有分享；右上角更多改成收藏，样式与播客卡片上的收藏一致，全页里默认用系统暗色那套。

6. **自动续播文字颜色**  
   `PodcastPlaybackProgressLabels.kt`：倒计时「N 秒后自动续播」用 `colorScheme.primary`；右侧总时长 `PodcastPlaybackTotalDurationLabel` 用 `onSurfaceVariant`。左侧在非倒计时时，拖动中是 primary，否则也是 `onSurfaceVariant`。目标是倒计时文字改成和右侧进度数字一样的颜色（现在右侧是 `onSurfaceVariant`）。

7. **回到顶部有时不出现**  
   显隐在 `shouldShowBackToTopForLazyList`：视口高度有效时，第一项已经滚走，或第一项还在但滚过视口一半，就应该出现。首页叠层是 `HomeScreenBackToTopOverlay`。现象是资讯 TAB 上划到阈值后按钮概率性不出现，切走栏目再切回来会好。根因这一关没有钉死，不把某一种猜测定成修法。

8. **联网搜索改 DeepSeek Search/Fetch**  
   开关在设置里，键 `web_search_enabled`。现在的检索不走 DeepSeek：大陆博查、境外 Serper（`WebSearchProviderFactory`）。拼进提示词的路径在 `LlmTaskRouter.getWebSearchAugmentPrefix` / `augmentUserPromptWithWebSearch`。能对上的调用方：`SummaryCoordinator` 用前缀；`AnomalyWebEnricher` 自己拿 Provider。`augmentUserPromptWithWebSearch` 在 `app/src` 里没有别的调用点。余额查询和展示已经在云端大模型设置页（`LlmSettingsViewModel.queryBalance`、`CloudLlmSettingsScreen`「当前余额」）。Key 走应用里已有的 DeepSeek API Key（用户在云端大模型里设了就用设置值，否则用内置默认值）。新的 Search/Fetch 要做成公共方法，业务按需调用；调用后用现有余额查询更新现有展示位置。按门面约束，不要把这套再写进 `LlmTaskRouter` 的业务流水线。

9. **DeepSeek V4 Flash 文案与接口**  
   展示名和模型 ID 集中在 `DeepSeekModel`：ID `deepseek-v4-flash`，展示名 `DeepSeek V4 Flash`。定价页（2026-11-24 读取）写明：推荐模型名是 `deepseek-flash`，模型版本是 DeepSeek-V4.1-Flash-1017；旧名 `deepseek-v4-flash` 仍可调用，对应模型已下线，请求由 V4.1-Flash 提供服务并按 Flash 价格计费。展示名改成「DeepSeek V4.1 Flash」是本条写明的。接口 ID 改不改，见待确认。

## 历史记忆核对

| 条目 | 结论 |
|------|------|
| mem-136 光晕消散时长 | 已核对。横屏飞回只藏越过分割线后的光晕，不改全局消散。 |
| mem-178 光晕只跟按下 | 已核对。不改按压判定。 |
| mem-139 消散单帧 16ms | 已核对。不改帧预算。 |
| mem-080 / mem-088 玻璃不许画过分割线 | 已核对。这条不靠把玻璃画过分割线来做。 |
| mem-289 退出搜索的列表顶距 | 已核对。搜索框位置不动；加宽时不用估算高度去顶摘要卡。 |
| mem-297 播客全页收回路径 | 已核对。按钮搬家不改「从卡片打开再收回」的溶回。 |
| mem-090 刷新后要第二次冷启动才看见新资讯 | 待确认。下拉刷新要接到现有 `refresh()`，不另做一套列表替换。 |
| mem-010 / mem-034 等端侧争用 | 不适用。本条云端 Search/Fetch 与展示名，不改端侧档位。 |
| mem-042 禁止对照 HEAD 回滚 | 已核对。本关只读。 |

## 需求分析报告：1.5.0.08 细节优化

### 1. 问题定义

这一版把已经点名的几处界面对齐到设计稿 v3 里写明的做法，并改联网搜索所用的接口和 Flash 的展示名。核心问题是现有页面和稿子、以及现有联网搜索和 DeepSeek 文档，对不上。来源是用户本条版本说明。紧迫性是这一版要发 `1.5.0.08`。

### 2. 利益相关方

| 谁 | 诉求 |
|----|------|
| 日常使用者 | 首页刷新、栏目名字、播客全页、回顶按钮和摘要卡高度跟看到的一致 |
| 使用云端模型的人 | 联网搜索走 DeepSeek，余额仍显示在原来的位置；Flash 的名字和实际模型一致 |
| 维护命令目录的人 | 按钮搬家后，竖屏和横屏命令还能点到 |

### 3. 约束

- 搜索框留在资讯顶栏原位置，只因少一颗刷新钮而加宽。
- 三个栏目的路由标识不改，只改显示名和图标。
- 光晕时长、玻璃采样、芯片边距、端侧争用不在这版里改。
- 分享文本和分享音频继续调用现有功能。
- 版本号只按调用写明的 `1.5.0.08` / `15008` 改。
- 界面能点的操作要同时改命令目录。

### 4. 风险

| 风险 | 可能性 | 影响 | 应对 |
|------|--------|------|------|
| 回顶按钮根因猜错，修了仍概率不出现 | 中 | 资讯首页仍偶发没有回顶 | 先钉住「切栏目就好」的状态差，再改显隐 |
| 模型 ID 改成 `deepseek-flash` 后，已保存的旧档位对不上 | 中 | 云端能力档位失效或打到错误模型 | 先定 ID 改不改；若改，读写旧值要能对上 |
| 栏目改名后命令或文案仍写资讯/播客/设置 | 中 | 口头说的和界面不一致 | 显示名和命令说明一起改，路由标识不动 |
| 下拉刷新另写一套列表更新 | 低 | 又出现刷新完要重启才看见 | 接到现有 `refresh()` |

### 5. 建议方向

- 界面对齐稿子里已经点名的几处，功能调用保持现有的。
- 联网搜索改成 DeepSeek 的公共 Search/Fetch，调用方从现在的博查/Serper 前缀迁过去，余额仍走现有查询。
- Flash 的用户可见名字改成 V4.1；接口 ID 是否改成文档推荐的 `deepseek-flash`，单独拍板。

### 6. 待确认问题

- 三个栏目显示名是否就是稿子里的聚光、听见、书房。
- 模型 ID 保持 `deepseek-v4-flash`（文档写明旧名仍由 V4.1 承接），还是改成 `deepseek-flash`。

## 拟写入的文件

不写方案文件。本关只留这份探索笔记。
