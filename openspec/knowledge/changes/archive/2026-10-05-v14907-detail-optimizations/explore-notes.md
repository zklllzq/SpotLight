---
type: Explore Notes
title: Explore — v14907-detail-optimizations
description: Phase 1 探索结论（req-to-deliver）。
tags: [req-to-deliver, explore, phase-1]
timestamp: 2026-10-04T00:45:00+08:00
change: v14907-detail-optimizations
---

# Explore — 1.4.9.07 细节优化

`graphify_bootstrap: exists` — `graphify-out/graph.json` 已在，未跑 update。一次 query 被「Group / Color」带偏，没有收敛到 ≤3 个模块。

`investigator: used` — 本会话没有 `cavecrew-investigator` 这个子代理类型。改由三个本机探索代理按「路径:行号」合同定位，主会话再核对关键函数。代理：[分流与画像](71be7820-237a-43e9-b74f-26e8a8d07c4b)、[播客与摘要](f7866b86-e691-4cb6-873a-31b5e436f601)、[光晕与 Backdrop](951dd1f7-684c-4007-b4f2-5e737525d9da)。

`explore_path: explore-then-analyst`。本关不写方案文件。

版本：现网 `versionName` `1.4.9.06` / `versionCode` `14906`（`app/build.gradle.kts`）。调用消息明示 `1.4.9.07`。`versionCode` 仍是 `unanswered`，禁止写成 14907。文档路径：`README.md`、`UPGRADE.md`。

架构约束已读：`/Users/kevincheung/Desktop/LightSpot-后续开发架构设计约束.md`（2026-09-17）。文内「当前生产口径 1.4.9.03」已过期，以 Gradle 现网为准。

## 代码事实（11 条）

### 1. 排队时仍显示「正在刷新分流」

列表 tip 只看 `inboxTriageUi.running`，文案写死「正在刷新分流」。

- `HomeScreenHeapsAndFeed.kt:182-185` 有可见组且 `running` → `UnifiedTip`
- 同文件 `:197-198` 空列表且 `running` → `UnifiedEmptyState` 同一句
- `HomeViewModelInitTriageRun.kt:117-118` 在入队之前就把 `running = true`（注释：尽早反馈，避免等画像）
- 推理队列本身能分「正在跑」和「还在排队」：`InferenceTaskState.kt:80-81` `currentTask = runningTasks.firstOrNull()`；`InferenceQueueStructures.kt:32-35` `hasCurrentTask` / `queuedCount`
- 首页另一条推理 tip（`HomeScreen.kt:729-737`）已经按「有正在跑 / 只有排队」分文案。分流列表这条 tip 没有接这套

等待文案用户没写具体句子。不能代拟最终用字。

### 2. 议题目录：现有顺序不是首字母，也没有筛选标签

- 面板：`HeapIndexPanelContent.kt`。先「已关注」，再「其他议题」。组内顺序 = 传入 `items` 的顺序，没有首字母排序
- `items` 来自首页可见组。首页组序在 `InboxTriageHeapCoordinator.kt:216-234` `sortNamedTopicHeaps`：未分类垫底 → 24h/7天/更早 → 关注抬升（关注主题少于 8 个才抬）→ 最新发布时间 → 组内最好档 → 标题
- 面板顶部没有横滑标签。`FollowTagSelectChipGrid` 只有 import
- 播客对照：`PodcastScreen.kt:416` `UnifiedTopBarFilterTagRow`；选中在 `PodcastViewModel.setFilter`（`filterType` / `filterFavoritesOnly`）
- 该行是顶栏筛选专用（内部 `TopicTagRowWithFadeAndBlur` + Large `UnifiedTag`）。面板在 `ui/business/panel/`。复用选中和横滑方式可以；禁止为塞进面板改 16/8/6/40/10 dp

未决：首字母是「已关注 / 其他两段各自排」，还是打成一张表按首字母排。

### 3. 右滑「移出分组」：现在只有左滑收藏

- `SwipeFavoriteActionCard.kt:155-156` 位移只允许负方向到 0，没有右滑
- 点收藏后 `offsetX.animateTo(0f)` 回位（`:250-270`）
- 调用点：`HomeScreenFeed.kt:601`。用户要的是 AI 分流列表里的卡，不是所有列表
- 组成员存在 `InboxTriageDataStore` 的 heap record（`heapId` + members），不是 Room
- 现成策略 `InboxTriageHeapUserPolicy` 是整组并组 / 忽略骤增，没有「单篇改组」
- 未分类堆 id 已有（`UNCATEGORIZED_HEAP_ID`）
- 弹窗必须走统一弹窗（宽度顺序 padding 24 → 280–560 → fillMaxWidth）。新操作是可点的，以后要进命令目录

### 4. 播客全页收起「看起来更短」

展开和收起常量已经一样：`PodcastFullScreenSlideLayer.kt:92-93` 都是 `slide*Vertically` + `fade*`，`tween(260)`。

收起后 `MainActivity.kt:487-490` `delay(280)` 才清掉最后一条内容，用来撑住退出动画，不是另一段更短的动画。

全屏内部切歌 `Crossfade` 也是 260ms（`PodcastFullScreen.kt:425`），不是收起页。

结论：没有第二套更短的收起时长。观感更短，要沿同一条 260ms 时间轴看淡出是否把页面提前藏没。不能靠改 chip 边距或关玻璃来「修」。

### 5. 非高亮段落：只有变淡，没有模糊

`PodcastFullScreen.kt:780` 当前行 `onSurface`，其它行 `onSurfaceVariant` alpha `0.42`。颜色过渡 200ms（`:126`）。没有高斯模糊。

加上模糊时：禁止 Haze；禁止把 Backdrop 拆掉或改成只铺色；模糊半径要跟现有高亮切换一起渐变，而不是瞬间开关。段落很多，模糊不能做成每帧全列表重采样。

### 6. Kyant Backdrop

钉在 `gradle/libs.versions.toml`：`backdrop = "2.0.0"`，坐标 `io.github.kyant0:backdrop`。Maven `latest` / `release` 为 **2.0.1**（2026-08-26）。GitHub `Kyant0/AndroidLiquidGlass` tag `2.0.1` 说明只有一行：Update Compose to 1.12.0。本仓 Compose BOM 是 `2026.08.00`。用户已要求有更新就更新。兼容性要在实现时对 BOM 核对，不能靠这句说明就当无风险。

### 7. 摘要卡高度和分页点、下面列表不同步

分页点在摘要卡外面、同一列的下方：`UnifiedSummarySection.kt:291` `UnifiedPagerIndicator`。卡高变化时，点会跟着列的布局马上动。

下面资讯列表是另一套位移：`CardListSoftSpringPlacement` / `ListItemPlacementDurationMs` 320ms。切页窗里摘要块自己还有 `UnifiedAnimateUnclippedContentHeight` 的 spring（`HomeScreen.kt:822`，约 500ms 窗），这段时间列表项的 `animateItem` 位移被置空（`:754`）。展开收起高度是 300ms（`ExpandableContentMotion.kt`）。指示器窗口滑动默认 250ms，点大小 200ms。

所以用户看到的「点先走、列表后跟上」和这几套时钟对得上。要对齐的是同一次高度变化里，点和列表用同一套位移，不是把点的动画关掉。

### 8. 组内「可跳过」并不是一律垫底

`orderHeapArticles`（`InboxTriageHeapCoordinator.kt:165-174`）：先按发布时间新的在前，同一时间才按 `NOW → LATER → SKIP`（枚举序 0/1/2）。

更新的「可跳过」会排在更旧的「现在读 / 稍后读」前面。`mem-254` 写的「组内仍是读>稍后>可跳过」指的是这个第二关键字，不是「不管新旧都垫底」。

### 9. 分流已经吃画像、关注、不感兴趣

所有者是 `InboxTriageRunner`，不是 `LlmTaskRouter`。

- 不感兴趣：先硬拆成 SKIP（`InboxTriageRunner.kt:154-157`），再把语义亲和度放进 prompt
- 关注 + 画像：`resolveTriageFollowForPrompt` → `AiUserProfileConsumer.toTriagePromptBlock`
- 解析失败才走规则分桶 `heuristicBucketByGlobalIndexForBatch`

「更匹配」没有对照样本。不能在探索里另起一套策略。

### 10. 阅读深度

`computeReadingEngagementRatio`：`min(1, 停留毫秒 / 估算读完毫秒)`，估算 = `(字数 / 350) * 60000`。常量 `READING_FACT_ESTIMATED_WPM = 350`。不足 3 秒不记。画像展示把这个比例做成百分比（`MyAiProfileScreen.kt:426`）。

阅读事实里已有：链接、标题、来源、停留、字数、分流标签、关页时的标题+描述截断。画像侧还有关注匹配、不感兴趣特征、收藏摘要这条链。哪一类「对不上」，本关没有样本，不能猜公式。

### 11. 亮色白光不止一处

和「HDR/SDR 光」最贴的是按压光晕：`rememberInteractiveChromeHdrGlowPalette` 亮暗都用 `Color.White`，`hdrUsesWhite = true`；HDR 着色器入口 RGB 写死 `1,1,1`（`UnifiedInteractiveChromePressGlow.kt:341`）。暗色按用户要求不改。

另外仍是白色、但是另一类光：按钮缘光（`UnifiedButtonEdgeLightingOverlay.kt`）、底栏岛 rim、底栏按压高亮、亮色磨砂条 `FrostedChromeBarColorLight`。`mem-136` 禁止为了别的问题把光晕消散从 640ms 改短。`mem-200` 禁止借采样重构改回磨砂条颜色。主题色候选：亮色 `primary` `#165DFF`、`tertiary` `#4080FF`。具体用哪一个，用户说「主题色中一种」，没点名。

## 需求分析报告：1.4.9.07 细节优化

### 1. 问题定义

首页分流、播客全屏、摘要卡高度、统一光晕，各有一处和日常使用对不上。核心是把这 11 处对齐现有列表、分组数据和统一组件，而不是新做一个阅读产品。来源是用户本条。紧迫性：定为 1.4.9.07。

### 2. 利益相关方

| 谁 | 在意什么 |
|----|----------|
| 日常读者 | 排队时不要被说成正在刷新；分组好找；能把一篇从组里移走；可跳过不要挡在要读的前面 |
| 播客听众 | 收起不要比展开「短一截」；没在读的句子糊一点，高亮切换要顺 |
| 看摘要的人 | 翻页或展开时，圆点和下面的列表一起动 |
| 亮色模式用户 | 白光在浅底上看不清 |
| 维护者 | 不新开第二套导航、第二套分组库、第二套玻璃 |

### 3. 约束

- 时间：一个版本，11 条一起落，不拆成「先做界面、策略以后再说」除非用户改范围
- 架构：一件事一个所有者；Screen 只订本页 ViewModel；分流逻辑留在 `InboxTriageRunner` / heap coordinator；单篇改组写现有 `InboxTriageDataStore`，不上 Room、不新店
- 视觉：不关 Backdrop、不改按压回弹、不改冻结边距、不改弹窗拉满、不改开关
- 文案走展示文案网关。可点的新操作要进命令目录
- 版本名可以到 1.4.9.07；版本号整数本条没写，保持空着
- Backdrop 升到 2.0.1 是用户点名的依赖更新，不是顺手升别的库

### 4. 风险

| 风险 | 可能性 | 影响 | 怎么对付 |
|------|--------|------|----------|
| 把「可跳过」改成一律垫底，打乱现在「新的在前」 | 高 | 组里旧闻被顶上来 | 先让用户选排序主次 |
| 亮色白光改多了，把暗色或磨砂条一起改了 | 中 | 暗色变样，或踩 mem-200 | 只改用户点名的那一层，暗色不动 |
| 段落模糊做成整表实时模糊 | 中 | 卡顿，被人用关效果来「修」 | 只模糊非高亮行，过渡跟现有 200ms，不拆玻璃 |
| 议题标签行误用顶栏边距或改成另一套横滑 | 中 | 按压被裁、边距铁律破 | 选中状态照播客那一行，边距不改 |
| Backdrop 2.0.1 只声明 Compose 1.12，和本仓 BOM 不齐 | 中 | 编译或玻璃行为变 | 实现时先对 BOM，再改一个版本坐标 |
| 分流「更匹配」被做成重写 prompt | 高 | 和现有画像/关注/不感兴趣重复，还难回归 | 没有样本就不改权重 |

### 5. 建议方向

1. **十一处都做，但都接在现有所有者上。** 界面问题按上面的事实修；分流和画像只在已经读入的画像、关注、不感兴趣、阅读事实上收紧。优点是和数据库、架构连续。缺点是「更匹配」若其实要新信号，会做错方向。
2. **先做能看出来的八处（文案、目录、右滑、播客、圆点、可跳过、Backdrop、亮色光），分流策略和画像计算等用户举出对不上的例子。** 优点是不猜。缺点是版本说明里 9、10 两条会空着。
3. **把分流和画像当成一次重做。** 优点是可能更贴。缺点是违反「搬家不是重写」，也没有样本，不建议。

探索建议走方向 1，但方向 1 里下面几条没有用户原句，不能当成已经选了。

### 6. 待确认问题

- 排队提示的最终句子
- 议题目录是两段各自按首字母，还是一整张按首字母
- 可跳过是一律垫底，还是维持「新的在前、同一时间再按档」
- 白光改按压 HDR/SDR 光，还是连缘光、底栏、磨砂条
- 亮色主题色用 primary 还是 tertiary（用户说「其中一种」，没点名；可跟上一问一起说）
- 分流「更匹配」相对现在的三路输入，还要加什么
- 画像「关联数据」指哪一类对不上
- 阅读速度若要快过 350 字/分钟，数字是多少
- `versionCode` 整数

## 历史记忆核对

| id | 结论 |
|----|------|
| mem-001 | 已核对。移出分组的弹窗若内容长，渐隐用上层遮罩，不裁内容 |
| mem-003 | 已核对。玻璃只保持方案 C |
| mem-004 | 已核对。目录筛选标签不改边距 |
| mem-076 | 已核对。模糊、对齐高度、升 Backdrop 都不许拆玻璃或拆按压 |
| mem-077 | 已核对。弹窗不拉满 |
| mem-079 / mem-086 | 已核对。标签仍走统一按压，不另起浮层 |
| mem-092 | 已核对。有 Backdrop 就走 C |
| mem-095 / mem-100 / mem-148 | 已核对。新弹窗沿现有叠层，不自采 |
| mem-136 / mem-139 / mem-178 | 已核对。改光的颜色，不改 640ms 消散，不改帧上限 |
| mem-159 | 不适用。不改滑条自采样 |
| mem-160 / mem-167 / mem-170 / mem-173 / mem-174 / mem-115 / mem-193 / mem-196 | 不适用。这次不改角标、实况、验证页 |
| mem-186 / mem-198 / mem-199 / mem-194 | 已核对为禁区。底栏岛结构不动；若用户把白光范围扩到底栏 rim，再单独立项，不在默认范围 |
| mem-254 | 待确认。它锁的是「时间优先、同时间再按档」。和「可跳过一律垫底」可能冲突，已列入决策 |
| mem-253 | 已核对。分流列表仍是普通资讯卡 |
| mem-042 | 已核对。不回滚 |
| mem-231 / mem-189 | 已核对。页面不直读容器；列表滚动不新开一套 |
| mem-010 / mem-034 | 已核对。不靠缩短正文换性能；争用档位不散写 |
| mem-200 | 待确认。磨砂条白色不在默认修改面 |

## 架构约束对照（摘要）

- 分流提示和列表：首页 ViewModel 已有队列状态，tip 改接它，不在 Screen 读容器
- 单篇改组：写现有 heap record，策略放现有 triage Policy/Coordinator，不新店、不上 Room
- 目录筛选：业务面板里复用统一标签的选中方式；顶栏边距冻结
- 播客模糊和收起：只动全屏字幕和滑层时长观感，不卸列表、不关玻璃
- 摘要高度：点和列表共用同一次高度位移，不新开滚动所有者
- 光：unified 里亮色按压光的颜色；暗色分支保持
- Backdrop：只动版本坐标 `2.0.0` → `2.0.1`，不换玻璃方案
- 命令目录：右滑移出、弹窗确认、目录筛选若可点，要补目录
- 不做：Hilt/Koin/Room/Navigation/Haze；不改 MainActivity 去超预算；不把滚动写回保存状态

## 拟写入的文件

不写方案文件。
