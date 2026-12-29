---
type: Session Memory Digest
title: Session — v14904-feed-card-soft-motion
description: Phase artifact (session-memory-digest.md) for change v14904-feed-card-soft-motion.
tags: [req-to-deliver, memory, phase-7, v14904-feed-card-soft-motion]
timestamp: 2026-09-20T07:13:12Z
change: v14904-feed-card-soft-motion
---
# Session Memory Digest

## 整段会话做了什么

同一条会话从「对照桌面柔和动画方案做分析、不要改代码」走到 1.4.9.04 收尾。先有画布和时长取舍（保留 MediumBouncy、卡片高度不加弹簧），用户书面指定遵守架构约束文档，并点名版本 `1.4.9.04` / `14904`。随后 `/req-to-deliver` 走完 INIT→Explore→Critic→Propose→Audit→Apply；独立分支 `req/v14904-feed-card-soft-motion`。

立项锁死的产品手感：资讯卡入场 450ms 淡入加短位移、退场 300ms 淡出缩到 0.94、留下的卡仍 MediumBouncy；新 key 最多 8 张 45ms 错开、其余与第 8 张同到；搜索最新编号立刻打断；冷启动第一次无入场；首页与搜索同一列、已滚过瞬间到位；全量结果与查看更多同一档；禁止关玻璃/关回弹/改 chip 边距。Apply 后又把柔和档扩到关注主题、稍后阅读、推理、播客 TAB、RSS；共用名必须是 `CardListSoft*`，禁止词不达意的 `HomeFeed*` 冒充共用。

真机环远长于动效本身：冷启动列表对错与耗时、日期筛选落盘但冷启动回到全部、屏外留下的卡要就地淡入、空列表不得卸 LazyColumn、稍后阅读切分类不得一律回顶。同会话还修了 Ars RSS 人机验证（Policy/Coordinator/Engine 一条状态机）和文章验证 tip（全文已在就收，不跟解锁倒计时）。DCS：组成员标题只认快照格式化文案；Factory/peek 不在 Splash 前填 sidecar 盘。STOP_5 用户先说「我真机都看过了」，再选「真机看过没问题」。收尾选「写进正式文档再归档」。官方 `openspec archive` sync-now：主 spec added 14；归档 `openspec/changes/archive/2026-09-20-v14904-feed-card-soft-motion/`。SearchConversations 无其它会话命中；本会话 transcript 从 2026-09-19 方案分析覆盖到本单收尾。

## 踩坑与回退

- 探索把会话开始时的 `git status` 当成「现在还没提交」，把已入库的冷启动/同一列改动当成本 change 包袱。最终：只信当前工作区与仓库历史。勿再犯。
- 共用进出定义一度仍叫 `HomeFeed*`。用户怒斥命名词不达意。最终：`CardListSoftMotion` / `CardListSoft*`。
- 为修「切分类看起来像已上滑」把稍后阅读改成分类一变就回顶。用户否决。最终：只在已在列表起点时钉回 index 0；该禁令写入回退铁律。
- 播客/推理空态卸掉 LazyColumn，进出变闪。最终：空态叠在仍挂着的列上。
- 普通列表日期筛到两天前，屏外留下的卡从旧下标弹簧飞过来像闪变。最终：不在屏上的留下项就地走入场淡入。
- 冷启动 AI/普通列表对错、先错后闪：日期前缀与组成员拆开；组序可恢复，组员和异常证据必须是完整当前集。
- 异常组先闪 RSS 再变 DCS：`formattedTitles` 塞了 `item.title`。最终：只认与原文不同的快照 DCS。
- 修完闪再填 sidecar 盘，冷启动 +30–50ms。最终：关键路径不 `fillFromDisk`，落盘后用列表索引补。
- 文章验证 tip 跟解锁倒计时，正文已出仍倒数。用户否决为 tip 加新 API。最终：`holderFullText` / `preloadedBlocksIsFullText` 收口。
- Ars 人机：过期 `aws-waf-token` 在空白文档上当过关，toast 拆弹窗；浏览器门控与人机门控揉成一个布尔，skip OkHttp 后弹窗再也不升。最终：两条门控分开；主文档未分类不得收口；已知人机不够直接把文章画进弹窗。
- 分析 Debug 开口就去 logcat。用户怒斥 Debug 自己一直落盘。最终：先读 `files/debug_session_logs/`。
- 会话摘要后把已过关实现关退回再问范围。最终：`dev-switch: passed` 后禁止重问前四关；「决策」只做出题。

## 真机与单测债务

- 真机：PMA120 与后连 OPD2515。Debug `com.xmankevin.lightspot.debug`、Release `com.xmankevin.lightspot`，versionName `1.4.9.04` / versionCode `14904`。用户声明真机都看过；`manual-qa.md` 表项未逐格改「通过」，证据以用户口头为准。
- 冷启动 PMA120 Release：修 DCS 闪后一度 410–425（尖刺 510）；改为内存保留 + 索引后连杀约 417 / 385 / 369 / 404 / 402ms，尖刺消失，回到约 370–404。对照基线约 357–401。Factory `titlesNeedIo=false`。
- 单测：禁降视觉四件套绿；动效/打断/错开/迁移声明相关单测绿。构建 debug/release 0 错 0 警。
- 正式包无 lsctl。STOP_5 未再开命令行套餐。
- 历史归档 8 个 change 规格校验失败（不挡本单）。本 change archived valid。

## 建议写入 memory 的候选

- 探索不得把会话开始时的 git status 快照当成「现在还没提交」；已在仓库历史里的改动不是本 change 包袱（§流程偏好 · scene=explore-not-stale-git-status · high）
- 多列表共用的进出/错开/弹簧位移必须叫 `CardListSoft*`；禁止 `HomeFeed*` / `newsFeed*` 冒充共用名（§实现陷阱 · scene=card-list-soft-shared-names · high）
- 柔和档列表空态须保持 LazyColumn 挂着、空态叠上；禁止卸成空 Box 换闪切（§实现陷阱 · scene=empty-soft-list-keep-column · high）
- 屏外仍留下的卡必须就地淡入，禁止从旧下标弹簧飞过来冒充柔和（§实现陷阱 · scene=offscreen-stay-enter-in-place · high）
- 组成员/异常证据标题只认快照 DCS（与 RSS 原文不同才拷）；Factory/peek 禁止 `fillFromDisk`；禁止把 `item.title` 塞进 `formattedTitles`（§历史反复 · 并入 mem-213 · high）
- 文章验证 tip 以全文已在收口，禁止跟解锁倒计时挂死，禁止为 tip 另开 API（§实现陷阱 · scene=article-waf-tip-fulltext-close · high）
- WAF 浏览器门控与人机门控禁止揉成一个布尔；空白文档上的过期 token 不算过关；未确认人机禁止 skip OkHttp；落盘失败不得 Failed 拆人机窗（§实现陷阱 · scene=article-waf-two-gates · high）
- 分析 Debug 问题须先读应用 `files/debug_session_logs/`，禁止开口就当没有、只去 adb logcat（§测试与验证 · scene=debug-disk-log-first · high）
- 冷启动首页日期筛选与已读未读一样回到全部；磁盘可留日期键，首屏必须清日期（§用户强调 · scene=cold-start-date-filter-clears · high）
