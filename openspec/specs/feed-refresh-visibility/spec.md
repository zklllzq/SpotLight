# feed-refresh-visibility

## Purpose

Home feed refresh visibility: separate network/cache/list success stages, cold-start stable window boundaries, field-aware unchanged detection, and pending flush when UI protection clears.

## Requirements

### Requirement: Feed refresh success has separated visibility stages

Feed refresh MUST distinguish network refresh success, cache update success, and visible list update success.

#### Scenario: Network succeeds before visible update
- **WHEN** feed network refresh and cache merge succeed but visible list replacement is deferred
- **THEN** the app MUST NOT imply that the visible list already contains the refreshed content
- **AND** the pending visible update MUST be tracked until applied or intentionally skipped

#### Scenario: Visible list update completes
- **WHEN** refreshed items are applied to the home feed state
- **THEN** the app MUST mark the visible list update as completed
- **AND** downstream tasks that depend on visible feed items MAY run from the updated list

### Requirement: Cold-start stable window does not delay network fetch

Cold-start feed stable windows MUST NOT delay background feed network fetch; they MAY only delay full visible list replacement.

#### Scenario: Warm cache cold start
- **WHEN** the app starts with a warm feed cache and auto refresh is due
- **THEN** the network refresh MUST be allowed to start without waiting for the full stable-window duration
- **AND** only full visible list replacement MAY be deferred

#### Scenario: Stable window ends with pending items
- **WHEN** the stable window ends and pending refreshed items exist
- **THEN** the pending visible list update MUST be flushed promptly unless another explicit UI protection window is active

### Requirement: Feed unchanged detection includes important field changes

Feed refresh MUST NOT treat incoming items as unchanged solely because link sets are equal when important visible fields changed.

#### Scenario: Same links with changed visible fields
- **WHEN** refreshed feed items have the same link set but changed title, description, primary cover, cover list, publish date, source, or ordering
- **THEN** the refresh MUST be considered visibly changed
- **AND** the home feed list MUST update or queue a visible update according to the stable-window policy

#### Scenario: Same links with no visible changes
- **WHEN** refreshed feed items have the same link set and no important visible-field or ordering changes
- **THEN** the refresh MAY complete without replacing the visible list

### Requirement: Refresh completion triggers pending flush attempts

Feed refresh completion MUST actively attempt to flush pending visible updates instead of relying only on later flow emissions.

#### Scenario: Refresh completes during protection window
- **WHEN** refresh completes while visible replacement is deferred by stable window or UI protection
- **THEN** the pending update MUST be stored
- **AND** a flush attempt MUST run when each blocking window clears

#### Scenario: Protection already cleared
- **WHEN** refresh completes and no stable window or UI protection is active
- **THEN** the visible list update MUST be applied promptly

### Requirement: Deferred feed flush runs downstream refresh side effects

When a pending feed refresh is applied to visible UI state after cold-start stable window or UI protection clears, the system MUST run the same downstream side effects that a non-deferred refresh would run, including pre-vectorization scheduling and inbox triage bump when candidates exist.

#### Scenario: Pending flush after stable window

- **WHEN** `pendingFeedRefreshItems` is applied to `feed.items` after deferral
- **THEN** the app MUST invoke post-refresh heavy IO (including pre-vectorization for eligible items)
- **AND** MUST attempt inbox triage bump when triage candidates are non-empty
- **AND** MUST notify feed cover refresh coordination

#### Scenario: User filter switch applies pending refresh

- **WHEN** the user switches filter to ALL and deferred refresh items are applied
- **THEN** the same downstream side effects MUST run as in the stable-window flush path

### Requirement: Manual feed refresh bypasses stable window deferral

User-initiated feed refresh MUST apply visible list updates promptly and MUST NOT defer replacement solely due to cold-start stable window.

#### Scenario: Pull to refresh with many cached cards

- **WHEN** the user manually refreshes the home feed tab with existing cards
- **THEN** visible feed items MUST update without waiting for the 8s stable window
- **AND** pending refresh MUST flush when refresh completes if no other UI protection is active

### Requirement: Feed filter changes use stable lazy keys and inference-aligned motion

Feed list lazy item keys MUST NOT include filter dimensions. Filter changes MUST animate with the same motion policy as inference task list: **320ms** placement+fade for newly entering items, **520ms** placement-only for repositioned items.

#### Scenario: Filter change animates cards

- **WHEN** the user changes read/favorite/source/date filter on home feed
- **THEN** cards that remain visible MUST animate position with 520ms placement spec
- **AND** newly visible cards MUST animate with 320ms placement and fade
- **AND** lazy keys MUST use stable identifiers such as `feed_${link}` without filter prefix

#### Scenario: Filter with synchronous sections

- **WHEN** any home feed filter is active
- **THEN** section computation MUST remain synchronous (mem-011)
- **AND** MUST NOT write filtered results into async sections cache

### Requirement: UI warmup prefers warmed snapshot over cold bootstrap

`ensureFeedCacheWarmedForUi` MUST prefer the latest `warmedSnapshot` over a stale `coldStartBootstrapResult` so disk-refreshed items can reach the home list in the same session.

#### Scenario: Refresh writes disk then UI hydrates same session

- **WHEN** feed refresh persists new items to disk and warmup publishes a warmed snapshot
- **THEN** subsequent UI warmup MUST NOT permanently prefer an older bootstrap snapshot
- **AND** the visible list MAY update in the same cold-start session without requiring a second process start

### Requirement: Deferred visible update must not mark lastLoaded early

When visible feed replacement is deferred, the app MUST NOT advance `lastLoadedFeedCacheSignature` / revision as if the UI already hydrated. Tracking signatures MUST update only after the visible list actually applies the refresh (or an intentional skip).

#### Scenario: Defer does not skip later loadFromCacheOnly

- **WHEN** a refresh is deferred during the cold-start stable window
- **THEN** the app MUST NOT mark lastLoaded as already matching the new disk signature before UI apply
- **AND** a later `loadFromCacheOnly` / flush path MUST still be able to hydrate the visible list

### Requirement: Collapse window does not replay feed placement

资讯 TAB 中 AI 分流或 AI 摘要卡因横滑切换而自动收起后，系统 MUST NOT 让资讯列表头几张卡片再播放一次额外的列表位移动画。`animateItem` MUST 保留；收起时间窗内 feed 项 placement MUST 被抑制。MUST NOT 用改 padding/行高或改 Lazy key 来消除该动画。

#### Scenario: Vertical scroll after pager collapse

- **WHEN** 用户展开摘要或分流卡后横滑切到其它卡（自动收起），再上下滑动资讯列表
- **THEN** 头几张资讯卡 MUST NOT 再出现一轮额外的 `animateItem` placement
- **AND** 列表项 MUST 仍使用 `animateItem`（placement 可在该窗内为 null）

### Requirement: Cleanup restart first refresh is visible

清理资讯缓存并重启后的首次资讯刷新 MUST 跳过 1 分钟冷却，且成功后 MUST 更新可见列表。

#### Scenario: First refresh after cleanup restart

- **WHEN** 用户在清理重启后第一次点刷新且距上次成功刷新不足 1 分钟
- **THEN** 刷新 MUST 被允许
- **AND** 成功后可见列表 MUST 反映新数据或空列表，MUST NOT 只把更新留到第二次冷启动

### Requirement: Visible list ahead of incoming snapshot must not be replaced

When the in-memory home feed already contains article links that an incoming warmup or disk snapshot lacks, the app MUST NOT replace the whole visible list with that older snapshot. Launch auto-refresh and manual refresh MUST share one job so tapping refresh cancels auto-refresh.

#### Scenario: New cards must not vanish under older cache

- **WHEN** the visible list already shows links that the incoming cache snapshot does not contain
- **THEN** `loadFromCacheOnly` and deferred flush MUST skip whole-list replacement
- **AND** MUST NOT rewrite last-loaded signatures as if the older snapshot won

#### Scenario: Manual refresh cancels launch auto-refresh

- **WHEN** the user pulls to refresh while launch auto-refresh is still running
- **THEN** the auto-refresh job MUST be cancelled
- **AND** the manual refresh MUST own the shared refresh job

### Requirement: AI-mode filter results must not poison section cache

When date, source, or status filters are applied in AI mode, the home `feedSectionsAndLabels` asynchronous cache MUST NOT store the filtered heap list as the unfiltered sections snapshot. Switching back to "all sources" or leaving AI mode MUST recompute from unfiltered feed data.

#### Scenario: Leave AI mode after filtering

- **WHEN** the user filters sources in AI mode and then switches back to the ordinary list with all sources
- **THEN** the ordinary list MUST show the unfiltered feed
- **AND** MUST NOT reuse the filtered heap snapshot as cached sections

### Requirement: New-article triage flush is visible this session

When new home articles trigger an automatic triage rerun, the visible AI-mode list MUST receive the new heaps in the current session. The app MUST NOT mark last-loaded complete in a way that requires a second cold start to see the new heaps.

#### Scenario: New articles appear without second cold start

- **WHEN** a refresh brings new articles and automatic triage finishes
- **THEN** the AI-mode list MUST show heaps that include those articles before the process is killed
- **AND** MUST NOT require a second cold start solely to flush that result

### Requirement: AI-mode list updates when feed items apply

When auto or manual refresh writes new home-feed items, the AI-mode visible heaps MUST recompute in the same write. New or leftover articles MUST appear without waiting for a later combine tick or a second cold start.

#### Scenario: Auto refresh while AI list is showing

- **WHEN** the user is in AI mode and an automatic feed refresh applies new items
- **THEN** the AI-mode list MUST show those items in an existing heap or 未分类 in the same session
- **AND** MUST NOT keep the pre-refresh heap snapshot as the only visible list

### Requirement: 资讯首页用下拉刷新并显示状态条

资讯首页 MUST NOT 再在搜索框右侧放刷新圆钮。列表在顶部时，用户下拉 MUST 触发与现在手动刷新相同的刷新。下拉过程 MUST 在顶栏下面显示状态条：未过线时为「下拉刷新」，过线后为「松手刷新」，刷新进行中为「正在刷新 · 点一下停止」，点状态条 MUST 停止刷新。搜索框 MUST 留在现在的位置，并加宽以补上被去掉的那颗钮。本变更 MUST NOT 改底岛的收拢、展开或形状。刷新状态条 MUST NOT 新建采样层或高动态层；若要模糊，MUST 复用现有顶栏采样。下拉刷新 MUST 调用现有手动刷新，MUST NOT 改变封面视口预热、列表滚动时的重组收缩、速览快照、着色器缓存和来源 logo 缓存。

#### Scenario: 顶部下拉开始刷新

- **WHEN** 用户在资讯首页列表顶部向下拉过刷新线后松手
- **THEN** 系统 MUST 执行与现在点刷新钮相同的手动刷新
- **AND** 状态条 MUST 显示正在刷新

#### Scenario: 没过线则不刷新

- **WHEN** 用户在资讯首页向下拉但没有过刷新线就松手
- **THEN** 系统 MUST NOT 开始刷新
- **AND** 状态条 MUST 收回

#### Scenario: 搜索框仍在原处

- **WHEN** 用户查看资讯首页顶栏
- **THEN** 搜索框 MUST 仍在原来的位置
- **AND** 刷新圆钮 MUST NOT 出现

### Requirement: 刷新状态切走栏目后必须收起

资讯正在下拉刷新时，用户切到别的栏目再回来，刷新状态 MUST NOT 一直停在界面上。再次手动下拉 MUST NOT 是让它消失的唯一办法。横屏用侧栏切换栏目时同样适用。

#### Scenario: 刷新中切走再回来

- **WHEN** 用户在资讯栏目下拉刷新尚未结束时切到别的栏目，然后再回到资讯
- **THEN** 界面 MUST NOT 一直显示那次刷新还在进行
- **AND** 用户 MUST 能再次下拉以开始一次新的刷新

### Requirement: 满三十分钟的自动刷新不看端侧模型是否驻留

应用退到后台再回到前台，若距上次刷新已满 30 分钟，系统 MUST 自动刷新资讯。端侧模型是否处于驻留 MUST NOT 作为跳过这次自动刷新的条件。系统 MUST NOT 为此关闭或收窄模型驻留，也 MUST NOT 拆掉玻璃或按压效果。搜索模式开着时，下拉刷新 MUST 仍然不可用。没开搜索时，回到前台后用户 MUST 能下拉列表触发手动刷新。自动刷新和手动刷新 MUST 仍共用同一次刷新，不得并行两趟。

#### Scenario: 驻留中超过三十分钟仍自动刷新

- **WHEN** 端侧模型正在驻留，用户离开应用超过 30 分钟后再打开，且资讯不在搜索模式
- **THEN** 系统 MUST 自动刷新资讯

#### Scenario: 没开搜索时可以手动下拉

- **WHEN** 用户回到前台，资讯不在搜索模式
- **THEN** 用户 MUST 能下拉列表触发手动刷新

#### Scenario: 搜索模式仍不能下拉刷新

- **WHEN** 用户回到前台时资讯仍处于搜索模式
- **THEN** 下拉 MUST NOT 开始刷新

### Requirement: 下拉刷新演练被取消后由新一次接过

下拉刷新演练胶囊被下一次触发取消后，MUST 由新一次刷新接过重演。中途取消时 MUST 复位胶囊状态，MUST NOT 一直停在「正在刷新」或半透明卡住。

#### Scenario: 新一次打断旧演练

- **WHEN** 用户或系统在演练未结束时再次触发下拉刷新
- **THEN** 旧演练 MUST 让出
- **AND** 新一次 MUST 接管胶囊状态，界面 MUST NOT 卡住

### Requirement: Ordinary list refresh still follows triage when capability enabled

When inbox triage capability is enabled and a feed refresh produces pending triage candidates, the system MUST notify triage follow-after-refresh and MAY arm the pull-refresh triage capsule even if the home list mode is ordinary. List mode MUST NOT be used as an early-return gate that skips notify. Switching between AI and ordinary list modes MUST NOT reorder topic heaps as a side effect of this follow path.

#### Scenario: Ordinary mode still notifies

- **WHEN** triage capability is enabled
- **AND** the home list mode is ordinary
- **AND** a refresh finishes with pending triage candidates
- **THEN** the system MUST call the same notify-after-refresh path used for AI mode follow
- **AND** MUST NOT skip notify solely because list mode is ordinary

#### Scenario: Follow does not reorder heaps

- **WHEN** ordinary-mode refresh triggers triage follow
- **THEN** the system MUST NOT reorder existing topic heaps solely due to the list-mode value
