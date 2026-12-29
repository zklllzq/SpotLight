# Spec drift notes — v15104-study-habit-usage

- [MODIFIED] capability/experimental-feature-visibility · 阅读洞察不再仅调试包可见，正式包可在我的习惯页看到 | source: Phase5 QA | ref: UPGRADE 1.5.1.04
- [MODIFIED] capability/app-cli-command-catalog · 按书面同意删除阅读洞察独立页命令 | source: Phase5 task | ref: CliProductSurface
- [MODIFIED] capability/reading-insight-profile-layer · 没有有效阅读的周期档位不出现；摘要卡本周数字与习惯页本周同一套计算 | source: Phase5 QA | ref: ReadingInsightDerived / SettingsViewModel
- [MODIFIED] capability/unified-topbar-frosted-glass · 书房副标题写明「累计使用」并显示时长 | source: Phase5 QA | ref: SettingsScreen
- [MODIFIED] capability/ui-component-layering · 近期阅读只外露最新三条，其余进习惯页查看更多 | source: Phase5 QA | ref: MyAiProfileScreen
- [ADDED] capability/home-ai-feed-topic-clusters · 异常组外部证据卡标题去掉记者署名和粘上的正文 | source: Phase5 QA | ref: AnomalyEvidenceTextPolicy
- [ADDED] capability/on-device-mnn-inference · Embedding / Main 校验不因让路或 CPU 回退误报失败；动态形状未完成时成功提示不加那一句 | source: Phase5 QA | ref: LlmSettingsViewModel
- [MODIFIED] docs/architecture/design-change-ledger · R-02 阅读洞察并入已由本需求落地 | source: Phase5 | ref: design-change-ledger.md
- [MODIFIED] capability/android-build-toolchain · 当前版本钉到 1.5.1.04 / 15104 | source: Phase5 版本任务 | ref: app/build.gradle.kts
