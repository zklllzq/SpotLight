# STOP_5 — v14904-feed-card-soft-motion

## 进度

- change：`v14904-feed-card-soft-motion`
- 分支：`req/v14904-feed-card-soft-motion`
- tasks.md：7/7 已勾选
- 本关未问过关题：柔和档 `manual-qa.md` 场景仍全部「未测」

## 完成任务

1. 柔和档时长/错开/离场 0.94（资讯卡所有者抽到 `CardListSoftMotion`）
2. hold 打断、冷启动第一次无入场、已滚动进搜索瞬间到位
3. 全量结果、查看更多接线；HomeScreen 未涨行
4. 禁降视觉四件套与相关守卫
5. 版本 1.4.9.04 / 14904；迁移登记日期筛选键
6. README / UPGRADE
7. manual-qa 底稿

真机环增量（仍停在本阶段，未另开需求）：

- 源站验证 tip 以全文已在收口
- 异常组标题走 DCS，不先闪 RSS 原文
- 冷启动关键路径去掉 sidecar 填盘
- 关注主题 / 稍后阅读 / 推理 / 播客 / RSS 同一柔和档；空列表不卸 LazyColumn
- 稍后阅读切分类：仅已在列表起点才钉回顶部

## 测试

- 柔和档与冷启动相关单测此前已绿
- 架构清单守卫本轮复跑通过（Navigation / AppContainer / FileSizeBudget / WAF / CLI 等）
- 禁降视觉四件套：任务 4.1 已勾

## manual-qa 完成度

底稿 11 项：10 项「未测」，按压/玻璃「单测通过；真机待测」。用户在 PMA120 / OPD2515 上测过源站验证、冷启动耗时、DCS 首帧，**没有按柔和档手测表逐项勾选**。

## 构建清零

| 形态 | 命令 | 错误 | 警告 | 结果 |
|---|---|---|---|---|
| debug | `./gradlew :app:assembleDebug --warning-mode all` | 0 | 0 | BUILD SUCCESSFUL |
| release | `./gradlew :app:assembleRelease --warning-mode all` | 0 | 0 | BUILD SUCCESSFUL |

本关前清掉 `ColdStartFeedBootstrap.firstScreenSlice` 多余 `?.` 编译告警。Gradle 配置缓存提示不算编译警告。`deferred_risks` 空。

## 缓清风险项

无。

## 未关闭缺陷

无用户未关 bug 工单。柔和档手测表未跑，不能当成「真机已验收通过」。

## 门禁三项

| 项 | 状态 |
|---|---|
| 真机/等价验证完成 | 未齐（柔和档表未测） |
| 无未关 BUG | 暂无报修 |
| 无新增修改需求 | 「走下面流程」不是新功能 |

因此 **禁止** 问过关题。

## 真机环轮次

1. 源站验证弹窗 / token / 全文
2. 验证后 tip 倒计时
3. 冷启动耗时与异常组 DCS 闪原文
4. 耗时优化后再装 Release 连杀对照；Debug 与新设备 OPD2515 覆盖安装

## 实现回顾

已定稿：`implementation-retrospective.md` 含现象/根因/勿再犯（DCS 闪原文、sidecar 挡启动、tip 收口、空列表卸树）。`spec-drift-notes.md` 已记五张列表、14904 存储、tip、DCS。

## 装包记录（本阶段）

- PMA120 Release `com.xmankevin.lightspot` 1.4.9.04 / 14904，`lastUpdateTime=2026-09-20 14:42:21`（其后又装过 Debug）
- PMA120 Debug `com.xmankevin.lightspot.debug` 1.4.9.04-debug，`lastUpdateTime=2026-09-20 14:51:38`
- OPD2515 Debug `14:53:30`；Release `14:53:32`

## 待决策（下一轮 Ask，本轮不弹）

- 要不要按 `manual-qa.md` 在真机上把柔和档表走完，再决定能不能收尾
