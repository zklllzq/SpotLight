# Memory Candidates

- **Coil3 动态门控陷阱（v14810 QA3）**：Coil3 默认 `AsyncImageModelEqualityDelegate.Default` 只比 context/data/memoryCacheKey/diskCacheKey/sizeResolver/scale/precision，**不比 networkCachePolicy/httpHeaders**。用网络策略做动态门控（如缓存检查 pending 期禁网）时，策略翻转不会重发请求——已失败的请求永久悬空。必须配 painter 重建（`key(...)`）或让 cacheKey/data 随策略变化。headers 同理（Referer 重试曾因此潜伏失效）。
- **ColorOS HANS 后台联网防火墙（v14810 QA4）**：非前台 UID 被 HANS 防火墙限制，`cm.activeNetwork` 视角无 VALIDATED；冷启动「进程已起、UID 未完成 fg 切换」有 ~1s 窗口（log 特征：`Destroyed live tcp sockets for uids` → `state to fg`）。环境受限类跳过（网络/能力）必须配补偿重试，否则该次触发永久丢失。
- **生命周期副作用用稳定态（v14810 QA4）**：ProcessLifecycleOwner 自身 700ms 去抖之外，保活 overlay 摘除等还会引起 27ms 级 ON_STOP/ON_START 闪烁；ON_STOP 的副作用（取消前台任务、启动后台运行）须再去抖 ~1s 提交，回前台撤销。
- **调度锁不得覆盖整轮运行（v14810 QA4）**：触发器持锁跑长任务（分钟级）会阻塞期间所有触发；触发层只做节流判定即入运行层队列（合并 + 串行 + 结束后最新快照补轮）。
