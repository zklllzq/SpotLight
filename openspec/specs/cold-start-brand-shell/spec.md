# cold-start-brand-shell Specification

## Purpose
定义冷启动默认走系统启动层接到首页；仅在需要写入的数据库升级或升级失败时，才展示数据库升级页。无升级任务时不得再叠一层自定义品牌启动页。

## Requirements

### Requirement: Cold start uses platform splash until home unless an upgrade is running

普通冷启动 MUST NOT 展示自定义应用启动页。系统强制启动层 MUST 保留到首页可绘制首帧；仅当本次启动存在需要写入的数据库升级任务或升级失败时，才 MUST 展示数据库升级页并拆除系统层。MUST NOT 为展示品牌页而增加固定等待。MUST NOT 在系统层退出后露出空白主题页等待资讯缓存。

#### Scenario: Normal cold start
- **WHEN** 用户冷启动应用且没有数据库升级任务
- **THEN** 用户 MUST 只看到系统启动层直到首页
- **AND** MUST NOT 出现第二张自定义品牌启动页、状态文字、百分比或 Spinner
- **AND** 下一次明显视觉变化 MUST 直接进入首页
- **AND** 系统 MUST NOT 为延长品牌曝光而增加固定长等待

#### Scenario: Platform splash hands off to home
- **WHEN** 没有升级任务且系统强制启动层退出
- **THEN** 应用 MUST 已能接续首页
- **AND** 用户 MUST NOT 感知到自定义第二张启动页
- **AND** 用户 MUST NOT 先看到空白主题页再等待首页

#### Scenario: Feed bootstrap overlaps Application init
- **WHEN** 应用进程冷启动且没有升级任务
- **THEN** 系统 MUST 在 Application 初始化期间并行读取资讯缓存并计算首屏分组
- **AND** MUST NOT 等首页放行后再开始读盘
- **AND** 首屏分组 MUST 在 IO 算完再交给 HomeViewModel.Factory；MUST NOT 在首页首帧于主线程 `computeSections`
- **AND** 无升级时首页 MUST 在系统启动层下立刻创建，MUST NOT 再加一层「等资讯才组树」把封面解码推到进页之后
- **AND** 封面 MUST 由首页卡片在系统启动层下加载（与 HEAD 相同）；MUST NOT 在冷启动路径对首屏封面做批量 `Coil.execute` 抢 Default/解码线程
- **AND** 端侧 MNN 库加载（CPU/OpenCL）与预向量化主循环 MUST 在 Application 初始化期间异步开始，避免进页后立刻滑动/切 Tab 无运行时；MUST NOT 把 NPU 探测加回这条路径

#### Scenario: Cold start does not probe NPU
- **WHEN** 普通冷启动
- **THEN** Application 初始化 MUST NOT 调用模型 NPU 可用性探测（`ModelNpuSupportCoordinator.refreshAll`）
- **AND** MUST NOT 为启动而做 QNN/SoC NPU 运行时检测（含 `SocNpuLabel.getNpuDisplayName` / `isMtkSoc` / `isQcommSoc`）
- **AND** Embedding 后端解析 MUST NOT 在默认参数里探测 SoC NPU
- **AND** MUST NOT 把 NPU 探测加回冷启动或首页第一帧路径

#### Scenario: Same-version cold start does not rewrite the ledger
- **WHEN** 账本已处于目标版本终态且全部步骤已完成
- **THEN** 引擎 MUST 立即 NothingToDo
- **AND** MUST NOT 再次 inspect 或 commit/fsync

#### Scenario: Startup is ready before platform splash exits
- **WHEN** 核心初始化在系统启动层退出前已经就绪且没有升级任务
- **THEN** 系统层 MAY 直接接续首页
- **AND** MUST NOT 为展示应用自定义启动壳而人为延时

### Requirement: Migration progress is shown only on the database upgrade page

需要数据升级时，应用 MUST 使用无卡片的全屏数据库升级页：品牌图标、阶段/处理量、横向进度条与失败按钮作为一组垂直居中簇展示；图标 MUST 紧挨进度区，失败按钮 MUST 紧挨进度条，MUST NOT 用弹性空白把图标顶到屏幕顶部或把按钮甩到屏幕底部。数据库升级 MUST NOT 再使用首页上的居中 Dialog、悬浮卡片或玻璃面板。检查阶段（所有步骤均可跳过）MUST NOT 展示该升级页。

#### Scenario: Upgrade plan exists
- **WHEN** 本次冷启动生成了非空升级执行计划
- **THEN** 升级页 MUST 从 0% 显示真实进度
- **AND** MUST 显示当前阶段及可用的处理数量
- **AND** 进度 MUST 使用横向确定型进度条

#### Scenario: Inspect finds no work
- **WHEN** 所有候选步骤均被数据探针跳过
- **THEN** 系统 MUST NOT 展示数据库升级页
- **AND** MUST NOT 为凑进度人为延迟启动

#### Scenario: Upgrade overlay is absent
- **WHEN** 首页最终创建
- **THEN** 页面树 MUST NOT 再叠加数据库升级居中弹窗

#### Scenario: Failure actions on narrow or large-text layout
- **WHEN** 失败操作在窄屏、横屏或200%字体下无法放入单行
- **THEN** 动作区 MUST 换行且保持重试为主操作、退出为次操作
- **AND** 整组内容过长时 MUST 可滚动但按钮 MUST 保持可达

### Requirement: Home is gated by migration completion

升级计划的检查、执行、校验、清理和提交全部完成前，首页 MUST NOT 创建或可交互。成功后系统 MUST 只放行一次首页。无升级任务时，检查可在系统启动层下完成，但首页仍 MUST 在检查结束后才创建。

#### Scenario: Upgrade still running
- **WHEN** 任一升级阶段尚未完成
- **THEN** 用户 MUST 保持在系统启动层或数据库升级页，且首页 MUST NOT 创建

#### Scenario: Upgrade reaches committed success
- **WHEN** 所有登记步骤已经成功提交
- **THEN** 升级页 MUST 结束
- **AND** 首页 MUST 被创建且不发生重复放行

### Requirement: Failure remains recoverable on the database upgrade page

升级失败 MUST 分为可恢复、永久、停滞和存储不足。首次可恢复失败 MUST 自动重试一次；停滞只有在旧写入者确认安全停止后 MUST 自动重试一次。再次失败、永久失败、无法安全取消的停滞和存储不足 MUST 直接在数据库升级页显示对应原因与可执行动作，MUST NOT 无意义重复写数据或静默进入首页。

#### Scenario: Automatic retry succeeds
- **WHEN** 首次可恢复失败后自动重试成功
- **THEN** 进度 MUST 继续到提交完成
- **AND** 首页 MAY 被放行

#### Scenario: Automatic retry fails
- **WHEN** 可恢复失败的自动重试仍失败
- **THEN** 用户 MUST 可选择重试或退出
- **AND** 当前数据恢复状态 MUST 被保留

#### Scenario: Storage is insufficient
- **WHEN** 空间预检或写入发现存储空间不足
- **THEN** 系统 MUST 不自动重试写入
- **AND** 用户 MUST 看到释放空间后重试或退出的提示

#### Scenario: Permanent failure
- **WHEN** 状态格式不兼容、目标数据损坏或其它错误被分类为永久失败
- **THEN** 系统 MUST 不自动重试
- **AND** MUST 显示可诊断原因与安全退出

#### Scenario: Stall has uncertain writer
- **WHEN** 停滞任务无法确认已经释放写入权
- **THEN** 系统 MUST 禁用当前进程内重试
- **AND** MUST 提示安全退出或重启应用

#### Scenario: Stall releases writer safely
- **WHEN** 停滞任务确认在安全批次边界停止并释放写入权
- **THEN** 系统 MUST 从持久化checkpoint自动重试一次
- **AND** 再次失败后 MUST 显示重试与退出

### Requirement: Startup copy uses the display-copy system

升级阶段和失败状态的用户可见文案 MUST 走统一 Display Copy 展示组件，MUST NOT 在升级页中新增裸 Material 文案分支。

#### Scenario: Migration stage label renders
- **WHEN** 升级页显示升级阶段名称
- **THEN** 文案 MUST 通过统一展示入口渲染

### Requirement: Startup migration states remain accessible and stable

升级与失败状态 MUST 支持TalkBack、200%字体缩放、深浅色、横竖屏和系统“减少动态效果”。只有阶段变化 MUST 自动发送可访问性公告；百分比变化 MUST 不自动播报，但进度条获得焦点时 MUST 可读当前值。旋转或主题变化 MUST 保持runId、阶段、百分比、重试次数和失败动作；MUST NOT 重启迁移。

#### Scenario: TalkBack observes migration progress
- **WHEN** TalkBack开启且迁移持续推进
- **THEN** 焦点顺序 MUST 为品牌、阶段、处理量/百分比、说明、可用动作
- **AND** 仅阶段变化 MUST 自动公告
- **AND** 百分比变化 MUST NOT 自动抢占朗读
- **AND** 用户聚焦进度条时 MUST 听到当前百分比

#### Scenario: Failure becomes actionable
- **WHEN** 升级进入失败状态
- **THEN** 无障碍焦点 MUST 移到错误摘要
- **AND** 重试与退出 MUST 具有至少48dp触控区、明确标签和稳定焦点顺序

#### Scenario: Large text and rotation
- **WHEN** 字体缩放为200%或设备在升级/失败期间旋转
- **THEN** 阶段、进度和按钮 MUST 不截断、不重叠且可滚动或换行
- **AND** runId、阶段、百分比、重试次数和失败分类 MUST 保持

#### Scenario: Reduced motion is enabled
- **WHEN** 系统减少动态效果开启
- **THEN** 升级页 MUST 移除非必要位移和缩放
- **AND** 状态变化仍 MUST 通过静态层级、文案和进度可理解

#### Scenario: Light and dark theme handoff
- **WHEN** 用户分别在浅色和深色主题冷启动且需要升级
- **THEN** 系统层与升级页背景及图标对位 MUST 连续
- **AND** 文案、进度和按钮对比度 MUST 满足可读性要求

### Requirement: First paint must not delay related work to chase a time number

Cold start first paint SHOULD be fast on the existing brand-shell path. A measured first paint around 366–377ms is accepted and is NOT a ship blocker. Related work (feed refresh, inbox triage, pre-vectorization) MUST NOT be extra-delayed to chase a lower number. The list-replace stability window MUST be 1 second and MUST only defer a whole in-memory list replace; it MUST NOT defer those related jobs. After first paint, tab switches, scrolling, navigation, filters, search, and visible motion MUST stay on the existing silky path. Glass, press spring, and frozen chip padding MUST NOT be stripped to chase launch time. Offscreen tabs that the user can switch to MUST stay mounted so the first switch does not build the whole page at click time.

#### Scenario: First paint does not postpone triage

- **WHEN** a normal cold start hands off from the platform splash to home
- **THEN** first paint MAY exceed 350ms when the measured time stays near the accepted 366–377ms band
- **AND** inbox triage, feed refresh, and pre-vectorization MUST NOT be scheduled later than they are today solely to protect first paint

### Requirement: 15105 insight merge uses the existing database upgrade page

覆盖安装到 15105 且升级计划包含待迁的阅读洞察快照时，应用 MUST 使用现成的无卡片全屏数据库升级页展示真实进度。MUST NOT 另做升级弹窗、卡片或玻璃面板。检查阶段发现没有待迁数据时 MUST NOT 展示该升级页，MUST NOT 为凑进度人为延迟启动。

#### Scenario: Pending insight merge shows upgrade page

- **WHEN** 从仍有独立洞察库的旧版本覆盖安装到 15105，且本次计划含洞察并库步骤
- **THEN** 升级页 MUST 从 0% 显示真实进度
- **AND** MUST 显示当前阶段及可用的处理数量

#### Scenario: No pending insight merge hides upgrade page

- **WHEN** 15105 冷启动检查后所有候选步骤均可跳过
- **THEN** 系统 MUST NOT 展示数据库升级页
