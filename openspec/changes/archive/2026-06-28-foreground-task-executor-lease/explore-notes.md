## 历史记忆核对

- mem-010（禁止缩短 LLM 输入换性能）：本 change 不改 prompt，仅执行门禁 — **已核对，不适用**
- mem-004（chip 边距铁律）：无 UI 边距改动 — **不适用**
- 预向量化独立车道：executor 不接入 PreVec — **已核对**

## 根因

云端双任务并行非「端侧 vs 云端」双 lane，而是速览 batch 绕过 channel/租约 + 多摘要抢先 `taskStarted`。

## graphify

`graphify_bootstrap: exists`（跳过 Phase 1 bootstrap）
