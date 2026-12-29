# manual-qa — on-device-mnn-perf-stability-14618

**目标版本**：1.4.6.18 / 14618  
**MNN**：3.6.0 | **包名**：debug `com.xmankevin.lightspot.debug`  
**设备**：OPD2515 / 31715590（Qualcomm QNN） | **sign-off 日期**：2026-06-24

> 分阶段：**Phase A** smoke → **Phase B** full sign-off（autotest all + 本表）。  
> **autotest 入口**：2026-06-24 起 `./scripts/autotest-ai.sh` 改经 `AutoTestLauncherActivity` 冷启动（原 Broadcast 需 `DEBUG_AUTOTEST` signature 权限，adb shell 无法送达）。

## Phase A — Smoke

| 项 | 期望 | 证据 | 状态 |
|----|------|------|------|
| assembleDebug | BUILD SUCCESSFUL | `./gradlew :app:assembleDebug` + `installDebug` 2026-06-24 | 通过 |
| 安装版本 | 1.4.6.18 | `adb shell dumpsys package …` → `versionName=1.4.6.18-debug` `versionCode=14618` | 待装包验证 |
| autotest 触发 | Launcher 可启动、日志有 `AutoTest: === START` | `/tmp/lightspot-autotest-daily-check.log`：`AutoTestLauncherActivity: start` + `START: 1/1 每日摘要` | 通过 |
| autotest smoke 子集 | `daily,fav_tags,translation` forced=0 | 见 Phase B autotest 表 | 进行中 |

## Phase B — 单元测试（代码 sign-off）

| 套件 | 覆盖 | 状态 |
|------|------|------|
| `ResidencyRetryUnloadPolicyTest` | 驻留 ON retry 不 unload；Main↔Lite / LLM↔Embedding 常规切换 | GREEN |
| `OnDeviceFailureMessageTest` | 空输出/超时/load/encode 分因文案 | GREEN |
| `GpuPrefixCachePolicyTest` | GPU 禁用 prefix cache | GREEN |
| `EmbeddingResidencyUnloadPolicyTest` | Embedding 驻留 unload 策略 | GREEN |
| `EnginePowerReusePolicyTest` | high↔normal power 复用 | GREEN |
| `PreVecEncodeBatchFailureTest` | 预向量化 batch encode 失败 vs gate defer | GREEN |
| `./gradlew :app:testDebugUnitTest --tests "com.xmankevin.lightspot.data.llm.*"` | 聚合 | BUILD SUCCESSFUL 2026-06-24 |

## Phase B — autotest（端侧 forced=0）

**命令**：

```bash
adb shell settings put system screen_off_timeout 600000
adb shell svc power stayon true
./scripts/autotest-ai.sh --tests all --mode on_device --forced 0 --no-lock-screen
```

**说明**：13 项全量（`AutoTestRunner.ALL_TEST_IDS`），脚本 `EXPECTED_RESULTS=13`、`MAX_WAIT=3600s`。单项 daily 在 QNN 上约 15–20min（多 chunk 摘要），全量预估 **2–4 小时**；测试前须唤醒设备并保持 USB 连接。

| 能力 | autotest 项 | 状态 | 备注 |
|------|-------------|------|------|
| 每日摘要 | daily | 进行中 | 2026-06-24 15:30 启动；log 见 `generateWithTimeout done ok backend=mnn_qnn tokens_s≈2.5–4.8` |
| 昨日/7天简报 | yesterday / weekly | 待测 | |
| 收藏摘要/标签 | fav_summary / fav_tags / fav_tags_batch | 待测 | |
| 翻译 | translation | 待测 | |
| 主题分类 | topic_classify | 待测 | |
| 文章洞察 / Inbox | article_insight / inbox_triage | 待测 | |
| 能力模型选择 | capability_model_choice | 待测 | |
| TTS / 播客 | tts_short / podcast_on_device | 待测 | 依赖 TTS/播客模型部署 |

**首次 autotest 失败记录（已修复）**：2026-06-24 15:18 `CRASHED=1` — 应用未运行 + Broadcast 未送达；非推理崩溃。

## Phase B — 驻留 + retry（全能力代表，人工 + logcat）

| 场景 | 步骤 | 期望 | 证据命令 | 状态 |
|------|------|------|----------|------|
| 驻留 ON + 收藏失败重试 | 设置开启模型驻留 → 端侧收藏失败 → 点重试 | 不 unload；stage 含 `unload_skipped` 或 `resetLlmSession` | `adb logcat -s LlmTaskRouter:* AutoTest:* \| rg unload_skipped\|resetLlmSession` | 待测 |
| 驻留 ON + 连续翻译 | 翻译失败后立即第二篇 | 无反复「加载模型」Toast | logcat `ensureEngineLoaded` / `loadModelNative` 计数 | 待测 |
| 连续多能力 | 摘要 → 收藏 → 翻译 | 无 `generation_busy` 连锁失败 | logcat `generation_busy\|OnDeviceFailure` | 待测 |

## Phase B — GPU forced（native 根修，人工）

> 代码：`mnn_jni.cpp` GPU 禁用 prefix cache；warmup 仅 size=1。须 **单独** forced 抽测，不可仅依赖 forced=0 autotest。

| 档位 | 场景 | 步骤 | 期望 | 状态 |
|------|------|------|------|------|
| GPU Vulkan | forced=2 | AI 能力管理 → 多源摘要 forced L2 → 端侧摘要一次 | 不 SIGSEGV；成功或 CPU fallback Toast | 待测 |
| GPU OpenCL | forced=3 | 同上 L3 或收藏端侧 | 同上 | 待测 |

**证据**：`adb logcat -s lightspot_mnn_jni:* \| rg SIGSEGV\|FATAL` 无崩溃；tombstone 无 `lightspot_mnn_jni`。

## Phase B — Embedding

| 场景 | 期望 | 证据 | 状态 |
|------|------|------|------|
| 语义搜索 query encode 失败 | UI 展示「Embedding 编码失败…」非关键词 silent 兜底 | `OnDeviceEmbeddingSearchException.Kind.ENCODE` + `SearchHelper` | 代码 + 单测 |
| 预向量化 batch encode 失败 | 车道标 Failed + `forEmbedEncodeFailed()` 文案 | `resolvePreVecEncodeBatch` + `markPreVecLaneFailed` | 代码 + 单测 |
| 预向量化 lane 正常 | 后台 batch 有 chunk 日志 | `LightSpot/VectorPrecompute` chunk 事件 | 部分（daily 运行中观察到 prevec gate） |
| 语义搜索端侧成功 | encode + rerank | logcat `LightSpot/AiSemanticSearch` | 待测 |

## Phase B — UI

| 项 | 期望 | 状态 |
|----|------|------|
| 待重试分组无原因 chip 行 | 无 `RetryReasonFilter` 行 | 代码已删（Task 5） |
| 顶栏「待重试」筛选 | 仍可用 | 待人工 |
| 卡片失败原因文案 | 分因展示 | 待人工 |

## Phase B — perf（体感，accept-risk）

| 项 | 期望 | 状态 |
|----|------|------|
| tokens_s / 阶段耗时 | log 可见；相对 1.4.6.17 不慢于 3.5 时代 | daily autotest 观测 `tokens_s=2.48–4.80`（QNN，2026-06-24） |

## 自动化命令速查

```bash
# Phase A smoke
./scripts/autotest-ai.sh --tests daily,fav_tags,translation --mode on_device --forced 0 --no-lock-screen

# Phase B full（13 项，长时）
./scripts/autotest-ai.sh --tests all --mode on_device --forced 0 --no-lock-screen

# GPU forced 抽测（人工改 forced 后跑单项）
./scripts/autotest-ai.sh --tests fav_tags --mode on_device --forced 2 --no-lock-screen
./scripts/autotest-ai.sh --tests daily --mode on_device --forced 3 --no-lock-screen
```

## 证据归档

- [x] `./gradlew :app:testDebugUnitTest --tests "com.xmankevin.lightspot.data.llm.*"` BUILD SUCCESSFUL
- [x] autotest Launcher 路径修复：`AutotestConfigurator.kt` + `scripts/autotest-ai.sh`
- [ ] 全量 autotest all 日志：`~/Desktop/LightSpot AI 自动化测试-*.txt`（完成后勾选）
- [ ] GPU Vulkan/OpenCL forced 抽测 logcat
- [ ] 驻留 ON 连续多能力 logcat

## 阻塞 / 后续

1. **Task 6**：版本 bump 1.4.6.18 — 需用户明确授权后再改 `app/build.gradle.kts`。
2. **全量 autotest**：在真机长时运行完成后，将 `RESULT/FAIL/SKIP` 表填入本节 Phase B autotest 表。
3. **GPU / 驻留**：须人工按上表执行并贴 logcat 片段完成 sign-off。
