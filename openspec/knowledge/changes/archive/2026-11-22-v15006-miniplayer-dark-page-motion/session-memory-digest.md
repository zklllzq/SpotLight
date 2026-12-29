---
type: Session Memory Digest
title: Session — v15006-miniplayer-dark-page-motion
description: Phase artifact (session-memory-digest.md) for change v15006-miniplayer-dark-page-motion.
tags: [req-to-deliver, memory, phase-7, v15006-miniplayer-dark-page-motion]
timestamp: 2026-11-21T17:11:19Z
change: v15006-miniplayer-dark-page-motion
---
# Session Memory Digest

## 整段会话做了什么

2026-11-21 从 1.5.0.06 开工：迷你播放器接统一按压和光晕、跟底岛联动、进度环、单击暂停 / 双击停止留 3 秒 / 长按进全页；深色页面底离开纯黑；返回、关弹窗、收面板的光晕更快；横屏选中描边到位就淡；播客全页收起和展开一样长。探索、挑刺、方案、审计后开始写代码。版本写成 1.5.0.06 / 15006。

真机之后连续改：拿掉进度环高动态；环和圆做在一层；光晕收到圆钮的 0.68 倍；页面底改成 `#1A1A1A`、卡片 `#2E2E2E`；返回光晕改回 640 毫秒并沉到父栏下；停止倒计时改为先暂停、圆环走完再消失，图标不改红；底岛缩放放回玻璃层，播放器只跟左缘平移；全页和播放器的溶解与卡片路径拆开；展开和收起都改为 900 毫秒。进度环跟手渐变被要求只回退那一笔。

收回落点偏右反复出现。最后用会话日志对上 Compose 1.12 的到根偏移缓存，改走坐标链，并记入 mem-294。刷新了 baseline profile，正式口径冷启动 10 次，首页就绪中位数 195 毫秒。用户确认手机上看过、没有新要改的，全页收到播放器的衔接接受这版。规格按最终行为改过四份后归档。

## 踩坑与回退

- 调试包问题先拉了系统 logcat；会话已在本机又再拷；装了新包仍拿旧会话，并写过 12 小时有效期。门禁漏记 23:45 重装。最终以 `lastUpdateTime` 为准。
- 收起曲线在倒放、改回、再倒放、整页渐隐、两段各做之间来回，用户多次说越改越差。倒放会让后段变陡。
- 为了播放器不跟滑块变形，拆掉底岛按压缩放，和 main 不一致，联动也丢过。最终缩放留在玻璃层，播放器只平移。
- 停止倒计时一开始 `stop()`，之后无法再播放。停止图标被改成红色，已改回。
- 「收起更快」把返回光晕从 640 毫秒压到约 220 毫秒，已改回并沉到父栏下。
- 全页收回卡片套上了溶成迷你播放器的效果，已拆开。
- 偏右用静止位置、右栏起点、滚回眼前补了多轮，还把资讯页收回播客卡片钉偏。根因是坐标缓存漏掉布局阶段的负向摆放。靠猜加的补偿 17 次收尾里 0 次触发，已删。
- 第一版实现回顾只写了偏右一条，被指出没记下整段回归，已按每一次「已测试」重写。

## 真机与单测债务

- 偏右在入口不全在屏内时，用户确认已修好。
- 全页收到迷你播放器的衔接，用户说过不够完美，收尾时选择这版先接受，不再改。
- 冷启动：`~/Desktop/adb-logs/release-coldstart-20261122-0048.txt`，10/10 COLD，中位数 195 毫秒；历史合并中位数 205 毫秒。
- 收尾前 `:app:compileDebugKotlin`、`:app:compileReleaseKotlin` 警告 0，`:app:testReleaseUnitTest` 4647 通过。正式包 `reason=install-dm`。
- 没有未绿的本 change 单测。正式包不写调试会话日志，测正式包时不能拿调试会话下结论。

## 建议写入 memory 的候选

- [实现陷阱] 播客全页收起禁止倒放展开曲线。 | scene: podcast-collapse-curve | confidence: high
- [实现陷阱] 迷你播放器只跟底板左缘平移，不得拆底岛玻璃缩放。 | scene: miniplayer-plate-gap | confidence: high
- [实现陷阱] 溶成迷你播放器不得套到卡片收回路径。 | scene: podcast-card-dissolve-leak | confidence: high
- [实现陷阱] 收回落点不得用一条「别改落点」盖住所有路径。 | scene: return-rect-shared-path | confidence: high
- [实现陷阱] 停止倒计时禁止先 `player.stop()`，停止图标禁止改红。 | scene: miniplayer-stop-countdown | confidence: high
- [实现陷阱] 返回光晕保持 640 毫秒并沉在父栏下。 | scene: back-glow-not-dismiss-fast | confidence: high
- [用户强调] 进度环跟手渐变已否决，只回退那一笔。 | scene: miniplayer-ring-scrub | confidence: high
- [测试与验证] 会话是否过期看 `lastUpdateTime`，不看安装事件、不看 12 小时。 | scene: debug-session-install-time | confidence: high
- [实现陷阱] 窗口坐标走坐标链。已是 mem-294，不要再开一条。 | scene: compose-112-window-coord-cache | confidence: high
