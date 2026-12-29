# STOP_6 全文 — v14810-system-fixes

## 交付

- debug 包已装到已连接设备：`com.xmankevin.lightspot.debug`，versionName `1.4.8.10-debug`，lastUpdateTime 2026-09-06 01:55:56。
- 验收清单：`manual-qa.md`（8 bug + 9 优化 + 4 架构验收，共 21 行，含步骤/期望/证据列）。

## 未关闭缺陷

无。四轮真机反馈全部闭环（见下「真机环轮次」）。

## 门禁三项

1. 真机交付验证：debug 与 release 双形态均已装到已连接设备并经用户实测（手机 PMA120 + 平板 OPD2515）。
2. 无 BUG：QA 第 1–4 轮反馈项全部修复并复验，当前无未关闭缺陷。
3. 无新增修改需求：验收中用户追加 1 项优化（输入栏圆环把手拖动振动 + 两层实心圆），已实现并装包。

## retrospective

已定稿（修复链含 QA 第 1–4 轮「现象/根因/最终解法/勿再犯」、9.7 清偿对照表）。

## 真机环轮次（续）

第 3 轮（2026-09-06 08:39 release 反馈「刷新后新封面空白，回顶才出现」）：全量 log 落盘 `~/Desktop/adb-logs/lightspot-release-cover-blank.log`；根因=Coil3 默认 model 相等委托不比 `networkCachePolicy`/`httpHeaders`（3.5.0 字节码确认），pending 放行后请求不重发；修复=`pendingCoverMissed` + `key(coverRequestRevision)` 重建 painter，同隐患的 Referer 重试一并发掘修复。08:47:17 装 release。

第 4 轮（2026-09-06 08:50 反馈「自动缓存又没生效」）：实时复现（`lightspot-debug-autocache-live.log`）锁定三因——① 冷启动撞 ColorOS HANS 后台联网防火墙窗口致 network_not_allowed 无补偿；② 保活 overlay 摘除 27ms ON_STOP 闪烁误取消前台触发并误启动后台运行；③ triggerNow 持锁跑整轮（2m51s）阻塞后续触发。架构分层修复：运行层统一后处理+网络补偿重试，触发层只触发不运行+前后台稳定态去抖 1s。实测验证：闪烁零误触发、前台触发存活、长运行不阻塞、结束补轮最新快照。09:01:51 装 debug。

追加优化（2026-09-06 09:09 用户新需求）：统一输入栏圆环把手——拖动跨字符触发系统文本选择器同源 `TextHandleMove` 线性马达弱振动；圆环改两层实心圆（中心 `colorScheme.surface` 亮/暗自适应 + 外层蓝色环）。09:11:40 装 debug；09:14:04 / 09:12:06 双形态装手机；09:20:08 / 09:20:13 双形态装平板。

## 真机环轮次

第 0 轮：装包完成，等用户验收反馈。

第 1 轮（2026-09-06 02:13 反馈 6 bug + 3 优化）：全量 log 落盘 `~/Desktop/adb-logs/v14810-qa-round1.log`；根因表与修复见 retrospective §Bug 修复链「QA 第 1 轮」。修复后全量单测 3495+ 全绿、双构建错误 0、02:32:54 重装 debug。待用户复验：B2 面板/全应用小白条沉浸（页内容区延伸 + 面板内容延伸）、B5 封面黑块、B1 进度条、NI 暂停/1970、全屏看图、胶囊文案、标题字重。

第 2 轮（2026-09-06 02:36 反馈 2 项）：① 冷启动——对照实验（HEAD 代码 + 同 versionCode + 同 debug 形态）证明与本 change 同档（~2.3s），第 1 轮的「HEAD 0.8s」是降级崩溃环假象；非回归，不改代码；补 14810 迁移声明。② NI 整理暂停——真根因是设备 AI 搜索（Embedding）能力关闭导致无法 encode；UI 改为诚实显示「不可用：需开启 AI 搜索」。02:51:09 重装 debug。
