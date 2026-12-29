---
type: Session Memory Digest
title: Session — v14806-ai-search-semantic-priority
description: Phase artifact (session-memory-digest.md) for change v14806-ai-search-semantic-priority.
tags: [req-to-deliver, memory, phase-7, v14806-ai-search-semantic-priority]
timestamp: 2026-08-31T16:24:41Z
change: v14806-ai-search-semantic-priority
---
# Session Memory Digest

## 整段会话做了什么

v14806 从探索到验收：AI 搜索一点立刻跑（有生成时只向量或不打断；云端不插端侧队）；端侧同时 running 只允许 1 生成 + 1 主动搜索向量；预计算遇任一侧 running 必须让路；检索只用已落盘向量，N=0 关键词回落；排序先向量 top N 再轻量重排；组标题四档互斥；能力管理端侧一个选项两个值 Embedding / Embedding + Main，未部署挡住，卸部署改云侧；查找改 native 连续块。版本 1.4.8.06 / 14806。

Phase 6 真机多轮修预向量化息屏/退后台：导出系统广播、保活浮层与生命周期、FULL 档只跟模式、Activity.onStop 武装、息屏续锁、ColorOS Hans 深链。同会话后半修横屏左滑：卡须仍在列表里从左栏毛玻璃底下走到边，不加采样源。用户选「已经看过、没问题」过关。

## 踩坑与回退

- 交互搜索曾被理解成插队干等生成结束；改为立刻跑，并行路径禁止 `waitForGenerationIdle`。
- 预计算让路与生成 idle 必须仍走 `NativeInferenceContentionPolicy`，禁止另写档位判断。
- 息屏不跑：系统广播被 `RECEIVER_NOT_EXPORTED` 丢掉。
- 1px 浮层把 ProcessLifecycle 拉回 STARTED，曾误拆浮层；用户纠正浮层是保活，必须保留。
- ColorOS 上 Activity 已 stop 而进程仍 STARTED，只靠进程 ON_STOP 武装会晚到。
- 息屏 WakeLock 被 ForceRelease 后 Java `isHeld` 仍可能为 true；须先拿新锁再放旧锁。
- Hans LcdOff 冻 UID；禁止静音媒体假播放。自启动/关联启动深链失败禁止回落应用详情冒充。
- 横屏左滑三笔否决并回退：藏树内卡画进全页源、左栏叠第二张、窗外采样垫。用户纠正：不留空、不搬走、不加源；视口伸进已有全页 Rail 带。
- 助手把 MenuSample/OverlayExport/Gallery 说成三份全页源；用户纠正：菜单和弹窗采同一份全页，画廊才是看图时另建。

## 真机与单测债务

- 设备 PMA120；debug 包 `com.xmankevin.lightspot.debug`，`1.4.8.06-debug` / 14806。左滑修复后 `lastUpdateTime=2026-09-01 00:11:35`。
- 用户确认横屏左滑效果对；并确认未新增方案 C 采样源。
- 单测：aisearch 包、组标签、租约、SettingsCardRow、ANR/玻璃/Tag 形变、`ListUnderNavigationRailTest` 绿。未跑 androidTest。
- 预向量化息屏在未开 ColorOS 自启动/耗电不限制时仍可能被 Hans 冻住；权限页只提供深链与说明，不能替系统放行。

## 建议写入 memory 的候选

- [架构锚点] 主动 AI 搜索向量加载不得套安静窗/保护窗/自挡；保护窗只让预计算错峰 | scene: ai-search-embed-load-exempt | high
- [架构锚点] 端侧同时 running 仅 1 生成 + 1 主动搜索向量；预计算不得第三件 | scene: ai-search-dual-running-exception | high
- [架构锚点] 交互 AI 搜索并行路径禁止等到整段生成结束；档位仍只问既有争用规则 | scene: ai-search-no-wait-generation-idle | high
- [架构锚点] 合并进 mem-198：MenuSample/OverlayExport 是采全页的角色，不是新源 | scene: layerbackdrop-sites-not-mergeable | high
- [实现陷阱] 亮灭屏/解锁须 EXPORTED，否则 ColorOS 丢事件 | scene: prevec-screenoff-exported-broadcast | high
- [实现陷阱] 1px 保活浮层必须留；浮层在且 Activity 未 Resume 不得判可交互、禁止拆浮层换续跑 | scene: prevec-keepalive-overlay-lifecycle | high
- [实现陷阱] FULL 档只跟模式；已是 FULL 时 ON_STOP 也须再武装 | scene: prevec-full-profile-follows-mode | high
- [实现陷阱] ColorOS 须 MainActivity.onStop 立刻武装保活 | scene: prevec-keepalive-activity-onstop | high
- [实现陷阱] 息屏续锁须先拿新锁再放旧锁；禁止先 release 留空窗 | scene: prevec-screenoff-oplus-force-release-wakelock | high
- [实现陷阱] Hans LcdOff 冻 UID；自启动/关联启动失败禁止回落详情冒充 | scene: prevec-screenoff-hans-lcdoff-freeze | high
- [实现陷阱] 横屏左滑卡须留在列表里伸进已有 pageBackdrop 的 Rail 带；禁止藏卡重画、叠第二张、只垫窗外采样 | scene: landscape-swipe-under-rail-same-card | high
