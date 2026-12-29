---
type: Explore Notes
title: Explore — v14807-data-upgrade-podcast-experience
description: Phase 1 探索结论（req-to-deliver）。
tags: [req-to-deliver, explore, phase-1, database-migration, cold-start]
timestamp: 2026-09-01T03:38:00+08:00
change: v14807-data-upgrade-podcast-experience
---

# Explore — v14807-data-upgrade-podcast-experience

版本授权：`1.4.8.06` / `14806` → **`1.4.8.07` / `14807`**。  
交付文档：本 change 必须同步刷新 `README.md` 与 `UPGRADE.md`。  
`graphify_bootstrap: exists` — 使用现有 `graphify-out/graph.json`，未重建。  
`investigator: used` — 图谱查询返回 34 个节点但主要集中在 `UpgradeMigrationManager`，未展开散落的 DataStore、SQLite、Worker 和冷启动链；因此使用本机只读代码调查补齐。

## 一、结论

当前实现不具备“按两个版本之间的数据库差异升级”的能力，实际是：

1. `UpgradeMigrationManager` 用应用 `versionCode` 判断“是否发生过任意升级”。
2. 真升级时执行固定历史清单，只有 `<35` 一处分支按旧版本选择。
3. 各 DataStore、JSON、目录和 SQLite 又各自拥有独立的读时迁移或 `*_done` 键。
4. DCS 展示副本和 packed 向量索引在真升级分支无条件刷新，即使本版本没有相关格式变化。
5. 部分 Worker 只被调度，升级界面未等待真正扫库完成。
6. 任何步骤失败后仍可能写入最新 `last_version_code` 或完成标记，导致后续补迁清单不完整。
7. 升级与首页首帧并行：首页先进入 Compose 树，进度弹窗再覆盖其上。

因此，本 change 不是单纯修百分比，而是要建立从 1.4.8.07 起的统一升级协议：版本窗口负责选任务，数据探针负责判断是否真的需要执行，执行器负责真实进度、失败恢复和成功后清理，冷启动门闩负责完成前不进入首页。

## 二、现有启动与界面时序

### 2.1 当前调用链

```text
LightSpotApp.onCreate
  └─ AppContainer.init
       ├─ app_version.last_version_code 立即写入
       ├─ Feed 冷启动预热
       ├─ 旧 Room lightspot.db 异步迁移
       ├─ Podcast / InferenceHistory 等异步迁移
       ├─ 两份 SQLite 向量库初始化
       └─ MNN 缓存目录异步迁移

MainActivity.onCreate
  ├─ 系统 Splash：keepSplashScreen
  ├─ HomeViewModel.Factory：必要时 runBlocking 等 Feed bootstrap
  └─ setContent → LightSpotApp
       ├─ 协程 A：runMigrationIfNeeded
       └─ 协程 B：首帧后 composeAppContent=true → 首页进树
```

准确锚点：

- `app/src/main/java/com/xmankevin/lightspot/LightSpotApp.kt`：Application 启动并调用 `AppContainer.init`。
- `app/src/main/java/com/xmankevin/lightspot/AppContainer.kt`：`init`、Feed 预热、隐式迁移、MNN 缓存迁移。
- `app/src/main/java/com/xmankevin/lightspot/MainActivity.kt`：`keepSplashScreen`、`composeAppContent`、升级协程和首页进树。
- `app/src/main/java/com/xmankevin/lightspot/ui/screens/HomeViewModel.kt`：`Factory.createHomeViewModel` 在冷启动数据不足时同步等待 Feed。
- `app/src/test/java/com/xmankevin/lightspot/ui/screens/ColdStartTabAndFeedCardGuardTest.kt`：锁定“空壳帧后再进首页树”的冷启动契约。

### 2.2 “已有冷启动中间界面”的真实形态

仓库没有独立的数据库升级页面。现有中间态由两部分组成：

- Android 系统 Splash，由 `keepSplashScreen` 控制。
- Splash 下方的 Compose 空壳 `Surface`，`composeAppContent == false` 时不创建首页。

动态百分比不能直接画在静态系统 Splash 上。合理复用方式是：

1. 启动先保留系统 Splash。
2. 迁移计划就绪后释放系统 Splash。
3. 在现有空壳 `Surface` 内显示冷启动升级内容。
4. 阻塞升级、数据清理和完成标记全部成功后，才把 `composeAppContent` 放行为首页。

这能移除首页之上的 `UnifiedProgressDialog`，同时不改正常首页液态玻璃、按压形变或动效。

## 三、持久化存储与迁移现状

### 3.1 SQLite / 旧 Room

| 存储 | 当前迁移方式 | 问题 |
|---|---|---|
| 旧 Room `lightspot.db` | 文件存在时读取 `article_translation_cache`，合并到译文分片后删除 | 在 `AppContainer` 启动和 B2 路径都可能调用；未纳入统一进度 |
| 主向量库 `filesDir/vector_store.db` | 打开时建表、按 `vec_meta.normalized=1` 归一化；升级时重建 packed | 归一化幂等，但任意真升级都会重建 packed |
| 不感兴趣向量库 | 与主库相同；另有主库复制步骤 | packed 同样无条件重建 |

关键文件：

- `data/prefs/FeedCacheDataStore.kt`
- `data/llm/prevec/SqliteVectorStore.kt`
- `data/llm/prevec/NotInterestedVectorRepository.kt`
- `AppContainer.kt`

### 3.2 DataStore

| 存储 | 迁移入口 | 当前保护 |
|---|---|---|
| Feed 元数据 | 读时 preferences→JSON；整包译文→分片 | 旧键清空代表完成 |
| OnDevice LLM | `ensureMigratedUnlocked()` 顺序执行多个版本迁移 | 各版本独立 done 键，当前相对完整 |
| Image cache | 首次读取时从旧 DataStore 迁文件 | 完成后清空旧存储 |
| Vectorized links | 首次访问时拆 enhanced links | done 键；另有无调用方的 migration 标志 API |
| Inference history | `AppContainer.init` 异步执行三项迁移/裁剪 | 部分有 done 键；详情裁剪每次启动会写 JSON |
| Podcast settings | `AppContainer.init` 异步规范化 | 数据判据幂等，但不在统一版本计划 |
| Topic classification / Favorites summary | 首页或用户动作触发 | 存在完成标记早于真实工作完成的风险 |

### 3.3 JSON / 分片 / 目录

| 存储 | 当前行为 | 问题 |
|---|---|---|
| `feed_cache_items_v2.json` | 旧 preferences 迁入 | 未纳入统一启动进度 |
| `article_block_cache_v2/` | 正文、日程、SVG Worker 批处理 | 升级窗只 schedule，不等待 |
| `article_translations_v2/` | 整包译文迁分片 | 可重试，但无逐项进度 |
| `article_display_copy/` / `feed_display_copy/` | DCS 升级全量遍历 | 已有 formatterVersion / raw 指纹，却仍在真升级时无条件扫 |
| `mnn_data/` | 两处代码竞争迁旧 cacheDir | 重复实现、相同 done 键 |
| `article_summaries_v2/` | 一次性删除 | 清理未纳入真实计划与进度 |
| `on_device_llm_models/` | 旧 GGUF / Main Lite / NPU 目录分散清理 | `app_version` 与主升级版本双轨 |

## 四、固定进度为什么失真

当前 `MigrationState` 只有：

```text
isUpgrading / progress:Int / message
```

缺少：

- 本次计划包含哪些步骤。
- 每一步总量、已完成量和单位。
- 当前步骤 ID、版本来源、目标版本。
- 是否正在清理。
- 失败步骤、是否可重试。
- 每步成功状态和断点。

当前固定进度 `0→10→50→60→70→78→80→82→84→86→88→90→100` 与数据量无关。多个值在同一协程中连续写入，`StateFlow` 和 Compose 只会观察到最后一个快照，所以首个可见状态经常已经是 84% 或 88%。

各子系统已有或可取得的量：

- DCS：Feed 条数 + 文章块条数 + 译文条数。
- packed 索引：两份 `vec_rows` 行数。
- Room→分片：Room 查询结果条数。
- 整包→分片：待迁移 link 数。
- Article/Event/SVG：待检查/待变更 link 数。
- Inference history：记录条数。
- MNN 缓存：文件数或字节数。
- DataStore 固定迁移：步骤数。

但这些执行函数大多没有 `estimateWork()` 或逐项回调。

## 五、版本差异驱动的正确含义

运行时不能可靠地“自动比较两个 APK 的数据库代码差异”。需要从 1.4.8.07 建立显式、可审计的迁移清单：

```text
MigrationStep
  id
  introducedInVersion
  affectedStores
  dependsOn
  inspect()        // 当前设备是否确实有待迁数据
  estimateWork()   // 本次实际工作量
  execute(report)
  cleanup(report)
  completionKey / outputFormatVersion
```

任务入选需要同时满足：

```text
版本窗口命中：
fromVersion < introducedInVersion <= targetVersion

或同版本补迁：
步骤未成功 / 数据探针仍发现遗留状态

并且：
inspect() 确认当前设备确实需要执行
```

这解决三种场景：

- 相邻升级：只挑当前版本新增且实际需要的步骤。
- 跨版本：合并中间所有版本步骤，按依赖顺序执行。
- 跨很多版本：同样建立有序并集；已完成或数据已经是目标格式的步骤跳过。

完全相同的存储应在计划阶段被跳过，不能通过“再全量写一遍但结果相同”冒充无变化。

### 5.1 1.4.8.07 的基线职责

1. 把当前散落的历史迁移收敛为“遗留兼容桥”，通过数据事实检查，不盲跑全部旧任务。
2. 建立单一 `lastAppliedVersionCode` 和逐步完成记录。
3. 从 14807 起，每次存储格式变化必须新增一条显式版本步骤。
4. 保留旧 done 键作为探针或导入依据，确认统一状态落盘后才能清理。
5. 不能把所有设备直接标成 14807 已完成；老用户必须先通过遗留兼容检查。

## 六、失败、原子性与竞态风险

### 6.1 当前高风险

- 真升级分支的任务包在 `runCatching` 内，但 `last_version_code` 在其外无条件写最新版本。
- DCS 刷新失败后仍会写 `dcs_formatter_v2_refreshed`。
- 收藏标签清洗失败后仍会写完成标记。
- `app_version.last_version_code` 在 GGUF 异步清理完成前已推进。
- Feed 预热、Room 导入、DCS 刷新、HomeViewModel 冷启动读盘可以并发。
- MNN 缓存迁移有两个实现，可能同时复制/删除。
- packed rebuild 与首帧后 hydrate 可以重叠。
- 三个 Worker 在首页可交互时继续改文章块。

### 6.2 新体系必须满足

- 只有当前步骤执行和清理成功后才写该步骤完成。
- 只有本次阻塞计划全部成功后才推进 `lastAppliedVersionCode`。
- 步骤失败保留断点和遗留数据，不能提前删除源。
- 清理必须在所有依赖消费者确认迁移成功后执行。
- 迁移计划在冷启动时拥有排他执行权；相关 Feed 预热、HomeViewModel 构造、packed hydrate 和 Worker 不得抢跑。
- 新安装不扫空库、不显示升级界面；直接建立目标基线。
- 降级安装不得错误回写更低版本或破坏高版本数据。

## 七、建议架构边界

```text
ColdStartUpgradeShell
  └─ 只负责显示状态与首页放行

VersionAwareMigrationOrchestrator
  ├─ 读取统一版本状态
  ├─ 从 MigrationRegistry 生成本次计划
  ├─ 聚合真实单位进度
  ├─ 串行执行与恢复
  └─ 全部成功后推进版本

MigrationRegistry
  └─ 按 introducedInVersion + dependsOn 排序

MigrationStep
  ├─ inspect / estimate
  ├─ execute(progress)
  └─ cleanup(progress)

MigrationVersionStore
  └─ lastApplied + step completion + running checkpoint + failure
```

建议目录：

- `core/migration/MigrationStep.kt`
- `core/migration/MigrationRegistry.kt`
- `core/migration/MigrationProgress.kt`
- `core/migration/MigrationVersionStore.kt`
- `core/migration/VersionAwareMigrationOrchestrator.kt`
- `core/migration/steps/`
- `ui/startup/ColdStartUpgradeShell.kt`

`UpgradeMigrationManager` 可保留为兼容 façade，不能继续拥有固定历史清单和写死百分比。

## 八、进度算法建议

### 8.1 计划阶段

1. 生成候选步骤。
2. 每步执行 `inspect()`。
3. 对需要执行的步骤调用 `estimateWork()`。
4. 得到本次固定总单位后再展示 0%。

### 8.2 执行阶段

```text
overall =
  (已完成步骤单位 + 当前步骤已完成单位) /
  本次计划总单位
```

要求：

- 初始状态必须真实发出 0%。
- 进度单调不回退。
- 数据量在执行中发生微调时，总单位只能安全扩容，不能让百分比倒退。
- 清理动作作为独立单位放在对应迁移之后。
- 100% 只在数据写入、校验、清理和状态提交全部成功后发布。
- 进度更新可按 16ms～50ms 聚合，不能每条记录触发整页重组。
- 无任务时不显示升级壳，直接进入首页。

### 8.3 UI 状态

至少需要：

- `Planning`
- `Running(stepName, completedUnits, totalUnits, overallPercent)`
- `Cleaning`
- `Succeeded`
- `Failed(stepName, recoverable, message)`

## 九、冷启动升级界面建议

- 位于首页 Provider/Backdrop/Panel 树之外，不使用 `Dialog`。
- 使用主题背景、应用标识、阶段文案、进度条、百分比和“已处理 X / Y”。
- 用户可见文案走 `DisplayText` 或对应 DCS 展示组件。
- 正常首页的液态玻璃与动画不改变；这里只是首页尚未创建。
- 迁移失败不能静默进入首页。需要明确的重试/退出策略。
- 最短可见时间只作用于确实存在的迁移计划；无迁移不人为延迟冷启动。

## 十、需求分析报告：版本感知数据库升级

### 10.1 问题定义

核心问题不是进度条样式，而是升级任务选择、执行状态与 UI 生命周期没有统一事实来源。固定清单既造成无关全量刷新，也无法证明跨多个版本没有漏迁；首页先显示后迁移进一步引入读写竞态和视觉卡顿。

### 10.2 利益相关方

| 角色 | 诉求 |
|---|---|
| 相邻版本升级用户 | 不为无变化的库等待，不看见假进度 |
| 很久未升级用户 | 中间版本迁移不漏、不乱序，失败可恢复 |
| 新安装用户 | 不扫空库、不出现升级界面 |
| 维护者 | 每次存储变化都有可审计登记，测试可证明版本链正确 |
| 首页与推理模块 | 进入首页时所有阻塞数据结构已经稳定 |

### 10.3 约束

- 目标版本已授权为 1.4.8.07 / 14807。
- 不引入 Haze，不关闭 Backdrop、形变或正常动效来换性能。
- 新升级界面不再使用居中 Dialog。
- 不能删除现有数据后再赌迁移成功。
- DataStore、JSON、目录和 SQLite 都属于本次“数据库升级”治理范围。
- README 与 UPGRADE 必须覆盖本会话全部主题。

### 10.4 风险

| 风险 | 影响 | 应对方向 |
|---|---|---|
| 很老版本首次收敛耗时长 | 冷启动等待明显 | 数据探针先筛选；分批、真实进度、断点 |
| 清理顺序错误 | 数据永久丢失 | 成功校验后清理；依赖图与失败注入测试 |
| 把所有隐式迁移强行阻塞 | 启动时间变长 | 区分“结构兼容必须完成”与“可后台派生数据”；只前者挡首页 |
| 系统 Splash 无法动态显示 | 看不到进度 | Splash 只覆盖计划准备，Compose 冷启动壳显示动态进度 |
| 历史 done 键语义不一致 | 漏迁或重复迁 | 14807 遗留兼容桥逐项探测并导入统一状态 |
| 进度总量估算变化 | 百分比回退 | 计划阶段先定量；运行时只扩容并保持单调 |

### 10.5 产品策略方向

1. **统一版本注册表 + 数据探针 + 冷启动阻塞壳**：覆盖用户全部目标，可审计、可扩展；改造范围最大，但能根治。
2. 只修当前固定百分比：成本低，但跨版本、无差异刷新、失败推进和并发问题都保留，不满足需求。
3. 每个存储继续自治，仅统一 UI：能减少弹窗卡顿，但不能证明跨多个版本正确，也无法统一进度，不满足需求。

建议选择方向 1。

## 十一、历史记忆核对

| 记忆 | 结论 |
|---|---|
| mem-211：DCS formatter 升级须在覆盖安装窗内写完再进首页 | **已核对**。新注册表必须在 formatter 版本变化且存在脏副本时阻塞刷新；无 formatter 变化则不扫。 |
| mem-212：文章/Feed sidecar 生命周期跟 raw 清理联动 | **已核对**。废弃副本清理不能扩大为误删仍有 raw 的 Feed 副本。 |
| mem-214：Feed 标题表合并、冷启动先读落盘标题 | **已核对**。升级门闩完成后才进入正常冷启动标题读取，不在升级期间并发扫表。 |
| mem-007 / mem-090 / mem-091：冷启动 Feed 稳定与跳变问题 | **已核对**。迁移期间不创建首页；完成后维持现有 Feed 冷启动保护契约。 |
| mem-076 / mem-087：禁止为卡顿降低视觉和动效 | **已核对**。通过移除升级 overlay、调整启动编排解决，不改正常视觉质量。 |
| mem-077：统一弹窗宽度 | **不适用目标 UI**。升级 UI 将不再是 Dialog；现有 Dialog 组件本身不改宽度。 |
| mem-058：用户可见文案走 DisplayCopyGateway 包装 | **已核对**。冷启动壳文案使用 DisplayText 等统一入口。 |
| mem-042：禁止擅自回滚 | **已核对**。后续只向前修改。 |
| mem-083：README/UPGRADE 覆盖全部主题 | **已核对**。须记录版本注册表、进度、失败恢复、清理和冷启动壳。 |
| mem-151：禁止并行 Kotlin compile | **已核对**。后续验证单序执行。 |
| mem-182：回归守卫须有 memory 或规格依据 | **已核对**。新版本窗口、失败不推进、无差异不写和冷启动门闩将写入规格后再加守卫。 |
| mem-180 / mem-181 / mem-188：流程与记忆门禁 | **已核对**。本轮未发现同 scene 矛盾。 |

## 十二、建议测试矩阵

### 版本选择

- 新安装 `0→14807`：不扫库、不显示升级壳，建立基线。
- 相邻 `14806→14807`：只执行 14807 引入且探针命中的步骤。
- 跨版本 `14803→14807`：按顺序执行 14804～14807 的相关步骤。
- 很老版本 `34→14807`：遗留兼容桥补齐必要步骤，已是目标格式的存储不写。
- 同版本补迁：只重试失败/残留步骤。
- 降级安装：不回退统一版本状态、不破坏高版本数据。

### 进度

- 有任务时第一帧为 0%，单调增长到 100%。
- 总量按真实条数；清理纳入总量。
- 快速连续步骤也不能首帧跳到 80%。
- 失败不能发布 100%。
- 大库进度更新不会触发逐条整页重组。

### 无差异不写

- DCS formatterVersion 与指纹均命中：文件 mtime 和内容不变。
- packed 格式、维度、行数和快照校验命中：不重建。
- 已完成 Worker 且无待升级 block：不扫描写回。
- Inference history 无旧字段：不重写 JSON。

### 失败恢复与清理

- 每个步骤注入失败：不推进全局版本、不写该步完成。
- 源数据在目标校验通过前不删除。
- 重启后从完成步骤或批次断点继续。
- 全部步骤成功后才删除旧数据库、字段、键、目录和临时状态。

### 冷启动

- 升级期间首页、Panel、Dialog、packed hydrate 不进树/不启动。
- 完成后只放行一次首页。
- 无迁移时保持现有冷启动速度。
- 失败时显示恢复入口，不静默进入首页。
- 保留现有 ANR、液态玻璃、按压形变和冷启动 Feed 守卫。

## 十三、预计修改与新增路径

探索阶段不自动写 proposal/design/spec/tasks。进入后续立项阶段后，预计涉及：

- `app/src/main/java/com/xmankevin/lightspot/util/UpgradeMigrationManager.kt`
- `app/src/main/java/com/xmankevin/lightspot/MainActivity.kt`
- `app/src/main/java/com/xmankevin/lightspot/AppContainer.kt`
- `app/src/main/java/com/xmankevin/lightspot/core/migration/`
- `app/src/main/java/com/xmankevin/lightspot/core/migration/steps/`
- `app/src/main/java/com/xmankevin/lightspot/ui/startup/ColdStartUpgradeShell.kt`
- `app/src/main/java/com/xmankevin/lightspot/data/prefs/FeedCacheDataStore.kt`
- `app/src/main/java/com/xmankevin/lightspot/data/feed/FeedDisplayCopySidecarSync.kt`
- `app/src/main/java/com/xmankevin/lightspot/data/llm/prevec/SqliteVectorStore.kt`
- `app/src/main/java/com/xmankevin/lightspot/data/migration/*MigrationWorker.kt`
- `app/src/main/java/com/xmankevin/lightspot/data/prefs/OnDeviceLlmDataStore.kt`
- 相关 JVM 单元测试和源码守卫
- `app/build.gradle.kts`
- `README.md`
- `UPGRADE.md`

## 十四、待确认问题

1. **失败界面行为**：升级失败后，是留在冷启动升级界面提供“重试/退出”，还是自动重试若干次后只提供退出？建议提供一次自动重试，再显示“重试/退出”。
2. **耗时派生数据是否挡首页**：正文/日程/SVG 转换会随缓存量增长。用户要求“所有这些阶段完成后再进入首页”，按字面应全部阻塞；但这可能让很老版本首次启动等待较长。建议仅“读取兼容必须完成、旧数据会被新代码误读”的结构迁移阻塞；可以从现有数据重新生成、且新代码能安全 lazy 处理的派生缓存登记为非阻塞任务，不计入阻塞升级的 100%。
3. **动态升级壳形式**：建议系统 Splash 只保留到计划生成完成，随后切到 Compose 冷启动升级壳显示动态进度；这是现有平台限制下唯一能显示实时百分比的做法。

本阶段不写方案文件；上述内容只保存在 `explore-notes.md`，等待用户决策后进入需求漏洞检查。

## 十五、STOP_1 用户决策

- 升级失败：自动重试一次；仍失败则显示“重试”和“退出”。
- 首页放行：所有登记的数据库升级、缓存刷新和清理全部完成后，才进入首页。
- 冷启动界面：不把系统启动画面作为产品可见的等待界面；应用每次冷启动都显示自定义启动画面，需要数据库升级时在该画面中显示升级文案和实时进度。
- 产品形态：Android 原生手机 App。
- 下一阶段：进入需求漏洞检查。

平台约束待下一阶段处理：Android 12 及以上系统启动画面由系统强制提供，不能真正删除；目标应解释为不延长系统画面、尽快无缝切到应用自定义冷启动画面，且所有冷启动都经过该自定义画面。

## 十六、新增范围：播客播放进度与端侧 TTS 音频编排

用户在 STOP_2 修订期间将以下内容并入 1.4.8.07：

1. 修复播客卡片和播客全页面播放进度条不按当前位置/总时长推进。
2. 修复全页面点击字幕跳转播放后，进度条仍停在最左侧。
3. 修复手动/自动上一首、下一首后，不按新播客记忆位置和总时长刷新。
4. 端侧系统 TTS 生成的 ARTICLE / DAILY / TOPIC 播客使用不同片头。
5. 三类端侧系统 TTS 播客在正文播报期间使用不同背景音乐。
6. 个性化设置页用 UnifiedCard + UnifiedSlider 调节语音与背景音乐比例。

该范围与数据库升级存在直接交点：新增播客设置键、配置导入导出字段、音频资产版本和历史默认值必须登记为 14807 存储差异，不得继续在 `AppContainer` 中另起隐式迁移。

`graphify` 两轮查询结果：

- 播放进度查询未收敛到代码，只命中 UPGRADE 与历史总结；改用本机只读调查。
- TTS 查询定位到 `PodcastSettingsDataStore` 和配置导入导出，但未展开播放器与 PCM 管线；改用本机只读调查。

`investigator: used` — 两路本机只读调查分别覆盖播放器状态链和 TTS 音频生成链。

## 十七、播客播放进度根因

### 17.1 唯一播放状态没有完整同步

`data/podcast/PodcastPlaybackController.kt` 的 `PlaybackState` 包含：

- `currentPodcastId`
- `currentPositionMs`
- `totalDurationMs`
- `isPlaying`
- `isBuffering`
- `playbackSpeed`
- 自动续播倒计时

但 `updateState()` 只同步播放状态、当前 ID、总时长、缓冲和倍速，**没有同步 `MediaController.currentPosition`**。

当前位置只由 400ms 轮询更新，而轮询只在 `isPlaying == true` 时运行。后果：

- 暂停时，卡片不能稳定显示暂停点。
- seek、READY、媒体切换等离散事件若没有进入播放轮询，状态仍是旧值或 0。
- `duration == C.TIME_UNSET` 被 `coerceAtLeast(0)` 压成 0；若条目自身也没有 `audioDurationMs`，UI 分母为 0，滑块恒等于 0。
- `seekToOrLoad` 在 MediaController 尚未连接时直接 return，字幕跳转可静默失效。

### 17.2 列表性能优化把当前暂停播客换成全零状态

`PodcastScreen.kt`：

```text
useLivePlayback =
  当前条目 &&
  (正在播放 || 正在自动续播倒计时)
```

不满足时传 `PodcastListIdlePlaybackState`，其中进度为 0。当前播客一旦暂停、缓冲或刚完成 seek，就可能回到最左侧。

`LightSpotHomeTabPagerLayers.kt` 又构造了一个故意不依赖 `currentPositionMs` 的 `podcastPlaybackTransport`。切歌前保存旧曲进度时读取该快照，可能把旧曲记忆位置写成 0 或过期值。

### 17.3 切歌路径绕过记忆进度

- `seekToNextMediaItemIfAvailable()` / `seekToPreviousMediaItemIfAvailable()` 只调用 Media3 切换，不刷新 position/duration。
- 队列内切换成功时不会经过 `playPodcastWithProgress`，所以不读取新播客的 `lastPlaybackPositionMs`。
- 自动续播明确对新曲 `seekTo(0L)`，不读取新曲记忆位置。
- `onMediaItemTransition` 只调用缺 position 的 `updateState()`。

这解释了手动切歌、自动切歌、字幕定位和普通播放四个场景为何都可能卡在最左侧。

### 17.4 UI 本身的比例公式不是主根因

`UnifiedPodcastCard.kt` 与 `PodcastFullScreen.kt` 都按：

```text
progress = currentMs / totalMs
```

计算，并已使用 `UnifiedSlider`。问题在上游 `currentMs`/`totalMs` 为空、过期或被全零快照替换，而不是滑块绘制公式。

### 17.5 修复边界

播放状态应以 `PodcastPlaybackController` 为唯一事实源：

- 播放中继续按节流频率发布 position。
- seek、暂停、READY、媒体切换、恢复记忆位置时立即发布 position + duration。
- 当前播客即使暂停也必须向卡片和全页面提供真实状态。
- 非当前卡片是否显示各自持久化进度仍需用户确认。
- 所有手动/自动切歌必须走同一“保存旧曲 → 载入新曲 → 应用新曲记忆位置 → 更新状态”契约。
- 未连接时的 seek 不能静默丢失。

## 十八、端侧 TTS 音频生成现状

### 18.1 类型与生成入口

已有 `PodcastType.ARTICLE / DAILY / TOPIC`，三类当前只在以下方面有差异：

- 素材选择。
- LLM 任务类型。
- 播客脚本字数档位。

系统 TTS 路径包含：

- 云端写稿 + Android 系统 TTS。
- 端侧模型写稿 + Android 系统 TTS。

纯云端火山双人播客不属于本次类型片头/BGM范围。

### 18.2 当前片头

`util/PodcastIntroBed.kt` 只读取一个 `R.raw.podcast_intro_bed`：

- 16 kHz、单声道 PCM16 WAV。
- 约 4 秒。
- 必要时重采样到 24 kHz。
- 尾部 350ms 渐弱。
- 作为第一块 PCM 顺序拼在 TTS 之前。

三类播客目前完全共用这一个片头。

### 18.3 当前正文编码

`PodcastService.encodeSystemTtsToM4a()`：

```text
片头 PCM
  → TTS 分段 PCM Channel
  → StreamingM4aEncoder
  → filesDir/podcasts/{id}.m4a
```

当前没有：

- PCM 音轨混音。
- 背景音乐循环。
- 语音触发的自动压低。
- 混音限幅。
- LUFS 归一化。
- 三类音频资产选择。

播放期已有的 `fadeVolumeTo` / `crossfadeAround` 只服务上一首/下一首，不能替代生成期背景音乐混音。

### 18.4 字幕时间轴影响

字幕定位依赖：

- `preRoundAudioBytes`：正文前片头字节。
- `rounds[].audioByteSize`：每段 TTS PCM 字节。
- 总音频时长。

背景音乐若只与 TTS PCM 同长度混合，不额外增加时长，现有 round 字节时间轴可以保持。三类片头长度不同则必须把实际片头 PCM 字节写入 `preRoundAudioBytes`。任何额外尾奏、跨段过渡或补齐循环都可能使字幕映射漂移。

## 十九、行业参考与原创边界

只参考节目结构和声音属性，不复制第三方主题曲、旋律、音色采样或节目音频。

公开官方信息：

- NPR `Up First`：每日三条核心新闻，约 10 分钟，强调快速、清晰、晨间信息效率。
- NYT `The Daily`：约 20 分钟单主题深挖；官方说明主题常按单集情绪调整不同 stem/编排。
- BBC `Global News Podcast`：约 26～30 分钟、多条国际新闻与分析，工作日高频更新。
- Apple Podcasts 官方建议：整体约 `-16 dB LKFS ±1 dB`，true peak 不高于 `-1 dBFS`，并要求在编码前完成音量处理。

可提炼的原创方向：

| 类型 | 片头属性 | 正文背景音乐属性 |
|---|---|---|
| 每日 | 短、明确、节奏清晰、新闻提示感，快速进入正文 | 稳定低密度脉冲，突出信息效率，不制造紧张误导 |
| 文章 | 温暖、克制、叙事感，给长文进入空间 | 稀疏铺底、低频和中频让位人声，避免持续抢注意力 |
| 话题 | 探索感、现代、轻变化，体现主题讨论 | 柔和循环、略高流动性，但不使用强旋律干扰内容 |

三套片头和三套背景音乐必须是 LightSpot 原创、本地生成或拥有明确商业使用授权的资产；当前仓库中的旧 WAV 未发现许可证说明，须补齐资产来源记录。

## 二十、背景音乐音量控制的产品边界

个性化设置页已有统一范本：

- `TrackCrossfadeDurationSettingCard`
- `UnifiedCard`
- `UnifiedCardRow`
- `UnifiedIntSlider`
- `PodcastPersonalizationScreen`

新增卡片可复用相同结构，不能直接使用 Material Slider。

但以下仍需用户确认：

1. 一个全局背景音乐比例，还是每日/文章/话题分别设置。
2. 滑块是否允许 0（完全关闭背景音乐）。
3. 比例是固定增益，还是“用户设置上限 + 语音期间自动压低”。行业实践更偏向后者，以保证人声可懂度。
4. 设置只影响之后新生成的播客，还是也要求重新处理已有播客。当前 BGM 烘焙进 M4A 时，旧播客不能无损即时调整。
5. 背景音乐是否贯穿全部 TTS 正文，还是只在段落转场与重点段出现。用户原文倾向贯穿正文。

## 二十一、14807 存储差异登记

涉及：

- `podcast_settings` 新增背景音乐比例设置。
- `ExportedPodcastSettings` 新增可选导入导出字段。
- 三类片头/BGM资产版本。
- 如需记录生成时的混音配置，`PodcastEntry` 增加音频配置版本或资产版本字段。

DataStore Preferences 没有固定列 schema；缺键可以由默认值解释，因此“新增键”不一定需要写全库。但 14807 版本账本仍必须登记：

- 存储发生了什么变化。
- 旧数据缺字段如何读取。
- 是否需要实际写回。
- 配置导入旧包如何兼容。
- 哪些旧音频不重新生成。

若用户要求已有播客也更新 BGM，则会变成大规模音频再编码任务，必须进入冷启动升级计划和真实进度；当前需求尚未明确。

## 二十二、新增范围测试矩阵

### 播放进度

- 播放中卡片和全页面按 400ms 状态节流持续推进。
- 暂停后停在当前位置，不归零。
- 字幕点击后 position、时间标签、字幕高亮和滑块同步跳转。
- 播放器未连接时点击字幕，操作不丢失。
- 手动上一首/下一首读取新曲记忆位置。
- 自动续播读取新曲记忆位置。
- duration 未就绪时使用条目时长；READY 后切换到播放器真实时长。
- 杀进程恢复后按记忆位置启动，UI 同步。
- 横竖屏和文章内播客入口行为一致。

### 音频编排

- 三种 PodcastType 选择正确片头和 BGM。
- 片头重采样、尾部淡出和 `preRoundAudioBytes` 正确。
- BGM 循环跨 chunk 无断点。
- TTS+BGM 混音无 Int16 削波，峰值与响度合规。
- BGM 关闭/最小/最大比例下人声均可懂。
- 流式 AAC 失败后的批量回退使用同一混音结果。
- 取消生成后删除 spool 和半成品 M4A。
- 字幕 round 时间轴不因 BGM 漂移。
- 配置导入、导出、旧包缺字段和 14807 版本登记。
- UI 使用 UnifiedCard + UnifiedSlider，符合 SettingsCardRow 规范。

## 二十三、历史记忆增量核对

| 记忆 | 结论 |
|---|---|
| mem-107 播客文章横竖屏共用 LazyListState | **已核对**。播放进度修复不得借机改文章滚动状态。 |
| mem-189 播客主列表统一滚动入口 | **已核对**。卡片状态修复不得分叉新的滚动会话。 |
| mem-076 / mem-141 禁降视觉 | **已核对**。不能通过拆 UnifiedSlider 液态轨道或禁用动画换重组性能。 |
| mem-010 禁缩短 LLM 输入换性能 | **已核对**。BGM 混音和编码负载不得通过缩短播客素材或脚本规避。 |
| mem-034 / mem-062 / mem-132 | **不适用主路径但已读取**。不改 Embedding 争用、预向量化看门狗或 LLM mmap。 |
| mem-223 ColorOS 息屏可冻结进程 | **已核对**。端侧 TTS/BGM生成不能承诺息屏下一定持续。 |
| mem-185 Live crossfade | **不适用**。本次是音频曲目与 PCM 混音，不改实况封面。 |
| Apple Podcasts 官方响度要求 | **新增外部验收依据**。只用于原创音频质量，不复制第三方内容。 |

## 二十四、新增范围待确认

1. 非当前播客卡片是否显示自己的记忆播放进度。建议显示，符合播客“继续收听”习惯。
2. 背景音乐比例是一项全局设置，还是三类分别设置。建议一项全局比例，三套资产先做响度归一，降低设置复杂度。
3. 是否允许比例为 0，关闭背景音乐。建议允许。
4. 是否采用“用户比例作为上限，语音期间自动压低背景音乐”。建议采用，避免静态比例掩盖人声。
5. 设置是否只影响后续新生成的端侧系统 TTS 播客。建议只影响新生成；旧播客不在冷启动时重编码。
6. 背景音乐是否贯穿整段 TTS 正文。用户原文倾向是；建议全程低密度循环，并在语音下自动压低。
7. 三类音频资产采用本地原创程序化生成，还是等待用户提供已授权专业素材。当前无本地授权素材路径；建议本地生成原创初版，并保留可替换资产映射。
8. 当前 change 名只反映数据库迁移，是否改为覆盖“数据库升级 + 播客体验”的综合名称。

上述新增范围使原 STOP_1 / STOP_2 结论失效；须重新经过探索决策和需求挑刺。

## 二十五、第二轮 STOP_1 用户决策

### 播放进度

- 非当前播客卡片不显示记忆位置。
- 只有播客开始播放时才加载并显示其记忆进度。
- 是否使用记忆位置受已有“进度记忆”开关控制：
  - 开：播放、字幕跳转后的持久化、手动切歌、自动切歌均使用各播客记忆位置。
  - 关：新播放或切换到的播客从 0 开始，不写入记忆位置。
- 当前正在播放或暂停的播客卡片与全页面必须显示同一个 Controller 实时进度；暂停不能归零。

### 片头

- 三类新片头只影响以后新生成的端侧系统 TTS 播客。
- 片头始终存在，不受背景音乐滑块控制，不可关闭。
- 旧播客音频文件不重编码、不替换旧片头。

### 背景音乐

- 三类 BGM 共用一个全局音量比例。
- 滑块允许 0；0 只关闭正文 BGM，不关闭片头。
- 人声始终按当前系统媒体音量的 100% 播放。
- BGM 音量等于当前系统媒体音量 × 个性化设置百分比。
- 不做“说话时额外自动压低”；用户百分比就是实时播放比例。
- BGM 在整段播客正文期间循环播放。
- BGM 不烘焙进 M4A，而是播放时动态叠加：
  - 设置变化立即作用于正在播放的端侧系统 TTS 播客。
  - 设置变化作用于所有历史端侧系统 TTS 播客。
  - 后续版本替换 BGM 资源后，旧播客也使用新资源。
- 三类片头和 BGM先在本机生成原创初版，并保留未来替换专业授权素材的映射能力。

该决策推翻前一轮“BGM 烘焙进新生成 M4A”的探索假设。目标架构必须是播放期双音轨/混音层，而非生成期 PCM 混音。

### 动态 BGM 新技术事实

当前 `PodcastPlaybackService` 只拥有一个 `ExoPlayer + MediaSession`，`PodcastPlaybackController` 只控制主 Player；没有第二音轨、自定义 Session 命令或 BGM 状态。

实时 BGM 要求至少处理：

- 主音频 play/pause/stop/seek 与 BGM 同步。
- 手动/自动切歌时按新 `PodcastType` 换 BGM。
- 字幕 seek 不要求 BGM seek 到同一绝对位置，但循环相位行为必须稳定。
- 播放倍速变化时，BGM是否跟随倍速尚未决；默认不能代选。
- 耳机拔出、音频焦点丢失、来电暂停和后台播放时，两条音轨必须一起停/恢复。
- 主曲淡入淡出时 BGM如何跟随尚未决。
- 双播放器同时占用音频焦点可能产生竞争；单 Player 又无法直接给独立 BGM 音量。
- 旧 `PodcastEntry` 没有明确记录“系统 TTS / 火山云 TTS / 双人云端”的音频来源；仅凭 `.m4a` + `SINGLE_NARRATE` 推断存在误判风险。14807 需要来源字段和历史推断/兼容规则。

### 启动画面

用户继续以微信、哔哩哔哩、微博的可见体验为验收参照：冷启动后直接感知为本应用启动页。技术规格不得向用户暴露“系统层/应用层”割裂；实现内部仍须遵守 Android 强制 SplashScreen，但两层必须视觉一致、过渡不可辨。

### change 名

用户确认改为覆盖数据库与播客的综合名称：

- slug：`v14807-data-upgrade-podcast-experience`
- 可读名：`1.4.8.07 数据升级与播客体验`

### 下一阶段

用户确认重新进入完整需求挑刺。新的 critic 必须覆盖：

- 原数据库升级 C1～C10，其中 C2～C10 继续保持“写方案前必须解决”。
- 播放进度单一事实源、记忆开关和所有切歌入口。
- 播放期动态 BGM 的音频焦点、同步、倍速、淡入淡出、旧播客来源识别和实时设置。
- 原创资产质量、授权记录和响度验收。
