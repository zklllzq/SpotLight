| 场景 | 步骤 | 期望 | 证据 | 状态 |
|---|---|---|---|---|
| AI 分流优先于 AI 速览 | 冷/热启动后制造待分流候选，同时触发 AI 速览批任务 | AI 分流位于 AI 速览之前；AI 速览等待时在排队分组，不显示生成中 | 原失败：真机日志 14:43:46 AI 速览已 `taskStarted`，14:43:50 AI 分流才 `taskEnqueued/taskStarted`；修复：`scheduleAiInsightForFeedItems()` 内部重算待分流 key，未完成时先触发 AI 分流并让速览退出等待；自动：`HomeAiInsightBatchLifecycleTest`、`InferenceTaskCoordinatorGhostRunningTest`、`AiTaskRuntimeIntegrationTest` 通过 | fixed-pending-device |
| AI 速览等待分流后继续 | 等待 AI 分流成功/部分成功后观察 AI 速览 | AI 速览才进入运行中，进度从真实生成开始 | 截图 + 历史记录 | pending |
| 取消等待中的 AI 速览 | AI 速览等待 AI 分流时取消 AI 速览 | 只取消 AI 速览；AI 分流继续运行 | 截图 + 日志 | pending |
| 前台继续预向量化 | 开启前台继续预向量化，无其他前台 AI 任务时等待执行 | 状态显示实际 encode 进度或明确 blocker；不能长期泛化显示运行中无原因 | `LightSpot/VectorPrecompute` 日志 + 截图 | pending |
| 后台/息屏预向量化 | 有待处理向量时退后台/息屏 | keep-alive active/unavailable/restricted 可观测；无法推进时有恢复路径 | 通知截图 + wake/gate 日志 | pending |
| 冷启动刷新 | 缓存有旧列表且超过刷新间隔时冷启动 | 网络刷新不等待完整稳定窗；列表可见更新按稳定窗边界及时 flush | feed 日志 + 列表截图 | pending |
| 热启动刷新 | 后台超过刷新间隔后回前台 | 到期刷新开始；新增或字段变化后列表更新 | feed 日志 + 列表截图 | pending |
| 同 link 字段变化 | 构造同 link 但标题/封面/pubDate/排序变化的 feed 数据 | 刷新不被判定为无变化；列表更新或进入 pending visible update | 自动：`FeedRefreshUnchangedTest`；截图待补 | partial-auto |
| Feed 封面缓存回归 | 清 Coil 缓存但保留数据后刷新 feed | 已缓存封面仍显示；永久 logo 可通过 feed 刷新恢复 | 截图 + Repository 日志 | pending |
| NPU 连续任务稳定性 | 同设备同模型同 prompt 连续运行 5 次端侧任务 | 记录 cold/warm、prefill/decode、gap/reset、backend/fallback；不宣称无基线的芯片峰值 | 日志表 + 任务历史 | pending |
| Debug 主应用验证 | 如需真机，仅安装 debug 主应用 | 不运行 androidTest/connectedAndroidTest，不安装非 debug 或测试 APK | 自动：`adb devices` 发现 `31715590`；执行 `./gradlew :app:installDebug`，仅安装 debug 主应用，未运行 androidTest/connectedAndroidTest | pass-auto |
| 自动回归与构建 | 执行 `./gradlew :app:testDebugUnitTest && ./gradlew :app:assembleDebug` | 单元测试与 debug 构建均通过 | `BUILD SUCCESSFUL in 2m 43s`；`BUILD SUCCESSFUL in 769ms`；exit_code=0 | pass-auto |
| 真机 debug 日志巡检 | 安装 debug 主应用后抓取 `com.xmankevin.lightspot.debug` PID 日志 | 无崩溃；关键任务状态符合预期 | PID=6351；未见 `FATAL EXCEPTION` / `AndroidRuntime` / ANR；原发现 AI 速览早于 AI 分流启动，已补 ViewModel 调度入口修复，需重新安装 debug 后复测日志 | fixed-pending-device |
| 首页来源筛选外跳回归 | 筛选爱范儿→打开文章视频→外跳播放→返回→切「全部来源」 | 列表恢复全量来源，不再滞留爱范儿 | 用户 2026-06-28 真机 release 复测通过；修复：`feedSectionsAndLabels` 异步缓存在有筛选时不写入，无筛选时同步重算 | pass |
| 腾讯视频封面 | 打开含 v.qq.com 视频的文章 | 封面显示 puui.qpic.cn 候选图；可「在腾讯视频打开」 | 用户 2026-06-28 真机确认封面正常 | pass |
