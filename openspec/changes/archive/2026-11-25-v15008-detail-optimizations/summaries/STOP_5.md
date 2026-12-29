# STOP_5 进度（尚未过关）

phase: 5
change: v15008-detail-optimizations
state: openspec/changes/v15008-detail-optimizations/.req-deliver-state.json
updated: 2026-11-25

## 查阅包 lite

| 项 | 状态 |
|---|---|
| 进度 | 任务 1–5、7–10 已勾完；任务 6.1 还差「滑过阈值、人还在资讯页，回顶按钮就要出现」 |
| 完成任务 | 9.5 / 10 个任务块；6.1 未标完成 |
| 测试 | debug 4728、release 4728，失败 0、错误 0、跳过 0（2026-11-25 审计那次） |
| manual-qa | 真机测过冷启动和证据链；回顶「不必切栏目就出现」回顾里写明还没在真机上看过 |
| 调试构建 | 2026-11-25 assembleDebug 成功，错误 0，警告 0 |
| 发布构建 | 2026-11-25 assembleRelease 成功，错误 0，警告 0 |
| 缓清风险项 | 0 |
| 未关闭缺陷 | 0。时间轴打开本地资讯，用户已在手机上确认 |
| 门禁三项 | 未齐：回顶一条按你的选择不碰、整包还没说可以收尾 |
| 真机环 | 冷启动多轮；证据链用户指出对不上后又装了一版调试包 |
| retrospective | 有内容，回顶那条写明真机未看 |

## 已拍板

- `stop5-d-back-to-top-visible` = `stop`：先停，这次不碰回顶按钮这条。任务 6.1 最后一条保持未勾。不改回顶动画，不对齐旧版。
- `stop5-d-evidence-local-article` = `seen-ok`：用户在手机上看过，时间轴已经能打开本地资讯。
- `stop5-d-back-to-top-accept` = `accept`：接受回到顶部这条先不做。不改代码，不对齐旧版动画。任务 6.1 最后一条仍不勾成完成。

## 构建

`./gradlew :app:assembleDebug :app:assembleRelease --warning-mode all` 退出码 0。日志 `/tmp/ls-stop5-build-20261125.log`。调试与正式的错误、警告都是 0。Kotlin 编译任务已是最新，这次没有重新打出编译器告警。

## 下一题

整包签字可以问了。回到顶部按已拍板先不做。时间轴打开本地资讯已由用户在手机上确认。

## 已核对记忆

- mem-046：回顶动效禁止对齐 HEAD 来修。本阶段不改回顶滚动动画。
- mem-180 / mem-188：还在阶段 5，不写整段会话入库。
- mem-181：本条与记忆无冲突。
