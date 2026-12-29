# Tasks — v14903-architecture-overhaul

> 默认 `type: behavior`（RED→GREEN→BUILD）；`verify-build` 走 Verify→BUILD。触 mem-076/003/109/034/042/231/004/249 的步骤须在完成标准里自检。禁止关玻璃/关回弹/tint-only；禁止改 chip 边距；禁止擅自 restore；Screen 只订本页 VM。
>
> **版本**：1.4.9.03 / 14903 已写入 gradle。
> **旋转对照**：切本分支前的主线 1.4.9.02 安装。
> **快照**：锁开文章 / 搜索 / 分流等可感知路径，不只锁源码结构。
> **CLI**：每组改能点的面必须同一批改目录。
>
> 本 change 跳过视觉 mockup 审阅。

## 1. 阶段 0 · 红测与守卫小库 · type: verify-build

- [x] 1.1 Verify：跑 `OnDeviceTranslateRetryPolicyTest` 三则、`InferenceNotificationLaneCallSiteGuardTest.hybridPodcastCloudRewriteGoesThroughCloudQueue`、`DisplayCopyFixedLiteralGuardTest.eastAsianEllipsisLiterals_areMidline`、`UnifiedPanelHandleGestureTest.headerBar_appliesSheetChromeGestureAndBodiesUseAbsorb` 记录现状失败。改：约束仍有效则改查找位置，失效则删。BUILD：六则在 `testReleaseUnitTest` 绿，并改名入 `*Guard*Test` 清单（11A）
- [x] 1.2 Verify：无 `test/guard/SourceGuard.kt`。改：建 locate/readAll/forbidImport/forbidCall/allowlist/lineBudget + `GuardInventoryTest`。BUILD：新守卫测试能引用该小库
- [x] 1.3 Verify：无 `FileSizeBudgetGuardTest`。改：新文件 ≤500；旧文件基线只许减。BUILD：对现网 >1200 行文件登记基线且测试绿
- [x] 1.4 Verify：无 data/ui 全层 AppContainer 守卫。改：`DataLayerNoAppContainerGuardTest` allowlist 现状；扩展 `UiNoAppContainerGuardTest`。BUILD：两守卫绿（allowlist 等于现网，不得提前清零）

## 2. 阶段 0 · 快照、fakes、基线 · type: behavior

- [x] 2.1 **RED**：Home 开文章 / 搜索 / 分流无可感知快照。**GREEN**：characterization 锁这三条路径的可见结果。**BUILD**：相关单测绿（10A、D4）
- [x] 2.2 **RED**：测试无共享 `fakes/`。**GREEN**：`app/src/test/.../fakes/` 可被后续阶段引用。**BUILD**：至少 1 个测试使用 fake
- [x] 2.3 Verify：在切分支前的主线 1.4.9.02 安装上录 lsctl「旋转与记忆」25–35 条。交付：场景包 `rotation-memory`；基线 `openspec/changes/v14903-architecture-overhaul/baselines/rotation-memory/snapshots/`（`summary.json`）。安装仍为 `1.4.9.02-debug` / `lastUpdateTime=2026-09-15 12:20:38`。未跑 `pane-leftover`（会进清理数据）；设置 L2 用 RSS。BUILD：本分支不得把该安装换成 debug 新包再当基线（D3）
- [x] 2.4 Verify：冷启动 / 首页滚动 jank / 开文章耗时基线落盘。仪器化 macrobenchmark 按真机铁律禁止，改走 `am start -W` + `lsctl serial --id scroll-home|article-open-pin --run`。交付：`openspec/changes/v14903-architecture-overhaul/baselines/perf/baseline.json`。安装仍为 `1.4.9.02-debug` / `lastUpdateTime=2026-09-15 12:20:38`。BUILD：后续阶段用同一套命令对照，回退 >5% 不合（12A）
- [x] 2.5 Verify：提交修订 `app-architecture-snapshot` 的 delta（本 change 已起草）。BUILD：`openspec validate --strict` 本 change 通过

## 3. 阶段 1 · 导航所有者 · type: behavior

- [x] 3.1 **RED**：MainActivity 仍 rememberSaveable 持有 tab/subpage。**GREEN**：`AppShellNavigationViewModel` 为唯一写入点；CliHost 读 typed state。**BUILD**：`NavigationSingleOwnerGuardTest` 绿；`CliAdapterSourceGuardTest` 绿。自检 mem-231/249
- [x] 3.2 **RED**：竖屏设置 L2 仍是 MainActivity 内多块 AnimatedVisibility。**GREEN**：接入 `SettingsL2Content`。**BUILD**：旋转包相对 2.3 基线通过（mem-109 按改后 spec）
- [x] 3.3 **RED**：`GlobalPanelController` 仍在。**GREEN**：PanelCoordinatorViewModel 吸收栈；业务 PanelContent 在 `ui/business`。**BUILD**：`ui/components` 只剩壳+Host
- [x] 3.4 **RED**：杀掉后 tab/子页/子栈/文章/滚动不能从 SavedStateHandle 恢复。**GREEN**：五项恢复。**BUILD**：单测 + 真机杀进程。面板/搜索/播客/分流模式不硬验收（D5）
- [x] 3.5 Verify：新增 `navigation-single-owner.mdc`；log 标签开始改领域名。BUILD：规则守卫存在

## 4. 阶段 2 · 拆 Home · type: behavior

- [x] 4.1 **RED**：阶段 2 前 Home 快照仍绿。**GREEN**：拆出 ArticleSession / HomeSearch / InboxTriageCoordinator / 摘要与收藏等 Coordinator 后快照仍绿。**BUILD**：HomeFeedViewModel ≤1200；`DependenciesSizeGuardTest` 各宿主 ≤15 字段
- [x] 4.2 **RED**：HomeScreenComponents 仍 >1000 行。**GREEN**：Feed 卡下沉 `ui/business/feed/`。**BUILD**：体量守卫绿
- [x] 4.3 同一批：若用户能点的入口改了所有者，更新命令目录。**BUILD**：`CliAdapterSourceGuardTest` 绿

## 5. 阶段 3 · 播控与媒体判定 · type: behavior

- [x] 5.1 **RED**：仍读 `legacyPositionMs`。**GREEN**：MigrationStep 拷入 PositionStore（不覆盖已有值）后不再回退。**BUILD**：三条影路径单测 + 从 1.4.9.02 升级安装（mem 迁移、D10 判定）
- [x] 5.2 **RED**：图片四判定仍散落。**GREEN**：`ArticleImagePipeline` + `LocalArticleMedia` 唯一判定。**BUILD**：ui/article 无 AppContainer；正文仍走 `ArticleImageBlockContent`（mem-031）
- [x] 5.3 **RED**：unified 仍直读 data。**GREEN**：`UnifiedNoDataGuardTest` 清零。**BUILD**：禁降视觉四件套全绿
- [x] 5.4 `LightSpotShellRoot` 为唯一 CompositionLocal Provide。**RED**：无默认 CompositionLocal。**GREEN**：`CompositionLocalProvisionGuardTest` 扫全部 setContent。**BUILD** 绿

## 6. 阶段 3b · 渲染合并（可选） · type: behavior

- [x] 6.1 仅当本阶段开工：图片渲染 4→2。**RED/GREEN/BUILD** 与 5.2 快照对照。未开工则本项保持未勾选，不挡第 11 组版本号。BUILD：删 `ArticleImageBlockCachedImage`；`ArticleBodyImage.kt` 924→665；`ArticleImageRenderPathGuardTest` 绿；真机 `scroll-article` + HDR/Live 验证页对照 RED（`baselines/group6/green/`）

## 7. 阶段 4 · Router 与队列 · type: behavior

- [x] 7.1 **RED**：Router 仍含 Channel/云端队列。**GREEN**：`CloudTaskQueue` 抽出；Router 无 ui toast import。**BUILD**：门面守卫绿；行数只降不升
- [x] 7.2 **RED**：data/llm 根目录仍约 141 文件。**GREEN**：按能力子包；Runner 不再 `with(llm)` 借 internal helper。**BUILD**：根目录 ≤15
- [x] 7.3 预向量化让路只问 `NativeInferenceContentionPolicy`（mem-034）。**BUILD**：Policy 单测绿；不得砍 prompt（mem-010）

## 8. 阶段 5 · 构造注入 · type: behavior

- [x] 8.1 按直读次数从高到低把 data/util/service 的 `AppContainer.` 改为构造注入。**RED**：allowlist 仍含该文件。**GREEN**：该文件移出 allowlist。**BUILD**：每批 `DataLayerNoAppContainerGuardTest` 绿；Dependencies 保持 lazy（12A）
- [x] 8.2 **RED**：AppContainer 仍 `launch {}` 业务。**GREEN**：`ProcessLifecycleCoordinator` 拆出。**BUILD**：grep data/util/service 仅剩工厂

## 9. 阶段 6 · 持久化与死代码 · type: verify-build

- [x] 9.1 Verify：40+ DataStore 手写 Gson。改：`JsonPreferenceStore` + ExportableStore 注册表；导入 schemaVersion 分派。BUILD：ConfigExportImport ≤1200；旧 zip fixture 绿；未知 store 提示跳过
- [x] 9.2 Verify：死代码清单。改：删除后 `DeadCodeGuardTest` 改为不得再出现。BUILD：守卫绿
- [x] 9.3 Verify：unified 多入口。改：glass/fade/chrome 单入口。BUILD：单文件 ≤1200；零调用 public 删除。自检不合并 LayerBackdrop（mem-194/198）

## 10. 每阶段收尾套餐 · type: verify-build

- [x] 10.1 每完成 3–9 任一组：macrobenchmark 相对 2.4，回退 >5% 则不合。交付：数字表 `baselines/group10/perf-table.json` + 降温重测 `baselines/group10/perf-retest-thermal/compare-vs-24.json`。正式对照为 run3（thermal=0、cpuCap 82.1%、电池 31.6°C，与 2.4 同档）；六项均 ≤5%。热态与 run2 档位未对齐，不作 BUILD
- [x] 10.2 每完成 3–9 任一组：lsctl「装机后 5 分钟」+ 相对 2.3 的旋转包。阶段 5.1 / 9.1 必须升级安装。交付：collect 摘要 `baselines/group10/five-minutes.json` + `rotation-compare.json`
- [x] 10.3 每完成 3–9 任一组：更新对应 `.mdc` + architecture-snapshot 文档。BUILD：规则守卫绿

## 11. 版本号与文档 · type: verify-build

- [x] 11.1 版本号更新：仅当 1–10 中必做项完成（6 除外）。写入 `versionCode=14903`、`versionName="1.4.9.03"`。Verify：gradle 现为 14902/1.4.9.02。BUILD：debug/release 产物版本一致
- [x] 11.2 14903 迁移声明：播客进度、端侧模型拆库、导入分派；禁止写「无存储变化」
- [x] 11.3 README 与 UPGRADE 刷新：UPGRADE 新开 1.4.9.03 块，写全七阶段主题（mem-083）。Verify：无重复、与实现一致

## 12. 回归底稿 · type: verify-build

- [x] 12.1 跑通禁降视觉四件套与 `UnifiedDialogWidthRegressionTest`、`SettingsCardRowConventionTest`、`LlmTaskRouterFacadeGuardTest`
- [x] 12.2 写 `manual-qa.md`：旋转包、杀进程五项恢复、开文章/搜索/分流、播客进度升级、导入旧 zip。Verify：表含场景/步骤/期望/证据/状态
