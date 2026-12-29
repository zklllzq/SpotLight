---
type: Review Report
title: Critic — v14717-cpu-residency-npu-dead-cleanup
description: Phase 2 需求挑战报告（req-to-deliver）。
tags: [req-to-deliver, critic, phase-2]
timestamp: 2026-08-21T20:15:00+08:00
change: v14717-cpu-residency-npu-dead-cleanup
---

# 需求挑战报告：CPU 驻留限定与 NPU 死管线清理

## 已锁定前提（不挑战「是否做」，只挑战假设与缺口）

- 驻留仅 CPU；预载 `force-cpu-only`；开关默认 `false`
- mem-076 驻留子句 `accept-override`；JNI `deep-delete`；ContentionPolicy `must-fix-in-change`
- surface=`mobile-native`；版本 1.4.7.17 + README/UPGRADE

---

### 核心假设（需验证）

- **「deep-delete JNI 可控」**：假设能删掉 QNN/NeuroPilot 相关 native 而不留下 UnsatisfiedLinkError / stub 签名漂移。若删不全，半拆比「显式拒绝」更危险——为何仍把 deep-delete 当可交付默认，而不是失败时回退到 reject？
- **「默认 false 升级安全」**：假设改 DataStore 默认 `?: false` 即足够。老用户键已写成 `true` 时升级后仍常驻 OpenCL——默认变更对存量用户无效；是否假设「文案+行为门控」已够，还是隐含「必须迁移写盘 false」？
- **「force-cpu-only 预载不伤 OpenCL 用户」**：预载强制 CPU 时，用户若强制 OpenCL 摘要，后台可能短暂加载 CPU Main，占内存并触发 CPU warmup 发热脉冲——是否假设用户「宁可多余 CPU 预载」或假设「强制 OpenCL 时根本不预载」已写进需求但未验证？
- **「ContentionPolicy stub 与驻留同包不拖死」**：假设同 change 正修争用 Policy 不会阻塞驻留交付。Policy 现 wait≈ensureLoaded、yield 恒 true，修错会拖慢 PreVec 或放开争用——缺「修到何种可验收语义」的假设校验。
- **「mem-076 override 只碰驻留」**：假设审计/实现不会把 override 解读成允许热耗路径削弱视觉。缺数据：实现者如何在任务注释/单测中把两者切开？

### 缺失场景

- **存量开关已为 true 的 OpenCL 用户升级到 1.4.7.17**：行为变为「开关真、但不预载/不 skip unload」还是「迁移强制 false」？文案与真实行为不一致时的空态/首次打开设置提示？
- **能力档位混合**：多文摘要 AUTO、翻译强制 OpenCL、收藏强制 CPU——预载仍 force-cpu-only 时，是否与「仅 CPU 受益」故事冲突（后台 CPU 模型与前台 OpenCL 任务抢内存）？
- **压力抖动**：热/低内存/`uiPerformanceProtected` 抖动导致 skip 旗标翻转；OpenCL 任务结束后 30–60s unload 与 CPU 驻留旗标竞态——谁赢？
- **权限/空数据**：未部署 Main、仅 Embedding、mmap `npu/` 残留目录、导入配置仍带 NPU garbage 键——deep-delete 后清理失败怎么表现？
- **老用户 vs 新用户**：新装默认关 vs 老用户键 true；CPU-only 机（无 OpenCL）用户关掉开关后冷启动等待变长——是否接受？
- **HomeViewModel 驻留跳过 feed 刷新**：今日看 `getModelResidencyEnabled()`；默认 false 后多数用户恢复刷新，但「仅 CPU 且开关开」仍跳过——是否仍合理，还是应按「实际 skipIdleUnload 生效」？

### 优先级疑问

- **JNI deep-delete 是否真是 P0**：用户痛点是发热与误预载；Kotlin 门控 + 显式拒绝即可止血。deep-delete 是否伪紧急、把发布风险抬到驻留修复之上？
- **ContentionPolicy must-fix**：与发热主因（OpenCL 常驻）弱相关；是否被低估为「可 defer」却被标 must，挤占驻留/文案/单测带宽？
- **设置文案（mobile-native）**：若不改默认且不迁移存量 true，文案是唯一用户可见纠偏——是否被低估？
- **版本/文档**：mem-083 要求 UPGRADE 覆盖会话大主题——NPU 深删 + 驻留语义变更同条是否写清，还是薄摘要？

### 用户故事矛盾

- **故事 A**：「我开 OpenCL，不想发热」→ 关常驻 / 默认关。  
  **故事 B**：「我开开关想少等加载」→ 仅 CPU。  
  同一开关服务两类用户时，OpenCL 用户开开关**得不到**故事 B 的价值，却可能仍以为得到——价值句「以便少等」对 OpenCL 不成立。
- **故事 C**：「拆 NPU 不得影响 CPU/OpenCL」（mem-135）vs **故事 D**：「deep-delete NPU 管线」。深删若误伤 CPU mmap / OpenCL cachefile 路径，与 mem-135 直接冲突。
- **故事 E**：accept-override mem-076 驻留子句 vs **故事 F**：mem-087/076 视觉禁区。口头 override 驻留 ≠ 允许任何「为降温」改动——故事边界是否在 PRD 写清？

### 待解决清单（可写入 PRD 遗留问题）

- [ ] **T1** 存量 `model_residency_enabled=true`：仅靠行为门控，还是升级迁移写盘 `false`？
- [ ] **T2** 强制 OpenCL（或 AUTO 将落 OpenCL）时：是否**禁止一切预载**（含 force-cpu-only），避免 CPU 模型空占？
- [ ] **T3** JNI `deep-delete`：失败门槛是什么？是否允许实现中降级为 explicit-reject 而不再 Ask？
- [ ] **T4** ContentionPolicy：可验收的 CPU↔OpenCL 争用语义定义是否进 propose（否则 must-fix 无法测）？
- [ ] **T5** `HomeViewModel.autoRefreshOnResume` 与驻留旗标：跟开关键还是跟「CPU 驻留实际生效」？
- [ ] **T6** UPGRADE/README：是否必须单列「驻留默认关 + 仅 CPU + NPU 死代码清理」完整主题（mem-083）？
- [ ] **T7** mmap `npu/` 桶与 DataStore NPU 键：保留迁移清理 vs 运行路径彻底无视——边界？

### 记忆回归检查

| mem | 本需求是否可能再犯 | 建议门禁 |
|-----|-------------------|----------|
| mem-076 驻留/热耗 | 已 accept-override 驻留子句；仍可能借机砍视觉 | must-fix-before-propose（任务/单测写明禁视觉降级） |
| mem-087 ANR 视觉降级 | 若把发热修成去 Haze/tint-only | must-fix-before-propose |
| mem-135 NPU 拆除正交 | deep-delete 误伤 CPU/OpenCL | must-fix-before-propose |
| mem-034 争用单一来源 | stub 乱修或散落判定 | must-fix-before-propose（已选 must-fix） |
| mem-129 decode 不掉档 | 预载/争用改动导致连续任务掉速 | accept-risk（非本 change 主目标，须不故意引入） |
| mem-083 UPGRADE 全主题 | 文档薄摘要 | must-fix-before-propose |
| mem-056 TDD 同步 | 改驻留/Policy 不改测 | must-fix-before-propose |
| mem-010 禁缩短 prompt 换性能 | 无直接关系 | defer-to-prd |
| mem-042 禁擅自回滚 | 半拆失败时 restore | must-fix-before-propose（铁律提醒） |
| mem-118 glass DirtyGate | 无 UI 玻璃改动预期 | defer-to-prd |
