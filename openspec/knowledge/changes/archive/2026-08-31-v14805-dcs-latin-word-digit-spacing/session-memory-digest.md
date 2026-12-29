---
type: Session Memory Digest
title: Session — v14805-dcs-latin-word-digit-spacing
description: Phase artifact (session-memory-digest.md) for change v14805-dcs-latin-word-digit-spacing.
tags: [req-to-deliver, memory, phase-7, v14805-dcs-latin-word-digit-spacing]
timestamp: 2026-08-30T16:19:06Z
change: v14805-dcs-latin-word-digit-spacing
---
# Session Memory Digest

## 整段会话做了什么

本 change `v14805-dcs-latin-word-digit-spacing` 从 Explore 走到 Phase 7，版本授权 **1.4.8.05 / 14805**。产品主线：展示文案规则 v2（东亚/假名/韩文间距、单词↔数字、化学/专有、中英省略号、数字间破折号、正文末 `.`→`。`）；Feed 卡按条 sidecar（标题/摘要/日期/速览，原文+译文）；废除视口预热与滑动先画 RSS 原文；刚刷到在 `saveItems` 算一次落盘一次再进可见列表；冷启动只读已落盘、先首屏、不挡后台刷新；覆盖安装升级窗内写完文章+Feed sidecar 再进首页（最少 1 秒）；新装不弹窗不扫空库；固定界面字源码写死；进度窗收口 `UnifiedDialog(`（24 / 280–560）；清资讯缓存连坐删文章+Feed sidecar，确认短文案与倒计时不改（mem-126）。格式化仍只走 `DisplayCopyGateway`（mem-058）。原文（RSS / 块缓存 / FeedItem）不改。

STOP 决策链：STOP_1 定四窗口（刚刷到 / 冷启动 / 切原文 / 损坏）与升级、固定字假设；STOP_2 多条 must-fix（列表不顿、不接受慢、升级必须写完再进首页、固定字全改、进度窗绑定）；STOP_3 跳过效果图；STOP_4 审计后开工；STOP_5 `accept-empty-handbook` 进 QA；STOP_6 用户真机「暂时没看出啥问题」+ 清资讯缓存符合 +「进入下一阶段」→ `user-verified-ok`。

Apply 后真机预修：译文进 sidecar、冷启动禁止先扫译文分片再整表替换、列表热路径改进程内表 + `_list_titles.json` 一次灌表（单条 JSON 仍是指纹/写盘准绳；业务禁止 `getAll`）。用户否决两条：规范串=原文就跳过读副本；滑动冻结整张标题表。Phase 6 同会话还落地圆钮对齐胶囊：玻璃/描边走同一套 BackgroundLayer+Foreground；阴影顶栏 floating / 卡内 0.5dp；圆钮 `clip=true` 防八边形；去掉径向软阴影；不另起采样源、不关 blur/形变。清资讯缓存验收：会话仓 `session-20260831-000423.log` 见 `FeedCacheCleanup: clear start links=301` → `clear done`（无 step failed）；文章 sidecar 清空；Feed 旧文件无 00:08 前残留；RSS `rss_sources.preferences_pb` 未动。

## 踩坑与回退

- HEAD 滑动顺是因为先画 RSS 原文、停滑再刷规范字。本 change 禁止这条。按条开 JSON 比「内存已有那串字」重，真机闪/掉帧。最终：滑动只查表；冷启动一份列表索引灌表。
- 冷启动曾先扫全部译文分片再读 sidecar、整表替换 → 已画标题被抹、空标题闪几秒。最终：首屏预热注入、合并不替换、译文补写挪到上屏后。
- 「没差异就不读副本」收益肉眼没有，卡片 miss 易空标题。用户确认先不改。
- 「滑动冻整张标题表」不是翻译专用开关，会挡住译文、补读、刷新、切原文/译文、搜索高亮。用户否决；标题到了就合并。
- 清资讯确认文案本身无可扫标点；本 change 冻住短文案+倒计时，只扩删除范围。进度句省略号已改。
- 圆钮与胶囊曾是两套玻璃/阴影；对齐时禁止另起采样源、禁止径向软阴影、禁止为对齐关 blur/关形变。圆钮平台阴影须 `clip=true`，否则满圆易八边形。
- Debug QA 曾只拉系统 `logcat -b all` 再按 PID 找业务行。用户怒斥：Debug 须先读 `files/debug_session_logs/` 整份会话文件；禁止 `--uid` / `--pid` / 分轮补拉。

## 真机与单测债务

已过：Formatter/Gateway/sidecar/merge/viewport 守卫、弹窗宽度、圆钮抗锯齿与 ANR/按压/Tag 形变回归。Debug 安装 `1.4.8.05-debug` / `14805`，包名 `com.xmankevin.lightspot.debug`（圆钮对齐后 `lastUpdateTime=2026-08-31 00:04:22`）。清资讯会话仓 `session-20260831-000423.log`。用户口述首页/设置暂无问题；清理连坐符合。

未另测：全新安装空库路径（STOP_5 手册空表已 accept；本轮未清数据）。Release 包本轮未装。sidecar 删除本身无单独打点（`deleteForLinks` 不打 log），用目录清空 + 清理链路完成作证据。

## 建议写入 memory 的候选

- Feed 卡禁止未格式化原文顶上；刚刷到须在写入管线算一次落盘一次后再进可见列表。§历史反复 · scene: dcs-feed-no-raw-fallback · high
- `FORMATTER_VERSION` 升级须覆盖安装窗内写完文章+Feed 展示副本再进首页；新安装不扫空库。§边界与禁区 · scene: dcs-upgrade-full-rewrite · high
- 哪份资讯原文被清就删对应展示副本；单篇重载只删文章副本，禁止把 Feed 副本无条件塞进删正文块。§边界与禁区 · scene: dcs-sidecar-lifetime · high
- Feed 标题表须合并不得整表替换；禁止滑动冻结整表；冷启动禁止先扫译文分片再读已落盘标题。§实现陷阱 · scene: dcs-feed-title-table-no-replace · high
- 规范串与原文相同就跳过读副本：先不改；收益不明显且 miss 易空标题。§流程偏好 · scene: dcs-identity-skip-sidecar-deferred · high
- 顶栏/卡内圆钮玻璃描边阴影须与胶囊同源；圆钮阴影 `clip=true` 防八边形；禁止径向软阴影另起一套，禁止为对齐关 blur/关形变。§历史反复 · scene: unified-circle-shadow-octagon · high（覆盖 mem-044）
- Debug 问题先读 `files/debug_session_logs/` 整份会话仓；禁止只靠系统 logcat + `--pid`/`--uid`。§测试与验证 · scene: coloros-logcat-livephoto-wash · high（并入 mem-192）
