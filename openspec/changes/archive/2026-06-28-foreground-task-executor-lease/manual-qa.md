# manual-qa — foreground-task-executor-lease

| # | 项 | 结果 | 证据 |
|---|-----|------|------|
| 1 | debug：云端速览 batch 与每日简报租约串行 | pass | logcat `lease_granted`/`lease_released` 无重叠；简报完成后速览才 grant |
| 2 | debug+release 安装 | pass | `installDebug` + `installRelease`；1.4.6.20 / 1.4.6.20-debug |
| 3 | 预向量化未被本 change 阻断（云端 AI 忙时仍可 defer/运行） | pass | 架构审查：PreVec 不经过 executor；阻塞条件未改 |

**STOP_6**：用户会话内完成 debug 验证；无未关闭缺陷；无新增修改需求。
