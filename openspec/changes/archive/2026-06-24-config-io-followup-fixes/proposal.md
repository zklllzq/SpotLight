# 个人配置导入/导出跟进修复

## 背景

1.4.6.17 流式配置 I/O 上线后，真机反馈：火山豆包 API Key 导入误增历史、进度条约 80% 即结束、不感兴趣列表封面导入后再丢失。

## 范围

- 火山 Key：仅导出用户显式保存的 Key；导入跳过与内置默认相同的值；`setApiKey` 同值不写历史
- 进度：reporter/UI 至 FINISH 100%，完成前短暂停留
- NI 封面：`buildImageCacheImportAllowedUrls`、先应用快照再清理 image_cache；导出侧 recovery

## 验收

- 导出→导入同一文件：火山历史不增、进度 100%、NI 封面保留
- 单元测试：`CloudApiKeyDataStoreTest`、`ConfigImportProgressReporterTest`、NI 快照 round-trip
