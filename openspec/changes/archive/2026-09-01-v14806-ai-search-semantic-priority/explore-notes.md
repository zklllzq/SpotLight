---
type: Explore Notes
title: Explore — v14806-ai-search-semantic-priority
description: Phase 1 探索结论（req-to-deliver）。端侧 AI 搜索回落关键词、排队优先级与组标签。
tags: [req-to-deliver, explore, phase-1]
timestamp: 2026-08-31T11:35:00+08:00
change: v14806-ai-search-semantic-priority
---

# Explore — v14806-ai-search-semantic-priority

investigator: skipped — 用户 plan 已收敛到 5 个入口，图谱可 query。  
graphify_bootstrap: exists — `graphify-out/graph.json` 已在；query 命中 SearchHelper / OnDeviceTaskQueue / SqliteVectorStore / NativeInferenceContentionPolicy。

依据 plan：`.cursor/plans/ai-search-semantic-p0-p2.plan.md`（§4 已齐）。版本目标 1.4.8.06 / 14806（调用消息明示）。README + UPGRADE 随交付刷新。

## 历史记忆核对

| mem | 结论 |
|-----|------|
| mem-034 争用单一 Policy | **已核对**。预向量化继续只走 `NativeInferenceContentionPolicy`。交互 AI 搜索并行时用户书面要求同档也不 `waitForGenerationIdle`——这是 **Policy 的调用方豁免**，不是另写一套档位判定。须在 design 写清「例外仅交互搜索」。 |
| mem-101 保护窗只挡预向量化 | **已核对、且现状违规**。`ensureEmbeddingLoaded` 把 `uiPerformanceProtected` / QuietGate / `hasForegroundOnDeviceWork` 用在用户主动搜索上，与「保护窗只让 PreVec 错峰」冲突。本 change 要拆交互豁免。 |
| mem-076 / mem-141 禁降视觉 | **已核对 / 不适用实现路径**。本需求不改 glass。禁止借并行/ANR 拆 Backdrop、形变、tint-only。 |
| mem-010 禁缩短 LLM 正文换性能 | **已核对**。移出 Query 扩展是少一次主模型调用，不是砍 Embedding 文本。 |
| mem-062 预向量化僵尸锁 | **待实现注意**。不改看门狗则不适用；若搜索抢 Embedding 锁须走既有 cancel/标志清理。 |
| mem-132 CPU mmap 禁触页 | **待实现注意**。P2 native 向量 mmap 是小矩阵，禁止做成「整文件触页」去预热 LLM 权重。 |

## 代码事实（explore）

入口：`HomeViewModel.runSemanticSearch` → `SearchHelper` → `OnDeviceTaskQueue.runWithTaskId(EMBED, insertAtFront=false)`。

端侧关键路径包在 `withTimeoutOrNull(25_000)`：先 `generateQueryExpansion`（加载 Main）再 `ensureEmbeddingLoaded` 再 KNN。KNN 空 / 超时 / link 解析失败 → `buildKeywordFallbackList`，组标签只有「AI 搜索结果」或「（关键词匹配）」。

`ensureEmbeddingLoaded` 在 `isLoaded` 前可因 QuietGate（冷启动 20s / 推理后 45s）、`uiPerformanceProtected`、`hasForegroundOnDeviceWork` 直接 false。AI 搜索自身会 `backgroundTasksPaused=true`，形成自挡。

`SqliteVectorStore.search`：Kotlin 每 400 行 Cursor 抠 BLOB 全表扫。`libsqlite_vec.so` 靠系统 `loadExtension`，OEM 常失败。收藏向量只手清，条数会涨。

预向量化**新资格**仍为近 24h + 收藏；库是落盘的，旧向量在清理前应可被搜到。搜索现场补齐 N=0（已定）。

组标签识别靠字面量相等，全量页顶栏写死「AI 搜索结果」。

## 数据流（简图）

```
点执行
  → 端侧队列（现不插队、单 worker）
  → [可选] 主模型扩词（慢、占 25s）
  → 加载 Embedding（常被后台门控拒）
  → 全库扫向量（Java 抠库）
  → 关键词加分过大 → 看起来仍像关键词
  → 空/超时 → 关键词列表
```

## 需求分析报告：AI 搜索经常变成关键词、又慢

### 1. 问题定义

用户点 AI 搜索，期望按意思找到资讯。现在经常变成「标题里有没有这几个字」，而且还要等很久。根因是：先跑大模型扩词把时间用光、加载向量模型被自己挡住、向量库用笨办法通读、排序被标题加分压死。

来源：用户真机体感 + 已定计划。紧迫：搜索是核心能力，回落等于功能名不副实。

### 2. 利益相关方

| 角色 | 诉求 | 痛点 |
|------|------|------|
| 用搜索的人 | 按意思出结果、尽快出 | 等很久仍是关键词 |
| 同时开着摘要/翻译的人 | 摘要别被掐掉，搜索也能尽快开始 | 现在搜索排在队尾或互相卡住 |
| 收藏很多的人 | 旧收藏仍能被搜到，且不要越来越慢 | 收藏只手清，通读会越来越慢 |

### 3. 约束

- 版本 1.4.8.06；须改 README / 升级说明。  
- 新预向量化范围不扩大（仍 24 小时 + 收藏）；已落盘未清理的旧向量必须能搜。  
- 搜索时不现场补算向量。  
- 有别的任务在生成时，搜索只能跑向量、不能再调大模型；有排队则插到待做第一位，不打断正在生成的。  
- 列表组标签必须能看出：只向量 / 向量+大模型 / 云端。  
- 不为了快去关毛玻璃或减弱按压效果。  
- 真机只装调试包验收，不上自动点界面的测试包。

### 4. 风险

| 风险 | 可能 | 影响 | 思路 |
|------|------|------|------|
| 搜索和大模型同时跑，抢同一块运算 | 中 | 摘要变慢或卡住 | 只并行向量计算；同档短等锁、不等整段生成结束 |
| 端侧同时两张「进行中」卡片，和旧约定打架 | 高 | 列表状态错乱 | 书面例外：只允许「一个生成 + 一个 AI 搜索向量」 |
| 向量文件和数据库不同步 | 中 | 搜到已删文章或漏搜 | 增删清库两边一起改 |
| 组标签仍用死文字比较 | 高 | 搜到了但那一组不显示 | 用类型而不是字符串相等 |

### 5. 建议方向（产品，非技术选型——技术已在 plan 定）

1. **先保证「一搜就走向量、队头优先」**（建议）：用户立刻感到不是关键词。  
2. **再保证「结果条写清楚怎么搜的」**：避免和默认搜索、关键词兜底混在一起。  
3. **收藏变多仍要快**：存盘方式不变，查找改到手机本地连续计算，而不是一行行抠库。

### 6. 待确认问题

- 这次是手机 App（建议是）。  
- 正在生成摘要时，搜索并行且不等主模型整段结束——按已定计划走，还是要再收紧？  
- 端侧同时两张进行中卡片——按已定计划走？

## 建议 change / 形态

change：`v14806-ai-search-semantic-priority`  
形态建议：手机 App（android-native）  
能力域：AI 搜索编排、端侧队列、向量库、首页组标签。
