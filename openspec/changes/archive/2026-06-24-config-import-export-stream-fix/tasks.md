# Tasks — config-import-export-stream-fix

## 实现

- [x] **RED/GREEN**：流式导出 JSON、`writeJsonObjectStringValue*` 合法 JSON 单测
- [x] **RED/GREEN**：导入/导出进度 reporter 单调性单测
- [x] **RED/GREEN**：`not_interested_feed_snapshots` 与 NI 封面 image_cache 白名单单测
- [x] **RED/GREEN**：`prevec_foreground_allowed` llm_settings 往返单测
- [x] **BUILD**：`assembleDebug` / `assembleRelease` 通过
- [x] **QA**：真机 export/import + 不感兴趣列表 + release 安装验证

## 文档

- [x] **README 与 UPGRADE 刷新**（并入 1.4.6.17）
- [x] **openspec sync** → `config-import-export` + delta 合并
- [x] **graphify update**（Phase 7 subagent）
