---
type: Explore Notes
title: Explore — v15105-habit-insight-prevec
description: Phase 1 探索结论（req-to-deliver）。
tags: [req-to-deliver, explore, phase-1]
timestamp: 2026-12-24T03:45:00Z
change: v15105-habit-insight-prevec
---

# Explore — v15105-habit-insight-prevec

只读探索。不写业务代码。版本字段本关不改；调用已明示 `1.5.1.05` / `15105`，当前包仍是 `1.5.1.04` / `15104`。

- graphify_bootstrap: ok（无 graph.json，已委派 bootstrap `update .`；随后 query）
- investigator: used — 仓大；graphify 对「补一篇 / 我的习惯」未收敛到 ≤3 入口。环境无 cavecrew-investigator，改用 explore 子代理 + 锚点 Read/Grep
- 路径：INIT 选「先看代码，再把需求讲清楚」

## 需求原文（调用消息）

1. 修复：我的习惯页点「补一篇」打开资讯后，返回无缝动画绑错；应绑进入前点过的那张补一篇按钮所在卡片。
2. 优化：阅读洞察里读过、平均深度、盲点按卡片宽度自适应栅格，数字和标签垂直居中。
3. 调整：把关注主题、关注标签、排斥主题、不感兴趣样例融入阅读洞察，重做披露，不再单独成组；与已有洞察数据重复的去重。并确认 AI 画像 ABCD 层结构、采集、计算、推理是否要改，以及会读画像的关联业务是否要跟着改。
4. 修复：切换筛选导致阅读洞察卡片高度变化时，要走统一卡片高度形变过渡。
5. 调整：本周 / 上周 / 近 30 天筛选目前是组标签和卡片中间的一行标签，观感怪，要优化交互和视觉。
6. 修复：端侧 AI 收藏 / AI 收藏 + 主题分类 / AI 翻译之后，后台增强预向量化失败率高，要手动重试才成功。

用户本轮没有点名：改书房摘要卡版式、改首卡四格、改冻结边距、改玻璃/形变地板、删画像 B 层字段。

## 现状（代码事实）

### 习惯页结构（`MyAiProfileScreen.kt`）

自上而下：日上限提示 → 极光首卡 → **阅读洞察**（`myAiProfileInsightItems`）→ 有画像且列表非空时 **关注主题 / 关注标签 / 排斥主题 / 不感兴趣样例** 四组独立 `UnifiedSectionLabel` + 卡 → 近期阅读 → 画像刷新。

Screen 只订本页 VM（mem-231）。洞察与四组数据都来自 `MyAiProfileViewModel`。

### 阅读洞察指标

`MyAiProfileInsightItems.kt` 147–157：三指标是固定 `Row` + `SpaceBetween`，每格 `InsightBigNumber` 竖排数字+标签，**没有**按卡宽算列，也没有垂直居中容器。

同页兴趣漂移已用 `UnifiedInsightMetricGrid`（`UnifiedInsightSignalCard.kt` 40–82）：`BoxWithConstraints`，宽 ≥300→2 列、≥520→3、≥720→4。三指标没用这套。

书房摘要卡 / 习惯页首卡的本周数字是另一套极光卡 metrics（`UnifiedAuroraHabitCard.kt`），与洞察主卡不是同一布局。mem-335 只锁「本周计算同一套」，不锁版式。

### 周期筛选

`MyAiProfileInsightItems.kt` 67–108：组标签「阅读洞察」之后、主卡之前，一行 `UnifiedSelectableLargeTag` + `UnifiedTagFlow`。仅当可见周期 > 1 才出现。上一版（1.5.1.04 / 登记表 R-10）书面要求就是「周期筛选改用大尺寸可选中标签」「筛选与卡片留独立卡间距」。本轮用户说这一行看起来奇怪，要改交互和视觉，但**没有点名改成哪一种控件**。工程里已有统一分段控件规格（`unified-segmented-control`），本关不代选。

CLI：`settings.profile.insight.this_week` / `.last_week` / `.last_30_days`。改形态须命令编号不变、链路同步（`app-cli-sync.mdc`）。

### 换周期高度

洞察主卡、主题占比、漂移、盲点的 Lazy `key` 都带 `$periodKey`（如 `insight_period_card_$periodKey`）。换周期等于换掉整项，动效走 `animateItem` 列表变换。上一版 R-10 书面要求「周期切换走列表变换动画」。

`UnifiedCard` 默认已挂内容高度形变（`animateContentSize = null` 时跟 `UnifiedContentSizeAnimationSpec`）。当前换周期不是「同一张卡内容变高变矮」，所以看不到统一卡片高度形变。用户本轮要求切筛选时走统一卡片高度自适应形变，与上一版已验收的列表变换不是同一条表现。

### 补一篇返回绑定

- 按钮在盲点 `UnifiedInsightSignalCard` 的 `trailing`（`MyAiProfileInsightItems.kt` 234–254）。
- 该卡内部 `UnifiedCard(onClick = {})`，**没传** `anchorKey`（`UnifiedInsightSignalCard.kt` 149–152）。
- 卡内点击仍会 `FluxGrowOriginStore.capture` + `noteOpenedAnchor(entryAnchorKey)`（`UnifiedCard.kt` 425–450）。`entryAnchorKey` 为空时 `noteOpenedAnchor` 直接 return（`FluxGrowOriginStore.kt` 141–142）。
- 开文：`onFillArticleClick` → `onReadingFactClick` → `onOpenArticleLink` → `pushSettingsArticle(link)`（`PortraitSettingsL2Host.kt` 168–180）。近期阅读行走的是 `pushSettingsArticleItem`，补一篇没走带 FeedItem 的那条。
- 子栏换页键：`articlePaneMotionKey(link)` 仅当 `openedAnchorKey` 非空且 `openedArticleLink == link` 且入口键 ≠ link 时才用非 link 入口；否则退回 **link**（`FluxGrowOriginStore.kt` 155–161）。习惯页补一篇路径没有写 `openedArticleLink`。
- 近期阅读 `FeedCard` 的 `anchorKey = item.link`（`FeedCard.kt` 132、171）。同一篇若也出现在近期阅读，返回会落到那张资讯卡，而不是盲点卡。
- 登记表 V-04：卡内按钮打开的页也从**整张卡**长出、收回整张卡。用户本轮也要求绑「补一篇按钮所在卡片组件」。

### AI 画像 ABCD

| 层 | 落点 | 内容 |
|---|---|---|
| A | `AiUserProfile.readerSummary` | 自然语言读者总结，LLM 生成 |
| B | 同份 JSON | 关注主题/标签、排斥主题、不感兴趣样例、阅读事实 |
| C | 同份 JSON | 关注计数、不感兴趣条数/向量数 |
| D | **另一库** `ReadingInsightsDataStore` | 周期快照：关注主题、漂移、盲点 |

D 生成：`AiProfileRunner.refreshReadingInsightLayer` → `generateReadingInsightLayer`，输入含 A+B、收藏摘要、稍后读、不感兴趣样例、收藏播客标题。洞察失败只打日志，不把画像任务判失败。

展示层 `deriveReadingInsight`：读过/深度/主题占比/漂移/盲点按周期和阅读事实**现算**。主题占比候选已合并快照 `focusTopics` 与画像关注主题+标签（`readingInsightShareTopics`）。盲点判断用关注主题+标签（`readingInsightFollowNeedles`）。**算法层已交叉，UI 仍双披露。**

习惯页首卡已经展示主题数、标签数、不感兴趣数、向量数（UPGRADE 1.5.1.04）。四组标签列表仍在洞察下面单独成组。

### 会读画像的业务（D 层几乎只给习惯页和书房摘要）

| 消费方 | 读什么 | 是否读 D |
|---|---|---|
| 收件箱分流 `AiUserProfileConsumer` | A 总结；有总结时不再附 live 关注列表；B-NI 主题/样例；阅读事实只报条数 | 否 |
| 稍后读排序 | 有画像用 followBlock | 否 |
| 文章速览 | slice 主题/标签/C；Full 近期阅读来自 `readingFacts` | 否 |
| 首页/文章/专题相关锚点 | follow slice | 否 |
| 推理历史「画像变化」 | A + B-关注 + B-NI | 否 |
| 配置导入导出 | 整份 `AiUserProfile` | **不导出 D** |
| 清理画像 | 只清画像库 | **不清 D** |
| 习惯页 / 书房摘要 | 全画像 + D 快照 + 现算 | 是 |

规格：有画像时分流必须用总结，不得再附 live 关注/不感兴趣 extras；阅读事实标题已在总结里则不得再列（`ai-profile-settings`）。

**只改习惯页展示、不动 `AiUserProfile` 字段**：分流/速览/导出/Runner 输入可保持不变。若为合并而停写 B 字段，会拆掉 Runner、D 输入、分流、导出、历史快照。本关不代选。

### 预向量化失败

调用链：

```
端侧收藏成功 → 可选同步增量主题分类 → triggerAfterFavoriteSummary → scheduleForItems
端侧翻译成功 → triggerIncremental → scheduleForItems（整包缓存）
OnDeviceTaskQueue.finally → DeferredBackgroundWorkResume
  → 未阻塞则 resumePendingPreVectorizationAfterBlockingWork
  → 仍阻塞则只 wake
```

争用只走 `NativeInferenceContentionPolicy` + `PreVecWorkBlockers`（mem-034）。同档且主模型已加载才等生成空闲。

与「自动失败、手动重试成功」对得上的代码事实：

1. 收藏队列 `finally` 的续跑可能早于 `consumeFavoriteResult` 里的分类 / `triggerAfterFavoriteSummary`。
2. 任务刚结束时主 LLM 常仍驻留；`requestPreVectorizationExecution` 同档只等 **100ms** idle，失败就 defer（`PreVecSchedulerRequest.kt` 40–45）。
3. encode 让路 → null 批；连续 3 轮无进度 → `PREVEC_NULL_BATCH_EXIT_REASON` Failed。主循环只自动清这类 Failed；看门狗/加载失败要用户重试。
4. 手动重试走 `retryFailedBackgroundLane`，通常发生在争用已解除之后。
5. 没有「收藏/翻译 → 分类 → 增强预向量化」端到端对照测试。

日志：`LightSpot/VectorPrecompute`、`EmbeddingNpuGate`、`LlmTaskRouter`、`OnDeviceTaskQueue`。本关未拉真机日志（用户尚未报本轮已测）。

## 历史记忆核对

| mem | 结论 |
|---|---|
| mem-042 禁止擅自回滚 | 已核对。本关只读 |
| mem-180 / 188 / 181 流程与记忆冲突先问 | 已核对 |
| mem-231 Screen 禁直读 AppContainer | 已核对。习惯页已有 VM |
| mem-058 DisplayCopyGateway | 已核对。新披露文案须走 DisplayText / Gateway |
| mem-334 习惯页过渡保持极光、未要求不改圆角 | 已核对。补一篇返回修绑定不得借机改圆角或过渡底色 |
| mem-335 书房摘要本周数字与习惯页本周同一套计算 | 已核对。改洞察栅格不得改这套计算 |
| mem-333 洞察短语完整且 ≤16 字 | 已核对。合并披露仍须遵守 |
| mem-337 不感兴趣向量在独立库 | 已核对。合并展示不得只看主向量库 |
| mem-004 / 079 / 086 chip 边距与 Tag chrome | 已核对。若仍用标签做筛选，禁止改冻结边距、禁止 Popup |
| mem-076 / 087 / 098 禁止为卡顿降视觉/形变 | 已核对。高度形变须走统一卡片，禁止关动画顶过去 |
| mem-003 / 092 方案 C | 待确认。若筛选改成分段控件，玻璃须走现有采样，禁止新采样点并进开关/岛 |
| mem-034 / 062 / 251 / 220 预向量化争用与看门狗 | 已核对。修失败须走 Policy / Blockers / cancelActiveBatch，禁止旁路 |
| mem-010 禁止缩短收藏/标签正文换性能 | 已核对。预向量化修复不得靠砍输入 |
| mem-141 驻留改动不得降视觉 | 不适用（本需求未点名驻留） |
| mem-194 普通卡禁止 rememberLayerBackdrop | 已核对。洞察卡不得自建采样源 |

域包：chip / llm / anr 已强制读；glass 因「形变/卡片」扩读写过。RAG `--gmem --phase 1` 已跑。

## 需求分析报告：我的习惯、阅读洞察与预向量化

### 1. 问题定义

- 核心问题：习惯页洞察块的数字排布、周期筛选、换周期动效、补一篇返回落点都不对；关注/排斥信息与洞察重复成组；端侧 AI 刚跑完后增强预向量化容易失败。
- 来源：用户 1.5.1.05 书面需求，紧接 1.5.1.04 习惯页落地后的实测。
- 紧迫性：本版要修的产品问题；筛选新样式、合并后的披露样子、ABCD 是否改存储，尚未拍板。

### 2. 利益相关方

| 谁 | 诉求 | 影响 |
|---|---|---|
| 日常读者 | 习惯页一眼看懂洞察；补一篇返回落在原卡片；后台向量化别老失败 | 版式、动效、任务成功率 |
| 书房摘要卡 | 本周数字仍与习惯页本周同一套计算 | 计算口径不能被版式改动带偏 |
| 分流 / 速览 / 导出 | 继续读到完整画像字段 | 若停写 B 层会 silently 变笨 |
| 命令与守卫 | 筛选入口换形态时命令编号不变 | 漏改会红测 |

### 3. 约束

- 版本本关不改；过关后按调用消息升到 1.5.1.05 / 15105。
- 有 Unified 必用；高度形变走统一卡片；禁止为动效关玻璃或拆回弹。
- 筛选若继续用标签，冻结边距不动。
- 设计变更：筛选样式、指标栅格、合并披露、返回落点都属于视觉/动效/入口重组，方案阶段须逐项点名登记。点名不等于本关开工。
- 习惯页 Screen 不直读容器；导航仍走单一所有者。
- 预向量化争用不得旁路 Policy。
- 用户没点名的书房其余重排、首卡四格、摘要卡版式，默认不做。

### 4. 风险

| 风险 | 可能性 | 影响 | 应对思路 |
|---|---|---|---|
| 筛选新样式未点名就开工 | 高 | 做错控件或违反设计变更 | 交用户定交互 |
| 合并四组时停写 B 层 | 中 | 分流/导出/D 生成缺输入 | 交用户定只改展示还是改存储 |
| 去重口径不清 | 高 | 该留的关注列表被藏掉，或不该重复的仍重复 | 交用户定去重规则 |
| 换周期改成形变，与上一版列表变换冲突 | 高 | 已验收动效被改 | 交用户定以哪条为准 |
| 补一篇只补 anchor、近期阅读仍抢 link | 中 | 返回仍落错卡 | 探索记事实，方案阶段对入口键 |
| 预向量化只加重试、不修争用窗口 | 中 | 自动路径继续失败 | 根因按争用/时序，不打补丁 |

### 5. 建议方向（产品策略，非技术方案）

1. **窄做本轮点名**：修返回绑定、指标栅格、换周期高度形变、合并四组进洞察并去重、改筛选观感、修预向量化失败。ABCD 默认只核对、不改存储，除非用户要求改采集推理。优劣：范围清楚；披露新样子仍要用户定。
2. **连 ABCD 一起重构**：合并展示的同时改层结构和推理输入。优劣：数据更干净；牵动分流/导出/历史，超出「避免数据不对应」的最小核对。
3. **只修 bug、展示少动**：只修返回和预向量化，筛选和合并留到以后。优劣：改动小；与本轮书面六条不符。

建议先走方向 1。未决项由用户拍板后再写方案。

### 6. 待确认问题

见 STOP_1 待决策。本关不写方案文件。

## STOP_2 需求修订（用户拍板）

- 周期筛选：先前拍板用设置页那种「左边标题、右边当前值、点开下拉」。第 3 轮用户改口：放在「阅读洞察」组标签右侧，参考 AI 分流分组标签的样式，显示当前档位，点击后调用单选模式的统一菜单做档位筛选。只有一个周期时右侧怎么显示，本轮再挑。
- 画像：分层、采集、计算、推理和关联业务一起改，避免展示合并后数据对不上。
- 去重：洞察里已经出现过的，完整清单也不再单独出现。
- 指标排布：不是把三处都改成三格。按**有多少个数据**和**卡片宽度**自适应栅格；数字和标签垂直居中。走**统一设计组件**，禁止摘要卡、首卡、洞察卡各写一套。首卡仍是主题/标签/不感兴趣/向量四格；摘要卡仍是本周读过/深度/盲点；洞察卡仍是读过/深度/盲点。计算口径仍守 mem-335。
- 换周期：卡片高度形变为主，列表位移动画仍保留。
- 预向量化：可先按代码梳理，但不得把推断当成已证实的根因。端侧和云端收藏/翻译之后都要修。
- 空态：只有一个周期不出下拉；没生成写原因；画像关闭仍写明原因。
- 命令：原三条周期命令编号不变，仍直接切到对应周期，不必先打开下拉。
- 补一篇返回：只走现有统一无缝过渡，禁止另写一套。

## STOP_2 第 2 轮细节（用户拍板）

- 关注/排斥清单：不留单独一份给分流和导出。关联业务改读和使用 AI 画像的数据。阅读洞察是 AI 画像数据的一部分。
- 去重判定：主题占比、关注主题、关注标签、盲点里出现过的同一主题或标签，都算出现过。
- 统一栅格：新做一个数字加标签垂直居中的统一栅格，三处都走它。按数据个数和卡片宽度自适应，不是统一成三格。
- 周期筛选：阅读洞察组标签右侧，参考 AI 分流分组标签样式，显示当前档位，点击后调用单选模式的统一菜单。
- 云端失败：先按代码把云端失败长什么样查清；和端侧不一样就分开修。
- 命令直切后界面怎么跟上、没有本轮日志时怎么验收：先记下，写方案时再处理。

## STOP_2 第 3 轮细节（用户拍板）

- 阅读洞察是 AI 画像的子集，禁止把画像和阅读洞察拆成两套。关联业务读取和使用 AI 画像里面的数据。
- 样例不去重，只对主题和标签去重。
- 只有一个周期时，组标签右侧仍显示，仍可点开菜单，但只有一项。
- 组标签右侧是统一卡片组标签组件的能力。分流分组右侧和洞察右侧都走这个统一组件，不同业务调用不同效果。位置靠右，洞察点开的是统一菜单，不必做成关注/已关注。
- 新数字栅格进首卡和摘要卡时，极光过渡和圆角都不能动，只改数字排布。

## STOP_2 第 4 轮细节（用户拍板）

- 周期快照、导出、清理、书房摘要都按同一份画像数据走。阅读洞察是画像子集，不得再拆成两套。
- 扩统一组标签组件。分流和洞察都走它，不同业务调用不同效果。洞察点开单选统一菜单。

## 画像分层梳理（写方案前）

| 层 | 存哪 | 谁写 | 谁读 |
|---|---|---|---|
| A 读者总结 | `AiUserProfile.readerSummary` | `AiProfileRunner` | 习惯页首卡、分流 prompt |
| B 关注/排斥/阅读事实 | 同份 JSON | Runner + 关注层同步 + 阅读事实写入 | 习惯页（将并进洞察）、分流、速览、稍后读、相关锚点、历史快照、导出 |
| C 计数 | 同份 JSON | 同上 | 首卡四格、分流 slice |
| D 周期洞察快照 | `ReadingInsightsDataStore` | 画像任务内 `refreshReadingInsightLayer` | 习惯页洞察、书房摘要卡 |

用户已定：阅读洞察是画像子集，禁止拆开。关联业务读画像。周期快照、导出、清理、书房摘要都按同一份画像数据走。现状周期快照仍另库，导出和清理目前不带这份快照；方案须对齐，不得再写成两套数据。

## STOP_1 用户拍板（Ask 轮）

- 产品形态：手机 App。
- 周期筛选：改成下拉选择。不再用组标签和卡片中间那一行大标签。
- 四组披露：并进阅读洞察，用标签列出，重复的去掉。不再单独成组。
- 画像分层：先把分层和谁在用梳理清楚，再决定采集、计算、推理改不改。本关不代选「只改展示」或「一起改」。
- 去重：洞察里已经出现过的同一主题、标签或样例，不再单独列。
- 换周期动效：走统一卡片的高度形变。上一版列表整项替换不再作为本轮目标。
- 指标排布：书房摘要卡、习惯页首卡、阅读洞察一起改成同一套排布。计算口径仍须遵守 mem-335。
- 补一篇返回：走现有统一无缝过渡架构（卡内按钮从整张卡长出、收回整张卡；在眼前缩回、不在眼前按统一规则飞出）。禁止另写一套返回动画。要修的是绑错入口，不是重做转场。

上一轮过关「去挑需求漏洞」因六项未说清，暂不生效。说清后须再问过关。

## 拟写入的文件路径

不写方案文件。只保留本探索笔记与 STOP_1 全文。
