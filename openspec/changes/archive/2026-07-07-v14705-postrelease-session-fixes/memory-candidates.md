# Memory candidates — v14705-postrelease-session-fixes

- [实现陷阱] 冷启动 feed defer 只写 pending 不 flush 时，AI 分流候选来自可见 feedState 不会 bump；flush 成功须补 deferPostRefreshHeavyIo + notifyInboxTriageAfterFeedRefresh | scene: deferred-feed-flush-side-effects | source: Phase5 session | confidence: high
- [实现陷阱] 预向量化看门狗 cancel 批 Job 须 cancelActiveBatch() 清 encodeActive，否则 ensureRunning 认为 encode in flight 主循环永久空转 | scene: prevec-watchdog-encode-lock | source: Phase5 logcat | confidence: high
- [架构锚点] 云侧模型 id/展示名解析唯一入口 CloudModelResolver；DeepSeekModel/CloudPipelineLabel/LlmTaskRouter 禁止散落 override 逻辑 | scene: cloud-model-resolver | source: Phase5 | confidence: high
