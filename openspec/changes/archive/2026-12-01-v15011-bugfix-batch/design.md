---
surface: android-native
req-deliver-change: v15011-bugfix-batch
version-bump-authorized: true
visual-preview-enabled: false
---

## Context

Cursor plan（架构审计后）：`~/.cursor/plans/v15011_bugfix_batch_9f6cfcaf.plan.md`。STOP_2 已接受普通列表自动跟随、文案同版、八项一次过关；**写方案前必须钉清**的两项见下节。

## Goals / Non-Goals

**Goals**：八项行为按所有者表落地；双构建清零；debug 真机验收；版本 1.5.0.11。

**Non-Goals**：降玻璃/HDR；改 chip 冻结边距；Router 塞流水线；域名/单 RSS 特判；把 1dp WebView 挪进人机弹窗。

## STOP_2 must-fix（已钉入方案）

### A. 取消分流与 claim / unclaim 边界（STOP_4 修订 · 禁止入队即落盘）

**现状问题（须改）**：[`InboxTriageCoordinator.claimCandidateKey`](app/src/main/java/com/xmankevin/lightspot/data/llm/inboxtriage/InboxTriageCoordinator.kt) 在**入队**时即 `setLastTriagedCandidateKey`，把「防重复入队的内存 claim」与「分流成功后的 durable 完成 key」混成同一写入。取消只清任务不清 key → `already-enqueued` 永久 Hold。

**修订后双轨（单一所有者仍为 Coordinator；HomeViewModel 只调 API）**：

| 轨道 | 写入时机 | 存储 | 取消未成功时 | 成功收尾后 |
|---|---|---|---|---|
| **入队 claim** | enqueue 成功 | **仅内存** `lastAutoBumpKey`（`planTriageAutoRun` 的 already-enqueued） | **必须 unclaim**（清内存 claim） | 可保留为与完成 key 一致 |
| **成功完成 key** | **仅当**本轮 heaps/快照已成功落盘（现有 `persistedInboxHeapsThisRun` → `setLastTriagedCandidateKey` 路径） | DataStore `setLastTriagedCandidateKey` | **禁止**因取消而清已成功落盘的完成 key | 保持；表示该候选批已成功分流 |

硬性规则：

1. `claimCandidateKey` / 入队路径 **MUST NOT** 再写 `setLastTriagedCandidateKey`（入队只动内存 claim）。
2. DataStore 完成 key **只**由成功落盘路径写入（与 `performPostTriageHandoff` / `persistedInboxHeapsThisRun` 成功链对齐；**禁止** VM 另造平行 `completed` 布尔）。
3. `unclaimIncomplete(key)`（Coordinator）：若本轮无成功落盘标记 → 清内存 claim；若 DataStore 完成 key 等于该 key 但无成功落盘证据（历史脏数据）→ 一并回滚 DS；若已成功落盘 → no-op。
4. 取消路径：`cancelPullRefreshTriageImpl` / `cancelInboxTriageInferenceTasks` **必须**调用 `unclaimIncomplete`。
5. 冷启动：仅有内存丢失、DS 有完成 key 且确为成功落盘 → 保持；DS 被旧版入队误写且无成功快照证据 → 允许再 Bump（或启动时清理脏 claim）。

### B. 能力自动 DISABLED 矩阵

仅当配置 **从有效变为无效**（from-has-to-empty）时写入 `DISABLED`，保留 `lastChoiceByRowId` 供再开。

| 触发（从有效→无效） | 强制 DISABLED 的 choice |
|---|---|
| 云端 API Key：`trim` 后为空（非法非空不自动关，仍靠再开校验 toast） | 所有依赖云端的：`CLOUD_ONLY`、`ON_DEVICE_WHEN_OFFLINE`、播客 `CLOUD_TEXT_SYSTEM_TTS` |
| Main 槽：部署清空 / 校验为未部署 | 依赖 Main 的 `ALWAYS_ON_DEVICE`、`ON_DEVICE_WHEN_OFFLINE` |
| Embedding 槽：部署清空 / 校验为未部署 | 依赖 Embedding 的能力行（语义搜索/预向量化等相关行，与现有 `aiCapabilityChoiceBlockMessage` 同源判定） |
| 半损坏槽位 | 与「未部署」同一判定（deploy/validate 失败） |

写入者：`CapabilityAvailabilityPolicy`（纯函数）+ **进程级**订阅（`core/graph` 装配）；**禁止**仅依赖设置页 `LlmSettingsViewModel` 存活。遵守 mem-143：不得在 DataStore 未就绪时用默认关制造闪关。

## Decisions（其余）

1. WAF 可见：保留 Dialog 新建 WebView；expire/非 HTML 决策只进 `ArticleWafUnlockPolicy`。
2. client-render 质量门进同一 poll 核；壳识别仍 `ClientRenderedShellPolicy`。
3. 空壳一次重生（favorite-summary-quality）保持不 unload；`no_json_object` / `json_syntax` / 空壳耗尽 → `ResidencyRetryUnloadPolicy` forceUnload。
4. 摘要 waiting：`rememberPullRefreshSpinDegrees` + `AppIconStore.HourglassTop`；禁止 business 私写转圈。
5. surface：android-native；视觉预览默认不出图（STOP_3 Ask）。

## Owners（constraints §3）

见 Cursor plan 所有者表；实现不得旁路。

## Risks / Trade-offs

- ordinary 跟随可能让「只想看普通列表」的用户看到分流胶囊 → STOP_2 已 accept。
- forceUnload 与驻留体感 → 仅结构化解析失败类。
- 进程订阅与设置页竞态 → Policy「仅从有变无」+ hydration 就绪后再写。

## Migration

无数据迁移 schema；claim 残留靠 unclaim/可覆盖规则自愈。版本字段仅改授权的 versionName/versionCode。

## 项目记忆合规

同 proposal；实现任务须在证据中点名 mem-143 / mem-276 / mem-076。

## 统一审计报告
> 分支：req/v15011-bugfix-batch | 更新：2026-11-29T09:35:00Z

### 一句话结论
方案可实施：八项所有者清晰，STOP_2 必改项已钉进 design，规格检查已过，不出效果图。

### 规格真改动
12 条 ADDED（含新建 `ai-capability-availability`、`summary-card-generation-states`，以及分流/刷新/文章/端侧/收藏解析/CLI 等修改能力上的新增要求）。无 REMOVED/RENAMED。

### 阶段状态

| 段 | 状态 |
|---|---|
| 0A 澄清问题 | DONE（跳过：问题与方案已清晰） |
| 0B 健康基线 | DONE_WITH_CONCERNS（未跑全量 health；实现阶段双构建清零） |
| 1 范围 | DONE |
| 2A/2B-a 设计文字 | DONE（design 已有） |
| 2B-b 效果图 | DONE（跳过：用户选不要出图） |
| 3 工程审阅 | DONE_WITH_CONCERNS（见待你决定） |
| 4 根因 | DONE（日志已实锤项在 explore） |

### 你已确认的决定
- 对外行为要写规格；安卓手机；不要出图；普通列表跟随 accept；文案同版；八项一次过关；unclaim 边界与能力矩阵已钉。

### 待你决定
- Embedding 清空时「依赖 Embedding 的能力行」实现时是否严格只跟现有 `aiCapabilityChoiceBlockMessage` 同源列表（建议：就按现在的方案）。
- 「成功收尾」标记实现时复用 Coordinator 既有完成回调、不新造平行完成布尔（建议：就按现在的方案）。

### 专业修改摘要
- 取消路径必须调用 Coordinator unclaim，且成功收尾禁止回滚 claim。
- WAF 守卫继续锁新建 WebView；只改 Policy expire/非 HTML。
- 空壳一次重生与 no_json_object forceUnload 分路径，避免打脸 favorite-summary-quality。
- 能力自关进程级写入 + mem-143。
- 摘要 waiting 复用 pull-refresh spin。

### 明确不做（NOT in scope）
降玻璃/HDR；movableContentOf；域名特判；Router 塞流水线；改 5031d541 优化路径。

**Memory 合规：PASS**（mem-076/141/143/276/318/273/140 已对照；无强制 FAIL）

**VERDICT:** 可实施（附 STOP_4 修订：claim 双轨）

## 架构与组件审查（用户追加 · STOP_4）

对照 `docs/architecture/constraints.md` §3 / ADR-02/10/31/34、commit `5031d541`（用户口中的 aec0bc55）、液态玻璃与 HDR 层。审查对象 = 本 change 将改文件与关联所有者。

### 1. 是否完整落实架构约束、无新增问题

| 约束 | 结论 |
|---|---|
| Policy + Coordinator + Engine | WAF/client-render/分流 plan/能力可用性均落在既有或新建 Policy；落盘仍 Engine；Screen 不入队 WAF |
| ADR-02 守卫 KotlinAst | tasks 点名既有 *GuardTest / *Test；禁裸 contains |
| Screen 不读 AppContainer | 本批不在 Screen 新增 AppContainer 直读 |
| Router 门面 | 不往 Router 塞流水线；解析恢复走 Residency Policy |
| 入队 claim ≠ 成功 | **原方案不足** → 已修订：禁 claim 写 DS（见 design A） |
| mem-143 / 276 / 076 | 已写入合规；实现须带证据 |

**残留风险（实现盯）**：改 `claimCandidateKey` 时同步所有调用方与冷启动恢复，避免半改导致「永不 durable」或「永不 unclaim」。

### 2. 是否系统性落实产品诉求、无错误/残留/空引用分支

| 诉求 | 方案覆盖 | 空引用/残留风险 |
|---|---|---|
| #1+#4 分流 | unclaimIncomplete + 去 listMode 门闩 | 取消路径须两处都调 unclaim；禁留下「只清 UI 不清 claim」 |
| #2+#3 验证/渲染 | Policy expire/非 HTML/失败壳 | 禁 movableContentOf；禁域名特判 |
| #5 解析 | forceUnload 与空壳路径分叉 | 禁只改 Favorite 一处 |
| #6 能力自关 | 矩阵 + 进程订阅 | 禁只挂设置页 VM |
| #7+#8 文案/摘要 | DisplayText + waiting 态 | CLI 表面同步；禁第二套转圈 |

### 3. 对 `5031d541`（封面视口预热、列表重组收缩、速览共用快照、着色器与 logo 缓存）无劣化

| 优化点 | 本 change 接触面 | 约束 |
|---|---|---|
| 封面视口预热 | 不改 | 禁止动预热调度/张数 |
| 列表重组收缩 | 仅分流跟随/取消；禁借机改 Lazy 重组策略 | 对照 diff 不得进预热/重组文件无故改动 |
| 速览共用快照 | handoff 顺序铁律保留（`performPostTriageHandoff` 注释链） | unclaim **不得**打乱 syncSkip→lastAutoBump→history→handoff 顺序 |
| 着色器 / logo 缓存 | 不改 | 禁止新增/替换采样着色器 |

实现验收：对 `5031d541` 触及路径 `git diff` 为空或仅有与分流 claim 无关的零改动；manual-qa 含进页/滑动手感抽检。

### 4. 模糊/液态玻璃采样层、单一 HDR 渲染层无新增与破坏

| 层 | 本 change |
|---|---|
| Kyant Backdrop / 页采样会话 | **不改**；WAF Host 仍禁 haze / layerBackdrop（既有守卫） |
| 按压光效 / 常驻绘制层 | Summary 只用既有 capsule + 统一 spin；**禁止**新着色器 |
| 单一 HDR 渲染层 / Surface | **不改**；不增 UltraHdr 路径 |
| Dialog 宽度 / 方案 C | 可见验证仍 UnifiedDialog fillViewport；不改采样后端 |

**Memory 合规补充：PASS**（mem-193/194/170 对照：本批不碰 SkipNested/嵌套 Backdrop/Live+HDR 共存路径）

### 审查结论

在 **claim 双轨修订落地** 且实现 diff 遵守上表「不碰」路径的前提下，四项检查可通过；否则不得标 STOP_5 完成。
