# Proposal — v14706-backdrop-liquid-glass-c

## 背景

1.4.7.05 之后会话：正式接入 Kyant Backdrop 作为液态玻璃**方案 C**；统一组件接线/调参；遮罩跟手；统一交互 chrome / Tag 按压；弹窗铁律；资讯刷新与冷启动分流卡。版本 bump 至 **1.4.7.06 / 14706**（用户授权）。

## 目标（已实现）

- 开关 ON → 方案 C（Backdrop 2.0.0）；OFF → 方案 B（Haze）；`compileSdk` 37
- 顶栏/底栏/菜单/弹窗/面板/卡片/按钮/标签/输入栏/侧栏接入统一管线
- ANR 场景禁止降级视觉（Haze/形变/回弹）；回归单测死断言
- Tag 接 `UnifiedInteractiveChrome`（禁 Popup 双图层）
- Feed：warmed 优先、defer 不早标 lastLoaded、uiVsDisk 对账
- 冷启动分流卡占位高度，避免半张跳高
- README / UPGRADE §1.4.7.06 完整会话总结

## 非目标

- 不改 DataStore `CONFIG_VERSION`
- 不分发/打包文档

## 能力触及

- `liquid-glass-rendering`（方案 C 正式）
- `feed-refresh-visibility`（bootstrap/defer 灌入）
- UI unified interactive chrome / dialog（规则 + 单测）
