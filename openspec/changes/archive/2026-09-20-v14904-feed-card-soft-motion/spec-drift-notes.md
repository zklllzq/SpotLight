# Spec Drift Notes

格式：`- [ADDED|MODIFIED|REMOVED|RENAMED] capability/<name> · 一句话变更 | source: Phase5|Phase6 task/QA | ref: <文件或模块>`

（Phase 5 起按行追加；立项时无漂移。）

- [ADDED] home-feed-list-motion · 柔和档从资讯卡扩到关注主题、稍后阅读、推理任务、播客 TAB、RSS 订阅同一列进出 | source: Phase5 实现/UPGRADE | ref: CardListSoftMotion.kt
- [ADDED] version-aware-data-migration · 14904 登记 `home_feed_date_filter_v14904`，来源筛选磁盘增加日期键；冷启动首页日期仍回全部 | source: Phase5 task 5.2 | ref: LightSpotV14904Migration.kt
- [MODIFIED] article-content-rendering · 源站验证 tip 以全文已在收口，不跟解锁倒计时挂死 | source: Phase5 真机环 | ref: ArticleScreen.kt
- [ADDED] display-copy-system / cold-start · 组成员标题只认快照 DCS，启动关键路径不填 sidecar 盘 | source: Phase5 真机环 | ref: ColdStartFeedBootstrap.kt
- [ADDED] home-feed-list-motion · 播客/推理空态保持 LazyColumn，空态叠上不得卸成空 Box | source: Phase5 真机环 | ref: PodcastScreen.kt / InferenceTaskListScreen.kt
- [ADDED] home-feed-list-motion · 稍后阅读切分类仅在已在列表起点时钉回 index 0 | source: Phase5 真机环 | ref: ReadLaterUiHelpers.kt
- [ADDED] home-ai-feed-topic-clusters · 异常组首帧标题只认 DCS，禁止 RSS 原文冒充 formattedTitles | source: Phase5 真机环 | ref: ColdStartFeedBootstrap.kt
