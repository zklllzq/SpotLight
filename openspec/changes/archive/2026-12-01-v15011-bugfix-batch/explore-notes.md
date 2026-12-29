---
type: Explore Notes
title: Explore — v15011-bugfix-batch
description: Phase 1 探索结论（req-to-deliver）。
tags: [req-to-deliver, explore, phase-1]
timestamp: 2026-11-29T03:45:00Z
change: v15011-bugfix-batch
---

# Explore — v15011-bugfix-batch

## 元数据

- `investigator: skipped` — 本环境无 `cavecrew-investigator` 子代理类型；graphify 已定位主入口，用户 Cursor plan 已点名模块与守卫，主线程核对即可。
- `graphify_bootstrap: exists` — `graphify-out/graph.json` 已存在；已 `graphify query`（起点含 `schedulePullTriageFollowAfterRefresh` / `ArticleWafUnlockPolicy` / `ModelSlotCard` 等）。
- 设计输入：`~/.cursor/plans/v15011_bugfix_batch_9f6cfcaf.plan.md`（架构审计后定稿）。
- 版本：`1.5.0.11` / `15011`（INIT 已记 `version_bump.authorized`）。
- 分支：`req/v15011-bugfix-batch`。

## 一句话

修八类产品问题：分流取消后同批不再触发、普通列表刷新不跟随分流、人机验证 PDF 空转、SPA 失败页落盘、端侧 JSON 解析重试无效、Key/模型清空开关不关、模型未部署文案、摘要排队文案/沙漏；全部走既有 Policy/Coordinator 所有者，禁止域名特判与降玻璃。

## 核心问题 / 约束 / 风险

| 项 | 问题 | 关键路径 |
|---|---|---|
| #1+#4 | 取消后 claim 残留 → `already-enqueued`；ordinary 被 `listMode!=AI` 挡住 notify | `HomeFeedRefresh.schedulePullTriageFollowAfterRefresh`；`InboxTriageCoordinator` claim；`HomeForegroundPipeline.planTriageAutoRun` |
| #2 | 可见新建 WebView **intentional**；无条件 expire cookie + 非 HTML DOM/`keepVisible` 空转 | `ArticleWafUnlockPolicy` / Coordinator / Host+WebView；守卫禁 `movableContentOf` |
| #3 | client-render 失败诊断 HTML 仍 `saved=true` | 壳：`ClientRenderedShellPolicy`；质量门：`ArticleWafUnlockPolicy` poll 核；Engine 仅 ready 后 persist |
| #5 | 驻留下 `safeUnloadForRetry` 常只 resetSession | `ResidencyRetryUnloadPolicy` + Router generate / Runner 重试 |
| #6 | 缺「配置从有变无 → DISABLED」；不得只挂页级 `LlmSettingsViewModel` | 新建 `CapabilityAvailabilityPolicy` + 进程级订阅 → `AiCapabilitySettingsDataStore` |
| #7 | 未部署/导入按钮文案 | `ModelSlotCard` + DisplayText；CLI 表面同步 |
| #8 | queued 被当成「生成中」+ Progress 环 | `SummaryCoordinator` waiting\|generating；`SummaryCard` + `AppIconStore.HourglassTop` + `rememberPullRefreshSpinDegrees` |

**硬约束**：不碰 5031d541 主线程优化与玻璃/HDR；Router 门面；Screen 不读 AppContainer；mem-076/141 驻留改动不得降视觉；mem-276 切 AI/普通列表不得重排组；mem-143 能力自关不得制造首帧闪关；mem-273 tip 仍以全文收口；mem-318 驻留不得挡 30 分钟自动刷新。

**风险**：#2 若再引入「同一 WebView 挪进弹窗」会打脸既有守卫；#6 进程级写入与设置页 hydration 竞态；#4 打开 ordinary 跟随后须确认不违反 mem-276（只触发分流，不重排）。

## 需求分析报告：v15011 八项修复

### 1. 问题定义

用户在真机调试包上遇到分流/验证/解析/设置/摘要等多条体验缺陷；根因已用 session 日志与源码对照，需系统性修状态机与 Policy，而非单 URL 补丁。

### 2. 利益相关方

| 角色 | 诉求 |
|---|---|
| 终端用户 | 刷新后分流可再跑；验证可结束；失败页不当正文；设置与摘要文案可信 |
| 维护者 | 所有者清晰、守卫可回归、不劣化玻璃与冷启动 |

### 3. 约束

版本已授权 bump；Mobile 仅 debug 手测；TDD 行为项；禁止 host 白名单。

### 4. 风险

| 风险 | 应对 |
|---|---|
| WAF 架构误改成 movableContent | 守卫锁新建 WebView；只改 Policy expire/非 HTML |
| 能力自关闪屏 | 遵守 mem-143：只在「从有变无」写 DISABLED |
| ordinary 跟随副作用 | 只 notify/武装胶囊，不改 heap 序 |

### 5. 建议方向

1. **按 plan 所有者表落地**（建议）— 与 constraints §3 一致。  
2. 合并 #2+#3 为「浏览器收口质量」大包 — 易糊边界，不建议。  
3. 仅修 #1+#4 先发 — 范围小于用户八项清单，不建议。

### 6. 待确认问题

- surface：手机 App（既定产品）。  
- 是否把 Cursor plan 路径写入 design 引用（建议是，capture 时再写）。  
- 无其它产品未决；技术细节以 plan 为准。

## 历史记忆核对

| mem | 结论 |
|---|---|
| mem-076 / mem-141 | 已核对 — #5 驻留 unload 不得借机降视觉 |
| mem-143 | 已核对 — #6 自关不得默认先关/首帧闪 |
| mem-273 | 已核对 — #2 tip/收口仍跟全文，不另开 tip API |
| mem-276 | 已核对 — #4 ordinary 跟随不得重排主题组 |
| mem-318 | 已核对 — 不因本批改刷新/驻留挡 30min 自动刷新 |
| mem-251 | 已核对 — #8 排队态与预向量化 onDevice 占用口径分开 |
| mem-010/034/132/062 | 不适用或弱相关 — 本批不改 prompt/prevec 争用主路径 |
| mem-011/090/154 | 弱相关 — 不改 sections 缓存/二次冷启动/coil prune |
| mem-180/188/181/042 | 已核对 — 流程/G-MEM/冲突 Ask/禁擅自回滚 |

## 建议 change / surface

- change：`v15011-bugfix-batch`
- surface：`mobile-native`
- 拟写入方案文件（须 Ask `stop1-capture` 同意后才写）：`proposal.md`、`design.md`、`specs/**`、`tasks.md` — **本轮探索笔记本身已落盘，不需要 capture 同意**。

## 拟写入的文件路径（方案草稿）

若用户选「写进去」：

- `openspec/changes/v15011-bugfix-batch/proposal.md`
- `openspec/changes/v15011-bugfix-batch/design.md`（引用 Cursor plan + 所有者表）
- `openspec/changes/v15011-bugfix-batch/specs/...`（按能力域拆 delta）
- `openspec/changes/v15011-bugfix-batch/tasks.md`

建议 STOP_1 选「先不写，只留在探索笔记里」亦可；下一关挑漏洞后再立项写入。
