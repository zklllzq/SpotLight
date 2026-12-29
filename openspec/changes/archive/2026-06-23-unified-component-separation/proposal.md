## Why

LightSpot `ui/components/` 将 **Unified 视觉交互基础设施** 与 **业务 UI / DataStore 订阅** 混在同一命名空间（典型：`UnifiedPanel.kt` 1421 行直连 `AppContainer`）。维护者无法依赖「Unified = 纯视觉」规则，新增 Panel/卡片时重复踩坑。v1.4.6.16 在 user 授权下做 **全盘梳理与分层迁移**，使视觉、业务 UI、Screen 级组件职责可预测、可测试。

## What Changes

- **三层 taxonomy**（用户 STOP_1 + critic C1–C8 已拍板）：
  - `ui/unified/` — 布局、动效、主题、渐隐、按压；**禁止** `data.*` / `AppContainer` 订阅
  - `ui/business/` — 跨 Screen 业务 UI（`BusinessUi*` / 原 `SummaryCard` 等）；可收 domain model；**禁止** shell 基础设施
  - `ui/screens/*Components` — Screen 专属块（保持现状，新专属块不进 unified）
- **目录**：`ui/unified` + `ui/business` 一次性搬迁；**不**保留 `ui/components` re-export（**BREAKING** import 路径）
- **GlobalPanel**：Activity 级 `PanelCoordinator` 集中订阅；PanelContent 纯 State + 回调（细化 Q2：非 Panel 的 BusinessUi 仍由各 Screen VM 喂参）
- **UnifiedImage**：新建 `ImageCacheRepository`，行为与现 `imageCacheDataStore` + 配置导出一致；Composable 不写缓存
- **归类规则**：有 `com.xmankevin.lightspot.data.*` import → business；否则 → unified（争议项按 design 61 文件表）
- **规范**：同步修订 `unified-components.mdc` + `code-standards.mdc`（删除 SummaryCard 视觉例外，加入三层表）
- **范围**：`ui/components/` 全部 **61** `.kt` 迁移 + 全仓 import 更新
- **版本**：`1.4.6.16` / `14616`；README + UPGRADE 新版本块
- **QA**：manual-qa 全矩阵（4 Panel × 横竖屏 × 入口 Screen）
- **Git**：单 change 内实现完成后 **一次 commit**（C7）

## NOT in scope

- 全面拆分 `AppContainer` god object（除 `ImageCacheRepository` / `PanelCoordinator` 接入点）
- 修改 chip 冻结边距 / `InteractiveChipPressPopup` 架构
- `androidTest` / Espresso
- 播客/文章等非本次迁移文件的 behavior change（除 import 路径跟随）
- Coil-only 缓存策略变更（已选 `cache-repo-parity`）

## Capabilities

### New Capabilities

- `ui-component-layering`: 三层组件 taxonomy、目录、import 规则、61 文件归类与迁移验收
- `global-panel-coordinator`: Activity 级 PanelCoordinator、GlobalPanelHost 数据流、PanelContent 纯参数契约
- `image-cache-repository`: ImageCacheRepository 与 UnifiedImage  decouple，配置导出 parity

### Modified Capabilities

- `app-architecture-snapshot`: 架构快照扩展为组件分层 + PanelCoordinator + 性能/回归 mitigation（替代仅 panel 高度条目为主）

## Impact

- `app/src/main/java/com/xmankevin/lightspot/ui/components/**` → `ui/unified/**` + `ui/business/**`
- 全 App Screen / ViewModel import 与 GlobalPanel 调用链
- `MainActivity` / `PanelCoordinator` 新类型
- `data/` 或 `domain/` 新增 `ImageCacheRepository`
- `.cursor/rules/unified-components.mdc`, `code-standards.mdc`
- `README.md`, `UPGRADE.md`, `app/build.gradle.kts`
- 单元测试 + `manual-qa.md`

## 版本变更

- 目标：versionName `1.4.6.16` / versionCode `14616`
- 待改：`app/build.gradle.kts`
- 规则：`UPGRADE.md` 去点拼接惯例

## 文档刷新

- README：`/Users/kevincheung/Desktop/Cursor/LightSpot/README.md` — 组件分层说明、版本号
- UPGRADE：新 `1.4.6.16` 块 — 架构分层（维护者向）+ 无用户可见 breaking（import 为内部）
- 策略：`new-version-section`

## Mitigation（C8 scope-full-61 风险接受）

- design.md 61 文件归类总表 + 分批 task（实现顺序），单次 commit
- manual-qa 全矩阵 + 渐隐/chip 回归对照清单
- 严格 TDD：Repository/Coordinator 先测；迁移 batch 每批 BUILD 绿
- proposal 保留 Q2↔C1 分工：GlobalPanel → Coordinator；其他 BusinessUi → Screen VM
