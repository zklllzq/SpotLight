# Apply 证据（lite）

## Task 1 Formatter v2
- RED：`DisplayCopyFormatterTest` 7 红（东亚 `⋯`、VERSION=2、单词数字等）
- GREEN：`DisplayCopyFormatter.kt` + `FORMATTER_VERSION=2`；性能改为 `regionMatches`
- BUILD：`compileReleaseKotlin` + Formatter/Gateway/Coalescer/Performance 绿

## Task 2 Feed sidecar + 两档清理
- RED：Store 类不存在（编译失败）
- GREEN：`FeedDisplayCopySidecarStore`；列表移除/清缓存删 Feed 副本；`deleteArticleBlockCaches` 不删 Feed
- BUILD：Store + LifecycleGuard + CleanupPolicy 绿

## Task 3 废预热
- RED：新守卫 4 红
- GREEN：删 viewport / `rememberDisplayCopyState` / 先原文 / scrollDegraded 预计算
- BUILD：`FeedDisplayCopyViewportGuardTest` 绿

## Task 4 四窗口
- GREEN：`saveItems` 内 persist 后再回调；冷启动先读 20 条再读其余；`pickTitle` 只换字段
- BUILD：`FeedDisplayCopySidecarSyncTest` 绿

## Task 5 升级窗
- GREEN：`UpgradeMigrationMinVisibleMs=1000`；`dcs_formatter_v2_refreshed`；新装打标不扫；进度窗 `UnifiedDialog(`
- BUILD：`UpgradeMigrationDcsGuardTest` + `UnifiedDialogWidthRegressionTest` 绿

## Task 6–8
- 固定字面量东亚省略号写死；`versionName=1.4.8.05` / `versionCode=14805`；README + UPGRADE 1.4.8.05 五主题
- 二扫：三层 UI + Panel/HDR/视频 + 升级窗/部署阶段/推理通知/速览占位 的东亚 `…` → `⋯`；播客时长与 10 秒无障碍名补空格；`CONFIRM_COPY` / 密钥占位 / prompt 标点未动
