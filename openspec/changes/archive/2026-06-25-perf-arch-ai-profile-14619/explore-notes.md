# explore-notes — perf-arch-ai-profile-14619

version: 1.4.6.19 / 14619 | baseline: 14618 archived | investigator: used (large repo + graphify BFS)

## graphify query

- MyAiProfileScreen → UnifiedInsightCard, ProfileTagSectionCard, HomeScreen, LlmSettingsScreen (123 nodes)
- LlmTaskRouter → ensureEngineLoaded coroutines, generateArticleSummary (16 nodes; decompiled noise)
- AppContainer → init, publishFeedCacheWarmup, PreVec/Inference hooks (266 nodes)

## module map

```
LightSpotApp → AppContainer (Service Locator)
├── InferenceTaskCoordinator + OnDeviceTaskQueue (single worker)
├── LlmTaskRouter → MnnLlmEngine → mnn_jni.cpp
├── OnDeviceModelResidencyController, PreVecScheduler, AiProfileScheduler
MainActivity → PanelCoordinatorVM + HomeViewModel/HomeScreen
UI: unified(46) | business(15) | screens | components/UnifiedPanel.kt only
```

## 1 architecture

- unified: no data.* import ✓ | business: SummaryCard/UnifiedImage | screens: AppContainer 直连 (~162 in HomeVM)
- PanelCoordinator: VM+Effects feed panels; PanelContent 禁 AppContainer
- perf: uiPerformanceProtected (scroll 500ms release) → defer feed warmup, PreVec batch, snapshot rebuild
- gap: spec says ui/components zero files but UnifiedPanel.kt remains; Screen 无统一 Coordinator; MyAiProfile 无 VM

## 2 MNN debug toggles (3.6)

| toggle | UI | runtime | 3.6 relevant? |
|--------|-----|---------|---------------|
| OP_ENCODER tuning | Debug only LlmSettingsScreen | Release Kotlin forces false; cache still used | yes NPU/QNN; release 不跑 tuning |
| attention_mode=9 Q/K 8bit | Debug only | DataStore read always; inferAttentionMode auto 8/14 | edge; NPU forces 8 |

- chain: LlmSettingsScreen → OnDeviceLlmDataStore → LlmTaskRouter → mnn_jni.cpp → llm.cpp patch
- gap: UI 文案「release 可用」vs 实现 Release tuning=false; mode9 无 autotest 质量回归

## 3 on-device LLM/Embedding (post-14618)

- 14618 done: safeUnloadForRetry+residency, GPU SIGSEGV, failure copy, embedding stack
- Router ~7700L; MnnLlmEngine thin; OnDeviceTaskQueue 3s gap, 120s stuck cancel
- prefill/decode: buildRunConfigJson attention_mode/chunk_limits/reuse_kv; InferenceStageRecorder
- gap: Router+JNI monolith; embedding vs LLM NPU gate scattered; need 14618 autotest baseline before perf tune

## 4 cold/hot start + UI smoothness

- cold: AppContainer.init sync many objects; MNN initMnn on IO; feed DataStore warmup → publishFeedCacheWarmup
- hot: HomeVM defer pendingFeedCacheWarmupMeta when uiPerformanceProtected; deferPostRefreshHeavyIo max 3.5s
- PreVecScheduler: PAUSED_INTERACTIVE / CONCESSION / FULL; cooperates w/ scroll protection
- gap: no unified startup metrics; NavigationPerfBooster Oplus-only undocumented

## 5 NEW ai profile refresh frequency

- AiProfileScheduler DEBOUNCE_MS=30_000 hardcoded; runMutex serial
- triggers: AiProfileRefreshTrigger enum (IncrementalReadingFacts, DailyBeforeInboxTriage, …)
- AiProfileDailyGateDataStore: daily triage gate ≠ incremental frequency
- insert: DataStore key + Scheduler debounce param + MyAiProfileScreen UI + ConfigExportImport
- gap: no user setting; daily gate vs debounce overlap undefined

## 6 my habits page UI

- MyAiProfileScreen: Hero SummaryGradientCardShell; UnifiedInsightCard sections; ProfileReadingSectionCard max 10
- reading row: title + depth% + triage chip; **no link onClick** (AiProfileReadingFactRecord.link unused)
- refresh: enqueueManualProfileRefresh + queue state UI
- gap: static cards feel cold; no read time/source; no article navigation

## top 15 touch files

1 AiProfileScheduler.kt 2 MyAiProfileScreen.kt 3 AiUserProfileDataStore.kt 4 AiProfileReadingFactsWriter.kt
5 LlmTaskRouter.kt 6 mnn_jni.cpp 7 OnDeviceLlmDataStore.kt 8 LlmSettingsScreen.kt 9 AppContainer.kt
10 HomeViewModel.kt 11 HomeScreen.kt 12 PreVecScheduler.kt 13 OnDeviceModelResidencyController.kt
14 ConfigExportImport.kt 15 docs/ai-profile-integration-matrix.md

## 需求分析报告：v1.4.6.19 六域优化

### 1. 问题定义

- 核心：14618 修 MNN 稳定性后，14619 要架构清晰+运行流畅+端侧 perf+启动体验+画像可控+习惯页可用
- 来源：产品六目标 | 紧迫：版本已授权 1.4.6.19

### 2. 利益相关方

| 角色 | 诉求 | 痛点 |
|------|------|------|
| 日常读者 | 滑动流畅、点击快 | 刷新/推理时卡顿 |
| AI 重度用户 | 画像及时但不费电 | 30s debounce 不可调 |
| 端侧推理用户 | 稳定长任务、低延迟 | Debug 开关混乱 |
| 维护者 | 分层清晰可测 | AppContainer 上帝对象 |

### 3. 约束

- 五约束 on-device-llm-optimization.mdc | Unified/chip 边距铁律 | 无 MNN 版本升级 | 无 androidTest
- 14618 不重复修 | TDD 全项目 | README+UPGRADE 刷新

### 4. 风险

| 风险 | 影响 | 缓解 |
|------|------|------|
| 六域一版 scope 爆炸 | 延期/回归 | Phase2 分 P0/P1 |
| 降 debounce | 云/端 LLM 成本↑ | 枚举档位+manual |
| Release NPU tuning | 首载卡顿 | 保持 cache-only |
| 阅读链接 dead feed | 打不开的文 | cache lookup fallback |
| JNI 再改 | GPU 回归 | autotest gate |

### 5. 建议方向

- **A 产品优先**：P0 画像频率+习惯页链接/样式；P1 启动/滚动；P2 架构文档+Debug 清理；P3 Router perf 微调
- **B 平台优先**：先架构/启动/MNN 评估，画像 UI 跟随
- **C 分层交付**：14619a 画像+习惯页；14619b perf（需用户接受拆分）

推荐 **A**：用户可见价值快，14618 已托底 MNN 稳定性。

### 6. 待确认问题

1. ~~六域全进 vs P0 画像+习惯页？~~ → **scope-full-six**（用户决策）
2. 频率语义：**A+C** = 全局 debounce 枚举 + 每日上限 cap（与 DailyGate 分工待设计）
3. OP_ENCODER / mode9：见下节 **MNN 3.6 评估**（Phase 1 补探索）
4. ~~阅读点击~~ → **nav-article-screen**
5. 习惯页设置放哪：习惯页内 vs AiCapabilitySettings？
6. 14619 硬验收指标选哪几条？

---

## MNN 3.6 Debug 开关评估（补探索 2026-06-25）

### OP_ENCODER 自动调优

| 维度 | 结论 |
|------|------|
| **机制** | `llm->tuning(OP_ENCODER_NUMBER, {5,10,15,20})` 在 load 时跑 decode 基准，选最快 candidate；结果写入 DataStore `ENCODER_TUNING_CACHE` |
| **MNN 3.6** | `llm.cpp` L585–624 仍完整；LightSpot patch 保留 |
| **作用后端** | **仅 NPU 路径**受 `g_npu_tuning_enabled` 控制；CPU 路径仍无条件 tuning {5,10,20}；GPU 调用 tuning 但 **OpenCL 在 llm.cpp L592–595 直接 return**（实际无效） |
| **Release 现状** | Kotlin L991：`npuTuningEnabled = if (DEBUG) dataStore else **false**` → Release **从不跑 NPU 新 tuning**；有缓存则 JNI 直接用 cachedEncoder |
| **无缓存 Release** | 默认 OP_ENCODER=10，不调优 |
| **有效性** | **NPU 有意义**：encoder batch 影响 QNN prefill/decode 吞吐；缓存后 skip tuning 是正确 UX |
| **矛盾** | DataStore 注释/UI「release 亦可用」vs Kotlin 硬编码 Release=false；开关名「NPU」但 CPU tuning 不受控 |
| **首载代价** | tuning 需多次 forwardVec，NPU 首载可增 **数十秒**（与 autotest 长 load 一致） |

**建议（待用户确认 Debug/Release）**：
- 机制保留；Release 维持「仅缓存、不跑新 tuning」（当前行为，保护冷启动）
- 修正文案/命名；可选 Release 高级设置「允许 NPU 首次调优」读 DataStore
- CPU/GPU tuning 路径应单独评估是否需开关（OpenCL tuning 已 no-op）

### Attention Q/K 8bit（attention_mode=9）

| 维度 | 结论 |
|------|------|
| **机制** | `g_attention_mode_9=true` → `inferAttentionMode` **强制返回 9**，覆盖后端自动策略 |
| **自动策略（关开关时）** | NPU/GPU/OpenCL/Vulkan → **8**；CPU ≥2B → **14**（TQ4 KV + FlashAttention）；小模型 → 8 |
| **MNN 文档** | attention_mode 0/1/2/8/9/10；9 = Q/K 量化（见 transformers/README.md L208） |
| **Release 现状** | UI 仅 Debug，但 **L995–996 无 DEBUG 守卫** → 配置导入可在 Release 开启 mode9 |
| **NPU 开启 mode9** | 覆盖「NPU 强制 8」注释逻辑；**与「NPU 不支持 TQ4」不同轴**，但 3.6 上无 autotest 验证质量/稳定性 |
| **CPU 开启 mode9** | **降级**：自动会选 14（TQ4 KV），mode9 仅 Q/K 8bit，**可能更慢且更差** |
| **GPU 开启 mode9** | 覆盖 GPU 强制 8；文档称 GPU 支持 0/8/16，**9 是否稳定未验证** |
| **有效性** | **低/实验性**；`inferAttentionMode` 已按后端+模型体积优化；mode9 开关与 14618 稳定性路径无集成测试 |

**建议（待用户确认）**：
- **Release：禁止** mode9（Kotlin 加 DEBUG 守卫 + 导入忽略该键）
- **Debug：可保留** 供 CPU 对比 benchmark，UI 加「NPU/GPU 无效或风险」说明
- **或完全删除** 开关与 DataStore 键，减少与自动策略冲突

