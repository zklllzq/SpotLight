## 需求挑战报告：unified-component-separation（v1.4.6.16）

### 核心假设（需验证）

- **[假设] 61 文件一轮迁完可在 1.4.6.16 安全交付**：无用户可见收益，却承担全 App Panel/Feed/播客/画像/推理 UI 回归面；manual-qa 清单是否现实可签？
- **[假设] 「BusinessUi*」与现有 `Unified*` 重命名/搬目录后，全仓 import 一次改完无遗漏**：graphify 子图显示 `FeedCard`/`GlobalPanelHost`/多 Screen 交叉引用；漏改是否会在 Release 才暴露？
- **[假设] Screen ViewModel 喂 GlobalPanel 数据足够**：Panel 由 `MainActivity`/`GlobalPanelHost` 拉起，发起 Screen 可能已销毁；VM 生命周期与 panel 仍可见时 state 谁持有？
- **[假设] UnifiedImage 去掉 DataStore 写不影响离线/导入导出/配置同步**：`imageCacheDataStore` 若参与配置导出或预加载策略，上移 Repository 是否改变 persisted 行为？
- **[假设] 开发者会遵守新 taxonomy**：历史正是「为快堆进 UnifiedPanel」；无 lint/CI enforce 时，分层会否再次腐化？
- **[假设] 用户说的「全盘梳理」= 代码全迁**：也可能是 taxonomy + 规范 + 优先拆 P0；Q4 选 `scope-full-61` 是否与「质量/负载/耗时」五约束冲突未评估？

### 缺失场景

- **GlobalPanel 跨 Screen**：Home 打开「选择资讯」后切 Tab，Panel 仍开 — ViewModel 在 HomeScreen 还是 Activity 级？
- **HiddenTags 空集 auto-dismiss**：业务副作用在 PanelContent；迁到 VM 后 dismiss 时序变了吗？
- **横屏 / 双栏 / ChildPaneStackOverlay**：61 文件迁移是否覆盖 adaptive 路径？仅改 `ui/components` 是否不够？
- **Debug AutoTest / 截图基线**：若有内部 UI 测试依赖旧路径，全盘迁是否破坏自动化？
- **ClawPaw 包拷贝的 UnifiedDialog**：规则禁 common 另封装；BusinessUi _dialog 是否重复体系？
- **空数据 / 加载中 / 权限**：Panel 内 collect 变 props 后，loading/error 态由谁定义、是否每 Screen 重复？
- **老用户覆盖安装**：纯 refactor 无 migration — OK；但若 Image 缓存路径变，旧缓存是否浪费或重复下载？

### 优先级疑问

- **`scope-full-61` vs explore 推荐 Taxonomy+P0**：你选了最大 scope，但 explore 自身标「大 bang 高可能/高影响」— P0 `UnifiedPanel` 与 `UnifiedImage` 已覆盖主要耦合，其余 50+ 文件是否 P0？
- **SummaryCard 取消例外**：1080 行 + 全 App 摘要/首页/推理引用 — 与 Panel 同轮迁是否挤占 Panel 回归测试带宽？
- **UnifiedWebVideoPlayer / VideoPlayerView**：偏 infra 还是 business？归入哪层未定义，61 文件清单是否含边界争议文件？
- **版本 1.4.6.16 用户可见变更**：若 UPGRADE 只写「架构重构」，用户为何升级 — 是否违背「用户可感知变更」文档惯例？
- **规范同步**：`unified-components.mdc` 仍列 SummaryCard 例外、UnifiedPanel 行为 — 与 Q1 决策矛盾，是否纳入同 change P0？

### 用户故事矛盾

- **维护者「边界清晰」** vs **维护者「一轮 61 文件」**：故事 A 要可预测小步合并；故事 B 要巨型 PR — CI/review 哪条成立？
- **用户「无感知 refactor」** vs **用户「全盘优化架构」**：价值在工程不在终端；若 manual-qa 发现 1 处 Panel 回归，是否整 change 阻塞发版？
- **「Unified 禁止业务逻辑」** vs **「BusinessUi 仍跨 Screen 复用 domain model」**：新开发者是否仍会把 DataStore 写进「BusinessUi*」因为名字还带 Unified 历史路径？
- **Q2 Screen VM 喂数** vs **Q4 61 文件全迁**：每个 BusinessUi 都要新增 VM 字段/UseCase 吗 — 工作量与「仅梳理架构」动机是否一致？

### 待解决清单（可写入 PRD 遗留问题）

- [ ] GlobalPanel 状态下，各 Panel 类型的 ViewModel 归属表（Home / Topic / Inference / Activity?）
- [ ] `ui/components` → `ui/unified` + `ui/business` 目录树与 import 迁移策略（一次性 vs 兼容 re-export）
- [ ] 61 文件完整清单 + 每层归类争议项（WebVideoPlayer、AnomalyStrip、DisplayText 等）
- [ ] UnifiedImage 缓存上移后的 API 契约与配置导出兼容性验证项
- [ ] `unified-components.mdc` / `code-standards.mdc` 修订范围与 SummaryCard 条目删除
- [ ] manual-qa 矩阵：4 类 Panel × 横竖屏 × 相关 Screen 入口
- [ ] 是否接受分多个 commit/task 但在单 change 内（仍 1 OpenSpec change）
- [ ] critic 指出的 scope-full-61 与五约束冲突 — 用户是否接受「仅架构文档+lint」降级或「分 phase task 仍单 change」

---

## STOP_2 Ask 已闭合（C1–C8）

| 项 | 决策 | option id |
|----|------|-----------|
| C1 Panel VM | Activity 级 PanelCoordinator | `vm-activity-coordinator` |
| C2 目录 | ui/unified + ui/business 一次搬迁，无 re-export | `dir-split-no-reexport` |
| C3 归类 | 有 data.* import → business；无 → unified | `class-strict-data-import` |
| C4 Image 缓存 | ImageCacheRepository，行为+导出与现 DataStore 一致 | `cache-repo-parity` |
| C5 规范 | unified-components.mdc + code-standards.mdc 全量修订 | `rules-both-mdc-full` |
| C6 manual-qa | 4 Panel × 横竖屏 × 各入口全矩阵 | `qa-full-matrix` |
| C7 commit | 实现完成后单次 commit | `commits-single-end` |
| C8 scope | 坚持 scope-full-61，proposal 写 mitigation | `scope-keep-61-accept-risk` |
