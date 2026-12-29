# STOP_5 — v15011-bugfix-batch（全文）

## 阶段状态

- phase：5 · last_hard_stop：STOP_5
- change：`v15011-bugfix-batch`
- 分支：`req/v15011-bugfix-batch`
- state：`openspec/changes/v15011-bugfix-batch/.req-deliver-state.json`

## 实现摘要（八项 + 本阶段增量）

| 项 | 落地 |
|---|---|
| #1+#4 | claim 仅内存；`markCandidatePersisted` 写 DS；`unclaimIncomplete`；取消路径调用；去掉 ordinary `listMode` 门闩 |
| #2+#3 | WAF Policy：过期判定 / 非 HTML 收口 / 诊断壳；WebView 经 Policy |
| #5 | 非空壳解析失败重载：驻留下也 `safeUnloadForRetry(forceUnload = true)` |
| #6 | `CapabilityAvailabilityPolicy` + 进程级首帧只记快照 |
| #7 | 未部署说明 +「导入模型 Zip 压缩包」；CLI 表面同步 |
| #8 | `summaryWaiting` + 沙漏 |
| PDF 阅读面（本阶段真机环增量） | 沉浸滚动、统一页码胶囊/滑块、回顶动效、横竖屏位置记忆、文档会话复用、R8 反射 keep、关篇延迟释放文档 |
| Baseline | `refresh-baseline-prof.sh --walk` 已跑通并写回；正式包按新 `.dm` 重装 |

版本：`1.5.0.11` / `15011`（已授权 bump）。

## 构建与单测（过关硬门禁用）

| 项 | 状态 | 证据时间 |
|---|---|---|
| assembleDebug | 成功，无 Kotlin `e:`/`w:`（审计修复后一轮） | 2026-12-01 约 18:11 |
| assembleRelease | 成功 | 2026-12-01 约 18:13 / baseline 后 20:02 |
| testReleaseUnitTest | 4988 通过 / 0 失败 | 审计修复后一轮 |
| installDebug | 已装 | lastUpdateTime `2026-12-01 18:16:16`（后续 baseline walk 又动过调试包） |
| installRelease + `.dm` | 已装 | lastUpdateTime `2026-12-01 20:03:00`，`reason=install-dm` |

## 真机 / 验收

### 已做

- 调试包 / 正式包均已装到 PMA120。
- PDF：多轮真机反馈与修复（页码重复字、渐隐、横竖屏记忆、回顶动效/惯性、空白闪烁）；最新包已装，**用户尚未书面确认 PDF 已全部通过**。
- Baseline walk：竖屏+横屏进页套餐已跑（mem-311）。
- 正式包冷启动脚本三轮（mem-315 口径 HomeReady）：
  - `20261201-2007` 均值 210 / 中位 204（有尖刺）
  - `20261201-2035` 均值 215 / 中位 206.5（首两次尖刺）
  - `20261201-2047` 均值 206.2 / 中位 205（更稳）
- 对照记忆：mem-305（走查未完前勿下变慢结论；walk 已完）、mem-241（跨日/热机对照易造假象）、mem-322（须先排除热限频再归因代码）。**未把冷启动当成必须修的产品回归。**

### 未完成（挡住 `stop5-gate`）

- `manual-qa.md` 表内场景仍全部「待测」，tasks 余 1 项「待 manual-qa 勾完」。
- `implementation-retrospective.md` 仍为空壳（问过关前须定稿）。
- PDF 最新包用户确认、以及 manual-qa 各场景勾选 — **三条件未齐，禁止问「我已经在真机上看过了」过关题。**

## 查阅包 lite

| 进度 | 完成任务 | 测试 | manual-qa | Debug 错/警 | Release 错/警 | 缓清风险 | 未关缺陷 | 门禁三项 | 真机环 | retrospective |
|---|---|---|---|---|---|---|---|---|---|---|
| STOP_5 未过关 | 43/44 | 4988 绿 | 0/10 待测 | 0/0（最近清零构建） | 0/0 | 0 | PDF 待用户确认；QA 未勾 | 构建清零✓；真机验收✗；无新增需求待确认 | 多轮 PDF+冷启动 | 空壳，须补 |

## 待决策项（本关生效）

1. **manual-qa 与真机确认怎么走**：现在逐项手测勾表 / 你先确认哪些已测过可勾 / 还有问题先报缺陷继续修。
2. **实现回顾空壳**：过关前要写入 PDF 真机环与 R8/会话生命周期教训；是否按助手起草的回顾定稿（Ask 轮再问）。
3. **冷启动数字**：按记忆不单凭今晚热机/尖刺判回归；是否接受「不作为本 change 未关 BUG」继续走验收。

**禁止**在本总结轮问 `stop5-gate`（三条件未齐）。

## 记忆核对（本条指令）

- mem-192：调试包问题读会话仓（本条为续流程，未改产品代码）。
- mem-305 / mem-311：baseline walk 已含双方向；不得用未冷却尖刺下变慢结论。
- mem-241 / mem-322 / mem-315：冷启动对照与热限频、HomeReady 口径。

## 决策进度

- stop5-d-qa-all-pass → all-pass
- stop5-d-retrospective-finalize → finalize-as-is
- stop5-d-coldstart-not-blocker → not-open-defect
- 三条件已齐，可问 stop5-gate
