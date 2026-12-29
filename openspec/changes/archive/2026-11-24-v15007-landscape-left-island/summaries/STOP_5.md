# STOP_5 — v15007-landscape-left-island

phase: 5  
change: v15007-landscape-left-island  
state: openspec/changes/v15007-landscape-left-island/.req-deliver-state.json  
分支: req/v15007-landscape-left-island

## 查阅包

| 项 | 结果 |
|---|---|
| 进度 | tasks.md 全部勾完。实现、全量单测、双构建、PMA120 进页走查和冷启动都做过。等你确认能不能收尾 |
| 完成任务 | 竖向底岛、播放器在岛上方且岛不让位、选项本格内避让摄像头、上下留白、卡片从岛下露出、父栏顶板延伸并硬镂空、版本 1.5.0.07、README / UPGRADE、采样层与 aec0bc55 不劣化、设计变更登记、后续真机修正（贴底 32dp、换栏不裁切、删满高左栏） |
| 测试 | `:app:testReleaseUnitTest` 4675 条，失败 0、错误 0、跳过 0。日志 `~/Desktop/adb-logs/stop5-test-20261124.log`，退出码 0 |
| 手测 | PMA120（3B164D00Z7M00000）竖屏和横屏进页套餐走完，没有缺内容的步骤。竖屏冷启动三次记录在 `release-coldstart-20261124-0030.txt`、`0104.txt`、`0107.txt`。01:11 把调试包和正式包装上了另一台 OPD2515（31715590），那台上还没有看过界面 |
| 调试构建 | 错误 0，警告 0。`./gradlew :app:assembleDebug :app:assembleRelease --warning-mode all` 退出码 0。日志 `~/Desktop/adb-logs/stop5-build-20261124.log`。Kotlin 编译是 UP-TO-DATE；上一轮 `--rerun-tasks` 全量重编没有 `w:` / `e:` |
| 发布构建 | 错误 0，警告 0。同一条命令。`lintVitalRelease` 为 UP-TO-DATE 且通过。正式包安装记录：`versionName=1.5.0.07`，`lastUpdateTime=2026-11-24 01:11:33`，`reason=install-dm` |
| 缓清风险 | 0 |
| 未关闭缺陷 | 无 |
| 门禁三项 | 走查做过；没有未关问题；你说先到这里，没有再加新改动。收尾仍要你点头 |
| 真机环 | 命令行点击来回多轮，已收进回顾。没有降玻璃、降形变或改冻结边距 |
| 实现回顾 | 已定稿。来回超过两轮的两条都写了现象、根因、勿再犯 |

## 构建清零

- 命令：`./gradlew :app:assembleDebug :app:assembleRelease --warning-mode all`
- 调试：错误 0，警告 0
- 发布：错误 0，警告 0
- 缓清：无
- state `build_clean`：见同目录 `.req-deliver-state.json`

## 真机证据

- 进页套餐：`refresh-baseline-prof.sh --walk` 退出码 0。竖屏、横屏都走完文章、设置、播客、查看更多。
- 冷启动（首页就绪，PMA120，正式包 1.5.0.07，install-dm）：
  - 00:30 中位数 193.5 ms
  - 01:04 中位数 197.5 ms
  - 01:07 中位数 195.5 ms，跨度 187–206 ms
- 01:11 安装到 OPD2515：调试包 `1.5.0.07-debug`，`lastUpdateTime=2026-11-24 01:11:30`；正式包 `Success`，`reason=install-dm`。

## 记忆核对

- mem-042：本关没有回滚，没有拿 HEAD 当正确版还原。
- mem-180：整段会话摘要留到收尾归档，这次不写。
- mem-181：顶板伸进左栏和 mem-080 相反，只记在 `memory-candidates.md`，不改既有正文。
- mem-188：本条指令先读了索引、交付域四条，并跑了 `--gmem --phase 5`。
- mem-277 / mem-275 / mem-240 / mem-290 / mem-286 / mem-300：这次收尾不改对应代码。

## 实现回顾

路径：`implementation-retrospective.md`。新增两条：

- 命令行点设置行和查看更多：点露出来的命中框，不猜位置。
- baseline 启动规则：方法还在就保留上一份；三类缓存从启动段消失则不写回、不安装。

## 待你拍板

你已经在真机上看过这次横屏左栏了吗？没问题、也没有新要改的，才收尾归档。

- 我已经在真机上看过了，没问题（建议）
- 还有问题，先修
- 还有活要做
- 先停，这次不做了

本轮不弹选择题。你回复任意内容后，下一轮再弹出。
