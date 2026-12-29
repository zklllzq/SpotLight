## 1. AI task orchestration contract

- [x] 1.1 RED: add coordinator tests for dependency waiting vs resource queueing, including queued AI insight waiting for AI triage.
- [x] 1.2 GREEN: implement unified visible AI task states in `InferenceTaskCoordinator` without business-layer premature Running.
- [x] 1.3 GREEN: enforce AI triage priority over AI insight across cloud, on-device, and hybrid backend combinations.
- [x] 1.4 BUILD: run focused coordinator/task queue tests and `./gradlew :app:assembleDebug`.
- [x] 1.5 QA: verify inference task list shows dependency-waiting AI insight in queued group, not running group.

## 2. AI insight batch lifecycle and inference task list UI

- [x] 2.1 RED: add `HomeViewModel` tests for AI insight batch registration while AI triage is active, failed, cancelled, and partially successful.
- [x] 2.2 GREEN: change AI insight batch lifecycle so waiting-for-triage cards stay queued with dependency reason and move to running only on actual generation.
- [x] 2.3 GREEN: implement cancellation so cancelling queued AI insight does not cancel AI triage.
- [x] 2.4 GREEN: ensure AI insight history records only terminal batch outcomes.
- [x] 2.5 BUILD: run focused ViewModel/task-list tests and `./gradlew :app:assembleDebug`.
- [x] 2.6 QA: manual-check queue ordering, dependency text, cancellation, and history for AI triage plus AI insight.

## 3. Pre-vectorization runtime state and recovery

- [x] 3.1 RED: add pre-vectorization scheduler tests for runnable-but-blocked, concession-mode waiting, full-mode keep-alive, restricted, and stalled-recovering states.
- [x] 3.2 GREEN: separate pre-vectorization run intent from actual encode progress and expose blocker categories.
- [x] 3.3 GREEN: make foreground continue mode low-impact but verifiably progressing or explicitly waiting.
- [x] 3.4 GREEN: make background/screen-off keep-alive active/unavailable/restricted states observable and recoverable.
- [x] 3.5 GREEN: bound stall recovery when gate, mutex, native busy, or embedding load blocks progress.
- [x] 3.6 BUILD: run focused pre-vectorization tests and `./gradlew :app:assembleDebug`.
- [ ] 3.7 QA: manual-check foreground continue, background, and screen-off transitions with logs for gate reason and progress heartbeat.

## 4. Feed refresh visibility and cache authority

- [x] 4.1 RED: add feed refresh tests for network/cache/list success stages, same-link field changes, pending flush, and stable-window behavior.
- [x] 4.2 GREEN: start due launch refresh without waiting for the full cold-start stable window while preserving list replacement guard.
- [x] 4.3 GREEN: replace link-only unchanged detection with important visible-field and ordering signature.
- [x] 4.4 GREEN: actively flush pending visible updates when stable window or UI protection clears.
- [x] 4.5 GREEN: preserve `mem-008` by keeping feed cover refresh on Coordinator + Repository-first path, no dual loading.
- [x] 4.6 BUILD: run focused feed refresh tests and `./gradlew :app:assembleDebug`.
- [x] 4.7 QA: apply `mem-009` feed-cover QA when refresh touches cover visibility: clear Coil cache while preserving data, verify cached covers remain and permanent logo recovers after feed refresh.

## 5. On-device LLM NPU telemetry and stability

- [x] 5.1 RED: define the NPU benchmark matrix and pass/fail threshold before implementation (device, model slot, backend mode, prompt profile, token counts, cold/warm state, OP_ENCODER, allowed variance).
- [x] 5.2 RED: add telemetry parsing/tests for backend, prefill/decode/sample, load/warmup/wait/reset/gap, fallback, OP_ENCODER skipped/used, and consecutive task metrics.
- [x] 5.3 GREEN: record scheduling costs separately from MNN backend generation metrics.
- [x] 5.4 GREEN: add explicit baseline record fields for device, model slot, backend mode, prompt profile, token counts, cold/warm state, OP_ENCODER, and resource pressure notes.
- [x] 5.5 GREEN: measure consecutive task p50/p95 or equivalent distribution and identify cold first run separately.
- [x] 5.6 GREEN: if changing reset/gap/residency/tuning strategy, preserve structured output quality, timeout, empty output, and fallback protections.
- [x] 5.7 BUILD: run focused telemetry tests and `./gradlew :app:assembleDebug`.
- [ ] 5.8 QA: manual-run same model/prompt consecutive task matrix and record prefill/decode stability evidence; if no valid baseline exists, do not claim chip-platform target speed.

## 6. Integration, documentation, and delivery checks

- [x] 6.1 RED: add integration tests covering AI triage plus AI insight plus pre-vectorization blocker interactions where feasible.
- [x] 6.2 GREEN: verify no task writes version fields because no version bump was authorized.
- [x] 6.3 BUILD: run `./gradlew :app:assembleDebug` after all implementation tasks.
- [x] 6.4 QA: install only the debug main app if device verification is needed; do not run androidTest/connectedAndroidTest.
- [x] 6.5 README 与 UPGRADE 刷新: UPGRADE 并入当前版本段落并去冗合并，README 与本 change 行为对齐。
- [x] 6.6 Final verification: run focused tests, build, manual QA table, and req-to-deliver Phase 6 evidence capture.

## 统一审计报告
> 分支：main | 更新：2026-06-28T11:54:00+08:00

### 一句话结论

计划已从“多个体验问题集合”收敛为一个可实施的 Android 原生端系统治理 change；核心方向正确，但实现时必须先落状态契约和测试矩阵，不能直接改业务分支逻辑。

### 阶段状态

| 阶段 | 状态 | 结论 |
|---|---|---|
| 0B health | DONE | `./gradlew :app:assembleDebug` 通过：`BUILD SUCCESSFUL in 12s`，42 tasks，4 executed，38 up-to-date。 |
| 1 CEO 范围 | DONE_WITH_CONCERNS | 范围大但与用户“系统性解决”一致；通过分阶段任务控制 blast radius。 |
| 2A 设计文字审计 | DONE | 有 `design.md`，视觉预览已按用户选择跳过。 |
| 2B 设计审计 | DONE_WITH_CONCERNS | 不跑 mockup/Canvas；推理列表等待态和预向量化状态将通过文字规格 + manual QA 验证。 |
| 3 工程审计 | DONE_WITH_CONCERNS | TDD/Build/QA 已覆盖；已补强 NPU 基线阈值任务。 |
| 4 根因验证计划 | DONE | 根因假设覆盖状态分裂、依赖等待、预向量化 gate、刷新可见性、NPU 调度/后端指标。 |

### 你已确认的决定

- Surface：`android-native`。
- 视觉审阅：`visual-review-no`，跳过 mockup 与 Canvas。
- AI 分流：云端/端侧/混合场景都优先于 AI 速览。
- AI 速览等待 AI 分流时：显示任务卡，但必须在排队分组中。
- 前台继续预向量化：低影响但必须可验证推进，不能假运行。
- STOP_2 所有遗留项：均为 `must-fix-before-propose`，已在 proposal/design/specs/tasks 中关闭。

### 待你决定

- 本审计无新增必须决策项。NPU 真机阈值将在 Phase 5 任务 5.1 中按设备/模型/后台状态定义，不能在无数据时预设芯片峰值。

### 专业修改摘要

- 修正 `design.md` frontmatter：`visual-preview-enabled: false`。
- 移除 `design.md` 中 STOP_3 视觉待确认遗留，改为已跳过。
- 补强 `tasks.md` 5.1/5.8：实现前必须定义 NPU benchmark matrix 与 pass/fail threshold；无有效基线不得宣称达到芯片平台目标速度。

### 明确不做（NOT in scope）

- 不改版本字段。
- 不下载、替换或重新转换模型。
- 不从 Hugging Face 默认下载资源。
- 不执行 androidTest/connectedAndroidTest。
- 不通过修改 chip padding/margin/contentPadding/行高修复推理列表状态问题。
- 不承诺绕过芯片、驱动、MNN runtime 或 thermal 限制达到理论峰值。

### Memory 合规

**Memory 合规：PASS**

- `mem-004`：计划明确禁止借推理列表 UI 修复触碰 chip 边距铁律。
- `mem-005`：资讯刷新可见性以 Repository/DataStore 权威为准。
- `mem-006`：封面刷新如触及，保持 Feed 封面单例 Coordinator。
- `mem-007`：冷启动稳定窗只 defer 列表全量替换，不 defer 后台 `refreshFeeds` 网络 fetch。
- `mem-008` / `mem-009`：tasks 4.5/4.7 已纳入封面双轨加载风险与 manual QA 回归。

**VERDICT:** 可实施
