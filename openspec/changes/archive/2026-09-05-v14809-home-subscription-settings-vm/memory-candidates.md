# Memory Candidates
- [实现陷阱] Compose 快照态（collectAsState/remember）判空被编译器误报「Condition is always true」时，用 `@Suppress("SENSELESS_COMPARISON")`，不要为消警告加冗余条件 | scene: compose-snapshot-senseless-comparison | source: Phase5 | confidence: medium
- [实现陷阱] 压 M3 internal（INVISIBLE_MEMBER/INVISIBLE_REFERENCE）的告警不要再加抑制名（UNSUPPORTED/UNSPECIFIED 等），会引入第二条「UNSPECIFIED」告警；保留原有一对即可 | scene: m3-internal-suppress-names | source: Phase5 | confidence: medium
