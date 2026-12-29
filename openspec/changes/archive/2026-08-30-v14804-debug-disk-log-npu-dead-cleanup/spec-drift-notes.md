# Spec Drift Notes

格式：`- [ADDED|MODIFIED|REMOVED|RENAMED] capability/<name> · 一句话变更 | source: Phase5|Phase6 task/QA | ref: <文件或模块>`

- [MODIFIED] debug-session-disk-log · 保存成功/失败改为短 toast（`已保存 Download/文件名.zip`），卡内不再写结果句 | source: Phase6 QA | ref: MoreSettingsScreen / DebugSessionZipExporter
- [MODIFIED] on-device-mnn-inference · 删除随包装 NPU so 的 CMake/Gradle 开关，不只默认 OFF | source: Phase6 STOP_6 d-4 | ref: CMakeLists.txt / app/build.gradle.kts
- [MODIFIED] on-device-mnn-inference · Autotest 强制档只留 0 自动 / 1 OpenCL / 2 CPU，禁止多旧编号映射同一后端 | source: Phase5 用户纠正 | ref: AutotestConfigurator / scripts/autotest-ai.sh
- [ADDED] on-device-mnn-inference · 停写 qnn_env/qnn_probe；升级删旧文件；拆 JNI NPU setter 与 Router 调用 | source: Phase5 task 1 | ref: QnnEnv / MnnNative / LlmTaskRouter
- [MODIFIED] on-device-mnn-inference · 设置页 NPU 文案/vocab 按 keep-all 留下，但不得再作为可选加载档 | source: Phase6 STOP_6 d-3 | ref: LlmSettingsScreen
- [ADDED] on-device-mnn-inference · warmup 后 wipe 会话并清零 prompt_len/prefill/decode/sample；reset 走同一套 | source: Phase6 QA 空壳 | ref: mnn_jni.cpp wipeLlmSessionKeepWeights
- [ADDED] favorite-summary-quality · 收藏空 JSON 壳最多同会话再生成 1 次；空壳不 unload；阶段为「生成中（重新生成）」 | source: Phase6 QA | ref: FavoriteEmptyShellRecoveryPolicy / LlmTaskRouter
- [ADDED] glass-sample-unified-page-source · 页内无显式底色的胶囊自动 SkipNested，禁止换成 UnifiedOptionValue | source: Phase6 QA 语速/资讯「在 XXX 打开」 | ref: UnifiedCapsuleButton
- [ADDED] inference-task-list-ui · CPU/`mnn_cpu` 后端标签用 DeveloperBoard，与「端侧」Memory 区分 | source: Phase6 QA | ref: InferenceTaskStatusAndBackendTags
- [ADDED] ui-component-layering · 设置卡内左文案+右控件须 UnifiedCardRow（开关行除外） | source: 同会话设置规范 | ref: UnifiedCardRow / settings-card-row.mdc
