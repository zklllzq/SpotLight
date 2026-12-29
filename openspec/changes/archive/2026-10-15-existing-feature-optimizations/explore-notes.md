---
type: Explore Notes
title: Explore — existing-feature-optimizations
description: Phase 1 探索结论（req-to-deliver）。
tags: [req-to-deliver, explore, phase-1]
timestamp: 2026-10-14T16:10:00Z
change: existing-feature-optimizations
---

# 探索笔记 — 已有特性优化

可读名：已有特性优化。目录名 `existing-feature-optimizations`（不含版本前缀）。版本名 / 版本整数仍是 `unanswered`：用户写出 1.4.9.01，仓库现网 `1.4.9.08` / `14908`，且归档已有 `v14901-app-cli`。本关不改 Gradle。

`investigator: skipped` — 本会话没有 `cavecrew-investigator` 这一子类型。大仓且代码图查询未收到 ≤3 个模块，改由三个只读定位任务按「文件:行号」回传（见下）。  
`graphify_bootstrap: exists` — `graphify-out/graph.json` 已在，未跑 update。查询词太宽时落到 `View` / `Group` / `change`；收窄后能碰到 `InboxTriageRunner`、`AnomalyStatsEngine`、`PreVecScheduler`，播客全屏没有被查询词打中。定位以代码为准。

架构约束全文已读：`/Users/kevincheung/Desktop/LightSpot-后续开发架构设计约束.md`（2026-09-17）。文内写的生产口径 1.4.9.03 已过时，以仓库 `1.4.9.08` 为准。与 `.cursor/rules/` 冲突时以用户书面铁律和现网守卫为准。

## 代码事实

### AI 分流

- 「查看更多」打开资讯 TAB 的专题子页：`HomeScreenHeapsAndFeed.kt` 的 `onOpenTopicHeap` → `openHomeNewsL2(TopicHeap)` → `TopicHeapArticlesScreen`。
- 主列表右滑换组：`rememberMoveOutSwipeAction` → `moveArticleToHeap` → `moveArticleToHeapImpl`。查看更多页的 `HomeFeedListItem` 没有传入这套右滑。
- 换组落盘：`InboxTriageHeapUserPolicy.moveMember` 从源组去掉 link、追加到目标组末尾；随后 `saveHomeDisplaySnapshot` + `persistDisplayedHomeSnapshot`。**不**写入 `InboxTriageUserRules`。习惯库今天只有 `merges` 与 `ignoredSurgeTopics`。关注分组在 `TopicClassificationDataStore`。
- 组内排序规则在 `InboxTriageHeapMemberOrderPolicy.orderArticles`（自然日折算，NOW/LATER/SKIP 罚天，再按发布时间新到旧）。`assembleHeap` 会调用它。换组时 `replaceMembersKeepOrder = true`，`mergeHeapsInPlace` 只冻**组与组的先后**，组内用下一帧已经排过的文章列表。查看更多今天没有换组，因此也没有「移出当前子页 / 挪入后在子页里重排」这条链。
- 切回 AI 列表：`setHomeFeedListModeImpl` 只改模式并重算可见堆，不触发分流。自动分流走 `shouldAutoRunInboxTriageOnFeedStable`，跟「从普通切到 AI」不是一条线。`mem-255`：自动只送新增并 merge；手动重跑才全量 `replaceAll`。
- 清理页范本：`DataCleanupScreen` 的 `UnifiedCard` + `UnifiedCardRow` + 右侧 `UnifiedCapsuleButton`。
- 话题骤增：`AnomalyStatsEngine.computeTitleNgramCounts(n = 3)`，标题上滑动 3 字。`isMeaningfulGram` 只要求 3 字里至少 2 个是汉字或字母数字，没有词表。z≥3 且条数 ≥ max(3, 本批 15%)。这能解释「连单词都不算」的碎片。
- 议题目录：`HeapIndexPanelContent` 里骤增卡组直接 `heapIndexCards(anomaly)`，没有组标签。筛标签和列表之间有手写 `Spacer(8.dp)`。组标签间距应走 `UnifiedSectionLabel`，禁止为间距去改横滑 chip 的冻结边距（`mem-004`）。

### AI 播客

- 全屏字幕在 `PodcastFullScreen.kt`：当前段与其它段用不同字号；位移 320ms `FastOutSlowIn`，缩放用自己的 spring。没有用资讯卡列表的 `ListItemPlacementAnimationSpec`。
- 彩色流动背景 `PodcastFullscreenColorField` 的 `rememberInfiniteTransition` 约 36 秒无限循环，不看播放/暂停。
- 未播放进度色在 `UnifiedSlider.inactiveTrackColor`：`onSurface` 25% 透明，所以发灰。这是统一滑条的颜色，全屏播客在用它。
- 全屏顶栏只有「收起」返回，没有按住下拉。面板跟手收起在 `UnifiedPanelDragSheet.unifiedPanelSheetChromeGesture`。正文滚动不得带动收起（`mem-015`）；拖的全程不得把玻璃降级（`mem-081`）。
- 非当前字幕模糊目标是 `2.dp`。
- 没有「已播放的字跟音频位置对齐」的实现，个人配置导出也没有这一项。
- 每日稿：`addDailyPodcast` → `PodcastService.generatePodcast`。云端单人改写在 `PodcastRunner.generateCloudSingleNarrateScript`（DeepSeek）；端侧改写是另一条 prompt；火山侧另有 `VolcPodcastPrompt.buildPromptText`。
- 「始终使用云端」的模型菜单只有 DeepSeek V4 Pro / V4 Flash，默认 `AiCapability.PODCAST → V4_PRO`。语音合成已经走火山豆包 `VolcEngineTtsApi`。用户要的是：菜单里只能选豆包语音且默认它，并用豆包生成播客。菜单和生成路径今天是拆开的。
- AI 播客能力卡：副标题和 `UnifiedSwitch` 用 `Row + SpaceBetween`，中间没有固定缝。同类开关行空隙不一致：播客个性化页 `Spacer(4.dp)`，更多设置里 HDR 行 `Spacer(12.dp)`。架构约束第 7 节：禁止改 `UnifiedSwitch` 实现；开关行保持原来的左右排列，不得为了接 `UnifiedCardRow` 去改开关。

### 其它

- 可跳过 / 现在读 / 稍后读的桶在 `InboxTriageBucketsResult`。展示文案 `inboxTriageBucketDisplayLabel`。生产环境写标签的入口是分流跑完后的 `upsertTriageLabels`。收藏和文章播客都不写这个标签。
- 画像「B-阅读习惯」来自文章停留 `AiProfileReadingFactsWriter`，收藏只决定事实留不留，不记录「已收藏 / 已生成播客」。
- 删 RSS 源：`RssSettingsViewModel.removeSource` 只删源和 logo，不删未收藏资讯缓存，也不刷新资讯卡列表。超龄清理在 `FeedRepository.pruneOldCache`。若新增删除，展示副本要按 `mem-212` 连坐删，不能只删正文。
- 预向量化通知：做完后 `hasPreVectorizationKeepAliveWork` 不再把 Completed 算作业余量。`dismissSharedInferenceNotificationWhenInteractive` 在 `RUNNING_FULL` 时直接返回，不收通知。Failed 走 `updateBackground(finalMessage)`，不 `clearBackground`。`mem-280`：没有可见推理车道时，禁止用「推理任务进行中」占位。`mem-279`：1px 保活窗不能只因「已武装」就留着。

## 需求分析报告：已有特性优化

### 1. 问题定义

四块已有能力跟手感或数据对不上：分流的查看更多少了换组，换组学不会；骤增话题不像词；播客全屏的动效、进度色、收起和逐字高亮不完整；清理、删源、收藏/播客之后的「现在读」、预向量化通知各有一条没收干净的数据或通知。

来源：用户本条需求。紧迫性：用户要求按架构约束完整落地，不是探路。

### 2. 利益相关方

| 谁 | 在意什么 |
|----|----------|
| 日常读者 | 换组后列表立刻对、骤增话题能看懂、播客字幕跟得上声音 |
| 同一人的下次分流 | 纠错被记住，而不是只改当前这一屏 |
| 清理数据的人 | 分流结果和习惯真的删掉，回到普通列表；再打开 AI 分流会重新分一次 |
| 退订 RSS 的人 | 没收藏的旧文缓存不要留着 |
| 后台跑完预向量化时看通知的人 | 做完通知就走 |

### 3. 约束

- 一件事一个所有者：换组仍走 `moveArticleToHeap`；标签仍走 `upsertTriageLabels`；分流仍走 Inbox Runner；播客生成仍走 `PodcastRunner`；导航仍走 `AppShellNavigationViewModel`；播放状态仍走 `PodcastPlaybackCoordinator`。
- 不改版本字段，直到用户写明一个不低于现网、且不撞归档的版本。
- 不改 chip 冻结边距、不改 `UnifiedSwitch` 实现、不把开关行塞进 `UnifiedCardRow`、不降玻璃、不拆按压回弹、不用空 Box 卸栏目。
- 切普通/AI 不得借机重排主题组（`mem-276`）。清理后的第一次切回 AI 才跑完整分流。
- 换组必须继续写冷启动首屏快照（`mem-278`）。
- 新的可点操作要同步命令目录和产品面。用户可见文案走 Gateway。
- Screen 只订本页 ViewModel。data/util/service 不出现 `AppContainer`。

### 4. 风险

| 风险 | 可能性 | 影响 | 应对 |
|------|--------|------|------|
| 把「清理后再切 AI」做成每次切换都全量重跑，并重排已关注组 | 高 | 违反 `mem-276` / `mem-255` | 只在清理标记消费一次；组序规则不动 |
| 换组只改快照、不进习惯库，下次分流又改回去 | 高 | 用户以为没记住 | 习惯写入现有 `InboxTriageUserRules` 的所有者，分流读取同一份 |
| 播客开关行为了统一空隙去改 `UnifiedSwitch` 或改成卡片行 | 中 | 违反架构第 7 节 | 只收各页自己加的 Spacer，开关组件不动 |
| 模型菜单改成豆包，生成仍走 DeepSeek | 中 | 设置和结果不一致 | 菜单与 `PodcastRunner` 云端路径一起收 |
| 删 RSS 缓存漏掉展示副本 | 中 | 列表还显示旧文案 | 按 `mem-212` 连坐 |
| 全屏下拉收起误伤面板「正文滚动不收起」 | 中 | 面板手势回归 | 只在全屏顶栏；面板正文滚动逻辑不动 |
| 逐字高亮做成每个播客一份私有状态，导出丢 | 中 | 导入后失效 | 进已有导出注册表 |

### 5. 建议方向

1. **沿现有所有者补行为（建议）。** 查看更多复用主列表换组；排序复用 `orderArticles`；习惯并进现有 user rules；清理、删源、标签、通知各改自己的所有者。优点：不另开第二套分流或第二套播客生成。缺点：跨首页、播客、清理、RSS、通知，改动面宽。
2. **先只做分流和清理。** 播客与通知下一版。优点：面小。缺点：用户本条把四块写在一起，拆开会少做。
3. **播客云端改成独立新引擎。** 优点：豆包路径干净。缺点：合成已经在火山，再开一套会变成第二个生成所有者。

### 6. 待确认问题

1. 版本号不能用 1.4.9.01。等用户写出要用的版本名和整数。
2. 开关行空隙：按铁律只统一各页 Spacer，不改开关、不改成 `UnifiedCardRow`。若用户要的是另一种摆法，需要另说。
3. 「每日重点新闻联播」指稿件结构（导语、几条、收束）还是播音语气，还没写死。
4. 骤增碎片怎么滤：现网是 3 字切片加「至少 2 个字」。词表、最短长度、丢掉半截英文，还没选定。禁止在探索里代选算法。

## 历史记忆核对

域包与本次关键词命中。超长的「边界与禁区 / 架构锚点」没有通读，只核对域包、关键词命中、以及这两节各自最新 3 条。

| id | 结论 |
|----|------|
| mem-003 | 已核对。不引入 Haze，流动背景不另做采样层。 |
| mem-004 | 已核对。议题目录间距不准改 chip 边距。 |
| mem-010 | 已核对。不靠缩短收藏/标签正文换性能。 |
| mem-011 | 已核对。筛选缓存与「全部来源」不能互相污染；删源刷新走现有 feed 刷新。 |
| mem-015 | 已核对。全屏只允许顶栏下拉收起；面板正文滚动仍不得收起。 |
| mem-034 | 已核对。争用仍只走 `NativeInferenceContentionPolicy`。预向量化通知修复不得改档位等待。 |
| mem-042 | 已核对。不对照 HEAD 回滚。 |
| mem-051 | 已核对。滑条颜色若要改，走统一滑条单点，禁止只在全屏页涂一块白。 |
| mem-059 | 已核对。分流卡玻璃不改配方。 |
| mem-062 | 已核对。通知没收干净时，不要只 cancel 协程留下 encode 锁。 |
| mem-076 / mem-087 / mem-098 | 已核对。字幕动画要复用列表动效，禁止为了顺手关掉形变或 blur。 |
| mem-079 / mem-086 | 已核对。本需求不改 Tag 按压。现在读是分流档位文案，不是新的按压 Tag。 |
| mem-081 | 已核对。下拉收起全程不降玻璃。 |
| mem-090 | 不适用。不是修第二次冷启动刷新。 |
| mem-091 | 已核对。查看更多接换组时，不要把分流卡做成半高再跳。 |
| mem-092 | 已核对。有 Backdrop 仍走方案 C。 |
| mem-105 / mem-107 / mem-112 | 已核对。横屏子级退出查看更多走现有导航；播客文章列表仍共用同一个滚动状态。不修顶栏旋转闪一下。 |
| mem-126 | 已核对。新的「清理资讯分流缓存」若需确认，文案短、写明不可恢复，倒计时用现有清理弹窗，不改已有清理文案。 |
| mem-132 | 不适用。不碰 CPU mmap。 |
| mem-141 | 已核对。不借这次改 OpenCL 驻留。 |
| mem-143 | 已核对。能力开关首帧仍等 DataStore，禁止先画关再闪开。 |
| mem-154 | 已核对。删资讯缓存不要先改 Coil 网络栈。 |
| mem-159 | 不适用。不改 Catalog 滑条自采样。 |
| mem-180 / mem-188 | 已核对。Phase 7 才写整段会话记忆；本关每条指令先读 memory。 |
| mem-181 | 已核对。开关摆法若与铁律冲突，先问用户，不静默改成卡片行。 |
| mem-186 / mem-193 / mem-194 / mem-198 / mem-199 | 已核对。不改底栏岛、不新增嵌套 Backdrop、不改前台宿主常热。 |
| mem-189 | 已核对。列表滚动仍走 `ProvideUnifiedListScroll`。 |
| mem-212 | 已核对。删未收藏缓存必须连坐展示副本。 |
| mem-213 | 已核对。删源刷新后的卡片仍走已落盘文案，不回退原文。 |
| mem-218 / mem-219 / mem-222 | 已核对。收通知不得拆 1px 保活、不得改息屏广播导出标志、不得改 WakeLock 续锁顺序。 |
| mem-228 / mem-229 | 已核对。每日稿优化不改 BGM 循环，不关曲尾暂停。 |
| mem-230 | 不适用。不改 RSS 条件 GET。 |
| mem-250 / mem-251 | 已核对。全量分流不得把云端租约绑死；预向量化让路仍只认端侧 JNI。 |
| mem-253 | 已核对。分流列表仍是普通资讯卡。 |
| mem-255 | 已核对。清理后的那一次是全量；平时自动分流仍是增量 merge。 |
| mem-276 | 已核对。普通 ↔ AI 切换不得重排主题组。与「挪入后组内重排」不是同一件事：组内用 `orderArticles`，组序不动。 |
| mem-277 | 已核对。分流刷新提示、动效、回顶仍读同一个状态。 |
| mem-278 | 已核对。换组继续写冷启动首屏，不能只写 inbox。 |
| mem-279 / mem-280 | 已核对。做完预向量化要收 ongoing；没有推理车道不准显示「推理任务进行中」。保活窗规则不变。 |
| mem-283 | 已核对。全屏盖住首页时只停画，快照录制中不得停画。 |
| mem-284 | 已核对。全屏上一首/下一首逻辑不动。 |
| mem-258 | 已核对。版本等用户写明后再在收尾写字段；不把 1.4.9.01 当成可以降级。 |
| mem-231 | 已核对。页面不直读 `AppContainer`。 |
| mem-151 / mem-145 / mem-147 / mem-152 | 不适用。这次不升工具链，不并行编 debug+release。 |
| mem-176 | 待确认。四支柱缺一不得 bump；本需求不碰岛/HDR/Live。版本本身未定。 |
| mem-182 / mem-190 / mem-215 / mem-249 / mem-257 / mem-259 / mem-266 | 已核对（索引）。新回归测试要有记忆或规格；不把无关脏文件打进同一改动；探索不以旧的 git status 当未提交。 |
| mem-211 | 已核对（最新边界）。不借这次改文案升级全量重写。 |

与记忆冲突、尚未代选：开关行若被理解成「改成 UnifiedCardRow」，与架构第 7 节和 `mem-181` 冲突，留在 STOP_1 问用户。组内重排与 `mem-276` 不冲突，因为冻的是组序不是组内文章序。

## 拟写入的文件

本关不写方案草稿。
