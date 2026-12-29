# memory-candidates draft — v14717-cpu-residency-npu-dead-cleanup

- [用户强调] 驻留开关语义改为仅 CPU 后端预载/跳过空闲卸载；OpenCL 不得靠此开关常驻 | scene: model-residency-cpu-only | source: Phase1 用户锁定 | confidence: high
- [边界与禁区] 收窄 OpenCL 驻留须显式覆盖 mem-076「禁削弱端侧驻留」子句；禁止借此关 Haze/拆形变/tint-only | scene: residency-vs-mem076 | source: Phase1 | confidence: high
- [架构锚点] NPU 运行时已拆除后，驻留/预载/autoFallback 不得再走 NPU 尝试链；安静窗保留通用 20s/45s | scene: npu-dead-cleanup | source: Phase1 | confidence: high

- [实现陷阱] AI 能力开关默认 choice=CLOUD_ONLY，DataStore 未就绪时会先开后关闪动；勿用「先默认关」或「先不画开关」换闪，须预读或整页就绪后再首帧渲染 | scene: capability-switch-hydration | source: Phase6 QA | confidence: high
- [测试与验证] 驻留/demand/释放/任务卡/取消 ANR/导入 tip 真机一轮验收通过后，才可 STOP_6；开关闪动可记已知残差不挡收尾须用户选 | scene: v14717-manual-qa | source: Phase6 | confidence: medium
