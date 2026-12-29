---
type: Review Report
title: Critic — v15011-bugfix-batch
description: Phase 2 需求挑战报告（req-to-deliver）。
tags: [req-to-deliver, critic, phase-2]
timestamp: 2026-11-29T09:25:00Z
change: v15011-bugfix-batch
---

## 需求挑战报告：v15011 八项修复

依据：`explore-notes.md` + Cursor plan（架构审计后）+ 真机 session 证据。只挑战、不给方案。

### 核心假设（需验证）

- **取消分流 = 必须 unclaim 同 key**：若取消发生在「已部分落盘 / 已写 heap 但任务被杀」窗口，回滚 claim 是否会让同批内容被当成「从未分流」再次全量烧算？缺「取消语义」与「成功收尾」边界定义。
- **普通列表用户仍要后台分流 + 胶囊**：explore 假定 listMode 只影响展示。未验证：普通列表用户是否把「刷新后出现分流进度胶囊」当成打扰；能力开着但故意停在普通列表是否等于「不要自动分流」。
- **非 HTML（PDF）可统一退出 keepVisible**：假定 Content-Type / 资源形态总能识别。缺：假 HTML 壳包 PDF、或 403 页本身是 HTML 挑战页夹 PDF 链接时的误判成本。
- **「配置从有变无」可干净检测**：Key trim 空、模型目录清空都能触发。缺：Key 改成非法非空、槽位半损坏、多进程写 DataStore 时竞态是否误关/漏关。
- **进程级订阅一定活着**：假定不依赖设置页 VM。缺：冷启动到订阅挂上之前的窗口、用户清 Key 后立刻再开能力时 lastChoice 与 DISABLED 谁赢。

### 缺失场景

- 取消分流后立刻杀进程再冷启动：claim 在内存与 DataStore 哪边为准？
- 普通列表刷新触发分流期间用户切到 AI 列表 / 再切回：是否与 mem-276「切模式不重排」打架的**观感**（组出现时机）未写验收。
- 可见人机验证用户已通过，但主资源仍是 PDF 403：弹窗关了之后正文空/tip 如何，explore 未写用户可见结果。
- client-render 失败进 FailureCache 后用户下拉刷新/再开同链：是否永久不再试、还是有冷却？
- 摘要 waiting 时用户点取消 / 前序任务失败：按钮是否卡在「等待前序任务」。
- 只清空 Embedding、Main 仍在（或相反）：哪些能力行该关，explore 表较粗。

### 优先级疑问

- **#7 文案 / #8 排队文案**与 **#1–#5 行为故障**同批：文案项是否必须同版本 P0，还是可标为同车但验收可后置？未说明「少做文案是否阻断发版」。
- **#6 能力自关**影响面跨设置与所有能力运行入口：与修分流/验证相比，失败成本更高（误关能力）；是否应单独标「写方案前必须钉验收矩阵」而未在 explore 强调。
- 八项打包单一 change：任一项拖垮 STOP_5 双构建/真机，整体不能过关——是否接受「一批全过」策略未问用户。

### 用户故事矛盾

- 「我在普通列表浏览」vs「刷新后仍自动跑 AI 分流并出胶囊」：价值「新资讯被分流」与「我选择普通视图」可能冲突。
- 「驻留开启省加载」vs「解析失败必须 forceUnload」：用户开驻留是为少卸载；失败即卸可能让「驻留体感」变差——explore 未说明对用户怎么解释/是否限结构化失败类。
- 「人机验证弹窗」vs「PDF 无法 DOM 收口」：用户以为在过验证，实际资源类型不可解——关窗后看到什么未定义。

### 待解决清单（可写入 PRD 遗留问题）

- [ ] stop2-d-1：普通列表刷新后自动分流+胶囊，是否接受为正式产品行为？
- [ ] stop2-d-2：取消分流时，何种进度算「可 unclaim」、何种算「已成功不得回滚」？
- [ ] stop2-d-3：#7/#8 文案项是否与行为项同为发版必过？
- [ ] stop2-d-4：#6 能力自关的验收矩阵（Key/槽位组合）是否必须在写方案前钉死？
- [ ] stop2-d-5：八项是否坚持单 change 一次过关，还是允许方案里拆验收波次（仍同一 change）？

### 记忆回归检查

| mem | 是否可能再犯 | 建议处置（供 Ask） |
|---|---|---|
| mem-143 能力开关 hydration | #6 进程写 DISABLED 可能与首帧 CLOUD_ONLY 闪关叠加 | must-fix-before-propose |
| mem-276 切列表不重排组 | #4 ordinary 跟随若顺带改组序/展示 | must-fix-before-propose |
| mem-076 / mem-141 禁降视觉 | #5 unload 若被做成关玻璃/关形变借口 | accept-risk（plan 已禁；实现盯守卫） |
| mem-318 驻留不挡刷新 | #5/#1 改动若误挡 30min 自动刷新 | accept-risk（验收显式勾） |
| mem-273 WAF tip 跟全文 | #2 非 HTML 收口时 tip 生命周期 | defer-to-prd |
| mem-140 驻留仅 CPU | #5 forceUnload 与 OpenCL 驻留口径 | defer-to-prd |
| mem-251 摘要排队≠onDevice | #8 waiting 态命名与预向量化让路 | accept-risk |
