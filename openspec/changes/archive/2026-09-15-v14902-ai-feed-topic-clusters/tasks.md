# Tasks — v14902-ai-feed-topic-clusters

> 默认 `type: behavior`（RED→GREEN→BUILD）；`verify-build` 走 Verify→BUILD。触 mem-076/011/010/224/004/231/234/245/246/248/249 的步骤须在 task 注释或完成标准里写明自检。禁止截短正文、禁止关玻璃/关回弹、禁止改 chip 边距、禁止页面直读总容器。
>
> **MVVM**：`HomeScreen` 只订 `HomeViewModel`；`ui/unified` 禁止 `data.*`；关注/重跑/切模式/开面板写入只经 VM。
> **CLI 同批**：组 3 / 4 / 9 每加一枚可点控件，必须同一批改 `CliProductSurface` / `CliUserPath` / `cliId` / `CliAgentGuide` / lightspot-cli skill；禁止先做界面后补令。

## 1. 分流同一次产出堆 · type: behavior

- [x] 1.1 **RED** 单测：现网「索引|三桶」样例解析后没有堆 id / 堆名。**GREEN**：同一次输出可解析堆归属与堆名，一篇一文一堆或未分类。**BUILD**：`testReleaseUnitTest` 该解析类通过。MUST NOT 截短送进模型的正文（mem-010）
- [x] 1.2 **RED** 单测：候选仍是 24h 未读时，更早已读文不会进堆。**GREEN**：当前首页资讯全集可进堆或未分类。**BUILD** 通过
- [x] 1.3 快照写入堆名、堆内篇目、三档。**RED**：旧三桶-only 快照读入不得当新格式。**GREEN**：往返一致。**BUILD** 通过
- [x] 1.4 争用仍只问既有档位规则。**RED**：单测「异档不得新增 idle 等待」。**GREEN**：同档仍按政策让路（mem-034）。**BUILD** 通过

## 2. 首页模式与可见堆 · type: behavior

- [x] 2.1 列表模式记忆：无键默认普通列表；有键恢复。**RED**：无键不得进 AI。**GREEN**：切到 AI 后杀进程再开仍是 AI。数据只经 `HomeViewModel`（mem-231）。**BUILD** 通过
- [x] 2.2 VM 把快照收成可见堆：堆序按最高档，堆内再按读>稍后>可跳过；未分类一块。**RED**：混档堆单测。**GREEN**：通过。**BUILD** 通过
- [x] 2.3 大图：有封面的第一篇；都没有则只出标题和行。**RED**：无封面不得留空英雄框。**GREEN**：通过。**BUILD** 通过
- [x] 2.4 筛选同步切片，不得写入未筛分段缓存（mem-011）。**RED**：筛来源再切回全部，普通列表不是脏堆。**GREEN**：通过。**BUILD** 通过
- [x] 2.5 筛空藏堆；大图被筛掉用下一行顶上。**RED**：两则单测。**GREEN**：通过。**BUILD** 通过

## 3. 首页集合 UI 与去掉分流卡 · type: behavior

- [x] 3.1 顶栏筛选行增加 AI 分流钮（统一胶囊/圆钮 + 统一 chrome）。**RED**：边距仍是冻结值（mem-004）；可点控件无 Popup 双层（mem-079）。**GREEN**：能切模式。**同一批**登记 `home.feed.mode`（mem-245）。**BUILD** 通过
- [x] 3.2 画出议题集合：组标题可点开目录面板；大图和行开对应资讯；行上现有源标签+时间，无单独来源数。**RED**：点标题不得开文或主题页。**GREEN**：点行开文。**同一批**登记组标题/开文 hits。**BUILD** 通过
- [x] 3.3 去掉摘要第 0 页分流卡，Pager 4→3。**RED**：源码无该卡入口。**GREEN**：每日/7天/收藏仍在且走卡内玻璃范围（mem-059）。旧卡令无僵尸。**BUILD** 通过
- [x] 3.4 切模式：资讯卡位移渐隐、集合位移渐显，复用现有列表 motion，不改 padding/行高。**RED**：规格 `feed-refresh-visibility` 收起窗不 replay 仍成立。**GREEN**：切换可见。**BUILD** 通过
- [x] 3.5 新资讯自动刷新：顶 tip 或空页「正在刷新分流」；本轮列表能看见新堆（mem-090）。**RED**：不得早标 lastLoaded。**GREEN**：同会话可见。**BUILD** 通过
- [x] 3.6 AI 模式手动重跑钮放在顶栏筛选行。**RED**：普通列表不见此钮。**GREEN**：点了开跑且有 tip/空页。**同一批**把 `home.inbox.triage` 改挂到新钮。**BUILD** 通过
- [x] 3.7 再跑后保住滚动与右侧已开文，对不上停在原处。**RED**：单测「堆改名不关右栏」。**GREEN**：通过。**BUILD** 通过

## 4. 异常块 · type: behavior

- [x] 4.1 一条异常一块，置顶，标题用告警原文。**RED**：超过现网同次上限不得多画。**GREEN**：最多两块在最前。**BUILD** 通过
- [x] 4.2 大图用证据第一篇；证据不在首页列表则不可开。**RED**：不在列表的 link 点击无开文。**GREEN**：在列表则可开。**BUILD** 通过

## 5. 横屏摘要伸进侧栏 · type: behavior

- [x] 5.1 摘要 Pager 接与 Feed 相同的列表视口延伸，邻页走进已有全页源 Rail 带。**RED**：`ListUnderNavigationRailTest`（或后继）在摘要路径红。**GREEN**：同卡伸进，无第二张（mem-224）。**BUILD** 通过
- [x] 5.2 守卫：玻璃不得画过左右栏缝（mem-080）；摘要卡不另挂 LayerBackdrop（mem-194）。**RED**：源码守卫或单测失败条件。**GREEN**：绿。**BUILD** 通过
- [x] 5.3 跑通禁降视觉四件套。Verify：`AnrNoDegradeVisualMotionRegressionTest`、`LiquidGlassBlurBackendAnrRegressionTest`、`InteractiveChromePressBlurNoTintOnlyRegressionTest`、`UnifiedTagPressTransformRegressionTest` 全绿

## 6. 命令目录 · type: behavior

- [x] 6.1 登记顶栏模式令 + 竖横链；已在目标态不得先拨反（mem-245）。**RED**：`CliAdapterSourceGuardTest` 或开关单测红。**GREEN**：绿。**BUILD** 通过
- [x] 6.2 登记 AI 模式重跑令；旧分流卡令无僵尸。**RED**：对照表指向已删卡则失败。**GREEN**：新钮有 hit。**BUILD** 通过
- [x] 6.3 集合/异常开文只走 `article.open` + `article.card.` hits。组标题 hit 只开面板，不是开文。**RED**：把标题当开文令必须失败。**GREEN**：行命中可开。**BUILD** 通过
- [x] 6.4 更新 `CliUserPath`、`CliAgentGuide`、lightspot-cli skill、`lsctl help|collect`；连发 `lsctl serial --id … --run` 无 `journey.*`（mem-248）；大屏看左栏（mem-246）。**RED**：指南仍写旧卡则守卫或人工对照失败。**GREEN**：说法一致（mem-249）。**BUILD** 通过
- [x] 6.5 套餐能在分流列表上甩滑/开文，链接从 hits 填。**RED**：占位网址套餐不得登记。**GREEN**：serial 步骤皆已有令。**BUILD** 通过

## 7. 版本与文档 · type: verify-build

- [x] 7.1 版本号更新：`versionCode=14902`、`versionName="1.4.9.02"`。Verify：`app/build.gradle.kts` 与产物一致。BUILD 通过
- [x] 7.2 迁移声明 14902：模式记忆 + 堆快照；无关库不刷。**RED**：缺声明或误写「无存储变化」。**GREEN**：14901→14902 只跑声明项。**BUILD** 通过
- [x] 7.3 README 与 UPGRADE 刷新：UPGRADE 新开 1.4.9.02 块写集合列表、去掉分流卡、摘要钻玻璃、命令变更。Verify：无重复、与实现一致

## 8. 回归与验收底稿 · type: verify-build

- [x] 8.1 跑通 Screen 不直读总容器守卫：`SettingsScreenNoAppContainerGuardTest`、`HomeScreenSubscriptionGuardTest`
- [x] 8.2 跑通 `UnifiedDialogWidthRegressionTest`、`SettingsCardRowConventionTest`（本 change 不得误改）
- [x] 8.3 写 `manual-qa.md`：普通↔AI、筛选、无封面、异常证据与已读/忽略、组标题面板定位、一键关注、横屏摘要与集合大图滑过玻璃、手动重跑、命令主路径。Verify：表含场景/步骤/期望/证据/状态列

## 9. 审查扩范围 · type: behavior

- [x] 9.1 抽出分组协调器（可见堆、定位键、筛选切片）与 `ui/unified` 纯视觉集合卡；业务层绑定 VM。**RED**：Screen 直读总容器或 unified 包 `data.*` 则失败（mem-231）。**GREEN**：首页只订 HomeViewModel。**BUILD** 通过
- [x] 9.2 点组标题拉开统一面板：列出当前可见组标题并显示组数；点一项关面板并用现有列表滑动会话滚到该组。**RED**：适配器出现 `scrollToItem` 则失败。**GREEN**：面板走 OverlayCaptureStack，内容不自建 LayerBackdrop（mem-100/194）。**BUILD** 通过
- [x] 9.3 组标题旁篇数（筛后可见篇数）与关注钮。关注写入既有主题选择仓库，名=堆议题名，禁止 `tagToTopic`（mem-234）。**RED**：写入粗分类名则失败。**GREEN**：普通列表可按该议题跟随。**BUILD** 通过
- [x] 9.4 异常块提供标已读与忽略；证据开文规则不变。**RED**：证据不在列表仍不可开。**GREEN**：两枚动作各有令。**BUILD** 通过
- [x] 9.5 横屏集合大图左滑收藏接同一条 under-rail 延伸。**RED**：出现第二张或只垫窗外采样则失败（mem-224）。**GREEN**：与资讯卡同一守卫。**BUILD** 通过
- [x] 9.6 登记：开/关组标题面板、面板项定位、关注、异常已读、异常忽略；竖横链齐全；无僵尸。**RED**：`CliAdapterSourceGuardTest` 红。**GREEN**：绿。**BUILD** 通过
