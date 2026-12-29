---
type: Implementation Retrospective
title: Implementation — v14804-debug-disk-log-npu-dead-cleanup
description: Phase artifact (implementation-retrospective.md) for change v14804-debug-disk-log-npu-dead-cleanup.
tags: [req-to-deliver, implementation, phase-5, v14804-debug-disk-log-npu-dead-cleanup]
timestamp: 2026-08-30T08:05:23Z
change: v14804-debug-disk-log-npu-dead-cleanup
---
# Implementation Retrospective

## Bug 修复链

1. **保存结果写在卡内**：用户要短 toast 带 `Download/文件名.zip`，卡内不再写结果句。改 `MoreSettingsScreen` + 导出器成功/失败回调。
2. **Autotest 拆 NPU 后堆重复映射**：首版把 1/2/3/5 都映射 CPU、4 映射 OpenCL。用户指出同后端多档无意义。改为 **0 自动 / 1 OpenCL / 2 CPU**。
3. **随包装 NPU 默认 OFF**：STOP_6 用户确认不使用 NPU 后要求删 CMake pack 块与 Gradle SDK 参数，不只留关着的开关。不关 `setup-mnn-llm.sh` 的 `MNN_QNN`。
4. **收藏空 JSON / warmup 脏会话**：OpenCL 加载后第一枪吐 `{"摘要":"","标签":[]}`。根因 warmup `size=1` 后 reset 不清干净。JNI `wipeLlmSessionKeepWeights` + `zeroLlmContextCounters`；`FavoriteEmptyShellRecoveryPolicy` 空壳最多再生成 1 次且不 unload；Router 阶段改为「生成中（重新生成）」。
5. **资讯「在 XXX 打开」/播客全页语速颜色**：页内容 live 采封面/视频。修在 `UnifiedCapsuleButton`：页内无显式底色时自动 `LocalSkipNestedGlassSampling`。语速必须继续用胶囊，禁止换成 `UnifiedOptionValue`。
6. **推理任务 CPU 标签 icon 与「端侧」相同**：`resolveBackendTagVisual` — CPU/`mnn_cpu` 用 `Icons.Outlined.DeveloperBoard`。

## 组件回归风险

- 拆 NPU 死路径不得影响 CPU/OpenCL/Main（mem-135）；JNI setter 删除前须确认加载序只走 OpenCL→CPU。
- 页内胶囊 SkipNested 不得变成按压 tint-only，也不得拆形变（mem-076）。
- 设置卡改 UnifiedCardRow 不得改 `UnifiedSwitch` 实现（规则已写死）。
- Debug 会话清空不得碰 `executionLogLines`、资讯/图片缓存。

## 反复修改与试错

- Autotest `normalizeForcedLevel`：勿再犯：拆死档不要用「兼容旧数字」堆重复映射。
- 播客全页语速：用户要的是**同一颗** `UnifiedCapsuleButton` 对齐卡内颜色，不是换 `UnifiedOptionValue`。勿再犯：说「样式/颜色」时禁止改调用组件。
- STOP_6：用户确认不使用 NPU 后要求删随包装 so 开关，不只是默认 OFF。勿再犯：产品已不用 NPU 时留下「关着的开关」仍算死路径。
- 空壳：旧逻辑把空壳当「再跑也没用」。wipe 后 `pre-init` 须 `prompt_len=0, prefill_us=0`；空壳 cheap retry 不得停在「加载模型中」。

## 最终行为

- **Debug**：冷启动 `files/debug_session_logs/` + 本进程 logcat 泵；256MB 滚动；设置「保存近期 log」zip 到 Download，SHA-256 对上后清本机分片；短 toast `已保存 Download/文件名.zip`；广播走同一导出器。Release **无**会话仓、无调试卡。
- **NPU**：不写 `qnn_env.log`/`qnn_probe.log`；升级删旧文件；CMake 不再随包拷 QNN/NeuroPilot；JNI 无 NPU setter；Router 不调废掉的 NPU API；加载序 OpenCL→CPU；Autotest 仅 0/1/2。设置页 NPU 文案/vocab **keep-all**。`MNN_QNN` 编译旗标不关。
- **收藏空壳**：warmup/reset 同一套 wipe+计数归零；空壳最多同会话再生成 1 次；空壳不 unload；阶段「生成中（重新生成）」。
- **页内胶囊**：无显式底色、非顶栏/卡/面板时自动 SkipNested；语速仍是 `UnifiedCapsuleButton`。
- **推理任务**：CPU 后端标签 `DeveloperBoard`，端侧仍 Memory，GPU 仍 Speed。
- **版本**：1.4.8.04 / 14804。真机 Debug + Release 用户 `user-verified-ok`（2026-08-30 16:00）。
