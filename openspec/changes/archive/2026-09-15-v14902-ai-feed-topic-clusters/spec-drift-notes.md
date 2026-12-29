# Spec Drift Notes

格式：日期 | spec 路径 | 漂移摘要 | 处置（改 spec / 改实现 / 待确认）

2026-09-12 | app-cli-product-sync / app-cli-command-catalog | 观察栏 hits 按「当前屏、最多 80」落地：堆卡屏外行不得进 `$HIT_ARTICLE` | 改实现（`CliObserveHub.observeHits`）
2026-09-12 | home-ai-feed-topic-clusters | 顶栏「AI 分流 / 重新分流」放筛选行最前，避免被日期/来源/状态挤出当前屏 | 改实现（`UnifiedFilterDropdownBar.leading`）
2026-09-12 | home-ai-feed-topic-clusters | AI 列表必须与普通资讯卡同一套 DCS（组标签 + HomeFeedListItem + LocalFeedDisplayCopy）；禁止堆卡 | 改实现
2026-09-12 | home-ai-feed-topic-clusters | 模式钮改圆形无文字换 icon；重新分流从筛选行移到推理历史卡 | 改实现（用户书面纠正）
2026-09-12 | home-ai-feed-topic-clusters | 议题目录面板用 UnifiedCard 组 First/Middle/Last，去掉升高阴影矩形底 | 改实现
2026-09-12 | home-ai-feed-topic-clusters | 能力未开：禁止入队分流、禁止切 AI 列表；关闭后立刻回普通列表 | 改实现（用户书面纠正）
2026-09-12 | home-ai-feed-topic-clusters | 分流循环入队：去重键必须用稳定链接集合；跑着禁止再 bump；快照恢复后记住已分流键 | 改实现
2026-09-12 | home-ai-feed-topic-clusters | 自动分流只跑新增/未分流；刷新不得再送首页全集；手动「重新分流」才全量重跑并整表替换 | 改实现（用户书面纠正）
2026-09-12 | home-ai-feed-topic-clusters | 主题组按组内最新一篇排，不再按「现在读」档位把旧堆顶到最前；组内仍是读>稍后>可跳过，同档按新到旧；未分类垫底 | 改实现（用户书面纠正）
2026-09-12 | home-ai-feed-topic-clusters | 冷启动有分流快照时不得先画全量未分类再闪真堆；恢复完成前空 records 不拼 leftover；快照并行预读 | 改实现（用户书面纠正）
2026-09-12 | home-ai-feed-topic-clusters | 冷启动列表停在摘要顶，禁止当重跑滚到第一组；摘要缓存并行；三桶与主题堆分键 | 改实现（用户书面纠正）
2026-09-12 | home-ai-feed-topic-clusters | 已关注分组必须能取消；`home.heap.follow` 是开关，不是只加不减 | 改实现（用户书面纠正）
2026-09-12 | home-ai-feed-topic-clusters | 横屏摘要默认静止位置不得挪到左栏/Rail 底下；穿 Rail 用列表视口伸进，禁止再给摘要 Pager 加 startViewportExtra（邻页被 Rail 宽撑开导致滑不完）；禁止 Rail 宽当 parentHorizontalPadding；切页高度不得换包装重建 Pager，也不得 animateContentSize 裁穿卡 | 改实现（用户书面纠正）
2026-09-12 | home-ai-feed-topic-clusters | 冷启动首帧灌上次列表模式、主题堆和摘要缓存；恢复不得空等信息流 15s；灌表不得等清理；恢复期禁止全屏空态把列表钉在第一组再闪回顶；Factory 缺预热时 feed/inbox/摘要并行补读 | 改实现（用户书面纠正）
2026-09-12 | home-ai-feed-topic-clusters | 摘要邻卡间距 32dp（每页 16+16，pageSpacing=0）；摘要日期 hoist 到 Pager 外 rememberSaveable，禁止出视口/切列表先闪今天 | 改实现（用户书面纠正）
2026-09-12 | home-ai-feed-topic-clusters | 普通↔AI 不得改 listIdentity 整表重建；同一 LazyColumn 用 animateItem 做位移/渐隐；组标题「标题 › · 篇数」走 DisplayText | 改实现（用户书面纠正）
2026-09-12 | home-ai-feed-topic-clusters | 具名堆先按 24h/7天/更早分档，档内再抬关注组；关注主题≥8 不再抬关注；未分类垫底 | 改实现（用户书面纠正）
2026-09-12 | home-ai-feed-topic-clusters | 增量分流后，本批新议题把标题能对上的未分类篇并进该组；禁止为此把 leftover 再送模型；手动重跑不走吸入 | 改实现（用户书面纠正）
2026-09-12 | landscape-summary-pager-under-rail | 摘要横滑穿左栏须走 Pager start 视口 + contentPadding，禁止把 Rail 宽加进每一页 start 内边距（页宽被撑开会滑不完） | 改实现（用户书面纠正）
2026-09-12 | home-ai-feed-topic-clusters | 普通↔AI 资讯卡用同一 feed_link key 做位移替换；动效只跟当前可见 key；摘要项禁止 fadeIn 以免出视口前闪 | 改实现（用户书面纠正）
2026-09-12 | home-ai-feed-topic-clusters | 首页列表滚动禁止 rememberLazyListState 存盘恢复；冷启动不得先画旧下标再 scrollToItem(0) | 改实现（用户书面纠正）
2026-09-12 | home-ai-feed-topic-clusters | 组标题跳转箭头在「· 篇数」后面；AI 模式自动刷新落地后立刻重算可见堆 | 改实现（用户书面纠正）
2026-09-12 | landscape-summary-pager-under-rail | 摘要高度跟当前页（含空卡），AI 列表跟着上下移；垂直只裁预取闪一下，左右仍穿 Rail | 改实现（用户书面纠正）
2026-09-12 | landscape-summary-pager-under-rail | 禁止用 height() 把三张摘要卡拉成一样高；只报告宿主高度，卡仍 wrap 自己的内容 | 改实现（用户书面纠正）
2026-09-12 | home-ai-feed-topic-clusters | 分组只改云侧模型提示：专题提炼、组数少、单组也不堆满；禁止落地后并组 | 改实现（用户书面选择）
2026-09-12 | home-ai-feed-topic-clusters | 普通↔AI 错落入场；筛选/分流/tip 显隐用弹簧位移；目录跳转与分流锚点走回顶同一套 Lite，禁止裸滚 | 改实现（用户书面选择）
2026-09-12 | home-ai-feed-topic-clusters | 列表错落/弹簧加长；端侧分流与云侧共用专题提炼 + 堆字段行格式，旧 JSON 三档仅作解析回退 | 改实现（用户书面纠正）
2026-09-12 | home-ai-feed-topic-clusters | 列表变换对齐 GitHub android/snippets LazyItemAnimationWithSpec：同卡弹簧挪位，新卡 250 淡入、离场 100 淡出；错落只给普通↔AI 新入场 | 改实现（用户书面纠正）
2026-09-12 | home-ai-feed-topic-clusters | 专题分组不得按 24 条一批各自发明堆；只根据标题和 RSS 摘要对本次候选全集一次聚类；三档分类仍可分批；不足 3 篇进未分类 | 改 spec + 改实现（用户书面纠正）
2026-09-14 | home-ai-feed-topic-clusters | 具名专题不必 ≥3 篇；有短专名即使 1 篇也保留，未分类只留给没有可用堆名的篇 | 改 spec + 改实现（用户书面纠正）
2026-09-14 | home-ai-feed-topic-clusters / app-cli-command-catalog / app-cli-product-sync | 异常块去掉「忽略」；组标题前加异常 icon；命令目录删除 `home.anomaly.ignore` / `home.anomaly.dismiss` | 改 spec + 改实现（用户书面纠正）
2026-09-14 | home-ai-feed-topic-clusters | 增量分流不得整表清空异常组；点已读只下这一组；24h 按该组最新资讯时间、按组到期 | 改 spec + 改实现（用户书面纠正）
2026-09-15 | home-ai-feed-topic-clusters / app-cli-command-catalog | 组内 ≥4 篇外露 3 篇 +「查看更多」专题 L2；卡上推荐读/稍后读/可跳过；增量优先已关注；目录已关注分组；命令 `home.heap.more` | 改 spec + 改实现（用户书面纠正）
2026-09-15 | home-ai-feed-topic-clusters | skip-merge 时仍须释放云端租约；预向量化让路只认端侧 JNI 占用 | 改实现（真机环）
2026-09-12 | home-ai-feed-topic-clusters | 专题用两步：先出总目录再按目录归篇；归属可分段但不得新开组。禁止标题短语包含并组 | 改实现（用户书面选择 B）
