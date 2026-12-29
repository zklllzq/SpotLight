# version-aware-data-migration Specification

## Purpose
定义 LightSpot 从 1.4.8.07 起对所有持久化存储进行版本差异登记、按需升级、真实进度、失败恢复与安全清理的统一行为契约。

## Requirements

### Requirement: Every release declares storage changes

从 1.4.8.07 起，每个应用版本 MUST 明确声明该版本涉及的持久化存储变化；若没有变化，也 MUST 显式声明“无存储变化”。声明 MUST 覆盖 SQLite、DataStore、JSON/分片文件、目录结构、派生索引和废弃数据清理。

#### Scenario: Release has no storage change
- **WHEN** 新版本没有新增、删除或修改任何持久化格式
- **THEN** 该版本 MUST 存在“无存储变化”声明
- **AND** 升级计划 MUST NOT 因应用版本变化而刷新任一未变化存储

#### Scenario: Release changes one store
- **WHEN** 新版本只修改播客设置存储
- **THEN** 声明 MUST 只列出播客设置及其依赖
- **AND** 与该变化无关的 DCS、向量库和 Feed 存储 MUST NOT 被刷新

### Requirement: Migration plan uses version window and data facts

升级计划 MUST 同时依据来源版本、目标版本和当前设备的数据事实选择步骤。来源版本早于14807时 MUST 先执行一次遗留兼容基线，不得伪造14807以前不存在的逐版差异账本；来源版本不早于14807时，跨版本升级 MUST 按依赖顺序合并所有中间版本声明。已经完成或已经是目标格式的步骤 MUST 跳过。

#### Scenario: Adjacent upgrade
- **WHEN** 用户从 14806 升级到 14807
- **THEN** 计划 MUST 只考虑 14807 引入的步骤和仍未完成的遗留步骤

#### Scenario: Multi-version upgrade
- **WHEN** 用户从 14803 升级到 14807
- **THEN** 计划 MUST 执行一次14807遗留兼容基线
- **AND** MUST NOT 声称逐版重放14804、14805、14806的差异声明

#### Scenario: Multi-version upgrade after registry baseline
- **WHEN** 用户从14807升级到后续跨多个版本的目标版本
- **THEN** 计划 MUST 按顺序合并14807以后各中间版本声明
- **AND** 同一幂等步骤 MUST NOT 重复执行

#### Scenario: Same-version recovery
- **WHEN** 应用版本未变化但上次某一步失败或仍有遗留源数据
- **THEN** 系统 MUST 只重试未完成步骤

### Requirement: Unchanged stores are not rewritten

计划检查 MUST 优先使用轻量格式版本、完成标记、行数、指纹或文件存在性判据。判定为目标格式且内容一致的存储 MUST NOT 执行全量写回、索引重建或修改文件时间。

#### Scenario: Packed index is valid
- **WHEN** packed 格式、维度、行数和快照校验均与当前向量行一致
- **THEN** 系统 MUST NOT 重建 packed 索引

#### Scenario: Display sidecars are current
- **WHEN** formatter/schema 版本未变化且 sidecar 指纹有效
- **THEN** 系统 MUST NOT 全量重写 DCS sidecar

### Requirement: 14807 establishes a legacy compatibility baseline

14807 MUST 对更早版本可能存在的旧 Room、旧 DataStore 键、JSON/分片、向量库、DCS、MNN 缓存目录和文章 MigrationWorker 状态进行兼容检查。兼容检查 MUST 依据实际遗留数据执行，MUST NOT 无条件重放整份历史清单。

#### Scenario: Very old install already has target data
- **WHEN** 很老版本用户的数据已经由读时迁移达到目标格式
- **THEN** 14807 基线 MUST 识别并跳过对应写操作

#### Scenario: Legacy Room file remains
- **WHEN** 设备仍存在可读取的旧 `lightspot.db`
- **THEN** 兼容基线 MUST 在删除旧库前完成目标数据写入和校验

### Requirement: Migration progress reflects the current plan

有升级任务时，进度 MUST 从 0% 开始，覆盖计划检查、数据升级、校验、清理和最终状态提交，并单调到 100%。界面 MUST 显示当前阶段及可量化的已处理量/总量。100% MUST 仅在全部登记工作成功后出现。

#### Scenario: Large data migration
- **WHEN** 当前计划包含 N 条待处理记录
- **THEN** 进度 MUST 根据本次计划的实际工作单位推进
- **AND** MUST NOT 从历史固定的 80% 以上开始

#### Scenario: Work estimate expands
- **WHEN** 执行中发现实际总量高于计划值
- **THEN** 已显示百分比 MUST NOT 回退
- **AND** 总量调整 MUST 保持后续进度单调

#### Scenario: No migration work
- **WHEN** 所有候选步骤均被数据探针跳过
- **THEN** 系统 MUST NOT 显示数据库升级进度
- **AND** MUST NOT 为凑进度人为延迟启动

### Requirement: Completion state is committed only after success

每一步 MUST 分别记录执行、校验和清理阶段。所有步骤的目标数据均验证成功后，系统才可进入统一破坏性清理屏障；各步完成标记和全局已应用版本 MUST 在对应清理及最终提交成功后推进。任何失败 MUST 保留足够状态供下次恢复，MUST NOT 用最新版本号掩盖部分失败。

#### Scenario: Step fails after partial output
- **WHEN** 某一步写入部分目标数据后失败
- **THEN** 该步 MUST 保持未完成或可恢复状态
- **AND** 全局版本 MUST NOT 推进

#### Scenario: Retry is idempotent
- **WHEN** 失败步骤自动或手动重试
- **THEN** 已提交输出 MUST 被识别
- **AND** 重试 MUST NOT 复制数据或破坏已完成步骤

### Requirement: Migration state is integrity-checked

迁移状态 MUST 包含状态格式版本、manifest指纹、step schema版本和完整性校验，并使用可恢复的双代原子快照。读取到截断、字段缺失、校验失败或不兼容checkpoint时，系统 MUST fail closed并根据storage catalog重新检查实际数据；损坏状态 MUST NOT 直接授权破坏性清理或首页放行。

#### Scenario: Latest state snapshot is corrupt
- **WHEN** 最新迁移状态快照截断或完整性校验失败
- **THEN** 系统 MUST 尝试读取上一代有效快照
- **AND** MUST NOT 根据损坏快照进入清理

#### Scenario: Snapshot has trailing serializer whitespace
- **WHEN** 持久化快照被 XML/序列化层在末尾追加空白
- **THEN** 系统 MUST 仍能通过完整性校验并读取 lastApplied 与完成步骤
- **AND** MUST NOT 把账本当成空账本重跑遗留基线

#### Scenario: Both state snapshots are invalid
- **WHEN** 两代迁移状态均无效
- **THEN** 系统 MUST 从完整storage catalog重建只读检查结果
- **AND** MUST 尝试读取单行水印中的 lastApplied 与完成步骤以恢复版本窗口
- **AND** 在真实目标数据重新验证前 MUST NOT 删除源或推进版本

#### Scenario: Checkpoint schema is incompatible
- **WHEN** 当前代码无法理解持久化checkpoint或manifest指纹不匹配
- **THEN** 系统 MUST 显式升级checkpoint或停止并报告不可恢复状态
- **AND** MUST NOT 猜测旧游标含义继续写入

### Requirement: Migration execution is single-flight

同一应用进程在任一时刻 MUST 只有一个迁移执行者和一个实际存储写入者。旋转、重复 `onCreate` 或多个调用方重复请求时 MUST join同一运行，不得重复执行步骤。进程恢复 MUST 通过持久化运行编号和checkpoint识别前次运行。检测到停滞后，系统 MUST 在确认旧执行者已终止或到达可取消批次边界后才能自动重试；无法确认时 MUST fail closed，MUST NOT 启动第二个写入者。

#### Scenario: Duplicate migration request
- **WHEN** 同一目标版本的迁移正在运行且第二个调用方再次请求启动
- **THEN** 第二个调用方 MUST 等待同一运行结果
- **AND** MUST NOT 创建第二个执行者

#### Scenario: Joining observer is cancelled
- **WHEN** 等待共享迁移结果的Activity或Composable被销毁
- **THEN** 仅该观察者 MUST 停止等待
- **AND** 进程级迁移执行 MUST 继续

#### Scenario: Installed target changes during an unfinished migration
- **WHEN** 未完成迁移的持久化manifest指纹或targetVersion与当前安装包不一致
- **THEN** 系统 MUST 重新规划兼容的版本窗口或明确拒绝不兼容checkpoint
- **AND** MUST NOT 让两个目标版本并发执行

#### Scenario: Process restarts during migration
- **WHEN** 进程在某一步中断后重新启动
- **THEN** 新执行者 MUST 使用新的运行编号接管持久化checkpoint
- **AND** 旧运行编号的迟到回调 MUST NOT 提交状态

#### Scenario: Stalled writer does not acknowledge cancellation
- **WHEN** 系统判定某步骤停滞但旧执行者未确认终止或安全让出写入权
- **THEN** 自动重试 MUST NOT 启动第二个实际存储写入者
- **AND** 启动界面 MUST 提示用户安全退出或重启应用

#### Scenario: Stalled writer reaches cancellable boundary
- **WHEN** 旧执行者在原子批次边界确认停止并释放写入权
- **THEN** 系统 MUST 从持久化checkpoint自动重试一次

### Requirement: Cleanup occurs after dependent validation

废弃数据库、表、字段、旧键、旧目录和临时数据 MUST 在本次计划的所有目标数据验证成功后统一清理。进入清理前 MUST 做磁盘空间预检；可移动文件 MUST 先同盘隔离，数据库结构清理 MUST 使用其存储支持的可恢复/事务边界。清理状态 MUST 区分 PREPARED、ITEM_DONE、VALIDATED、TERMINAL_COMMITTED；隔离区 MUST 在终态提交成功后作为可重试垃圾回收，MUST NOT 在最终提交前先删除恢复依据。清理 MUST 纳入升级进度。清理失败 MUST NOT 被静默标记为全部完成。

#### Scenario: Source cleanup waits for validation
- **WHEN** 本次计划中任一目标存储尚未验证成功
- **THEN** 旧源数据 MUST 保留

#### Scenario: Cleanup barrier prepares recovery
- **WHEN** 所有目标存储均验证成功且即将开始破坏性清理
- **THEN** 系统 MUST 完成空间预检并持久化清理游标
- **AND** 可移动旧文件 MUST 先进入同文件系统隔离区

#### Scenario: Cleanup fails
- **WHEN** 数据已升级但废弃源删除失败
- **THEN** 当前步骤 MUST 报告清理失败
- **AND** 下次启动 MUST 可单独重试清理

#### Scenario: Process dies before terminal commit
- **WHEN** 清理项已完成并验证，但进程在终态提交前中断
- **THEN** 恢复流程 MUST 从持久化清理游标识别已完成的破坏性动作
- **AND** MUST NOT 重放这些动作或丢失隔离区恢复依据

#### Scenario: Terminal commit succeeds before quarantine GC
- **WHEN** 所有清理已验证且终态提交成功
- **THEN** 全局版本和完成步骤 MUST 已持久化
- **AND** 隔离区删除 MAY 作为可重试垃圾回收执行

#### Scenario: Quarantine GC fails after terminal commit
- **WHEN** 终态已经提交但隔离区回收失败
- **THEN** 已完成迁移 MUST NOT 回退或重跑
- **AND** 后续启动 MUST 可单独重试垃圾回收

### Requirement: Blocking migrations finish before home

用户已登记的升级、缓存刷新和清理步骤 MUST 全部完成后才允许首页可达。升级执行期间，与相关存储冲突的预热、读时迁移、索引 hydrate、业务 Service 和后台 Worker MUST NOT 抢跑。该门禁 MUST 覆盖 Application 启动代码、进程/Activity 生命周期回调、所有 Scheduler、Service恢复和 AppContainer；迁移所需基础存储的构造 MUST 无启动副作用。

#### Scenario: Migration is running
- **WHEN** 任一登记步骤处于计划、执行、校验、清理或提交状态
- **THEN** 首页 MUST NOT 被创建或显示

#### Scenario: Migration succeeds
- **WHEN** 所有登记步骤提交成功
- **THEN** 首页 MAY 被创建一次
- **AND** 后台维护任务 MAY 在此后启动

#### Scenario: Service is restored before startup gate
- **WHEN** 系统在迁移完成前恢复播客播放 Service
- **THEN** Service MUST 等待同一 StartupGate
- **AND** MUST NOT 启动首页运行时或触发读时迁移

#### Scenario: Application startup before migration completes
- **WHEN** Application 已创建但迁移尚未完成
- **THEN** 缓存清理、文章自动缓存、TTS检测、Feed刷新、运行时恢复和其它业务调度 MUST NOT 启动
- **AND** 只允许构造无副作用的基础存储与迁移依赖

#### Scenario: Lifecycle callback arrives during migration
- **WHEN** 进程或Activity生命周期回调在迁移期间到达
- **THEN** 回调 MUST 观察同一StartupGate
- **AND** MUST NOT 旁路启动DeferredRuntime或修改迁移涉及的存储

### Requirement: Migration failure supports bounded recovery

迁移错误 MUST 分类为 RECOVERABLE、PERMANENT、STALL 或 INSUFFICIENT_SPACE。RECOVERABLE 首次失败 MUST 自动重试一次；STALL仅在旧写入者确认安全停止并释放lease后 MUST 自动重试一次。PERMANENT、INSUFFICIENT_SPACE和写入者状态不确定的STALL MUST 不自动重试。无进度卡死、存储不足和不可恢复错误 MUST 被识别，MUST NOT 无限停留在“升级中”或重复执行无意义写入。

#### Scenario: First attempt fails
- **WHEN** 某一步首次返回可重试失败
- **THEN** 系统 MUST 自动重试该未完成步骤一次

#### Scenario: Retry also fails
- **WHEN** 自动重试仍失败
- **THEN** 系统 MUST 显示失败步骤和“重试”“退出”
- **AND** MUST NOT 进入首页

#### Scenario: Stall cannot be safely cancelled
- **WHEN** 停滞步骤无法确认已停止写入
- **THEN** 系统 MUST NOT 在当前进程内自动或手动启动第二份迁移
- **AND** 用户 MUST 获得安全退出或重启提示

#### Scenario: Insufficient space fails before source mutation
- **WHEN** 预检发现可用空间不足以完成目标写入和隔离
- **THEN** 系统 MUST 分类为INSUFFICIENT_SPACE并停止
- **AND** 源数据 MUST 保持未修改

#### Scenario: Permanent failure is not retried
- **WHEN** 错误被分类为PERMANENT
- **THEN** 系统 MUST 不自动重试
- **AND** MUST 保留诊断与恢复状态

### Requirement: Migration diagnostics are structured, bounded, and private

迁移 MUST 记录可关联的本地结构化事件，至少包含runId、stepId、phase、checkpoint摘要、attempt、完成单位、耗时和errorClass。诊断 MUST 不包含文章正文、字幕、配置值、密钥或其它用户内容，并 MUST 具有容量上限和滚动清理。

#### Scenario: Migration step fails
- **WHEN** 任一步骤失败
- **THEN** 诊断事件 MUST 可由runId和stepId还原本次阶段、checkpoint和错误分类
- **AND** MUST NOT 记录被迁移的用户内容

#### Scenario: Diagnostic storage reaches its limit
- **WHEN** 本地迁移诊断达到容量上限
- **THEN** 系统 MUST 按最旧优先滚动清理
- **AND** MUST NOT 阻塞迁移主流程或无限增长

### Requirement: Fresh install establishes baseline without scanning

新安装 MUST 只在两份旧版本记录均不存在且完整 storage catalog 确认无遗留持久化数据时建立当前版本基线。旧状态与数据库/文件不一致的部分备份恢复 MUST 进入遗留兼容检查，MUST NOT 被当成新装。确认新装后 MUST NOT 扫描空库、重放历史迁移或显示数据库升级进度。

#### Scenario: First launch with no prior data
- **WHEN** 两份旧版本记录均不存在且完整 storage catalog 无遗留持久化数据
- **THEN** 当前版本和步骤基线 MUST 被建立
- **AND** 历史数据迁移 MUST 被跳过

#### Scenario: Partial backup restore
- **WHEN** 版本记录缺失但任一数据库、DataStore、JSON或目录存在遗留数据
- **THEN** 系统 MUST 进入14807遗留兼容基线
- **AND** MUST NOT 直接标记当前版本完成

### Requirement: Downgrade is not supported after destructive cleanup

14807 完成不可逆旧格式清理后，系统 SHALL 以“不支持安装旧版本读取当前数据”为正式兼容边界，MUST NOT 为支持降级而保留已确认废弃的脏字段或数据库。

#### Scenario: Newer data sees older target
- **WHEN** 持久化状态版本高于当前运行包版本
- **THEN** 当前包 MUST NOT 回写更低的已应用版本
- **AND** MUST NOT 执行反向破坏性迁移

### Requirement: 14809 declares no storage changes

版本 14809（1.4.8.09）MUST 在迁移 manifest 中显式声明「无存储变化」；升级计划 MUST NOT 因 14808→14809 而刷新任一存储。

#### Scenario: Adjacent upgrade 14808 to 14809

- **WHEN** 用户从 14808 升级到 14809
- **THEN** 计划 MUST 合并 14809 的「无存储变化」声明
- **AND** MUST NOT 执行任何存储迁移步骤

### Requirement: 14901 declares no storage changes

版本 14901（1.4.9.01）MUST 在迁移清单中显式声明「无存储变化」。升级计划 MUST NOT 因 14810→14901 而刷新任一用户持久化存储。调试命令通道、观察窗与目录 MUST NOT 引入新的用户数据格式。

#### Scenario: Adjacent upgrade 14810 to 14901

- **WHEN** 用户从 14810 升级到 14901
- **THEN** 计划 MUST 合并 14901 的「无存储变化」声明
- **AND** MUST NOT 执行任何存储迁移步骤

#### Scenario: Fresh 14901 install skips empty rewrite

- **WHEN** 新安装直接进入 14901 且无遗留数据
- **THEN** 系统 MUST 建立 14901 基线
- **AND** MUST NOT 扫描空库或重写未变化存储

### Requirement: 14902 declares list-mode and heap-snapshot storage

版本 14902（1.4.9.02）MUST 在迁移清单中声明本版持久化变化：首页列表模式记忆，以及 AI 分流堆快照（堆名、堆内篇目、读/稍后/可跳过）。无关存储 MUST NOT 因 14901→14902 被整表刷新。

#### Scenario: Adjacent upgrade 14901 to 14902

- **WHEN** 用户从 14901 升级到 14902
- **THEN** 计划 MUST 只合并本版声明的模式记忆与堆快照步骤
- **AND** MUST NOT 重写与本版无关的存储

#### Scenario: Fresh 14902 install

- **WHEN** 新安装直接进入 14902
- **THEN** 系统 MUST 建立 14902 基线
- **AND** 缺模式记忆时 MUST 按「默认普通列表」对待，不得伪造旧模式

### Requirement: Follow from a heap reuses existing follow storage

一键关注 MUST 写入既有关注主题存储，名称用该堆议题名。MUST NOT 另开一套堆关注表。无关关注记录 MUST NOT 因 14901→14902 被整表刷新。

#### Scenario: Follow does not create a parallel store

- **WHEN** the user follows a heap after upgrading to 14902
- **THEN** the existing follow-topic store MUST contain that heap issue name
- **AND** MUST NOT require a second heap-only follow table

### Requirement: Overhaul migrations are registered steps

Podcast position copy, on-device LLM settings/runtime split, and config-import adapters MUST be registered migration steps. The 1.4.9.03 release MUST declare storage changes. Stages 3 and 6 MUST be verified with an upgrade install from the previous release, not only a fresh install.

#### Scenario: Upgrade from 1.4.9.02

- **WHEN** a user upgrades from 1.4.9.02 to a build that includes those steps
- **THEN** inspect/execute/validate MUST record the new steps
- **AND** existing podcast position and LLM settings MUST remain usable

### Requirement: 14904 declares home feed date-filter storage

版本 14904（1.4.9.04）MUST 在迁移清单中声明本版持久化变化：既有 `selected_source_filter` 增加 `selected_date_labels`。升级计划 MUST 登记 `home_feed_date_filter_v14904`。inspect MUST 认定缺日期键为合法空集，MUST NOT 改写已有 `selected_sources`，MUST NOT 为补空日期整表刷库。该 store 仍在配置导入忽略名单时，本步 MUST NOT 把它变成可导入键。

#### Scenario: Adjacent upgrade 14903 to 14904

- **WHEN** 用户从 14903 覆盖安装到 14904
- **THEN** 计划 MUST 合并 14904 的日期筛选存储步骤
- **AND** 已有来源筛选 MUST 原样保留
- **AND** 磁盘上没有日期键时 MUST 当作空集（与 14903 进程内日期、杀进程丢日期一致）

#### Scenario: Fresh 14904 install

- **WHEN** 新安装直接进入 14904 且无遗留筛选
- **THEN** 系统 MUST 建立 14904 基线
- **AND** 来源与日期 MUST 都按空集对待，直到用户改筛选后落盘

### Requirement: 14905 declares inbox merge and ignore storage

版本 14905（1.4.9.05）MUST 在迁移清单中声明本版持久化变化：inbox triage 增加用户合并规则与已忽略骤增话题名，且这两键进入配置导入导出。升级计划 MUST 登记 `inbox_triage_merge_ignore_v14905`。inspect MUST 认定缺键为合法空规则，MUST NOT 改写已有分流快照，MUST NOT 为补空规则整表刷库。

#### Scenario: Adjacent upgrade 14904 to 14905

- **WHEN** 用户从 14904 覆盖安装到 14905
- **THEN** 计划 MUST 合并 14905 的合并/忽略存储步骤
- **AND** 已有分流快照与列表模式 MUST 原样保留
- **AND** 磁盘上没有合并/忽略键时 MUST 当作空规则

#### Scenario: Fresh 14905 install

- **WHEN** 新安装直接进入 14905
- **THEN** 系统 MUST 建立 14905 基线
- **AND** 合并与忽略 MUST 都按空规则对待，直到用户改过后落盘

### Requirement: 14907 cleans stored inbox heap member order

版本 14907（1.4.9.07）迁移清单 MUST 登记 `inbox_heap_member_order_v14907`（affectedStores：`inbox_triage`、`cold_start_first_screen`）。inspect MUST 只在已存分组的组内次序不合 `InboxTriageHeapMemberOrderPolicy`（档位折算天数）时要求执行；execute MUST 只重排组内成员并写回分流库分组键与首屏快照，MUST NOT 改组归属、档位、组序，MUST NOT 清其它分流数据。14906→14907 覆盖安装、14907 同版本覆盖安装（该 step 未完成）、个人配置导入后的重检 MUST 都走这一步。versionCode / versionName MUST NOT 因此改动。

#### Scenario: Same-version overwrite install

- **WHEN** 已是 14907 的设备覆盖安装带本 step 的包，且本 step 未登记完成
- **THEN** 计划窗口 MUST 为 SAME_VERSION_RECOVERY 且只含本 step
- **AND** 有分组且次序过期时 MUST 重排并落库一次，之后 inspect MUST 不再要求执行

#### Scenario: No heaps

- **WHEN** 设备上还没有任何分流分组
- **THEN** inspect MUST NOT 要求执行，MUST NOT 为此整表读写分流库

### Requirement: 14907 titles legacy inbox merge rules

版本 14907 迁移清单 MUST 登记 `inbox_merge_rule_titles_v14907`（affectedStores：`inbox_triage`、`cold_start_first_screen`）。inspect MUST 只在存在「缺组名、且能按已存分组同 ID 补上」的合并规则时要求执行；execute MUST 先补分流库用户规则，再按补好的规则与快照自身分组补首屏快照里的规则副本。MUST NOT 增删规则、MUST NOT 改规则的组 ID；对应分组已不在的规则 MUST 原样保留。同版本覆盖安装与配置导入后的重检 MUST 都走这一步。

#### Scenario: Legacy rule with present heaps

- **WHEN** 旧规则只有 `source_catalog_id` / `target_catalog_id`，且两组都在已存分组里
- **THEN** 执行后规则 MUST 带上两组组名
- **AND** 再次 inspect MUST NOT 要求执行

### Requirement: 1.4.9.09 一次性把分流关注从关注主题页挪出

升级到 1.4.9.09 的覆盖安装（含同版本覆盖安装），以及个人配置导入之后的数据更新，MUST 各执行一次这一步：关注主题页里、与当前已存 AI 分流分组同名的主题，挪进分流关注并从关注主题页删除。被 AI 收藏标签归属到的主题 MUST NOT 从关注主题页删除，只在分流关注里补一份。这一步 MUST NOT 修改 AI 收藏的标签、标签归属主题或收藏结果。MUST NOT 在平时读设置、读分组或打开页面时顺手做这一步。新安装没有旧数据时 MUST 跳过。

#### Scenario: 覆盖安装后同名主题被挪走

- **WHEN** 用户从 1.4.9.08 覆盖安装 1.4.9.09
- **AND** 关注主题页里有一个与已存分流组同名、且没有被收藏标签归属的主题
- **THEN** 该主题 MUST 出现在分流关注里
- **AND** 关注主题页 MUST 不再有该主题

#### Scenario: 收藏标签挂着的主题留在原处

- **WHEN** 同名主题被某个 AI 收藏标签归属
- **THEN** 关注主题页 MUST 保留该主题
- **AND** 分流关注 MUST 也有该分组
- **AND** 该收藏的标签与标签归属 MUST 与搬家前相同

#### Scenario: 导入旧配置后同样搬一次

- **WHEN** 用户在 1.4.9.09 导入一份旧版本导出的个人配置
- **THEN** 导入完成后的数据更新 MUST 对导入的数据执行同一搬家规则

#### Scenario: 不顺手搬

- **WHEN** 搬家步骤已经执行过
- **AND** 用户之后在关注主题页新增一个与分流组同名的主题
- **THEN** 该主题 MUST 留在关注主题页，不被自动挪走

### Requirement: 15105 declares reading insight merge into profile storage

版本 15105（1.5.1.05）MUST 在迁移清单中声明本版持久化变化：阅读洞察周期快照从独立洞察库并进画像同一份物理存储。升级计划 MUST 登记对应迁移步骤。`15105` MUST 接在 `15104` 后面，MUST NOT 跳号。覆盖安装 MUST 走现有版本升级框架，MUST NOT 另写一套升级流程。inspect 发现没有旧洞察库、或已经迁完时 MUST 跳过该步。校验成功前 MUST NOT 清理旧洞察库。不感兴趣向量库 MUST NOT 并进这份画像存储。

#### Scenario: Adjacent upgrade 15104 to 15105

- **WHEN** 用户从 15104 覆盖安装到 15105，且设备上仍有独立洞察库快照
- **THEN** 计划 MUST 合并 15105 的洞察并库步骤
- **AND** 步骤 MUST 把已有周期快照写入画像存储
- **AND** 校验成功后 MUST 去掉独立洞察库入口

#### Scenario: Fresh 15105 install skips empty rewrite

- **WHEN** 新安装直接进入 15105 且没有旧洞察库
- **THEN** 系统 MUST 建立 15105 基线
- **AND** MUST NOT 扫描空库或重写未变化存储

#### Scenario: Already merged skips work

- **WHEN** 覆盖安装后检查发现洞察快照已在画像存储，独立洞察库已不存在
- **THEN** 该步 MUST 跳过
- **AND** MUST NOT 再次全量写回画像
