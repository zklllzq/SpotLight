# Manual QA — v14719-unplanned-dep-bumps

> surface=`no-ui`，跳过视觉 mockup。下列仍须手测（STOP_2 d-7）：正文/jsoup、C/D/E 真机冒烟、玻璃方案 B/C。状态 Phase 5/6 填写。

## 自动化证据（Phase 5）

| 项 | 结果 | 证据 |
|----|------|------|
| `V14719UnplannedDepPinGuardTest` | PASS | `phase5-evidence.md` |
| `V14718ToolchainPinGuardTest`（version 已改为 1.4.7.19/14719；AGP/BOM/Coil 仍钉） | PASS | 版本号 task GREEN |
| 各批 `:app:assembleDebug` | PASS | 每批 BUILD |
| `:app:assembleRelease`（D/E/G/版本号） | PASS | 每批 BUILD |
| 玻璃五件套 + DialogWidth（每批结束） | PASS | 每批 BUILD |
| jsoup/译文/链接既有单测 | PASS | 批次 B + IthomeTable* |
| `compile*AndroidTest`（若有 androidTest 源码） | PASS（debug） | `compileDebugAndroidTestKotlin`；无 release 同名任务 |
| Haze / Backdrop 未升 | PASS | `haze = "2.0.0-alpha03"` / `backdrop = "2.0.0"` |

## 真机冒烟

| 场景 | 步骤 | 期望 | 状态 |
|------|------|------|------|
| 资讯正文块（B） | 打开含图文/链接的文章 | 块结构、链接、译文对齐正常；文案仍走 DisplayCopy | **PASS**（直板；界面无可见差，`accept-expected`） |
| 窗口/折叠姿态（C） | 横竖屏切换；**若有折叠屏/分屏**再测铰链与双栏 | 布局跟窗口；横竖屏页面树与升版前一致；**无折叠屏则本行标「未测」不得勾 PASS** | 横屏 OPD2515：**PASS**（图闪空 / 橡胶限位 / 滑块内光晕，用户 23:11 过关）。折叠铰链：**未测**（`stop6-d-foldable=skip-no-device`，不得勾 PASS） |
| 播客播放（D） | 播放/暂停/切集 | Media3 1.10 可播，无崩溃 | 会话未单独点名；整关 `user-verified-ok` |
| 文章内视频（D） | 打开含视频块文章 | 播放控件正常 | 会话未单独点名；整关 `user-verified-ok` |
| 云侧摘要/网络（E） | 触发摘要或刷新依赖 Retrofit/OkHttp 的路径 | 请求成功；无 OkHttp 5 崩溃 | 会话未单独点名；整关 `user-verified-ok` |
| AI 播客能力关闭 | 能力管理将 AI 播客设为「不运行」，再新建文章/每日/话题播客 | 不出现新卡片；Toast 提示去能力管理开启 | **PASS**（已修；用户过关） |
| 图片加载（E·Coil+OkHttp force） | 信息流封面 + 正文图 | 加载正常 | **PASS**（Ars prune 与 feed 对齐；用户过关） |
| 方案 B 玻璃 | 关液态玻璃；顶栏/底栏/弹窗/按压 | Haze 模糊在；按压形变在；非 tint-only | 会话未单独点名；整关 `user-verified-ok`（禁区自检：未关 Haze / 未 tint-only） |
| 方案 C 玻璃 | 开液态玻璃；同上 | Backdrop 在；禁降级 | OPD2515 心跳 `liquidGlass=true`；滑块光晕在方案 C 下用户过关。关玻璃对照会话未单独点名 |
| 版本 | 设置/关于 | 显示 1.4.7.19（A–F 全绿且已 bump 后） | 包 `1.4.7.19-debug` / 14719 / `lastUpdateTime=2026-08-22 23:09:19`；设置页文案会话未单独点名 |

**签署**：STOP_6 `user-verified-ok` · 2026-08-22 23:11 · 折叠 `skip-no-device`

## 禁区自检

- 未关 Haze、未 tint-only、未拆按压形变
- 未改 `RotationPageStatePreserver` 行为（C 批 diff）
- 未对批红做整文件 restore
