# pre-QA · run-pre-qa · 2026-08-30

首轮 `git diff --stat HEAD`：41 files。随后按 STOP_6 决策修缺陷。

## 缺陷表（修后）

L1: ✅ 已删 `mnn_jni.cpp` / stub 的 NPU setter（`setUseQnnNpuNative` 等）。Kotlin 仍留 no-op 兼容。
L2: ✅ `DebugLogcatPump` 在 `started` 期间断流循环重挂（500ms）。
L3: 🔵 按 `keep-all` 留下设置页 UI + `graphify-out/.vocab.txt`。
L4: ✅ 已删 CMake 随包装 NPU so 块与 `LIGHTSPOT_PACK_NPU_RUNTIME`；Gradle 不再传 SDK 路径。`setup-mnn-llm.sh` 的 `MNN_QNN` 未动。
L5: ✅ Router 对废掉 NPU API 的调用已去掉；`setNpuBackend`/`setNoNpu` 为空操作。OpenCL/CPU/`loadModel` 未动。
