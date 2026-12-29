# Spec Drift Notes

格式：capability | 现状 spec 句 | 本 change 句 | 处理（改 delta / 接受漂移 / 推迟）

- [MODIFIED] app-architecture-snapshot · 整仓迁出容器直读在范围内，禁止再写非目标 | source: Phase3/5 | 已写入 delta
- [MODIFIED] rotation-page-state-preserve · 允许共用设置 L2 内容树；验收=表现不变+主线安装旋转包 | source: Phase3/5 | 已写入 delta
- [MODIFIED] ui-component-layering · ui/components 只留面板壳+Host | source: Phase3/5 | 已写入 delta
- [ADDED] app-cli-command-catalog · 列表卡可点须避开顶底栏；overlay 关闭钮不被首页顶栏裁死 | source: Phase5 QA | ref: CliHitGeometry.clipAgainstChrome
