# memory-candidates — v14718-agp-compose-coil-bump

> Phase 3 创建。跨 change 教训在此 append；Phase 7 再决定是否晋升 project-memory。

<!-- format: - YYYY-MM-DD | scene | one-line lesson | confidence: low|medium|high -->

- 2026-08-22 | toolchain-split-batch | STOP_2 将「一次整包升」改为「先 AGP+Gradle，后 BOM+Coil+版本」以降低 Compose 归因成本；同分支顺序门禁，非两个 change。 | confidence: high
- 2026-08-22 | kgp-agp-out-of-matrix | KGP 2.4.10 + AGP 9.3.1 超出完整支持表时，须在 UPGRADE 写明，并区分 compile-red / runtime-red 停机，禁止视觉降级换绿。 | confidence: high
- 2026-08-22 | daemon-jvm-21 | Gradle Daemon 已钉 toolchain 21；工具链 change 的 UPGRADE/tasks 应写明，避免贡献者只装 JDK 17。 | confidence: medium
