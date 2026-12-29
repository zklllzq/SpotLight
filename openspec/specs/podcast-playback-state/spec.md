# podcast-playback-state Specification

## Purpose
定义播客卡片、全页面、字幕定位、切歌与系统媒体控制共享同一播放位置、总时长和进度记忆行为的可验证契约。

## Requirements

### Requirement: Current playback position and duration have one source of truth

当前播客的播放位置和总时长 MUST 来自 Service内播放引擎唯一写入的进程内 `PlaybackStateStore`。该Store MUST 提供同进程只读transport/progress流；UI与MediaController MUST 无写权限。播放、暂停、缓冲完成、seek、媒体切换和时长就绪事件 MUST 更新该状态；暂停 MUST 保留当前位置，MUST NOT 归零。MediaController MUST 只负责发送命令，不得成为第二个进度轮询或事实源。

#### Scenario: Playback advances
- **WHEN** 当前播客持续播放
- **THEN** 卡片和全页面进度 MUST 按当前位置/总时长持续推进

#### Scenario: Playback pauses
- **WHEN** 用户暂停当前播客
- **THEN** 卡片和全页面 MUST 停在同一暂停位置
- **AND** 进度 MUST NOT 回到最左侧

#### Scenario: Duration becomes ready
- **WHEN** 播放器最初不知道总时长，随后获得有效时长
- **THEN** 状态 MUST 更新为有效总时长
- **AND** 进度 MUST 按有效分母重新显示而不长期保持 0

#### Scenario: Periodic position update stays in process
- **WHEN** 当前播客每400毫秒更新一次位置
- **THEN** Service MUST 只更新 `PlaybackStateStore.currentProgress`
- **AND** MUST NOT 通过周期性MediaSession事件广播整份状态

#### Scenario: UI observes service state
- **WHEN** 卡片、全页面或应用壳需要播放状态
- **THEN** 它们 MUST 只读同一个进程级PlaybackStateStore
- **AND** Controller与UI MUST NOT 写入或维护第二份position事实

#### Scenario: Service is not yet created
- **WHEN** UI状态观察先于播放Service创建
- **THEN** Store MUST 提供稳定的空闲状态
- **AND** MUST NOT 触发第二个轮询器

#### Scenario: Service is recreated
- **WHEN** 播放Service重建并重新连接真实Player
- **THEN** Service MUST 从Player与持久化队列重建Store状态
- **AND** UI MUST 继续观察同一Store实例而非切换事实源

#### Scenario: Controller disconnects
- **WHEN** MediaController断连但Service内Player仍存在
- **THEN** Store中已确认的播放状态 MUST 保持
- **AND** Controller MUST NOT 用默认0覆盖进度

### Requirement: Only the current entry receives live progress

只有当前播放或暂停的播客卡片进度区域及其全页面进度区域 MUST 订阅实时 position。MainActivity根树、Tab/Pager容器、非当前标签页、整张播客列表和非当前播客卡片 MUST 不订阅高频progress。非当前播客卡片 MUST 不显示历史记忆进度。实时更新 MUST NOT 触发上述范围的周期性重组，MUST NOT 降低列表滑动流畅度或增加不相关负载。

#### Scenario: One podcast is playing in a large list
- **WHEN** 列表有大量播客且其中一条正在播放
- **THEN** 周期性进度更新 MUST 仅影响当前条目的进度区域
- **AND** 非当前条目 MUST 保持稳定

#### Scenario: Progress ticks while another tab is visible
- **WHEN** 播客在后台播放且当前显示资讯或设置标签页
- **THEN** MainActivity、Pager和当前非播客页 MUST NOT 因400毫秒progress tick周期性重组

#### Scenario: Full-screen progress ticks
- **WHEN** 当前播客全页面可见
- **THEN** 只有时间、进度条和字幕高亮等需要position的最小区域 MAY 更新
- **AND** 页面外壳与无关内容 MUST 保持稳定

#### Scenario: Current podcast changes
- **WHEN** 用户切换到另一首播客
- **THEN** 旧卡片 MUST 停止实时订阅并显示无进度状态
- **AND** 新卡片 MUST 原子显示新播客的起始或记忆位置

#### Scenario: Large-list performance comparison
- **WHEN** 在同一真机、同一数据集和同一滑动脚本下对比改前基线
- **THEN** 播客列表卡顿率增加 MUST 不超过1个百分点
- **AND** MainActivity、Pager、非当前Tab和非当前卡片的progress tick重组数 MUST 为0

### Requirement: Progress memory switch governs restore and persistence

已有“进度记忆”开关 MUST 同时控制位置恢复和位置持久化。位置 MUST 写入独立的紧凑存储，不得为一次位置更新重写整份播客条目JSON。开启时，播放或切换到播客 MUST 恢复该播客记忆位置；关闭时，播放或切换 MUST 从 0 开始且 MUST NOT 写入新的记忆位置。400毫秒UI进度tick MUST NOT 直接写盘；持久化只发生在暂停、切歌、停止、完成和声明的有界周期checkpoint。

#### Scenario: Memory is enabled
- **WHEN** 播客已保存上次位置且“进度记忆”开启
- **THEN** 开始播放、手动切歌或自动切歌 MUST 从该记忆位置恢复

#### Scenario: Memory is disabled
- **WHEN** “进度记忆”关闭
- **THEN** 新播放或切换到的播客 MUST 从 0 开始
- **AND** 暂停、停止或切歌 MUST NOT 更新持久化记忆位置

#### Scenario: Live progress does not write storage
- **WHEN** 当前播客每400毫秒更新UI进度
- **THEN** 位置存储 MUST NOT 每400毫秒写盘
- **AND** 播客条目JSON MUST NOT 因进度tick被重写

#### Scenario: Process dies between checkpoints
- **WHEN** 进程在最近一次位置checkpoint后被系统终止
- **THEN** 恢复位置最多丢失15秒
- **AND** 播放期间 MUST 每15秒向独立位置存储提交一次最新位置
- **AND** MUST NOT 依赖Activity或Composable退出回调才保存

#### Scenario: Podcast is deleted
- **WHEN** 用户删除播客条目
- **THEN** 对应的独立位置记录 MUST 同步删除
- **AND** MUST NOT 影响其它播客的位置

### Requirement: Subtitle seek is authoritative

点击字幕定位 MUST 将主音频、播放状态、进度条、时间标签和字幕高亮更新到同一目标位置。播放器尚未连接时操作 MUST 被保留并在连接后执行，MUST NOT 静默丢失或触发播放后立即再次暂停。

#### Scenario: Tap subtitle while playing
- **WHEN** 用户点击对应中段时间的字幕
- **THEN** 音频和所有进度显示 MUST 跳到该时间

#### Scenario: Tap subtitle while paused
- **WHEN** 用户在暂停状态点击字幕并要求播放
- **THEN** 系统 MUST 只执行一次定位和一次开始播放
- **AND** MUST NOT 因旧 UI 状态再次切回暂停

#### Scenario: Controller is connecting
- **WHEN** 用户点击字幕时播放控制尚未连接
- **THEN** 该定位操作 MUST 在连接后执行

### Requirement: All track transitions use the same contract

应用内上一首/下一首、自动续播、通知栏、锁屏和耳机媒体控制 MUST 进入 Service 内同一个串行命令队列，并使用同一“保存旧曲 → 选择新曲 → 按开关恢复新曲位置 → 更新位置和时长”契约。每次切换 MUST 携带递增 transition revision；旧 revision 的播放器回调、持久化结果或状态发布 MUST 被拒绝。队列内快速切换 MUST NOT 绕过该契约。

#### Scenario: Manual next track
- **WHEN** 用户手动切换到下一首且进度记忆开启
- **THEN** 旧曲当前位置 MUST 被保存
- **AND** 新曲 MUST 原子显示并播放其记忆位置

#### Scenario: Automatic next track
- **WHEN** 当前播客结束并自动续播下一首
- **THEN** 下一首 MUST 使用与手动切歌相同的记忆规则

#### Scenario: Natural end still auto-continues after pause-at-end
- **WHEN** 自动续播开启、播放器队列中还有下一首，且当前曲自然播完
- **THEN** 即使播放器已在曲尾暂停、界面已显示未在播放，系统 MUST 仍启动自动续播倒计时并进入下一首
- **AND** MUST NOT 要求「界面仍显示正在播放」才续播
- **AND** 播放器 MUST 在曲尾暂停以等待倒计时，MUST NOT 无倒计时直接进下一首

#### Scenario: Auto continue needs a next queued item
- **WHEN** 自动续播开启但当前播放队列只有这一首
- **THEN** 播完 MUST 停止
- **AND** MUST NOT 虚构下一首

#### Scenario: System media next
- **WHEN** 用户从通知栏、锁屏或耳机触发下一首
- **THEN** 应用内卡片和全页面 MUST 同步到同一新条目、位置和时长

#### Scenario: Rapid mixed transport commands
- **WHEN** 用户快速连续触发下一首、上一首和字幕seek，且自动续播回调同时到达
- **THEN** 命令 MUST 按唯一队列顺序执行或被较新命令明确取代
- **AND** 旧曲位置 MUST NOT 被写入新曲

#### Scenario: Late callback from superseded transition
- **WHEN** 已被新切换取代的旧媒体回调迟到
- **THEN** 该回调 MUST NOT 修改当前曲目、位置、时长、记忆或BGM状态

#### Scenario: System next restores before publishing
- **WHEN** 系统媒体控制触发切换且新曲有记忆位置
- **THEN** 新曲 MUST 在恢复目标位置后再向应用发布当前状态
- **AND** MUST NOT 先发布或短暂播放0ms状态

### Requirement: Playback completion resets the completed entry

“进度记忆”开启时，播客自然播放完成 MUST 将该条目的记忆位置重置为0；自动续播下一首时，下一首仍 MUST 按其自身记忆位置决定起点。“进度记忆”关闭时自然完成 MUST 不写位置，旧记忆可保留但不得读取，下一次播放仍从0开始。

#### Scenario: Episode ends with auto continue
- **WHEN** 当前播客自然结束、自动续播开启且进度记忆开启
- **THEN** 已完成播客的记忆位置 MUST 为 0
- **AND** 下一首 MUST 使用自己的记忆位置

#### Scenario: Episode ends while memory is disabled
- **WHEN** 当前播客自然结束且进度记忆关闭
- **THEN** 系统 MUST 不写入0或其它位置
- **AND** 旧记忆 MAY 保留但 MUST 不被读取
- **AND** 下一次播放该播客 MUST 从0开始

### Requirement: Playback diagnostics correlate transitions without user content

播放诊断 MUST 以本地结构化事件记录commandId、transitionId、稳定mediaId摘要、transport阶段、BGM状态、耗时和errorClass，MUST 能关联UI、系统媒体控制和Service事件。诊断 MUST 不记录播客正文、字幕文本、标题原文、配置值或音频内容，并 MUST 具有容量上限。

#### Scenario: Late transition callback is rejected
- **WHEN** 旧transition回调被revision拒绝
- **THEN** 诊断 MUST 记录旧/当前transitionId和拒绝原因
- **AND** MUST NOT 记录播客正文或字幕

#### Scenario: Playback diagnostic storage reaches its limit
- **WHEN** 本地播放诊断达到容量上限
- **THEN** 系统 MUST 滚动清理最旧事件
- **AND** MUST NOT 影响主音频播放

### Requirement: Playback position has no legacy fallback

Current playback position MUST come from the playback position store. Reading a legacy millisecond field as fallback is forbidden after a registered migration step copies existing values without overwriting newer store values.

#### Scenario: Upgrade keeps the old position

- **WHEN** a user upgrades with a position only in the legacy field
- **THEN** that position MUST appear in the position store
- **AND** subsequent reads MUST NOT use the legacy field
