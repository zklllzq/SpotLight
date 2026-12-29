# Spec Drift Notes

行格式：`- [ADDED|MODIFIED|REMOVED|RENAMED] capability/<name> · 一句话变更 | source: Phase5|Phase6 task/QA | ref: <文件或模块>`

- [MODIFIED] capability/inbox-triage-heap-merge-ignore · 首页组序改回与上一版一致（档内抬组读关注主题页）；分流关注只影响「已关注」标签和议题目录，不抬组。用户 2026-10-15 指出本次没要求改置顶。 | source: Phase5 QA | ref: HomeInboxHeaps.kt
- [MODIFIED] capability/podcast-fullscreen-presentation · 全屏收起改为顶栏收起按钮，不再按住顶栏下拉跟手收起。 | source: Phase5 QA | ref: UPGRADE.md
- [MODIFIED] capability/rss-source-removal-cache · 除了当场删源，刷新资讯和冷启动也会清掉已不在订阅里、且未收藏的缓存；收藏留下。 | source: Phase5 QA | ref: RssSubscriptionScopePolicy.kt
- [ADDED] capability/article-content · 同一篇文章多段容器接上；装饰小图标不进入正文；标题里夹着的图拆成独立图，图说链接可点。旧缓存本地修标题插图，不自动重新联网。 | source: Phase5 QA | ref: ArticleContentParser.kt
- [ADDED] capability/unified-panel · 拉起完成前，面板内容的高度过渡直接到最终值，非全高面板一次拉到位，末尾不再补拉。 | source: Phase5 QA | ref: UnifiedPanel.kt
