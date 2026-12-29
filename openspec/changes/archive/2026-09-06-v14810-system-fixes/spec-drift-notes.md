# Spec Drift Notes

格式：每行一条 `<spec-file> | <原描述> | <实际实现> | <处置>`

app-architecture-snapshot | 任务 9.4「Factory runBlocking 改挂起 + 每卡片 observe 收敛」 | 实现时发现：① Factory 预热路径已零等待，runBlocking 仅预热缺失时兜底，异步化 VM 创建须牵动 MainActivity 根路径、收益未经真机 profiling 佐证 → 缓修（治理文档登记）；② 每卡片 `observe(link)` + distinctUntilChanged 正是守卫测试（HomeScreenSubscriptionGuardTest.insightCard_subscribesPerLinkWithDistinct）锁定的**正确范式**，无需收敛 | 缓修+理由已写入 docs/arch-governance-14810.md；9.4 改为验证性任务
app-architecture-snapshot | 任务 9.6「清偿 HomeScreen 直读」 | HomeScreen 组合体本就只订 VM 切片（守卫全绿）；同文件 internal suspend helper 由 HomeViewModel 调用，属 VM 路径代码物理位置问题，非违规 | 9.6 改为守卫验证 + 治理文档登记；不搬动函数（避免无谓回归）
feed-cover-coordination | pending 期禁网 miss 后「检查完成重组放行网络即恢复」 | Coil3 相等委托不比 networkCachePolicy，放行后请求不重发；须 pendingCoverMissed + key(coverRequestRevision) 重建 painter | QA3 修复，行为与 spec 意图一致（有缓存不联网不变），已加守卫 FeedCoverCacheContractTest
pre-vectorization-runtime / 自动缓存调度 | triggerNow 持 triggerMutex 跑整轮；ON_STOP 立即取消前台触发并触发后台轮 | 触发层只节流判定即入运行层 schedule 队列；ON_STOP 去抖 1s 提交后台副作用；network_not_allowed 前台 15s 补偿重试（≤2 次） | QA4 架构分层修复，spec 意图（前台保障秒开、后台不持续跑）不变
（新增）统一输入栏把手 | 原 spec 无此项 | QA 期间用户追加：拖动跨字符 TextHandleMove 弱振动 + 圆环两层实心（中心 surface 亮/暗自适应 + 外层蓝环） | 验收期新增需求，已实现；守卫 FormFieldPointerSelectionGuardTest.unifiedTextField_handleDragHapticAndSolidCenterFill
