---
type: Session Memory Digest
title: Session — v14804-debug-disk-log-npu-dead-cleanup
description: Phase artifact (session-memory-digest.md) for change v14804-debug-disk-log-npu-dead-cleanup.
tags: [req-to-deliver, memory, phase-7, v14804-debug-disk-log-npu-dead-cleanup]
timestamp: 2026-08-30T08:05:23Z
change: v14804-debug-disk-log-npu-dead-cleanup
---
# Session Memory Digest

## 整段会话做了什么

本 change `v14804-debug-disk-log-npu-dead-cleanup` 从 Explore 走到 Phase 7，版本授权 **1.4.8.04 / 14804**。产品三主题：Debug 冷启动会话仓 + 本进程 logcat 泵 + 「保存近期 log」zip（SHA-256 对上才清分片）；`PerfLog`/`HomeTabTrace` 仅 Debug；拆 NPU 死路径（停 `QnnEnv.prepare` 空跑、停写 `qnn_*.log`、升级删旧文件、CMake 不再随包拷 QNN/NeuroPilot、JNI 删 NPU setter、Router 不再调废 API）。`scripts/setup-mnn-llm.sh` 的 `MNN_QNN` **不关**。Autotest 强制档改为 **0 自动 / 1 OpenCL / 2 CPU**。

STOP 决策链（摘要）：STOP_1 保存卡用 Unified 卡+按钮、保留 adb 广播、接受 14804；STOP_2 多条 must-fix（泵必达、清单后拆净、zip 边沿）并把 Autotest 去 NPU；STOP_3 文案「保存近期 log」、广播同套 zip+清、SHA 对上才清、视觉跳过；STOP_4 SHA-256；STOP_5 用户先 more-tasks 再进 QA；STOP_6 缺陷决策后用户 `user-verified-ok`（2026-08-30 16:00）。

STOP_6 五项：d-1 不影响 CPU/OpenCL/后续 MNN 则删干净 JNI NPU setter；d-2 杀进程再开也能继续抓 log；d-3 **keep-all** 设置页 UI+vocab 留下；d-4 **删除**随包装 so 逻辑和开关（不是默认 OFF）；d-5 不影响 CPU/OpenCL/MNN 则删 Router 对废 API 的调用。

Phase 6 QA 同会话还落地了三块旁路：① OpenCL 第一枪空 JSON 壳 → JNI `wipeLlmSessionKeepWeights` + 计数归零，收藏空壳最多同会话再生成 1 次且不 unload，阶段「生成中（重新生成）」；② 页内胶囊 live 采封面/视频 → `UnifiedCapsuleButton` 自动 SkipNested，语速必须继续用胶囊；③ 推理任务 CPU 标签改 `DeveloperBoard`。设置子页卡内行接到 `UnifiedCardRow`（开关行除外）。真机 Debug 与 Release 均过：会话仓/泵/zip/toast/任务历史/无新 qnn/玻璃还在/OpenCL+CPU 能加载；Release 无调试卡、无会话仓。Release 安装：`com.xmankevin.lightspot` `1.4.8.04` `lastUpdateTime=2026-08-30 15:52:07`。

## 踩坑与回退

- Autotest 拆 NPU 时曾把多个旧数字映射到同一后端（1/2/3/5→CPU，4→OpenCL）。用户纠正：同后端多档无意义，只留三档。勿再「兼容旧编号」。
- 播客全页语速颜色不对时，曾出现换成 `UnifiedOptionValue` 的冲动。用户要的是**同一颗胶囊**对齐卡内，根因是页内容 live 采封面。最终 SkipNested，禁止改调用组件。资讯「在 XXX 打开」是同一根。
- 产品已不用 NPU 时留下「默认 OFF 的随包装开关」仍算死路径。用户要求删 pack 逻辑，不是关开关。
- 收藏空壳：旧逻辑把空壳当「再跑也没用」。warmup `size=1` 后 reset 不清干净，`prompt_len`/`prefill_us` 残留。wipe 须打 `hist/drop/prompt_len_before/hist_after`；cheap retry 不得停在「加载模型中」。
- 工作区另有 `UnifiedSwitch` 拇指采样改动（卡片色 Combined）。规则禁止改开关实现；本 Phase 7 **未回滚**（无书面授权 restore）。
- 拆 NPU 全程对照 mem-135：不得伤 CPU/OpenCL/Main。

## 真机与单测债务

已过：`V14804LogAndSessionGuardTest`、`V14804NpuDeadPathGuardTest`、空壳守卫、NestedGlass SkipNested、`InferenceBackendTagVisualTest`、`SettingsCardRowConventionTest`。真机 Debug 会话文件例 `session-20260830-153710.log`（wipe 后 pre-init 计数归零，第一枪 strict 成功）。保存 zip 例 `LightSpot-session-20260830-150801.zip`。

未另测：SHA 写坏真机路径（单测锁）；导出广播真机另发（与按钮同一导出器）。Release 不能 `run-as` 看私有仓，用「无调试卡 + log 无会话仓/无新 qnn + 用户确认加载」验收。

## 建议写入 memory 的候选

- Debug 会话 zip 须写完并 SHA 对读一致才清空；失败短 toast，卡内不写结果句。§用户强调 · scene: debug-session-sha-clear · high
- 本进程 logcat 泵读不到则不得发版，禁止只靠推理 mirror 顶替。§用户强调 · scene: debug-logcat-pump-required · high
- NPU 须先清单再拆；拆不完或伤 CPU/OpenCL/Main 不发版。与 mem-135 合并补源，不另立矛盾条。§边界与禁区 · scene: npu-removal-orthogonal · high
- 产品不用 NPU 时禁止留「关着的随包装开关」；删 CMake pack / Gradle SDK 路径。不关 `MNN_QNN`。§实现陷阱 · scene: npu-pack-switch-is-dead-path · high
- 设置页 NPU 文案/vocab 可 keep-all，但不得再当可选加载档。§用户强调 · scene: npu-settings-vocab-keep · high
- Autotest 强制档只留 0/1/2，禁止多旧编号映射同一后端。§实现陷阱 · scene: autotest-three-tiers · high
- 说「样式/颜色」时禁止改调用组件；页内无底色胶囊用 SkipNested 对齐卡内。§历史反复 · scene: page-body-capsule-skipnested · high
- warmup/reset 须同一套 wipe+计数归零；空壳最多再生成 1 次、不 unload、阶段为重新生成。§实现陷阱 · scene: llm-warmup-wipe-counters · high
- 推理任务 CPU/`mnn_cpu` 标签须 DeveloperBoard，禁止与「端侧」Memory 共用 icon。§架构锚点 · scene: inference-cpu-backend-icon · high
