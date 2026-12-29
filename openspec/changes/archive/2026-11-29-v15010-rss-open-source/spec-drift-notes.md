# Spec Drift Notes

一行一条：`- [ADDED|MODIFIED|REMOVED|RENAMED] capability/<name> · 一句话变更 | source: Phase5|Phase6 task/QA | ref: <文件或模块>`

- [ADDED] capability/rss-json-feed · 订阅地址返回 JSON Feed 时按条目映射成资讯，源名用 JSON 解析取根 `title` | source: Phase5 用户追加 | ref: `FeedRepositoryRssParse.kt`、`RssFeedTitleFetch.kt`
- [MODIFIED] capability/inbox-triage-anomaly · 异常组资讯改画在证据链里，旧异常组冷启动保留不截断；时间轴随卡片数伸缩（设计变更登记 V-38~V-40） | source: Phase5 用户追加 | ref: `InboxTriageHeapCoordinator.kt`、`EvidenceChainLineHost`、`anomalyEvidenceLazyItems`
- [MODIFIED] capability/inbox-triage-cloud · 每一批云端都没回内容时整次分流失败，不拿本地启发式冒充分流结果；单批失败仍用启发式补齐 | source: Phase6 审计 | ref: `InboxTriageRunner.kt`
- [ADDED] capability/ai-capability-run-mode · 端侧模型或云端密钥缺失时进程级自动纠偏能力运行方式，设置页给出缺什么的提示 | source: Phase5 用户追加 | ref: `AiCapabilityRunModePolicy.kt`、`AiCapabilityRunModeCoordinator.kt`、`AiCapabilitySettingsScreen.kt`
- [MODIFIED] capability/cloud-credential · 未配置密钥用类型化异常 `CloudCredentialMissingException` 表达，任务标签显示「未配置密钥」；火山账号四项齐全才算可用 | source: Phase6 审计 | ref: `CloudCredentialFailurePolicy.kt`、`VolcEngineTtsDataStore.kt`、`PodcastService.kt`
- [MODIFIED] capability/home-pull-refresh · 演练胶囊被下一次触发取消后由新一次接过重演，中途取消时复位胶囊状态，不再卡住 | source: Phase5 同批合入 | ref: `HomePullRefresh`
- [MODIFIED] capability/inference-execution-log · 执行日志展开收起圆钮间距对齐，暗色下圆钮用更高一档表面色（设计变更登记 V-37） | source: Phase5 用户追加 | ref: `InferenceTaskDetailExecutionLog.kt`、`ExpandableContentMotion.kt`
- [ADDED] capability/article-inline-image · 正文段落和列表里的行内图按行拆成懒列表项，屏外不排版不解码；视口 HDR 解码优先于屏外预取 | source: Phase5 用户追加 | ref: `ArticleBodyLazyEntries.kt`、`ArticleInlineImageFlow.kt`、`ArticleBodyImage.kt`
- [MODIFIED] capability/back-to-top · 回顶圆钮只在玻璃层裁圆，阴影层不裁，修 HDR 验证页外切正方形阴影 | source: Phase5 用户追加 | ref: `UnifiedBackToTop.kt`
