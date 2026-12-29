---
type: Implementation Retrospective
title: Implementation — v14806-ai-search-semantic-priority
description: Phase artifact (implementation-retrospective.md) for change v14806-ai-search-semantic-priority.
tags: [req-to-deliver, implementation, phase-5, v14806-ai-search-semantic-priority]
timestamp: 2026-08-31T16:24:41Z
change: v14806-ai-search-semantic-priority
---
# Implementation Retrospective

> Phase 6 定稿。验收范围以 STOP_1 / proposal 为准（mem-184），不按无关 INIT 原文打回。

## Bug 修复链

本 change 实现阶段未形成「改 A 坏 B」来回链。已知风险与落地对照：

| 风险 | 落地 |
|------|------|
| 插队干等生成结束 | `runImmediateWithTaskId`；交互搜索跳过 `waitForGenerationIdle` |
| 双 running 崩任务列表 | 状态层同 id 丢弃 + `toForegroundStructure` 去重（mem-033） |
| 安静窗挡住主动搜索加载 | `AiSearchLoadPolicy` + `interactiveUserSearch`（mem-101） |
| 标题加分压过向量 | 方案 B：先 top N，标题加分封顶 0.12 |
| 扩词吃掉 25s 首屏 | 扩词移出首屏时钟 |
| 预计算成第三件 | 前台生成或 AI 搜索向量时预计算让路（mem-138 例外边界） |
| mmap 触页掉档 | Packed 扫描不预热 LLM 权重（mem-132） |

Phase 6 真机第一轮：预向量化在息屏/退后台「有动作不跑」。根因是系统亮灭屏广播被 `RECEIVER_NOT_EXPORTED` 丢掉、暂停态主循环不实查屏幕。已改为导出系统广播、暂停窗轮询。

Phase 6 真机第二轮：编码实际跑过约 15 条后停死，通知狂刷。根因是 1px overlay 把 ProcessLifecycle 拉回 STARTED，门控误判可交互 → `PAUSED_INTERACTIVE` → `stopEncode`。曾误拆浮层，用户纠正：浮层是保活，必须保留。正修是门控把「浮层在且 Activity 未 Resume」判非交互，`onEnterFull` 武装 FGS，资格扫空收口 Completed；编完且无其它推理任务时才收走浮层，增量活再来会重新挂上。

Phase 6 真机第三轮：退后台概率性无通知/无浮层；后台或锁屏很慢。日志：Home 后 21 秒无 FGS（已是 FULL 不再 ENTER_FULL，未再武装）；亮屏后台走 CONCESSION 批 5；锁屏切 FULL 触发 unload+reload，单批 10 条 228s。已改为 FULL 档只跟模式走、ON_STOP 必武装、资格空连续两次才收保活。

Phase 6 真机第四轮：16:54:09 Activity 已 stop，全程无 FGS/无浮层。根因是只靠 ProcessLifecycle ON_STOP，ColorOS 上进程仍 STARTED；浮层一旦挂上又会触发 ON_START，若 Activity 尚未 pause 会立刻拆掉。已改为 MainActivity.onStop 立刻武装，浮层在则 ON_START 不当作用户回应用。

Phase 6 真机第五轮：通知/浮层已立刻挂上，但息屏后极慢。16:58:46 息屏后约 15s 仍能 10 条/11s；16:59:06 `OplusProxyWakeLock` 把 `LightSpot:PreVectorization` 丢进 ForceRelease；随后批间隔 48s、单 chunk 111s 直到亮屏。已加入息屏 8s 精确闹钟无缝 refresh 锁 + 1px 硬件层轻推，看门狗不再先 release 再 acquire。

Phase 6 真机第六轮：续锁后仍整段冻约 3 分钟。日志 `OplusHansManager freeze uid … scene: |StrictMode-1|LcdOff`，Hans 代理闹钟。用户选定只走 ColorOS 应用启动/后台不限制深链，禁止静音媒体豁免。权限检查页补「自启动 / 关联启动 / 耗电不限制」。

Phase 6 真机第七轮：三枚深链全掉进应用详情。根因是目标页要 `OPLUS_COMPONENT_SAFE`，`resolveActivity` 非空但 `startActivity` 失败后误回落到详情；详情只有耗电管理、没有自启动/关联启动。已改为自启动/关联启动打开设置搜索，耗电打开应用详情。

Phase 6 真机第八轮：横屏父子级左滑资讯/播客卡，左栏毛玻璃左一半看不见。试过三笔均否决并回退：① 把卡画进全页源再藏树内卡（挖空）；② 左栏再叠一张卡；③ 窗外左伸采样垫。用户纠正：卡必须仍在列表里跟手左移，不留空、不另画、不加源。正修是列表绘制视口伸进已有全页 `pageBackdrop` 的 Rail 带（`extendListViewportUnderNavigationRail`），静止位置用 start contentPadding 对齐。用户确认效果对；采样源表仍为 Page / list / 前台 Host / 岛染色 / 开关滑条轨 / 画廊，菜单与弹窗采全页那一份。

## 组件回归风险

- 未改 Backdrop / 按压形变 / tint-only / chip 边距（mem-076 / 141 / 004 / 079 / 086）。
- 设置「端侧模型」行走 `UnifiedMenuSettingRow`（内部 CardRow）。
- 组标签走 `UnifiedSectionLabel` + 四档枚举，禁止字面量相等识别（mem-058）。
- 回归单测：aisearch 包、Home 组标签、租约、SettingsCardRow、ANR/玻璃/Tag 形变守卫 — Phase 6 复跑绿。

## 反复修改与试错

- 调度从「插队干等」改为立刻跑：无生成按设置全量，有生成只向量或走云。
- 并行仅覆盖交互 AI 搜索的 `waitForGenerationIdle`；预计算档位仍只问 `NativeInferenceContentionPolicy`（mem-034）。
- 历史无 `aiSearchResultMode`：不得标增强，走 `historyModeWithoutMarker()` → 端侧语义。

## 最终行为

- 立刻搜：不打断正在生成的；云端不插端侧 SUMMARY 队。
- 四档组标签互斥：端侧语义 / 端侧增强语义 / 云侧 / 关键词匹配。
- 能力：端侧一个选项两个值 `Embedding` / `Embedding + Main`；未部署挡住 + toast；卸部署改始终云侧。
- 检索：只用已落盘向量；N=0 关键词回落；SQLite 真相源 + native 连续点积。
- 版本：`1.4.8.06` / `14806`。包名验证：`com.xmankevin.lightspot.debug`。
