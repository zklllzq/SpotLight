# Manual QA — v14707-glass-pipeline-arch

> 本 change 为架构收敛版，用户侧无新功能；QA 聚焦「视觉等价 + 流畅度 + 推理不受影响」。
>
> **STOP_5 决策 `skip-manual-qa`**：架构收敛无新功能，真机逐项 manual-qa 标 N/A；交付证据以单测回归 + assembleDebug 构建为准。

## 场景

| # | 场景 | 步骤 | 期望 | 证据 | 状态 |
|---|------|------|------|------|------|
| 1 | Home 滚动帧时 | Home 列表快速滚动 | 帧时与 1.4.7.06 持平或更优；无 blur 丢失 | N/A（skip-manual-qa） | N/A |
| 2 | 顶栏 Tag 按压 | 顶栏筛选 Tag 按压 + 横滑 | 形变/回弹/光晕完整；无裁切；无 Popup | N/A | N/A |
| 3 | 开 Menu | 点击菜单触发 | Menu 背板 blur 含筛选行；无纯色块 | N/A | N/A |
| 4 | 开 Dialog | 打开 UnifiedDialog | 背板 blur 完整；宽度不拉满；按压 FormField 不裁切 | N/A | N/A |
| 5 | 开 Panel | 打开 UnifiedPanel | 背板 blur 跟手；拖拽保玻璃；Tag 按压不降级 | N/A | N/A |
| 6 | 拖 Panel + 按 Tag | Panel 拖拽中按面板内 Tag | Tag 形变完整；Panel 拖拽不卡；保护窗激活 | N/A | N/A |
| 7 | B↔C 切换 | 设置切液态玻璃开关 | 切换帧无 double-sample / 漏 blur；无闪退 | N/A | N/A |
| 8 | 端侧推理并行 + 开 Dialog | 启动端侧推理（NPU 同档）+ 开 Dialog | Dialog blur 不变；PreVec 让路；主 LLM 不暂停 | N/A | N/A |
| 9 | API 31 钳制（若有 API 31 设备） | API 31 设备导入配置 liquid_glass_enabled=true | LocalLiquidGlassEnabled=false；渲染方案 B | N/A | N/A |
| 10 | 嵌套 Dialog（若有场景） | Dialog 内打开另一 Dialog | 内层 Dialog 采外层背板；无闪退 | N/A | N/A |

## 单测回归（8.1-8.2 已全绿）

```
铁律四件套：AnrNoDegrade / BlurBackend / PressBlurNoTintOnly / TagPressTransform
Scrim / Dispatch / ResolveIndependentOverlayBackdrop / DialogBackdropAndPressOverflow
新增：GlassSampleSession*(11) / GlassZBand(9) / LiquidGlassApi31(5) / GlassNoInference(1)
      / OverlayCaptureStack(5) / GlassSampleBridge(5) / UiProtectionWindow(5)
      / SolutionCNoHazeEffect(2) / HostExtension(3) / TagButtonHostEquivalence(5)
```

## 构建证据

```
./gradlew :app:assembleDebug → BUILD SUCCESSFUL
versionName: 1.4.7.07 / versionCode: 14707
```
