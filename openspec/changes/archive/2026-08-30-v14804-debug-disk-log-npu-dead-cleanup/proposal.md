---
type: Change Proposal
title: Proposal — v14804-debug-disk-log-npu-dead-cleanup
description: Debug 会话落盘+zip 带走；NPU 手续与加载死枝清完再发；1.4.8.04 文档。
tags: [req-to-deliver, proposal, phase-3]
timestamp: 2026-08-29T22:55:00+08:00
change: v14804-debug-disk-log-npu-dead-cleanup
---

## Why

真机 logcat 常被 ROM 配额丢掉，现有推理落盘太窄且会镜像公共 Download。产品已不跑 NPU，冷启动仍写「没打包」说明书，JNI/测试仍碰 NPU 死档。需要 Debug 从冷启动攒会话、设置页打包带走，并在发版前把 NPU 空手续与加载死枝清完。

## What Changes

- **Debug 全量会话落盘**（Release 不做）：冷启动后台写私有目录；上限 256MB 滚动；停持续 Download 镜像
- **本进程 logcat 泵必达**：泵读不到本进程记录则本 change **不得发版**
- **更多设置「调试」卡**：统一卡片；标题「保存近期 log」；副标题「打包近 24 小时到系统下载，成功后清空本机会话」；按钮「保存」。按钮左右/上下（T2）**defer**，实现可跟同组现网卡
- **zip**：近 24 小时（按文件时间）；打包时暂停写入；正在打包的分片不滚删。写出 MediaStore Downloads。**写完后重读文件并核对 SHA，一致才清空会话文件**；不一致不清空
- **adb 广播**：与设置页同一套 24h zip + 同一套成功/SHA/清空
- **不清**：任务历史 `executionLogLines`、资讯/图片缓存
- **变体**：`PerfLog` / `HomeTabTrace` 只 Debug；失败/探针/任务历史/`InferencePerfLogger` 一条 `Log.i` 等两包保留
- **NPU**：停 `QnnEnv.prepare` / `qnn_probe` 写文件；升级删旧 `qnn_*.log`。先排查全部代码与运行链路，确认清理范围与误伤处理，再拆 JNI/Kotlin 加载死枝与 Autotest NPU 映射。**拆不完或不解决完，不发版**。加载序仅 OpenCL→CPU。不关 `MNN_QNN` 编译。保留 NPU 档→CPU coerce
- **版本** 1.4.8.04 / 14804；README + UPGRADE **分写三主题**（会话落盘、logcat 变体、NPU 拆除）
- **不**改玻璃/形变/tint-only/chip 边距

## Capabilities

### New Capabilities

- `debug-session-disk-log`：Debug 会话仓、泵必达、zip+SHA 清空、设置/广播入口、变体收口

### Modified Capabilities

- `on-device-mnn-inference`：禁止 NPU 启动写文件与探针落盘；升级删旧 qnn 文件；加载死枝与 Autotest NPU 映射清完再发；不得误伤 CPU/OpenCL；不关 MNN_QNN

## Impact

- Kotlin：`AppContainer`、`InferenceDiskLog`、新会话 Store、`MoreSettingsScreen`、`DebugTtsReceiver`、`PerfLog`/`HomeTabTrace`、`LlmTaskRouter`/`MnnNative`、`QnnEnv`、`AutotestConfigurator`
- Native：`mnn_jni.cpp` / `qnn_probe.cpp` / CMake 链接（不关 libMNN QNN 编译）
- 导出：`ConfigExportImport` 仅作 MediaStore 样板，配置导出行为不变
- 测试：守卫单测（变体、SHA 清空、NPU 死枝、Autotest 映射）
- 文档：README、UPGRADE 1.4.8.04 块
- **不在范围**：androidTest；缩短 LLM prompt；改驻留开关语义；重编 MNN

## 项目记忆合规

| 条目 | 遵守方式 |
|------|----------|
| mem-135 | 拆 NPU 不得伤 CPU/OpenCL；伤则不发版 |
| mem-142 | 加载/测试不得再走 NPU 尝试 |
| mem-034 | 拆开关不旁路 ContentionPolicy |
| mem-076 / 141 | 不碰玻璃/形变/驻留视觉 |
| mem-010 | 不缩短 prompt |
| mem-083 | UPGRADE/README 三主题写全 |
| mem-042 | 半拆向前修或停发，禁止 restore |
| mem-181 | 文案已 Ask 锁定，禁止代写 |
| mem-151 | 不并行 debug+release Kotlin compile |
