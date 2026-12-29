# critic-report — on-device-mnn-perf-stability-14618

## 需求挑战报告：MNN 3.6 端侧运行时稳定性 + 全能力修复（1.4.6.18）

### 核心假设（需验证）

- **假设：MNN 3.6 升级是频繁推理失败的主因** — 用户体感与升级时间线对齐，但未排除 DataStore 迁移、mmap 全清、五档 forced level 行为变化、或应用层 retry 逻辑在 3.6 change 中一并引入的叠加效应；若根因在 Kotlin 路由而非 native，「再调 MNN 特性」可能无效。
- **假设：共享栈一次修复可覆盖全 AI 能力** — 各能力 decode 标志（structured / translation / freeform / prefix / triage）、槽位（SUMMARY vs Embedding）、任务长度差异大；平台级 patch 若未分后端分任务验证，可能修复收藏却仍失败翻译/摘要。
- **假设：模型驻留 ON 时 retry 路径不应 unload** — 驻留是为降延迟；失败时不 unload 可能保留脏 KV / 坏 session，导致后续**更多**失败；「不卸载」与「清 session 重试」是否互斥未定义。
- **假设：3.5 时代「无此问题」可作为回归基线** — 无保存的 3.5 构建 autotest 日志或 t/s 基线；「相对 3.5 体感」无法客观验收 perf 项（需求 1）。
- **假设：GPU Vulkan/OpenCL 崩溃可在应用层 workaround** — 若 crash 在 MNN upstream resize/warmup，LightSpot 仅 skip warmup 可能掩盖问题或导致首次 generate 更慢/更垃圾；是否必须 upstream patch 未验证。
- **假设：移除待重试区 chip 不影响用户筛选待重试任务** — 顶栏「待重试」状态筛仍保留；若用户依赖按失败原因（超时/解析/加载）筛选，能力损失未量化。

### 缺失场景

- **连续异能力任务**：摘要完成 → 立即收藏 → 翻译；槽位/forced level/power mode 切换与 `generation_busy` 交互未在需求层写验收。
- **模型驻留 ON + 内存压力**：系统 low memory 时是否仍 skip unload？与「全能力稳定」在 OOM 边界的行为未定义。
- **强制 GPU 档 + 崩溃**：用户显式选 Vulkan/OpenCL 时进程 SIGSEGV — 应 fallback CPU 并 Toast，还是标记能力不可用？与 upgrade-mnn-360 已定义的 forced GPU fallback 是否一致？
- **NPU 垃圾计数持久化 skip NPU**：全能力端侧下用户强制 NPU 仍可能被 skip，表现为「失败/重试」；是否算本 change 范围？
- **Embedding 独立栈**：语义搜索端侧路径经 `MnnEmbedding` + gate，与 Main LLM 争用 NPU；全能力修复是否包含 Embedding，还是仅 SUMMARY 槽？
- **后台任务**：预向量化、静默收藏、播客后台与前台推理并发；失败是否计入「频繁失败」用户故事？
- **云端/端侧切换**：能力设为「离线端侧」时失败文案与重试 UX；与纯端侧用户路径是否同一验收标准？
- **Config 导入后首次推理**：version bump 清 mmap 后的冷启动失败是否与本 change 的「稳定性」验收重叠？

### 优先级疑问

- **P0：全能力频繁失败修复（需求 2）** — 理由充分，是用户主诉；但范围最大，与 perf/GPU/UI 四项并行是否 realistic？
- **P0：GPU 必现崩溃（需求 4）** — 进程级 fatal，应为 P0；若 native 修复周期长，是否允许 Phase 5 先 disable GPU warmup 降级 ship？
- **P1 vs P0：MNN 3.6 perf 调优（需求 1）** — 用户要 decode/prefill/功耗，但在稳定性未闭环前调参可能引入新回归；是否应 defer 到 stability 验证后？
- **P2：移除待重试 chip（需求 3）** — 纯 UX 减法，与核心失败链无关；是否应独立 task 避免分散 Phase 5 注意力？
- **可能被低估：autotest all 全绿作为 ship 门禁** — 组合爆炸（能力 × 档位 × 驻留）；一次 run 失败是否阻塞整 change，还是分 tier smoke + full sign-off？
- **可能被低估：单测缺口** — 共享栈改动大但无 JNI/GPU/驻留集成测；仅靠 manual-qa 可能无法防回归。

### 用户故事矛盾

- **故事 A**：「端侧推理要稳定、少重试」 vs **故事 B**：「失败时要 unload+reload+CPU 兜底保质量」 — 现有收藏路径 parse 失败会 aggressive reload；与驻留、低延迟目标冲突。
- **故事 A**：「全 AI 能力都要修好」 vs **故事 B**：「perf 优化降功耗」 — 更多 session 复用/更大 KV cache 可能增内存与功耗，与需求 1 降功耗可能对冲。
- **故事 A**：「GPU 用户要选 Vulkan/OpenCL」 vs **故事 B**：「GPU 不能闪退」 — 在 crash 未修前，是否应临时隐藏/禁用 GPU 档（产品决策未写）。
- **故事 A**：「3.6 升级带来性能红利」 vs **故事 B**：「3.6 后比 3.5 更不稳定」 — 同一版本 narrative 需 UPGRADE 文案小心，避免用户困惑。

### 待解决清单（可写入 PRD 遗留问题）

- [ ] **stop2-d-1** 全能力修复是否 **包含 Embedding 栈**，还是仅 Main LLM（SUMMARY 槽）？
- [ ] **stop2-d-2** 模型驻留 ON 时 retry：**永不 unload** vs **仅 resetLlmSession 不 unload** vs **OOM/槽位切换仍 unload** — 产品期望？
- [ ] **stop2-d-3** GPU crash 短期策略：**native 根修** vs **warmup 降级 + Toast** vs **临时禁用 forced GPU 档**？
- [ ] **stop2-d-4** 需求 1 perf 是否与需求 2 稳定性 **同 change 交付**，还是 stability 先 ship、perf 后续？
- [ ] **stop2-d-5** Phase 6 QA：**autotest all 一次全绿** vs **分阶段 smoke（daily+fav+translation）+ 全量 sign-off**？
- [ ] **stop2-d-6** 失败文案「请检查模型是否已部署」是否 **必须**在本 change 改为更准确原因（全能力）？
- [ ] **stop2-d-7** 移除待重试 chip 是否 **无争议** 直接做，还是需确认无用户依赖按原因筛选？
