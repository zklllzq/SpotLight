## Why

个人配置导入/导出在大收藏量、多图片时易 OOM 闪退；流式 JSON 曾写出畸形 `image_cache_data` 导致新包无法导入；进度条阶段回跳；不感兴趣列表仅导出 link 元数据，导入后标题/时间/封面丢失或 1970 占位；「前台继续预向量化」开关未纳入 `llm_settings` 同步。

## What Changes

- 流式导出/导入（ZIP + JSON）、FGS 保活、单调进度 reporter
- `ConfigExportStreamEncoding` 修复 JSON 键名与 Base64 流式写出
- `not_interested_feed_snapshots` 纯加法字段 + 导入后 backfill/merge
- 流式导入 NI 快照封面 URL 并入 `image_cache_data` 白名单
- `llm_settings.prevec_foreground_allowed` 导入/导出
- `ImageCacheDataStore.delete`、推理历史/已读等导入合并补强（同批实现）

## Capabilities

### New Capabilities

- `config-import-export`: 个人配置流式导入导出、字段往返与 OOM 防护

### Modified Capabilities

- `image-cache-repository`: 配置导入时 NI 相关图片 URL 保留规则
- `on-device-mnn-inference`: `prevec_foreground_allowed` 纳入配置导出

## Impact

- `data/prefs/ConfigExportImport*.kt`、`ConfigImportExportScreen.kt`
- `service/ConfigExportForegroundService.kt`、`ConfigImportForegroundService.kt`
- 单测：进度单调、NI 快照往返、LLM prevec 字段

## 版本变更

- **无 bump**：并入当前 `1.4.6.17` / `14617` 文档段落（用户未授权新版本号）
