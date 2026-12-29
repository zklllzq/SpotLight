# manual-qa — perf-arch-ai-profile-14619

| 域 | 场景 | 步骤 | 期望 | 证据 | 状态 |
|----|------|------|------|------|------|
| 架构/VM | 习惯页加载 | 有画像 → 打开我的习惯 | 正常展示；无 crash | log：无 FATAL；ManualRefresh 完成 | [x] |
| 架构/VM | 手动刷新 | 点重新生成 | 队列态 UI 更新 | log：`ManualRefresh` taskCompleted ~3.8s | [x] |
| MNN | Debug encoder | Debug 包 → 端侧设置 → 开关 | 开关可用；load 行为符合 | `cachedOpEncoder=10`；`OP_ENCODER_NUMBER=10`；`attention_mode=8` | [x] |
| MNN | Release 高级项 | Release/Debug 高级「NPU 首次调优」 | 默认 OFF；ON 仅安全窗 tuning | 本次 Debug 包；Release 未测 | [ ] |
| MNN | mode9 已删 | 端侧设置 | 无 Q/K 8bit 开关 | log 无 mode9；attention_mode=8 | [x] |
| 端侧 LLM | 手动推理 | 端侧 L4 跑每日简报或收藏摘要各 1 次 | 成功出字；无 stuck/误 unload | 收藏摘要×2 + 主题分类×2 taskCompleted；驻留 skip unload | [x] |
| 启动/流畅 | 冷启动 | 杀进程；有 feed 缓存启动 | 首屏可交互；不明显空白/二次列表闪变 | Factory `awaitColdStartFeedReadyForHome` 保证 items+分组；用户验收「就这样吧」接受当前 release ~520ms / debug ~2.3s；debug 包 `com.xmankevin.lightspot.debug` | [~] |
| 启动/流畅 | 刷新滑动 | 资讯刷新中快速滑动 | 无明显 jank | `ensureEmbeddingLoaded: defer`；`scheduleRebuild: defer`；无 defer list replace | [~] |
| 画像频率 | debounce | 习惯页改「立即」→ 阅读关页 | 画像任务较快 enqueue | `IncrementalReadingFacts` 2.8s 完成 | [~] |
| 画像频率 | cap 触顶 | cap=1 → 触发 2 次自动增量 | 第二次 skip + 页内提示 | log 未见 cap skip | [ ] |
| 画像频率 | 手动 exempt | cap 触顶 → 手动重新生成 | 仍执行 | `ManualRefresh` taskCompleted | [x] |
| 习惯页 UI | 阅读跳转 | 点近期阅读行 | 进 ArticleScreen | 多次 `ArticleOpen earlyIO` 30–97ms | [x] |
| 习惯页 UI | feed miss | 点已 prune 条目 | Toast「资讯已过期」 | log 未捕获 | [ ] |
| 习惯页 UI | 卡片视觉 | 各分区卡片 | Unified 风格一致；cap 提示在「我的习惯」卡上方 | 需截图复验 | [ ] |

## §日志（Phase 6 助手拉取 debug logcat）

安装：`./gradlew :app:installDebug`

```bash
adb logcat -d | rg -i "AiProfileScheduler|AiProfileRunner|loadModelNative|OP_ENCODER|LightSpotApp|AppContainer|OnDeviceTaskQueue" | tail -500
```

| 标签 | 关注 |
|------|------|
| AiProfileScheduler | debounce/cap skip、enqueue trigger |
| loadModelNative / OP_ENCODER | tuning 是否仅在安全窗 |
| OnDeviceTaskQueue | stuck/cancel |
| AppContainer | 冷启动 warmup 时序 |

助手将 log 摘要填入上表「证据」列；**不以 autotest 脚本为 ship 门禁**。
