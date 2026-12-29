# critic-report — upgrade-mnn-360

## 需求挑战报告：MNN 3.6.0 升级 + GPU 后端五档可选

### 核心假设（需验证）

- **假设：MNN 3.6.0 与现有已导入 .mnn/.zip 模型前向兼容** — 大版本跳跃常伴随算子/schema 变更；未验证前「只换 tag」可能导致 silent 质量下降或 load 失败，full-slot-retest 成本被低估。
- **假设：LightSpot llm 补丁可稳定 auto-patch 到任意 3.6.x** — `setOpEncoderNumberForCommit` 是 fork 能力；3.6.0 的 `llm.cpp` 结构若已变，脚本 patch 可能每次升级都需人工介入，与「自动化」叙事矛盾。
- **假设：用户显式选 GPU(Vulkan) 时设备均可用 Vulkan** — 部分机型 OpenCL 可用而 Vulkan 驱动不完整；无清晰 fallback 策略时，用户选 Vulkan 却频繁落 CPU 会判为「选项无效」。
- **假设：五档（自动/NPU/GPU Vulkan/GPU OpenCL/CPU）可无痛替换原四档** — DataStore 现 `coerceIn(0,3)`、export/import、Autotest forced level、legacy L1–L5 映射均绑定 0–3；未定义迁移规则则老用户「GPU(2)」语义会变。
- **假设：MNN 3.6.0 + GPU UI + Embedding 五档 + full-slot QA 同属一个 change 可按期交付** — 三条独立风险线（native 编译、路由/UI、全能力 QA）并行，任一阻塞即拖垮版本 1.4.6.17。

### 缺失场景

- **Vulkan 选中但 load 失败**：应 toast？静默 fallback CPU？是否计入推理任务失败？与「强制档位 strict」语义未定义。
- **OpenCL 与 Vulkan 互斥失败中间态**：路由若误设双 true，native 行为未在需求层约定验收标准。
- **自动档 GPU 路径**：原 auto 对 Qwen3 先试 Vulkan 再 OpenCL；改为五档后「自动」是否仍保留 heuristic，还是纯 NPU→?→CPU？未写清会与用户「自动=省心」预期冲突。
- **Embedding strict NPU 档**：扩展 GPU 档后，`strictNpu` 与 GPU(Vulkan/OpenCL) 组合语义未定义（Embedding 当前无 GPU 路径实现）。
- **NPU 垃圾计数 + 新 MNN 版本**：升级 3.6.0 会触发 garbage reset，但用户强制 NPU 档可能在垃圾窗口内仍被 skip — 与「强制 NPU」用户故事是否一致？
- **Config 导出/导入跨版本**：新增档位值或重编号后，旧备份恢复时的降级策略未定义。
- **Main Lite 与 Main 共用 forced level**：五档变更是否同步到所有 SUMMARY 能力子项？合并组「混合配置」展示如何更新？
- **无网络 + 强制 GPU**：离线时 GPU 后端初始化失败是否与云端降级逻辑交互？（运行方式=端侧时）

### 优先级疑问

- **P0：MNN 3.6.0 构建通过** — 理由充分，是基线。
- **P0：五档 UI + 路由** — 与 MNN 升级耦合，若 3.6.0 BUILD 阻塞，UI 无法真机验证；是否应先 BUILD 再 UI，还是并行？
- **P0：full-slot-retest** — 用户已选，但「全部 AI 能力 × 五档 × Main/Lite/Embed」组合爆炸；未划边界时 QA 可能无法在本 change 内闭环，却阻塞 ship。
- **可能被低估：legacy forced_level=2 迁移** — 现网用户 GPU 档=OpenCL；重编号后若映射错误，等于 silently 改用户后端偏好，影响面大于文档更新。
- **可能被低估：KleidiAI 1.14→1.16** — 与 MNN 3.6.0 绑定，setup 脚本 sentinel 失效会导致 BUILD 失败，非纯文档问题。

### 用户故事矛盾

- **故事 A**：「我要显式 GPU(Vulkan)」 vs **故事 B**：「自动模式应智能选最快后端」 — 五档后 auto 的 GPU heuristic 若保留，与「GPU 分轨」产品语言可能重复；若移除，auto 行为回归可能变慢。
- **故事 A**：「升级 MNN 提升推理质量/速度」 vs **故事 B**：「full-slot 全量重测才 ship」 — 前者希望快发版获益，后者要求长 QA；同一 change 内目标冲突。
- **故事 A**：Embedding「自动=NPU 优先」 vs **故事 B**：Embedding 也要 GPU(Vulkan/OpenCL) — Policy 需重写，与 Main 路由五档是否一致未对齐（用户要求文案一致，实现复杂度不同）。
- **故事 A**：「端侧档位失败可 fallback CPU」（现 forced 1–2） vs **故事 B**：「GPU(Vulkan) 强制就是 Vulkan」 — strict vs fallback 边界未定义。

### 待解决清单（可写入 PRD 遗留问题）

- [ ] **stop2-d-1** 五档枚举值与 legacy `forced_level=2(GPU)` 的迁移映射表是否必须在 propose 前定稿？
- [ ] **stop2-d-2** 用户选 GPU(Vulkan) 且 load 失败时：strict 失败 vs fallback CPU，产品期望哪一种？
- [ ] **stop2-d-3** 「自动」档是否保留 Qwen3→Vulkan→OpenCL heuristic，还是改为固定顺序？
- [ ] **stop2-d-4** Embedding GPU 档是否 strict（不回退 CPU）还是与 Main 相同 fallback 规则？
- [ ] **stop2-d-5** full-slot-retest 是否允许分阶段（BUILD smoke → 全能力 sign-off），还是必须同一 manual-qa 全绿？
- [ ] **stop2-d-6** auto-patch-in-setup 失败时是否阻断 BUILD/ship（无 silent stub）？
- [ ] **stop2-d-7** MNN 3.6.0 升级后已导入模型零重导假设是否接受风险，还是 propose 须含「抽样重导」task？
