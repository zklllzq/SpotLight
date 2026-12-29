# NPU 死路径清单（task 1.1 · mem-135）

> 拆 NPU 不得影响 CPU/OpenCL/Main。`ForcedBackendTier.coerce` / 导入剥离 / `MNN_QNN=ON` **保留**。

## 写文件（须停 + 升级删旧）

| 点 | 路径 | CPU/OpenCL/Main |
|----|------|-----------------|
| `QnnEnv.prepare` | `native/QnnEnv.kt` → `filesDir/mnn_data/qnn_env.log` | 否（仅诊断） |
| `qnn_probe.cpp` | `filesDir/.../qnn_probe.log` | 否 |
| `AppContainer` IO | L1481 `QnnEnv.prepare(ctx)` | 是（启动序；删调用不得挡 `MnnNative.ensureLoaded`） |

## 加载死枝（须拆）

| 点 | 路径 | 备注 |
|----|------|------|
| JNI flags / health / probe | `mnn_jni.cpp` `setUseQnnNpuNative` / `npuHealthCheck` / `runProbe` | 现网无 `setUse*(true)` |
| Kotlin JNI 封装 | `MnnNative.kt` | |
| stub | `mnn_jni_stub.cpp` | 须同步删符号 |
| CMake | `qnn_probe.cpp` + QNN_HEADERS + HEALTH_CPU_TWIN | 不关 `MNN_QNN` |
| Router | `LlmTaskRouter` `setNpuBackend` / `setNoNpu` / fallback Toast | Main/OpenCL 路径只清 flag |

## Autotest

| 点 | 现状 | 目标 |
|----|------|------|
| `normalizeForcedLevel` | 0 自动 / 1 OpenCL / 2 CPU；不得落 NPU |

## 保留

`ForcedBackendTier.coerce` / `migrateStoredTierToFourTier` / `ConfigExportImport.normalizeImported*` / `applyNpuAndMainLiteRemovalV14716` / `scripts/setup-mnn-llm.sh` `-DMNN_QNN=ON` / mmap `npu/` 桶清理。
