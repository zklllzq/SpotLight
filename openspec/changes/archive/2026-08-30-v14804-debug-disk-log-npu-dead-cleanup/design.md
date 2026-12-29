---
surface: android-native
req-deliver-change: v14804-debug-disk-log-npu-dead-cleanup
version-bump-authorized: true
visual-preview-enabled: false
---

# Design: v14804-debug-disk-log-npu-dead-cleanup

## Context

`InferenceDiskLog` 仅 Debug、仅推理 tag、约 4MB，并镜像 Download。`QnnEnv.prepare` 无 QNN 仍写 `qnn_env.log`。`PerfLog`/`HomeTabTrace` 两包 `Log.i`。用户锁定：会话只 Debug、256MB、zip 24h、SHA 对上才清空、泵必达、adb 与设置同一套、NPU 全链路清完再发、文案「保存近期 log」。

## Goals / Non-Goals

**Goals:**

1. Debug 冷启动会话仓 + 本进程 logcat 泵（读不到不发版）+ 推理 mirror。
2. 设置页/广播：zip 近 24h → MediaStore → SHA 复核 → 清空会话。
3. 停 Download 持续镜像；停 qnn 写文件；升级删旧 qnn 文件。
4. 清单后拆除 JNI/Kotlin NPU 加载死枝与 Autotest NPU 映射；序仅 OpenCL→CPU。
5. 变体收口；版本 1.4.8.04；文档三主题。

**Non-Goals:**

- 关 `libMNN.so` `-DMNN_QNN=ON`。
- 改驻留开关语义、玻璃/形变/tint-only、chip 边距。
- Release 全量落盘；androidTest。
- 清空任务历史/资讯缓存。
- 定死按钮在右还是在下（T2 defer）。

## Decisions

### D-store — 会话仓

- **选择**：`filesDir` 分片；单后台线程；256MB 删最旧；`InferenceDiskLog` 改为 thin wrapper 进同一仓。
- **理由**：D3/D4；不堵主线程。
- **备选**：沿用单文件 4MB — 否决（不够带走）。

### D-pump — 泵必达

- **选择**：Debug 进程读自身 logcat 写入会话仓。初始化失败或持续读不到 → 视为未完成，**不得发版**（守卫/真机验收须证明泵有行）。
- **备选**：泵尽力而为 — 用户否决。

### D-zip — 暂停写入 + mtime + SHA

- **选择**：zip 前暂停写入；按分片 mtime 取 24h；源分片在打包中不滚删。MediaStore 写完后重读字节算 SHA，与写出前摘要一致才清空。失败保留会话并提示。
- **备选**：insert 成功即清空 — 用户否决。

### D-ui — 文案锁定，版式 defer

- **选择**：`UnifiedCard` + 统一按钮 + `DisplayText` 标题/副标题。字已锁。左右/上下跟现网调试组即可。
- **理由**：T2 defer；禁 Material Button。

### D-adb — 同一导出器

- **选择**：广播与按钮走同一 `exportRecentSessionZip`（含 SHA/清空）。
- **备选**：广播仍只拷推理文件 — 用户否决。

### D-npu — 先清单后拆，拆不完不发

- **选择**：先列出 Kotlin/JNI/CMake/Autotest/运行时写文件点与 CPU/OpenCL 影响；再删 `QnnEnv.prepare` 空跑、`qnn_probe` 链接、`setUseQnn/Mtk`、health、Autotest NPU 映射。coerce/导入剥离保留。CMake `LIGHTSPOT_PACK_NPU_RUNTIME` 默认 OFF 可留。不关 MNN_QNN。
- **备选**：只停写文件留 JNI — 用户否决（须清完）。

### D-variant — C2/C3

- **选择**：`PerfLog`/`HomeTabTrace` 加 DEBUG 门。C3 列表两包保留。

## Risks / Trade-offs

| 风险 | 应对 |
|------|------|
| ColorOS 仍不给本进程 logcat | 泵必达 → 不发版；不得改成「尽力而为」 |
| SHA 重读失败误不清 | 提示失败；不清空 |
| 拆 JNI 伤 OpenCL | 清单+加载单测；伤则不发 |
| 256MB 占空间 | 滚动；zip 只 24h |
| 借 ANR 砍玻璃 | mem-076 禁；不在范围 |

## Migration Plan

1. 升级：删 `filesDir/mnn_data/qnn_env.log` 与已知 tmp `qnn_probe.log`（两包）。
2. 停 Download 持续镜像；旧 `lightspot_inference_debug.log` 不再写。
3. 无回滚脚本；半拆禁止 git restore（mem-042），向前修或停发。

## Open Questions

- 按钮在右还是在下（T2 defer）。

## 项目记忆合规

同 proposal 表：mem-135/142/034/076/083/042/181；不碰 mem-010/132/062。

## 测试覆盖图

| 面 | RED/验收 |
|----|----------|
| NPU 无写文件 | 冷启动不得创建 `qnn_*.log` |
| Autotest | 0 自动 / 1 OpenCL / 2 CPU；不得落 `ForcedBackendTier.NPU` |
| 加载旗标 | 不得 `setUseQnnNpu(true)` / `setUseMtkNpu(true)` |
| OpenCL/CPU | 既有加载单测仍绿 |
| 变体 | Release 无 `LSPerf` / `HomeTabTrace` |
| 会话仓 | Debug 有、Release 无、无 Download 镜像 |
| 泵 | 无行则门禁失败 |
| zip/SHA | 不一致不清空；清空不含任务历史 |
| 文档 | UPGRADE 三主题 |
| 真机 | installDebug + `manual-qa.md`；禁 androidTest |

## 统一审计报告

> 分支：main | 更新：2026-08-29T23:00:00+08:00

### 一句话结论

方案能做：文案、SHA-256 清空、泵必达、NPU 清完再发都已锁；视觉小样已跳过。泵读不到就不发、SHA 用 SHA-256 已确认。

### 阶段状态

| 阶段 | 状态 |
|------|------|
| 0A | 跳过（问题与方案已清） |
| 0B | 跳过（本轮不跑 health 栈） |
| 1 CEO | DONE |
| 2A | 跳过（已有 design） |
| 2B-a | DONE（文案已锁；版式 defer） |
| 2B-b | 跳过（visual-review-no） |
| 3 eng | DONE（测试覆盖图已写） |
| 4 根因 | 跳过（非缺陷调查） |

### 你已确认的决定

安卓；不要小样；保存近期 log 文案；广播同 zip 且成功后清空；泵必达；SHA 对上才清空；zip 暂停写+mtime；NPU 清单后拆完才发；Autotest 去掉 NPU；1.4.8.04；文档三主题。

### 待你决定

无（STOP_4 Ask 已填：泵读不到不发；SHA-256）。

### 专业修改摘要

- `visual_preview` 关闭并豁免签字。
- tasks 第 7 组改为跳过 mockup。
- 补测试覆盖图；建议 SHA-256。

### 明确不做

关 MNN_QNN；改驻留/玻璃/chip 边距；Release 全量落盘；androidTest；清空任务历史。

**Memory 合规：PASS**（mem-135/142/034/076/141/083/042/181；未触 mem-010/132/062）

**VERDICT:** 可实施（DONE_WITH_CONCERNS）
