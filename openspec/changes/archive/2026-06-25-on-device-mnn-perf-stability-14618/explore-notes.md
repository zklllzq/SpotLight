# explore-notes — on-device-mnn-perf-stability-14618

> Phase 1 | surface: mobile-native | version: 1.4.6.17→1.4.6.18 | investigator: **used**（大仓 + graphify 155 nodes 未收敛 + 需求 2/4 需 logcat 证据链）

## graphify query 结论

```bash
graphify query "端侧 MNN LLM 推理 load generate unload 连续失败 GPU Vulkan OpenCL LlmTaskRouter MnnNative"
```

- 155 nodes；核心簇：`MnnNative.kt` ↔ `LlmTaskRouter.kt` ↔ JNI `loadModel/generate/waitForGenerationIdle`
- 入口：Kotlin 路由 → `MnnNative` → `mnn_jni.cpp` → MNN `llm.cpp`

## 代码探索摘要（ASCII）

```
用户任务 → OnDeviceTaskQueue → LlmTaskRouter.ensureEngineLoaded
         → MnnNative.loadModel (GPU warmup/resize)
         → generateWithTimeout → MnnNative.generate → runGenerateBody
失败链 → safeUnloadForRetry() [默认 forceUnload=true，无视驻留]
       → ensureEngineLoaded 重载 / generation_busy 失败
       → InterruptedTaskDataStore → 推理列表「待重试」
```

## 需求 2 范围（用户补正 ×3）

**不只**「失败后不应卸载」——须解决 **MNN 3.6 升级后频繁端侧推理失败**（3.5 时代未出现）：用户反复点重试、或 UI 提示「检查模型加载」；模型驻留开启时仍被 retry 路径 unload。

**范围（用户纠正 STOP_1 ×2）**：
- ~~仅 AI 收藏单任务~~ → **所有现有 AI 能力**在端侧推理模式下均须修复
- ~~首要假设为多 chunk~~ → 用户尚未验证多 chunk；**AI 收藏**为当前已观测到的失败样例，**不代表**只修收藏

**修复层级**：优先改 **共享推理栈**（`LlmTaskRouter` / `generateWithTimeout` / `safeUnloadForRetry` / `ensureEngineLoaded` / `mnn_jni.cpp` / 驻留控制器），一次修复覆盖全部能力；能力特异逻辑（JSON/greedy/chunk/prefix）仅在共享层参数化，不做「只修收藏」补丁。

### 端侧 AI 能力矩阵（[AiCapability] 全量，用户可选端侧）

| 能力 | displayName | 典型任务类型 | 共享栈特征 |
|------|-------------|-------------|-----------|
| MULTI_SUMMARY | AI 摘要 | 每日/7天/收藏聚合/单篇摘要 | chunk + prefixCacheKey；freeformSummaryGreedyDecode |
| FAVORITE_SUMMARY | AI 收藏 | 收藏一句话+标签 | structuredJsonDecode；parse retry + unload 链 |
| TRANSLATION | AI 翻译 | 全文翻译 | translationGreedyDecode |
| AI_TOPIC_CLASSIFY | AI 分类 | 主题归类 | structuredJsonDecode |
| SEMANTIC_SEARCH | AI 搜索 | 语义重排 | Embedding + LLM rerank |
| PODCAST | AI 播客 | 播客文案 | 长文本 freeform |
| ARTICLE_QUICK_READ | AI 速览 | 单篇速览 | structured/freeform |
| HOME_INBOX_TRIAGE | AI 分流 | 收件箱分流 | structuredJsonDecode + inboxTriageBuckets |
| HOME_AI_REVIEW | AI 读后回顾 | 回顾生成 | freeform |
| AI_USER_PROFILE | AI 画像 | 画像更新 | 可端侧 |
| TOPIC_* / QUESTION_BOX / BRIEF_BUILDER / COGNITIVE_MAP / INTEREST_DRIFT | 主题/研究工具 | 各专题任务 | 经 [willUseOnDeviceForCapability] 统一路由 |

**autotest 已覆盖子集**：daily / yesterday / weekly / fav_summary / fav_tags / fav_tags_batch / translation / topic_classify（`scripts/autotest-ai.sh`）— Phase 6 须 **all** 端侧回归。

### 共享失败链（全能力共性）

```
任意 AiCapability（端侧）
  → ensureEngineLoaded(slot, forcedLevel)
  → generateWithTimeout(... flags: structured|translation|freeform|prefixKey|triage)
  → 空输出 / timeout / garbage / parse 失败
  → safeUnloadForRetry() [默认 forceUnload=true，15+ 调用点]
  → ensureEngineLoaded 重载 / generation_busy
  → 「端侧模型加载失败，请确认已部署并重试」或待重试
```

### Top 5 根因（平台级，覆盖全能力）

| # | 根因 | 影响面 |
|---|------|--------|
| 1 | **`safeUnloadForRetry()` 全能力 retry 链默认强制 unload**，无视 `OnDeviceModelResidencyController` | 收藏/翻译/摘要/分流等任一失败后均可能误卸载 |
| 2 | **`generateWithTimeout` + `MnnLlmEngine` 空输出/超时判失败**，文案误导为「模型未部署」 | 全能力 |
| 3 | **`ensureEngineLoaded` reload + `generation_busy`**（3.6 五档 forced level 变化） | 连续多能力/多任务 |
| 4 | **3.6 后端 generate 回归**（NPU greedy 链、GPU warmup crash、session reset skip） | 按后端与 decode 标志分化，但根在 JNI/路由 |
| 5 | **NPU 垃圾计数 / mmap 清理 / 版本升级清缓存** 级联 | 全能力 backend 回落 |

### 能力特异分支（共享栈参数，非独立补丁）

| 分支 | 能力示例 | 备注 |
|------|----------|------|
| `structuredJsonDecode` | 收藏、分类、分流 | session reset；parse retry unload |
| `translationGreedyDecode` | 翻译 | |
| `freeformSummaryGreedyDecode` | 摘要/播客/速览 | |
| `prefixCacheKey` | 多文摘要 chunk | 次要假设；GPU + OpenCL KVMeta |
| Embedding 独立栈 | 语义搜索、预向量化 | `MnnEmbedding` + `EmbeddingNpuGate` |

## 需求 4 GPU 崩溃

| 层级 | 位置 | 说明 |
|------|------|------|
| Native 首要 | `mnn_jni.cpp:1500–1562` load warmup | OpenCL/Vulkan resize SIGSEGV，JNI 不捕获 |
| Native generate | `runGenerateBody` + prefix cache 双次 generate | GPU 上 prefix + reset 组合 |
| Upstream | `third_party/mnn` opencl/vulkan | 3.6 device 相关 crash 可能需 patch |

## 需求 1 性能（MNN 3.6 特性）

- 已有 3.6.0 + encoder patch（`upgrade-mnn-360` 归档）；本次 **运行时调优**：decode/prefill、power mode、thread、tuning cache、draft/lookahead
- 触点：`mnn_jni.cpp` `buildRunConfigJson`、warmup 策略、`llm.cpp` patch、`LlmTaskRouter` power/forced reuse

## 需求 3 UI

- 删除 `InferenceTaskListScreen.kt` L701–724 `RetryReasonFilter` 横滑 chip 行
- 保留顶栏状态筛选「待重试」、卡片展示、组标题

## 关键改动文件

| 需求 | 文件 |
|------|------|
| 1+2+4 | `app/src/main/cpp/mnn_jni.cpp`, `LlmTaskRouter.kt`, `OnDeviceModelResidencyController.kt`, `MnnLlmEngine.kt`, **`MnnEmbedding.kt`**, **`EmbeddingNpuGate.kt`**, **`mnn_embedding_jni`** |
| 3 | `InferenceTaskListScreen.kt`（+ 清理 `RetryReasonFilter` enum/state） |
| 文档 | `README.md`, `UPGRADE.md`, `app/build.gradle.kts` |

## 测试覆盖与缺口

- 有：`OnDeviceModelResidencyControllerTest`（仅 preload）、`ForcedTierBackendReuseTest`、`LlmTaskRouterAutoFallbackOrderTest`
- **缺口**：GPU prefix cache、safeUnload+驻留、generation_busy、JNI warmup crash — 无单测；依赖 `autotest-ai.sh` 真机 **全能力**

## Phase 5 修复顺序（平台级，覆盖全 AI 能力）

1. **共享栈稳定性**：`safeUnloadForRetry` 驻留、`generateWithTimeout` 空输出/重试、`ensureEngineLoaded` busy（全能力）
2. **JNI/后端**：session reset、GPU warmup crash、3.6 decode 标志对齐（全能力）
3. **能力特异参数**：structured/translation/freeform/prefix 在共享层收敛，禁止单能力 hack
4. perf 调优（稳定性验证后）
5. UI 删 chip（可并行）

## Phase 6 QA 门禁（STOP_2 定稿）

**分阶段**（非一次 autotest all 全绿才允许进入 manual-qa）：

1. **Smoke**：BUILD + `autotest` 核心子集（daily + fav_tags + translation）端侧 L0
2. **Full sign-off**：`autotest --tests all --mode on_device` + `manual-qa.md` 全能力矩阵

复现矩阵：

1. autotest 核心子集 → 全量 all
2. 用户已观测：单篇 AI 收藏（回归样例之一）
3. 驻留 ON + 任意能力失败：`resetLlmSession` 不 unload，查 `unload_skipped` stage
4. 强制 Vulkan / OpenCL（GPU native 根修验收，**不接受 warmup 降级 workaround**）
5. 连续切换能力（摘要→翻译→收藏）
6. Embedding 栈：语义搜索端侧 + 预向量化 gate
7. （次要）多 chunk 摘要 + prefix cache

---

## STOP_2 决策锁定（需求修订，revise-req）

| ID | 决策 | 对 propose/实现的要求 |
|----|------|---------------------|
| stop2-d-1 | **含 Embedding 栈** | `MnnEmbedding` / `EmbeddingNpuGate` / embedding JNI 纳入全能力稳定性与 QA |
| stop2-d-2 | **驻留 retry：resetSession 不 unload** | 驻留 ON 时 retry 优先 `resetLlmSession`；**OOM / 槽位切换 / 显式 forceUnload** 仍 unload |
| stop2-d-3 | **GPU crash：native 根修 only** | 禁止以 skip warmup / 临时禁用 forced GPU 作为 ship 方案 |
| stop2-d-4 | **stability + perf 同 change** | 需求 1 与 2 同版本 1.4.6.18 交付；perf 在共享栈稳定后调参 |
| stop2-d-5 | **分阶段 QA** | smoke → full sign-off（见上） |
| stop2-d-6 | **必改失败文案** | 全能力：空输出/超时/busy 等须区分原因，禁止一律「请检查模型部署」 |
| stop2-d-7 | **直接移除待重试 chip** | 删 `RetryReasonFilter` 行；保留顶栏「待重试」筛选 |


## 需求分析报告：端侧 MNN 3.6 运行时稳定性

### 1. 问题定义

- **核心问题**：MNN 3.6 升级后，端侧推理 **失败率显著上升**（3.5 未出现），用户频繁重试或重新加载模型；GPU 后端必现崩溃；性能/功耗未达 3.6 预期。
- **来源**：用户反馈 + 与 `upgrade-mnn-360` 时间线对齐的回归。
- **紧迫性**：高——影响所有端侧 AI 能力可用性。

### 2. 利益相关方

| 角色 | 诉求 | 痛点 |
|------|------|------|
| 核心用户（端侧 AI） | 摘要/翻译/收藏等稳定一次成功 | 反复重试、加载等待、GPU 闪退 |
| 设置驻留用户 | 模型保持加载减少延迟 | retry 路径仍 unload，与承诺矛盾 |
| 开发/维护 | 可观测、可回归 | 失败链复杂，缺 GPU/prefix cache 单测 |

### 3. 约束

- 五约束（质量/负载/耗时/兼容/架构）不可默认牺牲
- 禁 androidTest；QA = installDebug + manual-qa
- 禁改 Unified chip 边距铁律（需求 3 为删除行，非改边距）
- 版本 1.4.6.18 已授权

### 4. 风险

| 风险 | 可能性 | 影响 | 应对 |
|------|--------|------|------|
| GPU prefix 禁用影响 CPU/NPU 路径 | 低 | 中 | 条件分支仅 GPU |
| 驻留+不 unload 导致 OOM | 中 | 高 | 保留 force unload 于 OOM/切换槽位 |
| upstream MNN patch 升级冲突 | 中 | 中 | 锁定 patch + setup 脚本验证 |
| perf 调优引入质量回归 | 中 | 高 | autotest + manual-qa 全能力 |

### 5. 建议方向（产品策略）

1. **平台级稳定性优先**：修共享推理栈，一次覆盖全部 AI 能力端侧路径；收藏仅为已观测样例。
2. **后端分治 + 统一 retry 策略**：GPU/NPU/CPU 分化在 JNI；unload/驻留/reload 在路由层统一，禁止 per-capability 补丁。
3. **全能力 QA 门禁**：autotest all + manual-qa 矩阵，非单点收藏验证。

### 6. 待确认问题

- GPU crash 复现设备/档位 → **accept-assumption**
- 失败范围 → **全 AI 能力端侧推理**（用户明确）；收藏为已观测样例
- perf 基线 → **accept-assumption**
