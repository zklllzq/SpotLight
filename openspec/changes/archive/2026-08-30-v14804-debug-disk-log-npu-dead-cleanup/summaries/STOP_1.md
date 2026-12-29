# STOP_1 全文 · v14804-debug-disk-log-npu-dead-cleanup

## 阶段

Phase 1 Explore 完成。路径：explore-then-analyst。graphify 已有图，仅 query。investigator used。

## 一句话

Debug 冷启动会话落盘（256MB、zip 近 24h、成功后清空）+ 拆除 NPU 空手续与 JNI 加载死枝；版本 1.4.8.04；刷 README/UPGRADE。

## 核心问题 / 约束 / 风险

- 问题：logcat 丢行；`InferenceDiskLog` 仅推理+4MB+Download 镜像；`QnnEnv.prepare` 无 QNN 仍写 `qnn_env.log`；`PerfLog`/`HomeTabTrace` 两包刷 `Log.i`。
- 约束：D1–D12/D14–D15；D13 由用户覆盖为 1.4.8.04/14804；mem-135 正交拆 NPU；mem-076 不动玻璃；D11 不关 MNN_QNN；D7 不清任务历史。
- 风险：误伤 OpenCL/CPU；泵堵主线程；Release 误落盘；README 薄摘要（mem-083）。

## graphify

`InferenceDiskLog` / `QnnEnv.prepare` / `qnn_probe`+CMake / `LlmTaskRouter`→`setUseQnnNpu` / `ForcedBackendTier` / `PerfLog` / `HomeTabTrace` / `DebugTtsReceiver.onExportInferenceLog` / `ConfigExportImport.exportToDownloads`。

## investigator

used（[Locate NPU/log call sites](8f953b5b-03e8-4a5e-8047-ca6a35f96c76)）。补全：`AutotestConfigurator` 仍映射 NPU 档须改；`OnDeviceLlmDataStore` / 配置导入 coerce **keep**；`InferencePerfLogger` `Log.i` **keep**；已 DEBUG 的滚动/驻留诊断 **keep**。详表见 explore-notes「investigator 补全」。

## 建议 change / surface

change 已建：`v14804-debug-disk-log-npu-dead-cleanup`。surface 建议 mobile-native（更多设置 Debug 分组）。

## 未决

1. surface（建议 mobile-native）
2. 按钮文案
3. DebugTtsReceiver 广播导出去留
4. 接受 plan D13 被 1.4.8.04 覆盖

## 产出路径

- `openspec/changes/v14804-debug-disk-log-npu-dead-cleanup/explore-notes.md`
- `openspec/changes/v14804-debug-disk-log-npu-dead-cleanup/.req-deliver-state.json`
- `openspec/changes/v14804-debug-disk-log-npu-dead-cleanup/summaries/STOP_1.md`
- 输入 plan：`~/.cursor/plans/debug落盘log与npu死路径清理.plan.md`
