---
surface: android-native
req-deliver-change: v14715-batch1-unified-ai-feed
version-bump-authorized: true
visual-preview-enabled: false
---

## Context

LightSpot Android 1.4.7.14。统一菜单/底栏走玻璃背板后选中前景偏弱；`UnifiedMenuSettingRow` 把 Menu 挂在整卡 Box 上导致锚在左侧；收藏任务用全局 `favoriteAutoSummaryGenerating` 且入队前窗口协调器无卡片；标签 Guard 放行 `/`；Debug 与 Release 共用 `defaultChoice`（非 DISABLED）；清理数据页无「资讯缓存」项；摘要横滑收起触发 feed 520ms placement。

约束：不降玻璃/动效；菜单单一管线；租约禁 taskType 特判；文案走 DisplayCopy；弹窗宽度/渐隐/破坏色；清 Coil 须同步 Repository。

## Goals / Non-Goals

**Goals:**

- 菜单选中 icon、底栏+Rail 选中色在 B/C 玻璃上更可读（只改前景）
- SettingRow 菜单从右侧值区弹出
- 多篇收藏入队后离开文章，上一篇仍在列表并可跑完
- 标签无 `/` 等非法符；新旧数据一致；一句话 prompt 目标 100–200，短句仍收
- Debug 升到 1.4.7.15 一次全关，之后保留用户改动
- 资讯缓存一项清锁定范围，倒计时弹窗重启，首次刷新免 1 分钟且列表一次可见
- 横滑收起后资讯卡不再多一次 placement

**Non-Goals:**

- 不改 glass scrim/blur/采样/形变
- 不提升一句话上限（保持 200）
- 不清 RSS 订阅源
- 不为项 4 等待 log（accept-risk）
- 不引入 ProcessPhoenix

## Decisions

1. **对比只改前景**  
   菜单抽选中 icon tint/样式（可描边或实心），底栏/Rail 只改 `adaptiveTabSelectedColor` / `rememberAdaptiveTabItemColors`。备选（否决）：加厚 Menu/BottomBar scrim — 违反 mem-076/082。

2. **锚点改挂载不改象限**  
   `UnifiedMenuSettingRow` 右侧值区外包 Box，Menu 作为其子级，父坐标即值区。备选（否决）：`popupOffset.x` 或 call site `popupAlignment` — 违反 mem-049。

3. **收藏状态按 link**  
   生成中/入队以 `articleLink`+taskId 为权威；去掉或降级全局单旗标。入队须在协调器可见之后再依赖列表。修法走 `ForegroundTaskExecutor` 统一租约，不按 taskType 分支。

4. **字数与标签**  
   上限常量保持 200（云/端同一常量）。底线 100 只写入 prompt，校验不因 `<100` 失败。符号黑名单：`/` + 现有句读/结构符，Guard 与 `looksLikeFavoriteTag` 对齐。旧标签：去非法字符后回写 DataStore，展示走同一规范化，禁止各 Screen 自滤。

5. **Debug 一次迁移**  
   `UpgradeMigrationManager` 或 DataStore 版本门：`versionCode < 14715` 且 `BuildConfig.DEBUG` 时把所有 `AiCapability` 写成 `DISABLED`，并记已迁移键。之后 `resolveModelChoice` 仍读用户键。Release 不跑此迁移。

6. **清缓存编排**  
   新 orchestrator（Repository 层）：先 `cancel` 在途收藏/推理/预向量化，再清列表、正文块、收藏、已读、不感兴趣、Insight、向量库、Coil+ImageCacheRepository。不清 RSS 源 DataStore。确认弹窗短文案点明不可恢复（收藏/已读等）。随后 **UnifiedDialog**（非 toast）3s 倒计时+进度，不可 dismiss，到点 `startActivity` 清栈 + `finishAffinity`（或等价进程重启）。`last_refresh_completed_at=0`，且清 `lastLoaded`/pending 以免 mem-090 二次冷启动。

7. **列表动画**  
   摘要/分流 `expandedPage` 因 pager 切页收起的时间窗内，feed 项 `placementSpec=null` 或等价抑制；窗结束恢复 `groupMoveSpecs`。不关 `animateItem`，不改边距。

## Risks / Trade-offs

- [前景仍不够] → 本 change 不回调 glass；若 QA 不够须另开需求
- [项 4 假设错] → 实现期有设备则按包名拉 log 校正，仍禁止 taskType 补丁
- [清收藏不可恢复] → 短文案必须出现「不可恢复」+ 收藏/已读
- [预向量化重跑] → accept-risk，不在清理流程做增量保留
- [倒计时不可关] → 3s 后必重启，避免半清状态停留

## Migration Plan

1. Debug 覆盖安装 1.4.7.15：一次写入 DISABLED  
2. 旧非法标签：打开收藏相关存储时回扫或清理后首次读时规范化  
3. 回滚：git revert 本 change；已清数据无法从应用恢复

## Open Questions

- 已决：`android-native`；`visual-review-no`。
- STOP_4：选中色加强现有 `primary`/`tertiary`；旧标签升级迁移回扫一次；确认/倒计时短文案 Apply 时写。

## 项目记忆合规

与 proposal 同表。设计步骤不违反 high 条目；无 override。

## 视觉预览规格

待 STOP_3 `stop3-visual-review`。若 `visual-review-no`：本 change 跳过视觉 mockup 审阅。
