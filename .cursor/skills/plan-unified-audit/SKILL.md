---
name: plan-unified-audit
description: >
  统一 Plan 审计编排 skill。合并 /gstack-office-hours、/gstack-health、/gstack-plan-ceo-review、
  /gstack-design-consultation、/gstack-plan-design-review、/gstack-plan-eng-review、/gstack-investigate
  的审查流程；审计结论以大白话写回原 plan，不新建报告文件；每项决策须 AskQuestion 确认后再写入。
  触发词：/plan-unified-audit、统一 plan 审计、plan 全量审查。
disable-model-invocation: true
---

# /plan-unified-audit — 统一 Plan 审计

一次跑完 gstack 计划审查流水线，**不重复读**七个源 skill 的全文，**不新建**独立审计文件；结论写回**当前 plan**。

与 `/autoplan` 的区别：**你确认每一步**；助手不替你做范围/架构/设计决策。

---

## 硬约束

1. **只改 plan 文件**（外加 plan 内嵌的 DESIGN.md 草案段落，若用户确认写入）。禁止新建 `*.audit.md`、`~/.gstack/ceo-plans/`、独立 test plan 等，除非用户明确要求。
2. **决策必问**：范围变更、架构方向、设计取舍、TODO 入库、outside voice 采纳 — 全部 `AskQuestion`，确认后再改 plan。
3. **省 token**：本文件 + `manifest.json` + `SOURCES.md` 即入口；源 skill **按章节** `Read offset/limit`，禁止一次读整份 `SKILL.md`。
4. **跳过 gstack  boilerplate**（已在下文内联，勿再读源 skill 对应节）：Preamble、Voice、Context Recovery、AskUserQuestion Format、Completeness Principle、Repo Ownership、Search Before Building、Completion Status Protocol、Operational Self-Improvement、Telemetry、Plan Mode Safe Operations、Plan Status Footer、Plan File Review Report、Review Readiness Dashboard、Review Log、Skill routing 提示、Prerequisite Skill Offer（由本 skill 统一调度）。
5. **不改项目源码**。Plan 模式只读仓库、写 plan。
6. **health 只读**：出仪表盘与建议，不修 lint/测试。

---

## 启动（每次执行）

```bash
# 1) 源 skill 索引是否过期（sha256 变化则提示重跑，不阻塞）
/Users/kevincheung/Desktop/Cursor/.cursor/skills/plan-unified-audit/scripts/refresh-sources-index.sh

# 2) 定位 plan 与分支
git branch --show-current 2>/dev/null || echo "unknown"
```

1. 读 `plan-unified-audit/SOURCES.md`（章节行号索引）。
2. 读 `plan-unified-audit/manifest.json`（阶段顺序与 optional 规则）。
3. 确定 **plan 文件路径**（会话 plan 引用 > 用户指定 > 询问）。
4. 通读 plan 全文；扫 `CLAUDE.md`、`TODOS.md`、`DESIGN.md`（若存在）。
5. `AskQuestion`：**本次要跑哪些阶段？**（见下「阶段菜单」默认推荐 + 可勾选跳过）。

---

## 内联：AskQuestion 格式（全阶段共用）

每条决策：

1. **Re-ground**：项目、分支、当前 plan 任务（1～2 句）。
2. **Simplify**：用大白话说明问题与影响（无行号堆砌）。
3. **Recommend**：`RECOMMENDATION: Choose [X] because …`；选项带 `Completeness: X/10`。
4. **Options**：`A) … B) … C) …`；有工作量则 `(human: ~X / CC: ~Y)`。

**一问题一 AskQuestion**。无真实取舍则说明将怎么做并继续。

---

## 内联：Voice（审查输出）

直接、具体、像 shipped-today 的 builder。plan 里**代码/架构修改**用专业表述（模块名、接口、测试策略）；**审计摘要**用大白话。禁止 AI 套话与 em dash。

---

## 阶段菜单与默认顺序

| 阶段 | 源 skill | 默认 | 跳过条件 |
|------|----------|------|----------|
| 0A | office-hours | 问题模糊或无 design doc 时建议 | 已有清晰 problem statement + 方案 |
| 0B | health | 仓库有代码 | 空仓库 / 纯文档 plan |
| 1 | plan-ceo-review | 开 | 用户只要 eng/design |
| 2A | design-consultation | 有 UI 且无 DESIGN.md | 无 UI / 已有 DESIGN.md |
| 2B | plan-design-review | 有 UI | 无 UI |
| 3 | plan-eng-review | 开 | 用户显式跳过 eng |
| 4 | investigate | plan 含 bug/根因/故障 | 纯 greenfield 功能 |

**推荐顺序**：0A? → 0B? → 1 → 2A? → 2B? → 3 → 4?

阶段开始前 `AskQuestion` 确认；阶段内每处实质性决策再 `AskQuestion`。

---

## 按需加载源 skill

对当前阶段 `id`，在 `SOURCES.md` 找**绝对路径**与章节行号，例如 CEO 审查：

```
Read <SOURCES.md 中 plan-ceo-review 路径> offset=589 limit=220   # PRE-REVIEW + Step 0 开头
Read <同上路径> offset=1020 limit=240  # Review Sections 1-2
…
```

**禁止** Read 整文件。Telemetry / Review Log / Dashboard 等跳过节不读、不执行。

`manifest.json` 中 `paths` 按序解析；`refresh-sources-index.sh` 与 `.agents/vendor/gstack/*/SKILL.md`（或 bundle 内 `vendor/skills/gstack/`）同步。

---

## 各阶段执行要点

### 0A — office-hours（可选）

**读**：`SOURCES.md` → office-hours：`Phase 1`～`Phase 4`、`Phase 3 Premise`、`Important Rules`（跳过 Preamble/Handoff/YC 推销/写 ~/.gstack design doc 到磁盘）。

**做**：澄清问题、前提、2～3 种方案；结论**写入 plan** 新节 `## 问题与方案背景`（不写到 `~/.gstack/`）。

### 0B — health（可选）

**读**：health `Step 1`～`Step 6`、`Important Rules`。

**做**：跑 health 栈、出 composite 分；摘要写入 plan `## 代码健康基线`（表格 + 3 条以内建议）。**不修代码**。

### 1 — plan-ceo-review

**读**：`PRE-REVIEW SYSTEM AUDIT`、`Step 0`（含 0C-bis 方案）、`Review Sections 1-11`（按 UI 有无跳过 Sec 11）、`Required Outputs`、`CRITICAL RULE`。

**不做**：`0D-POST` 写 ceo-plans、`docs/designs` promotion、Review Log/Dashboard（除非用户要 gstack 仪表盘）。

**做**：

- 系统审计 → plan 内 `## 审计：现状扫描`（短）。
- Step 0：方案对比 + 模式选择 → **AskQuestion** 定模式与选用方案。
- Sections 1-11：逐节审查；**每个需决策点 AskQuestion**；架构/错误/安全/测试等专业修改**直接改 plan 正文**。
- 产出：`NOT in scope`、`What already exists`、错误/失败模式表（可缩写）→ plan 对应小节。

### 2A — design-consultation（可选）

**读**：`Phase 0`～`Phase 6` 核心（跳过 browse setup 细节若工具不可用）。

**做**：提案设计系统；用户确认后 plan 内 `## DESIGN.md（草案）` 或更新已有 DESIGN.md 引用 — **AskQuestion** 选写入方式。mockup 仅用户要可视化时做；路径可记 plan 内，默认不落 `~/.gstack/` 除非用户要。

### 2B — plan-design-review（可选）

**读**：`PRE-REVIEW`、`Step 0`、`Step 0.5`（DESIGN_READY 时）、7 passes、`Required Outputs`。

**做**：0-10 评分 + 补全 plan 内 UI 规格（状态表、旅程、响应式）；mockup/comparison board **仅用户同意**；**AskQuestion** 逐条设计决策。

### 3 — plan-eng-review

**读**：`BEFORE YOU START`、`Step 0 Scope Challenge`、Sections 1-4、Test diagram 规则、`Required outputs`；Outside Voice **可选**（AskQuestion）。

**做**：架构/质量/测试/性能；测试覆盖 ASCII 图写入 plan `## 测试覆盖图`；缺失测试条目补进 plan 实施步骤。**Test plan 不单独落盘** — 内容进 plan。

### 4 — investigate（可选）

**读**：`Phase 1-5`、`Important Rules`（plan 模式通常只 Phase 1-3 + 根因写入 plan）。

**做**：若 plan 描述故障/根因，在 plan 增 `## 根因与验证计划`（假设、验证步骤、回归测试要求）。**不在此 skill 默认修代码**；用户确认要修则另开任务。

---

## 写入 plan：统一审计报告

每完成一个阶段（或用户要求阶段性落盘），更新 plan **末尾**（若已有则替换）：

```markdown
## 统一审计报告

> 由 `/plan-unified-audit` 生成 | 分支：{branch} | 更新：{ISO 日期}

### 一句话结论
{大白话：这份 plan 现在能不能开干、最大风险是什么}

### 阶段状态
| 阶段 | 状态 | 要点 |
|------|------|------|
| 问题澄清 (0A) | 跳过/完成 | … |
| 健康基线 (0B) | … | 综合分 X/10 |
| CEO 审查 (1) | … | 模式；N 个决策已确认 |
| 设计系统 (2A) | … | … |
| 设计审查 (2B) | … | 评分 X→Y |
| 工程审查 (3) | … | N 问题；M 测试缺口 |
| 根因分析 (4) | … | … |

### 你已确认的决定
- {决策 1：选了什么、为什么}

### 待你决定（未答 AskQuestion）
- {无则写「无」}

### 专业修改摘要（架构/代码/测试）
- {文件/模块级修改已写入 plan 正文的位置指引，专业用语}

### 明确不做（NOT in scope）
- …

**VERDICT:** {可实施 / 需补决策 / 需缩范围 / 阻塞原因}
```

**规则**：

- 摘要用大白话；plan 正文里的架构/接口/测试保持专业精度。
- 不复制 gstack 巨型 Completion Summary；表格 + 短 bullet 即可。
- 若 plan 已有 `## GSTACK REVIEW REPORT`，**合并**为一行状态或替换为上述结构（AskQuestion 若用户要保留 gstack 表格格式）。

---

## 阶段结束

1. 刷新 `## 统一审计报告`。
2. `AskQuestion`：继续下一阶段 / 暂停 / 结束审计。
3. **不跑** gstack Telemetry / Review Log（除非用户要对接 `/ship` 仪表盘）。
4. 状态：`DONE` | `DONE_WITH_CONCERNS` | `BLOCKED` | `NEEDS_CONTEXT`。

---

## 源 skill 同步（维护者）

gstack 更新后：

```bash
/Users/kevincheung/Desktop/Cursor/.cursor/skills/plan-unified-audit/scripts/refresh-sources-index.sh
```

脚本对比 `manifest.json` 中各 id 的 sha256；变化时重读 `SOURCES.md` 行号。改 orchestration 逻辑只改本 `SKILL.md` + `manifest.json`。

---

## 快速参考：各源 skill 必读章节（行号见 SOURCES.md）

| id | 必读章节（## 标题） |
|----|---------------------|
| office-hours | Phase 1, 2A/2B, 2.75, 3, 4, Important Rules |
| health | Step 1–6, Important Rules |
| plan-ceo-review | PRE-REVIEW SYSTEM AUDIT, Step 0, Review Sections, Required Outputs, CRITICAL RULE |
| design-consultation | Phase 0–6, Important Rules |
| plan-design-review | PRE-REVIEW, Step 0, Step 0.5, Review Sections (7 passes), Required Outputs |
| plan-eng-review | BEFORE YOU START, Step 0, Review Sections 1–4, Required outputs, CRITICAL RULE |
| investigate | Phase 1–3（plan 模式）, Important Rules |

行号随 gstack 变；**始终以最新 `SOURCES.md` 为准**。
