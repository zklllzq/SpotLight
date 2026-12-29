# Memory Candidates

- [实现陷阱] Android lint `UnsafeOptInUsageError` 只认 `androidx.annotation.OptIn`，不认 `kotlin.OptIn`；播客 Media3 须用前者 | scene: lint-androidx-optin | source: Phase4 清 lint | confidence: high
- [实现陷阱] 迁移完成标记必须同步 `commit()`，禁止改 `apply()`；集中走 `commitMigrationWatermark()` | scene: migration-prefs-commit | source: Phase4 清 lint | confidence: high
- [用户强调] 静态检查错误和警告须清到 0 才能开始该 change 的需求开发；编译缓存绿不算健康基线 | scene: lint-clean-before-apply | source: Phase4 用户纠正 | confidence: high
- [用户强调] 首页议题集合必须符合 MVVM：页面只订本页 ViewModel，unified 禁止 data.*，关注/切模式/重跑只经 VM | scene: home-heap-mvvm | source: Phase5 用户补充 | confidence: high
- [用户强调] 每加一枚可点控件须同批改/增 CLI（目录、竖横链、命中、说明书）；禁止先做界面后补令 | scene: cli-same-batch-as-ui | source: Phase5 用户补充 | confidence: high
- [实现陷阱] 首页 skip-merge 不得绑在 bump 上才放云端租约；只要跳过合并就要让路给分流 | scene: insight-cloud-lease-skip-merge | source: Phase5 真机环 | confidence: high
- [实现陷阱] 预向量化让路只认端侧摘要 JNI 占用；云端摘要排队不得当 onDevice 让路；计数须包住全部 return | scene: prevec-yield-jni-only | source: Phase5 真机环 | confidence: high
- [实现陷阱] 旧异常条拆掉后禁止留 `home.anomaly.open` / `expand` 空壳令；组标题只留 `home.heap.title` | scene: cli-no-empty-anomaly-alias | source: Phase5 用户纠正 | confidence: high
