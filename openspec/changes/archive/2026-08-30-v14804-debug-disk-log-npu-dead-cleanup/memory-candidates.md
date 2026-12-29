# Memory Candidates

- [用户强调] Debug 会话 zip 须写完并 SHA 对读一致才清空；不一致必须保留会话文件 | source: Phase3 STOP must-fix | confidence: high
- [用户强调] 本进程 logcat 泵读不到则不得发版，禁止只靠推理 mirror 顶替 | source: Phase3 | confidence: high
- [用户强调] NPU 须先清单再拆，拆不完或不解决完不发版 | source: Phase3 | confidence: high
- [实现陷阱] Autotest 拆 NPU 后不得把多个旧档位都映射到同一后端；只留 0 自动 / 1 OpenCL / 2 CPU | source: Phase5 用户纠正 | confidence: high
