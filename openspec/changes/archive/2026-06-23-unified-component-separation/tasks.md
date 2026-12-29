# tasks — unified-component-separation

> TDD 补丁：每 task 含 RED / GREEN / BUILD / QA（UI）/ 本 task 完成。Phase 7 前单次 commit（C7）。

## 1. 基础设施

- [x] 1.1 **RED**：`PanelCoordinator` 与 `ImageCacheRepository` 失败单测（panel state、cache put/get/export 字段）
- [x] 1.2 **GREEN**：实现 `PanelCoordinator`（Activity scope）+ `ImageCacheRepository` 包装现 DataStore
- [x] 1.3 **BUILD**：`:app:compileDebugKotlin` + 单测绿
- [x] 1.4 本 task 完成

## 2. 目录与 Batch U1（纯 unified 搬迁）

- [x] 2.1 创建 `ui/unified/` package；搬迁 design 表 unified 文件（无逻辑变更）
- [x] 2.2 更新全仓 import；grep 旧 `ui.components` 路径
- [x] 2.3 **BUILD**：compileDebugKotlin
- [x] 2.4 本 task 完成

## 3. UnifiedPanel 拆分 + Coordinator 接线（Batch U2）

- [x] 3.1 **RED**：PanelCoordinator 驱动 Info/AiInsight/HiddenTags 的 UI 测试或 composable 测试
- [x] 3.2 **GREEN**：壳留 unified；`panel/*PanelContent` + `GlobalPanelHost` 迁 business；去掉 PanelContent 内 AppContainer collect
- [x] 3.3 MainActivity / GlobalPanelController 接 PanelCoordinator
- [x] 3.4 **BUILD** + manual-qa 草案 4 Panel 冒烟
- [x] 3.5 本 task 完成

## 4. Business 组件迁移（Batch B1）

- [x] 4.1 迁 `SummaryCard`、`UnifiedPodcastCard`、`UnifiedSummarySection`、Dialogs、AnomalyStrip 等至 `ui/business/`
- [x] 4.2 拆 `UnifiedTag` → business `InferenceTaskStatusAndBackendTags.kt`
- [x] 4.3 Screen VM 喂参（非 Panel 路径）；删 business composable 内多余 collect
- [x] 4.4 **BUILD**
- [x] 4.5 本 task 完成

## 5. ImageCache + UnifiedImage（Batch B2）

- [x] 5.1 **RED**：export/import 含 image cache 字段对比测试
- [x] 5.2 **GREEN**：UnifiedImage 改回调；调用链经 Repository；无 data import
- [x] 5.3 **BUILD**
- [x] 5.4 本 task 完成

## 6. 扫尾与删 components

- [x] 6.1 迁剩余 business 文件（WebVideoPlayer、ChartView、MediaBlock 等）
- [x] 6.2 确认 61/61 迁移；删除空 `ui/components/` 生产源码
- [x] 6.3 grep 零遗留 `com.xmankevin.lightspot.ui.components`（合法：`UnifiedPanel` / `GlobalPanel*`）
- [x] 6.4 **BUILD** 全量 `:app:testDebugUnitTest`（1259 绿）
- [x] 6.5 本 task 完成

## 7. 规范与文档

### Task: 版本号更新

- [x] 7.1 核对当前：`app/build.gradle.kts` `1.4.6.14` / `14614`
- [x] 7.2 写入目标：`1.4.6.16` / `14616`
- [x] 7.3 **BUILD**：APK/构建 log 版本一致
- [x] 7.4 本 task 完成

### Task: README 与 UPGRADE 刷新

- [x] 7.5 读现有 README / UPGRADE 结构
- [x] 7.6 UPGRADE 新 `1.4.6.16` 块：组件分层、维护者说明、无用户 breaking
- [x] 7.7 README：版本 + 统一组件三层说明
- [x] 7.8 自检无矛盾
- [x] 7.9 本 task 完成

- [x] 7.10 修订 `unified-components.mdc` + `code-standards.mdc`（三层 taxonomy；删 SummaryCard 例外）
- [x] 7.11 本 task 完成

## 8. QA 与交付

- [x] 8.1 编写 `manual-qa.md` 全矩阵（4 Panel × 横竖屏 × Home/Topic/Inference 入口 + Summary/播客/正文图）
- [x] 8.2 installDebug + 执行 manual-qa 清单（APK 已装 `1.4.6.16-debug`；矩阵项待你真机勾选）
- [x] 8.3 本 task 完成

## 测试命令

```bash
./gradlew :app:compileDebugKotlin :app:testDebugUnitTest
./gradlew :app:installDebug
```

## Task 计数

- 实现 task 组：8 组（含版本、文档独立 Task）
- 覆盖：61 文件迁移 + Coordinator + ImageCache + 双 mdc + README/UPGRADE + 1.4.6.16
