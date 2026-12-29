---
type: Proposal
title: Proposal — v14805-dcs-latin-word-digit-spacing
description: DCS 规则扩展、Feed 展示副本、固定文案写死、升级窗全量重写。
tags: [req-to-deliver, proposal, phase-3]
timestamp: 2026-08-30T22:40:00+08:00
change: v14805-dcs-latin-word-digit-spacing
---

# Proposal: DCS 展示层规则 + Feed 展示副本

## Why

列表滑动时先出现未整理的标题、停滑再跳成规范字，和正文已走展示副本的体验不一致；规则本身也漏了东亚间距、英数分词、省略号分语境、货币/化学/专有。现在要在同一入口一次补齐，并让列表与正文同一套「原文不动、展示读副本」。

## What Changes

- 扩展 `DisplayCopyFormatter` 单次扫描：东亚判定、省略号分语境、数字间破折号、单位/货币/化学/专有、对齐数字插空格；`FORMATTER_VERSION` 1→2。
- **扩展**既有 `display-copy-system`：Feed 卡标题/摘要/日期/速览与正文同一套展示副本；废除视口预热与滑动先原文。
- 固定界面字面量按规范在源码写死（扫 `ui/unified` + `ui/business` + `ui/screens`，凡与规则不一致的都改）。
- 覆盖安装：升级窗内按原文把文章 + Feed 展示副本全部写完再进首页；窗最少可见 1 秒。「数据升级中」弹窗本版收口统一弹窗壳。
- 新安装：不弹升级窗、不扫空库；首启刷到的资讯走「刚刷到」窗口。
- 哪份原文被清，就删对应展示副本。清资讯缓存时确认文案与倒计时交互不改。
- **BREAKING（展示层）**：旧 `FORMATTER_VERSION=1` 副本作废，须重写后才能当命中。

版本：`1.4.8.04`/`14804` → **`1.4.8.05`/`14805`**（已授权）。README + UPGRADE 本版刷新。

## Capabilities

### New Capabilities

- （无。对照 `openspec/knowledge/capabilities/index.md`：不新建 capability。）

### Modified Capabilities

- `display-copy-system`：规则 v2；Feed 展示副本与四窗口；废除预热/降级；升级窗全量重写覆盖旧「按篇 lazy」；固定字面量写死；写盘失败与新安装口径。
- `data-cleanup-feed-cache`：清资讯缓存时一并删除文章 + Feed 展示副本；确认文案与倒计时交互保持不变。
- `unified-dialog-scroll-fade`：`UnifiedProgressDialog` 必须走统一弹窗壳（宽度/玻璃/正文展示字），禁止自绘分叉。

## Impact

- `DisplayCopyFormatter` / `DisplayCopyCache` / `DisplayCopyGateway`；文章 sidecar；新建 Feed 展示副本存储。
- `HomeViewModel` / `HomeScreen` / `FeedCard` / `rememberDisplayCopyState` 及稍后读、主题、不感兴趣、搜索、面板等列表。
- `FeedRepository` 清理漏斗、`UpgradeMigrationManager`、`UnifiedProgressDialog`、`MainActivity` 升级窗。
- 固定字面量：三层 UI 包扫描改正。
- 单测：规则对照表；守卫改为锁「不再预热/不再先原文」；弹窗宽度/玻璃回归。
- 不改 RSS/块缓存/FeedItem 原文；不改玻璃/岛/chip 边距；不改 Coil 网络栈；不并行两套 Kotlin 编译。

## 项目记忆合规

| 条目 | 本 change 如何遵守 |
|------|-------------------|
| mem-058 | 规则只扩 Formatter；调用方仍只走 Gateway / DisplayText；禁止 Screen 直调 Formatter |
| mem-076 / mem-087 | 禁止用关模糊、关形变、只留底色换列表不卡或升级窗绿 |
| mem-077 / mem-085 | 进度窗收口后禁止拉满、禁止为躲裁切改宽高 |
| mem-001 | 进度窗若出现长内容滚动，只用上层遮罩渐隐 |
| mem-100 / mem-095 / mem-148 | 走既有同窗 overlay；进场透明度须正确合成；禁止自采、禁止加回另一套毛玻璃 |
| mem-007 / mem-090 | 冷启动读展示副本不得挡住后台刷新；不得再造成「第二次冷启动才看到新资讯」 |
| mem-011 | 禁止为喂展示副本把筛选结果写进首页分组缓存 |
| mem-126 | 清资讯缓存只扩删除范围，不改确认短文案、不用 toast 顶倒计时 |
| mem-154 | 清理展示副本时不碰 Coil / 网络栈 |
| mem-083 | UPGRADE/README 须写规则、Feed 副本、固定文案、清理联动、升级窗，禁止一句「优化文案」 |
| mem-091 | 刚刷到须先有规范字再进可见列表，避免半张卡再跳高 |
| mem-182 | 新守卫须有本 change 记忆或规格漂移记录 |
| mem-042 | 禁止擅自回滚 |
| mem-151 | 实现阶段单变体编译/测试 |

## Critic 待解决如何收口

| 项 | 用户口径 | 方案约束（写进 design/spec） |
|----|----------|------------------------------|
| 刚刷到算+写会顿 | 列表必须流畅 | 算与写在资讯写入管线、不在滑动/组卡线程；条目进入可见列表前内存已有规范字 |
| 冷启动读很多文件慢 | 不接受慢 | 首屏不得靠「一条一个小文件排队打开」才画；只读已落盘命中项，不算不写 |
| 升级库大要等 | 必须全部写完再进首页 | 接受等待；窗最少 1 秒；写完才进列表 |
| 字画了文件没写成 | 写方案前必须先定 | 本进程可继续用内存份；下次当未命中，再算一次并写一次；成功路径禁止二次落盘再刷 |
| 摘要/日期/速览 | 必须同一套副本 | 本版与标题同一份 Feed 展示副本 |
| 固定字 | 必须全部改到符合规范 | 三层 UI 扫全，不一致的都改 |
| 升级弹窗改外观 | 必须和本版绑定 | 本版收口统一弹窗壳 |
| 新装首启全库现算 | 写方案前必须先定 | 新装不扫空库；第一次刷到的资讯走刚刷到窗口 |
