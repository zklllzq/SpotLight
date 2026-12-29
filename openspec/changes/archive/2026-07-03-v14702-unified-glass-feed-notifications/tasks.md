## 1. 版本与文档

### Task: 版本号更新

- [ ] 1.1 核对当前 `versionName=1.4.7.01` / `versionCode=14701`
- [ ] 1.2 写入 `versionName=1.4.7.02` / `versionCode=14702`（`app/build.gradle.kts`）
- [ ] 1.3 **BUILD**：`assembleDebug` 产物版本与目标一致
- [ ] 1.4 本 task 完成

### Task: README 与 UPGRADE 刷新

- [ ] 1.5 UPGRADE：新 1.4.7.02 块（glass 扩展、开关语义、L 形移除、回顶/Feed/通知/云端档位）
- [ ] 1.6 README：首部版本行与 1.4.7.02 对齐
- [ ] 1.7 自检：无重复段落、与实现一致
- [ ] 1.8 本 task 完成

## 2. 液态玻璃分派与 unified glass 扩展

- [ ] 2.1 **RED** 单元测试：`LiquidGlassDispatch` 开/关均返回 Solution B（1.4.7.02）
- [ ] 2.2 **GREEN** 实现分派 + `LocalLiquidGlassEnabled` 读取；更新 More Settings 文案
- [ ] 2.3 **RED** 测试：`UnifiedGlassSurface` 有/无 hazeState 降级
- [ ] 2.4 **GREEN** 扩展 glass 至 UnifiedButton 族 / BackToTop / Tip / Tag / TextField（页面 chrome 范围；mem-004 禁止改边距）
- [ ] 2.5 **BUILD** `assembleDebug`
- [ ] 2.6 本 task 完成

## 3. 顶栏背板显隐与 L 形移除

- [ ] 3.1 **RED** 测试：`frostedBackplateVisible` 与 scroll 信号推导
- [ ] 3.2 **GREEN** UnifiedTopBar refactor → `LiquidGlassBackgroundLayer`；scroll 联动 alpha + 渐隐 sync
- [ ] 3.3 **GREEN** 移除 L 形 chrome；独立 TopBar + NavigationRail；haze 采样链不变
- [ ] 3.4 **BUILD** + manual-qa 横屏顶栏/Rail
- [ ] 3.5 本 task 完成

## 4. 资讯内容页回顶

- [ ] 4.1 **RED** `ScrollBehaviorTest` / 文章回顶：index=0 offset=0；无 extra placement
- [ ] 4.2 **GREEN** Article 专用 one-shot `scrollToItem(0,0)` + programmatic cooldown ≥320ms
- [ ] 4.3 **BUILD**
- [ ] 4.4 本 task 完成

## 5. Feed 刷新与筛选动效

- [ ] 5.1 **RED** 测试：手动 refresh bypass 稳定窗；stable lazy key 不含 filterKey
- [ ] 5.2 **RED** 测试：Feed motion policy 320/520ms 对齐推理列表
- [ ] 5.3 **GREEN** HomeViewModel 手动刷新 immediate flush；事件驱动 pending flush
- [ ] 5.4 **GREEN** `rememberHomeFeedListMotionPolicy` + stable keys（mem-011 同步 sections；mem-033 dedup）
- [ ] 5.5 **BUILD**
- [ ] 5.6 本 task 完成

## 6. 推理通知静默化

- [ ] 6.1 **RED** 测试/断言：InferenceService channel IMPORTANCE_LOW
- [ ] 6.2 **GREEN** 迁移 channel；移除 DEFAULT 升级逻辑
- [ ] 6.3 **BUILD**
- [ ] 6.4 本 task 完成

## 7. AI 能力云端 DeepSeek 档位

- [ ] 7.1 **RED** DataStore + `DeepSeekModel.modelIdForCapability` override 测试
- [ ] 7.2 **RED** Config round-trip `capability_cloud_models`（CONFIG_VERSION=1）
- [ ] 7.3 **GREEN** AiCapabilitySettingsScreen 云端档位 picker；移除 trigger 默认（含 AI 画像、SearchHelper）
- [ ] 7.4 **GREEN** 导入导出双路径 + coerce 非法 model id
- [ ] 7.5 **BUILD** + `testDebugUnitTest`
- [ ] 7.6 本 task 完成

## 8. 集成 QA

- [ ] 8.1 `assembleDebug` exit 0
- [ ] 8.2 `testDebugUnitTest` exit 0
- [ ] 8.3 编写 `manual-qa.md`（glass、回顶、Feed、通知、云端档位、横屏）
- [ ] 8.4 本 task 完成

**本 change 跳过视觉 mockup 审阅**（visual-preview disabled · STOP_2 accept-risk）。
