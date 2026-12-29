## 需求挑战报告：v1.4.6.19 perf-arch-ai-profile-14619

**范围**：六域全进 | 频率 A+C | 习惯页设置+ArticleScreen | MNN encoder Debug保留+Release高级项 | mode9 删除

---

### 核心假设（需验证）

- **六域一版可 ship**：假设架构梳理、MNN 评估、端侧 perf、启动流畅、画像频率、习惯页 UI 可在单版本内 TDD+QA 且不互相回归 — 14618 已占大量 MNN 改动，再动 Router/JNI 与 UI 大改叠加风险高，**缺工作量与回归矩阵**。
- **用户需要调画像频率**：假设 30s debounce 是痛点；无 telemetry 证明用户因「刷新太慢/太快」流失或投诉 — 价值可能集中在 power user，**主流用户是否感知未知**。
- **每日 cap + debounce 可共存**：假设两者语义清晰且不重复限制 — DailyGate 已管「分流前每日一次」，再加 cap 可能让用户困惑「今天还能刷新几次」。
- **Release 高级项「允许 NPU 首次调优」有人用**：假设 advanced 用户愿意接受数十秒首载换 perf — 与目标 4「冷启动/点击响应」**目标可能冲突**。
- **删除 mode9 无回归**：假设无用户依赖配置导入的 mode9 — 需确认 ConfigExportImport 是否有存量导出含该键。
- **架构优化可度量**：假设「层级更清晰」可验收 — **无客观指标**（包依赖数？重组范围？）易滑向 endless refactor。
- **14618 为稳定基线**：假设 autotest/manual-qa 已通过 — explore 未验证当前 HEAD 测试状态，**14619 可能建立在未签收基线上**。

---

### 缺失场景

- **画像频率「仅手动」**：debounce=手动后，阅读事实/Ni/关注变更是否仍 enqueue 但永不自动跑？用户如何知道有待刷新？
- **每日 cap 触顶**：达上限后增量 trigger 丢弃还是排队到次日？ManualRefresh / DailyBeforeInboxTriage 是否 exempt？
- **配置导入/export**：新频率键 + 删除 mode9 键 — 旧包导入新包、新包导入旧包降级路径？
- **阅读条目 ArticleScreen**：feed 已 prune / 仅 RSS 无正文 / NI 文章 — fallback UI？空正文 vs 404？
- **习惯页美化**：深色模式、空阅读列表、画像生成中、队列失败 — 非「冷冰冰卡片」的 loading/error 态？
- **Release NPU 首次调优**：用户在资讯 Tab 滑动时触发 load+tuning — 与 `uiPerformanceProtected`、PreVec 争用？
- **六域并行 QA**：manual-qa 矩阵是否覆盖「调频率 + 长任务推理 + 冷启动 + 习惯页跳转 + 架构改动页」交叉场景？
- **低端机 / 无 NPU**：encoder 高级项、画像增量、PreVec 同时 — 内存与队列饥饿？
- **云侧画像路径**：频率设置是否也约束云端 Flash/Pro 调用？还是仅端侧 Scheduler debounce？

---

### 优先级疑问

- **scope-full-six P0 理由**：六目标并列但资源有限 — 架构(1)与习惯页(6)用户可见度差异大，**为何与 MNN perf(3) 同级一版**？
- **目标 1 架构**：PanelCoordinator 推广 vs 文档快照 — 全进是否意味着代码迁移还是 design 文档？**范围未钉死易膨胀**。
- **目标 2 MNN 开关**：决策已 mostly 清理 — **是否应从「六域」降为「实现项」**而非独立产品目标？
- **目标 4 启动/滚动**：与 14618 perf 重叠 — **增量价值需对比 14618 已交付项**，否则伪 P0。
- **encoder-release-advanced-setting**：对多数用户 hidden — **是否 P2** 而 P0 只做 cache-only + 文案修正？
- **习惯页链接 P0**：低实现成本 high 价值 — **是否应明确为 MVP 锚点**以防被架构拖没？

---

### 用户故事矛盾

- **故事 A**：「我要画像及时反映阅读」 vs **故事 B**：「我要省电池/少推理」 — 频率「立即」与 cap「每日 3 次」方向相反，**同一设置页需解释优先级**。
- **故事 C**：「冷启动要快、滑动流畅」 vs **故事 D**：「Release 允许 NPU 首次调优」 — 首载 tuning 直接损害 C。
- **故事 E**：「端侧推理稳定长任务」 vs **故事 F**：「六域一版大改 Router/JNI」 — 大 diff 增加 F 所避免的 regression。
- **故事 G**：「习惯页美观、可点击资讯」 vs **故事 H**：「Unified/chip 边距铁律不可改」 — 美化若需 layout 调整可能撞规范。
- **故事 I**：「架构延展性」 vs **故事 J**：「1.4.6.19 单版本 ship」 — 延展性常需多 phase，**一版难同时满足**。

---

### 待解决清单（PRD 遗留）

- [ ] 14618 QA/autotest 基线是否已通过？未通过则 14619 起点无效
- [ ] 目标 1「架构优化」验收：代码变更清单 vs 仅 architecture snapshot 文档？
- [ ] 画像频率：云侧是否纳入 cap/debounce？
- [ ] cap 触顶行为 + exempt trigger 列表（Manual / Daily / Full）
- [ ] 「仅手动」模式下 pending 变更如何提示用户
- [ ] Release NPU 调优高级项：默认 OFF？与模型驻留/预加载交互？
- [ ] mode9 删除：ConfigImport 兼容与迁移
- [ ] 阅读跳转：feed miss 时 UX（Toast / 浏览器 / 隐藏行）
- [ ] 六域 manual-qa 矩阵与 autotest 子集定义
- [ ] 目标 4 相对 14618 的增量 KPI（冷启动 ms? jank?）
- [ ] 习惯页除主卡片外哪些 card 改 Unified 组件 — 设计稿或 reference screen？
- [ ] 每日 cap 与 AiProfileDailyGateDataStore 合并还是独立 store？

**总结**：六域全进 ambitious；MNN 决策已收敛；最大风险在 scope 1+3+4 与 5+6 争抢同一 release train，以及频率 A+C 产品语义未闭环。
