# revised-requirements — v1.4.6.19 perf-arch-ai-profile-14619

> STOP_2 `revise-req` 产出。锁定 must-fix 决策；`accept-risk` / `defer-to-prd` 见文末。

## 版本

| 字段 | 目标 |
|------|------|
| versionName | 1.4.6.19 |
| versionCode | 14619 |

## 范围（六域全进 — 用户 STOP_1 锁定）

| # | 目标 | 14619 交付边界（修订后） |
|---|------|--------------------------|
| 1 | 架构 | **有界代码 + 设计快照**（见 §1） |
| 2 | MNN Debug | encoder Debug 保留；Release 高级项；**删除 mode9**（见 §2） |
| 3 | 端侧 LLM/Embedding | 14618 基线上 perf/稳定性增量；**不重复** GPU crash/驻留 retry |
| 4 | 冷启动/流畅 | 增量优化 + **硬 KPI**（见 §4） |
| 5 | 画像频率设置 | A+C：debounce 枚举 + 每日 cap（见 §5） |
| 6 | 习惯页 UI | 设置页内 + ArticleScreen + Unified 卡片（见 §6） |

---

## §1 架构（stop2-d-2 must-fix）

**验收**：`design.md` 更新 architecture snapshot + **有界代码变更**，非全仓 refactor。

**In scope**

- 新增 `MyAiProfileViewModel`：习惯页不再直读 `AppContainer`（profile/scheduler/refresh）
- `MyAiProfileScreen` 经 VM 喂参；导航 callback 由 Screen 编排
- `design.md`：三层 taxonomy 增量、MyAiProfile 数据流 ASCII、PanelCoordinator 与 AppContainer 边界说明
- 可选小步：习惯页相关 reading facts 刷新链文档化于 `docs/ai-profile-integration-matrix.md`

**Out of scope**

- 全 Screen 去 AppContainer
- `ui/components` 除 UnifiedPanel 外迁移
- Unified/chip 边距冻结值变更

---

## §2 MNN Debug（stop2-d-5/6 must-fix）

### OP_ENCODER

- **Debug**：保留 UI 开关（默认 ON）
- **Release**：LlmSettings **高级设置**「允许 NPU 首次 OP_ENCODER 调优」
  - 默认 **OFF**
  - ON 时：仅 **无缓存** 且 **非** `uiPerformanceProtected` 且（后台 **或** 用户位于端侧设置页主动加载）才跑 tuning
  - 有缓存：始终用缓存，不跑 tuning
- Kotlin：Release 读 DataStore 高级键，不再硬编码 `false`

### mode9

- **删除**：Debug UI、DataStore 键、`setAttentionMode9` 调用链、ConfigExport 字段
- **Release 禁止**：`inferAttentionMode` 自动策略唯一来源
- **ConfigImport 迁移**（stop2-d-6）：导入含 `debug_attention_mode_9` → **忽略并丢弃**；export 不再写出

---

## §3 端侧 LLM/Embedding

- 基线：14618 共享栈（accept-risk stop2-d-1）
- 增量：长任务队列间隔/ stuck 恢复微调（若测出回归）；prefill/decode 在 manual-qa + log 验证后调整；Embedding 与 LLM 门控对齐文档

---

## §4 冷启动/流畅 + KPI（stop2-d-9 must-fix）

| KPI | 门禁 |
|-----|------|
| 有 feed 缓存冷启动 → Home 首屏可交互 | manual-qa 记录；相对 14618 **不得退步** |
| 资讯刷新期间滑动 | `uiPerformanceProtected` 路径保持 defer；manual-qa 主观流畅 |
| 端侧推理 | manual-qa 手动跑简报/摘要 + logcat 分析（**不以 autotest 为门禁**） |
| 端侧长任务 | 连续 3 能力 sequential manual-qa 无 stuck/unload 误报 |

软 KPI（不硬 block）：LightSpotApp init 主线程 work 清单 + 1 项可测优化（如 DataStore 预热顺序）

---

## §5 画像频率 A+C（stop2-d-3/4 must-fix）

### 云侧（stop2-d-3）

- 设置约束 **Scheduler 层所有自动 enqueue**（含路由到云端 Flash/Pro 的增量）
- **不约束**：用户手动「重新生成」、清理后 Full、首次 FullAfterClassification

### Debounce 枚举（用户选）

| 档位 | debounceMs |
|------|------------|
| 立即 | 0 |
| 标准 | 30_000 |
| 省电 | 300_000 |
| 仅手动 | ∞（不自动 enqueue） |

默认：**标准（30s）**

### 每日 cap（增量）

| 档位 | 上限/自然日 |
|------|-------------|
| 不限 | ∞ |
| 宽松 | 5 |
| 标准 | 3 |
| 极简 | 1 |

默认：**标准（3）**

### Exempt（不计入 cap、不受 debounce 档位为「仅手动」阻塞）

- `ManualRefresh`
- `DailyBeforeInboxTriage`
- `FullAfterClassification` / `AfterCleanup`
- 首次无画像 → Full

### Cap 触顶

- **skip** 本次自动 incremental enqueue；写 debug log
- 习惯页显示 subtle 提示：「今日自动刷新已达上限，可手动重新生成」
- pending 变更 **合并保留**，次日 cap 重置后 debounce 触发

### 存储

- 新键：`AiUserProfileDataStore` 或 `AiProfileSettingsDataStore`
- `AiProfileDailyGateDataStore` **保留**（分流前每日逻辑独立）
- ConfigExportImport 同步

### UI

- **我的习惯页内** `UnifiedMenuSettingRow` 两行：debounce 档位 + 每日 cap

---

## §6 习惯页 UI（stop2-d-10 must-fix）

**Reference（无独立设计稿，以现有 Unified 为准）**

- Hero：保持 `SummaryGradientCardShell`
- 分区卡片：`UnifiedInsightCard` + 组标题 `UnifiedSectionLabel` 风格
- 阅读行：`UnifiedCard` 可点击行 — 标题 + 深度% + 时间 + 分流 chip；按压 `ListItemPlacementAnimationSpec` 同级
- NI/关注：现有 tag 区保留，卡片容器统一圆角/间距（**不改** chip 边距铁律）

### 阅读跳转（stop2-d-7 defer）

- Phase 3 `design.md` 定义：有 cache → ArticleScreen；无 cache → Toast「资讯已过期」+ 可选复制 link

---

## §8 QA 矩阵（stop2-d-8 must-fix）

Phase 3 创建 `manual-qa.md` 须含：

| 域 | 最小路径 |
|----|----------|
| 架构/习惯页 VM | 习惯页加载/刷新/设置改档位 |
| MNN | Debug encoder 开关；Release 高级项 OFF/ON；确认无 mode9 UI |
| 端侧 LLM | autotest L4 三简报 + 收藏摘要 |
| 启动/流畅 | 冷启动有缓存；刷新中滑动 |
| 画像频率 | 改 debounce/cap；触顶提示；手动 exempt |
| 习惯页 UI | 阅读点击进文章；卡片视觉抽检 |

---

## 风险接受 / 遗留

| ID | 决策 |
|----|------|
| stop2-d-1 | **accept-risk** — 14618 基线未预验证；Phase 6 autotest all 兜底 |
| stop2-d-7 | **defer-to-prd** — feed miss UX 在 design.md 细化 |
