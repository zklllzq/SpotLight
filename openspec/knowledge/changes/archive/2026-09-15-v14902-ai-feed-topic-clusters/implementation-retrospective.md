---
type: Implementation Retrospective
title: Implementation — v14902-ai-feed-topic-clusters
description: Phase artifact (implementation-retrospective.md) for change v14902-ai-feed-topic-clusters.
tags: [req-to-deliver, implementation, phase-5, v14902-ai-feed-topic-clusters]
timestamp: 2026-09-15T03:58:33Z
change: v14902-ai-feed-topic-clusters
---
# Implementation Retrospective

## Bug 修复链

| 轮次 | 现象 | 根因 | 修法 | 勿再犯 |
|---|---|---|---|---|
| 1 | `home-ai-heaps` 开文 `MISSING_CONTENT`（`article.card` 在 hits 里却点不到） | 堆卡一次画出全部行，观察栏把屏外行也算进 hits；`$HIT_ARTICLE` 按哈希顺序抽到屏外篇 | 观察栏只报当前屏、按从上到下 | 集合卡不是一条资讯一项时，hits 必须按屏内框，不能按登记全集 |
| 2 | `home.inbox.triage` 点不到 | 「重新分流」接在三个筛选胶囊后面，被横滑挤出当前屏；竖滑找不到 | 模式钮和重跑放筛选行最前（`leading`） | 顶栏新增胶囊先保证当前屏能点，不要默认接到行尾 |
| 3 | 真机：堆卡不像资讯列表、DCS 另写、分流空转、目录矩形底 | 整堆一张卡 + 候选 key 跟排序走 + 重跑放顶栏 + 面板每项 Single+升高阴影 | AI 列表改普通资讯卡同构；稳定 candidate key；重跑进推理历史卡；目录走卡片组 | 用户说「和普通资讯卡片列表一致」就不要另做堆卡文案 |
| 4 | 能力关掉仍能切 AI 列表 / 入队分流 | 自动 bump、冷启动续跑、历史卡重跑、模式钮都不看「不运行」 | 能力关：不入队、不切模式、立刻回普通列表；禁用时不认领 candidate key | 能力开关是分流总闸，不能只挡设置页文案 |
| 5 | 分流一直在刷 | 刷新用发布时间 join 当去重键，和稳定链接集合对不上；跑着还能再 bump；冷启动不记得已分流键 | 全链路同一套 `inboxTriageCandidateKey`；跑着禁止再入队；快照恢复后落盘已分流键 | 去重键只能有一种算法，禁止再 join 当前排序 |
| 6 | 刷新出新资讯仍跑全集 | 自动跑键和 LLM 入参都是首页全集；多 1 篇键就变，整表再送模型 | 自动跑只送未入堆/未 done 的 pending；结果 merge 进旧堆；只有历史卡「重新分流」才 replaceAll | 列表展示可以是全集，模型自动跑禁止再吃全集 |
| 7 | 前几组全是几天前的旧文 | 组序只按 NOW>LATER>SKIP；云端常把旧文标 NOW、新文标稍后/fallback | 具名堆按组内最新一篇排；组内同档再按发布时间；未分类仍垫底 | 档位只决定组内先后，不能把旧 NOW 堆顶到列表最前 |
| 8 | 冷启动先闪全量未分类再跳出真堆 | 信息流先到、堆快照后到；空 records 被当成「全部未分类」写进列表 | 恢复完成前禁止拼未分类；快照并行预读并先灌 heapRecords；过期 combine 不得盖掉已恢复堆 | 没有堆记录 ≠ 全部未分类，冷启动不能先画假组 |
| 9 | 冷启动慢、摘要晚出、列表不在顶 | 首帧把空堆当成重跑滚到第一组；摘要缓存排在清理后面；三桶和主题堆同一份大 JSON | 首帧不滚组；摘要缓存并行读；三桶与主题堆分键，摘要只读三桶 | 冷启动列表必须停在摘要顶；摘要不得等主题堆解析 |
| 10 | 已关注不能取消 | 组标题「已关注」`trailingEnabled=false`，且 `followHeapTopic` 只 `addCustomTopic` | 同一钮/同一令做开关：已关注再点走 `removeCustomTopic` | 已关注必须还能点，禁止把状态钮做成死按钮 |
| 11 | 横屏摘要默认跑到左栏底下，横滑穿卡时隐时现 | 把 Rail 宽塞进 Pager `parentHorizontalPadding`（静止被对称左移）；切页还套 `animateContentSize` 裁穿出绘制 | `startViewportExtra` + 同值 start 内边距保静止 16dp；切页高度改 `UnifiedAnimateUnclippedContentHeight` | 穿 Rail 只加 start 视口，禁止用 Rail 宽当左右对称 parent pad；摘要外层禁止会裁切的 `animateContentSize` |
| 12 | 冷启动仍慢，摘要/列表晚出，先停在一组再闪回顶 | 首帧 listMode 默认普通再切 AI；恢复堆要等信息流最长 15s；清理缓存挡住首屏灌表；恢复期全屏空态把滚动钉在第一组 | Factory 首帧灌 listMode/堆/摘要；恢复不再空等；灌表与清理并行；恢复期不插全屏空态并钉在摘要顶 | 冷启动首帧必须已是上次列表模式；禁止用全屏空态占位再替换；置顶是钉住不是事后闪回 |
| 13 | 横屏横滑摘要滑不完、列表重刷上移回第一张 | 切页时摘要在 Column 与高度动画之间换包装，Pager 被销毁回到 0；又给每页加了 Rail 宽 startViewportExtra，邻页间距被撑开滑不到下一张 | 摘要永远同一套 UnifiedAnimateUnclippedContentHeight；穿 Rail 只靠列表视口伸进；邻卡 16+16=32dp | 禁止为切页换包装重建 Pager；禁止把 Rail 宽写进摘要页 start 内边距 |
| 14 | 摘要日期出视口/切 AI 会闪今天 | 日期状态在每页 CollapsibleBar，初值 today，Lazy 回收或整表重建先画今天再 LaunchedEffect 改回缓存日 | 日期 hoist 到摘要区 rememberSaveable；初值用缓存日；普通↔AI 不再改 listIdentity | 可见日期禁止先写今天再改；列表 identity 不得夹带 AI 模式 |
| 15 | 普通↔AI 卡、没有位移渐隐 | listIdentity = 搜索 to AI，切模式整表 key() 重建，animateItem 全废 | identity 只跟搜索走；堆 header/feed 键纳入 motion | 搜索↔资讯才允许整表重建，模式切换必须留在同一 LazyColumn |
| 16 | 增量分流后旧未分类对上新主题仍留在未分类 | leftover 已在 doneLinks，不再送模型，merge 也不吸入 | merge 之后按本批议题名匹配吸入未分类；手动重跑不走 | 增量禁止再送 leftover 全集；匹配上主题的旧文必须进新组 |
| 17 | 横屏摘要滑得出去但左栏底下看不见 | 为修滑不完拆掉了 Pager start 视口，页只在内容区里裁 | 视口再伸进 Rail，Rail 宽走 Pager contentPadding，不进每页 start 内边距 | 穿栏看的是同一张页；页宽必须仍是内容区宽 |
| 18 | 普通↔AI 没有位移替换 | 两套列表 key 都算进 motion，进出都当已存在；卡 key 还带日期/堆 id | 只跟当前可见 key；资讯卡统一 feed_link；同卡 520ms 位移 | 模式切换禁止整表 identity，也禁止两套 key 同时喂给 motion |
| 19 | 冷启动先停在错误位置再闪回顶 | rememberLazyListState 恢复旧下标，恢复完成后再 scrollToItem(0) | 列表 state 不存盘；首帧就是 0；恢复完成只解除 pin | 冷启动置顶必须首帧就在，禁止先画再拉 |
| 20 | AI 列表卡顿、摘要进屏前闪、自动刷新像没生效、箭头在篇数前、横滑空摘要列表不跟着矮 | LazyColumn/Pager 垂直不裁预取邻页；刷新只改 items 堆要等 combine；idle placement=null 且 Pager 吃最高页；冷启动还空等 3 秒才上网 | 只裁上下留左右穿 Rail；items 落地立刻 sync 堆；Pager 高度跟当前页；箭头在篇数后；立刻 autoRefresh，顶栏首帧 0ms | 禁止为卡顿关 blur/形变；AI 列表必须和普通列表同一帧吃到刷新结果；空摘要高度不得被邻页撑住 |
| 21 | 横滑摘要卡被拉成一样高 | 用 `Modifier.height()` 回灌 Pager 约束，各页 `fillMaxHeight` 玻璃跟最高页齐 | 只向父级报告当前页固有高度，页内 `wrapContentHeight`，禁止 height() 回灌 | 列表跟着矮 ≠ 三张卡一样高；卡必须各跟自己内容 |
| 22 | tip 闪现、分组碎、切模式动画不对、目录跳卡 | tip 没进 motion；云侧提示按事件拆组；模式切换与筛选共用 tween；目录裸滚叠玻璃 | tip 走 animateItem+弹簧；提示改专题提炼；普通↔AI 错落、其余弹簧；目录/锚点走 Lite 会话 | 用户已选错落/弹簧，禁止再 Ask；禁止落地后并组；禁止为卡顿关 blur/形变 |
| 23 | 列表动画太短；端侧分组和云侧不一致 | 错落/弹簧时长偏短；端侧只约束 JSON 三档，不写堆 | 加长错落间隔与弹簧；端侧与云侧共用专题提炼提示和 `索引\|类别\|堆id\|堆名`，关 NOW/LATER/SKIP 掩码 | 分组规则必须两端同一套；禁止只改云侧提示 |
| 24 | 列表动画难看 | 把留下的卡也按错落延迟 tween，整表一格一格跳，不是列表变换 | 对齐 GitHub `android/snippets` animateItem：留下的卡立刻弹簧挪位，离场 100ms 淡出，只有新入场才错落 | 列表变换是同 key 位移，禁止给 stay 加 delay |
| 25 | 1400 条分成 170 组，大量 1～2 篇 | 专题跟三档绑在每批 24 条里发明堆 id，批与批对不上 | 三档仍分批；专题先出总目录再按目录归篇，不足 3 篇进未分类 | 专题禁止按批发明，也禁止用标题短语包含并组 |
| 26 | 两步目录后仍大量未分类、错组、token 爆 | 曾用「限制候选范围」顶质量 | 用户书面回退范围限制；改提示与两步归篇，禁止砍候选换质量 | 禁止用缩小送模范围假装修好分组 |
| 27 | 全表未分类；助手拉错 debug log | 用户点测 Release，分析却按 debug 包名 | 按当前装包变体拉 `-b all` 全量 log，禁止 UID / `--pid` / 猜变体 | 用户测哪包就分析哪包 |
| 28 | 分流停不下来、点停止无响应 | 入队/续跑与取消路径脱节 | 取消须打到真实 worker；跑着禁止再 bump | 停止必须当轮见效，禁止只改按钮文案 |
| 29 | 987/1400 未分类 | 具名堆硬门槛 ≥3 篇 | 有短专名即使 1 篇也保留，未分类只留给没有可用堆名的篇 | 禁止用篇数门槛把有名堆打进未分类 |
| 30 | 异常组「忽略」误导；组标题中英混杂；点已读只拿钮；增量把别组也清掉 | 旧异常条动作套到组标题；到期按整表 | 去掉忽略；标题前异常 icon；点已读只下这一组；24h 按该组最新资讯时间 | 异常是组级提示，禁止整表清空未到期组 |
| 31 | 用户要组内收起、「查看更多」L2、三档标签、增量优先关注 | 原集合一次铺完全组 | ≥4 篇外露 3 + `home.heap.more` L2；卡上 UnifiedTag 三档；增量关注>已有>新建；目录已关注分组 | 新可点控件必须同批登记命令 |
| 32 | L2 左右无间距；竖屏 L2 仍露底栏 TAB；进场前底栏先消失 | L2 当设置子页/独立 clip；底栏时序与设置 L2 不同 | 内容水平 16dp；竖屏 overlay 与设置同一套底栏退出；进场前不得先藏 TAB | 资讯 L2 对齐设置 L2 底栏时序，禁止另开一套 |
| 33 | Release 分流一直请求像卡死 | 候选键不变时 skip-merge 不放云端租约，速览占 lane 空等分流 | `shouldPreemptInsightForIncomingTriage = shouldSkipQueueMerge`；等分流先 `releaseTurn` | skip-merge 必须放租约，禁止绑在 bump 上 |
| 34 | 无前台端侧任务时预向量化仍卡死 | 云端摘要一进函数就加占用计数；单 chunk 提前 return 泄漏 | 计数只包端侧 Map-Reduce JNI；让路函数不看云端排队 | 预向量化让路只认 JNI，禁止把云端排队当 onDevice |
| 35 | 用户要拆清「JNI 占用 vs 云端排队」 | 一条 `aiSummary=true` 让路日志分不清 | stall 日志拆 `jni` / `queuedCloud=not_a_yield` | 诊断字段禁止回流进让路条件 |

## 组件回归风险

- `UnifiedFilterDropdownBar` 增加 `leading`，推理任务列表仍只传 `columns`，不受影响。
- 观察栏 hits 改为屏内后，`$HIT_ARTICLE` 只开看得到的卡；指定屏外 `--link` 仍走原列表甩滑。
- 云端租约：skip-merge 抢占只打速览 worker，不得误取消用户前台分流。
- 预向量化让路改 JNI 后，同档 NPU 端侧摘要仍须让路（`PreVecAiSummaryYieldTest`）。
- 删 `home.anomaly.open` / `expand` 后组标题只留 `home.heap.title`，异常已读仍走 `home.anomaly.mark_read`。

## 反复修改与试错

- 守卫测按函数名截窗口曾误扫到后面的 `selectedArticle`，改切到下一个私有字段。
- 分组质量多次用「缩小候选 / n-gram」试探，用户回退；最终只改提示与两步目录，禁止标题短语并组。
- 为卡顿改摘要高度/Pager 包装导致滑不完、等高卡；已纠正为不换包装、不 `height()` 回灌。
- 用户明确「先这样吧」后不再做协调器级「等依赖放租约」、也不给「单篇摘要」补能力门禁。

## 最终行为

- 首页 AI 模式是议题集合，普通资讯卡 + DCS；卡上有推荐读 / 稍后读 / 可跳过。
- 组内 ≥4 篇外露 3 篇，「查看更多」进专题 L2（竖屏 overlay，横屏资讯 TAB 子级）。
- 组标题开目录、行开文、关注写议题名；已关注再点取消；目录里已关注单独分组。
- 横屏摘要静止仍在内容区 16dp；横滑邻页从已有侧栏玻璃下穿过，不另画一张。
- 异常块置顶，可标已读，无忽略；按组 24h 到期。
- skip-merge 时释放云端租约；预向量化不因云端摘要排队让路。
- 命令与界面同批；`lsctl serial --id home-ai-heaps --run` 可走完切模式→开文→关文；`home.heap.more` 进 L2。
