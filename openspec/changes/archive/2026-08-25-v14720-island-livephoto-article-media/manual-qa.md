# Manual QA — v14720-island-livephoto-article-media

> surface=`android-native`。视觉 mockup 在 Phase 4 定稿；本表 Phase 5/6 填状态。禁 androidTest。包名 debug=`com.xmankevin.lightspot.debug`。

## 自动化证据（Phase 5）

| 项 | 结果 | 证据 |
|----|------|------|
| 岛采样 / 厂商矩阵 / 表 fixture / 角标条件 单测 | 绿 | `BottomCapsuleIslandSamplingRegressionTest` 等 + `LivePhotoDetectorTest` + `ArticleMediaGalleryTableWalkTest` |
| 玻璃五件套 + DialogWidth + Tag 形变 | 绿 | 六件套含 `HdrGlowReleaseDeferRegressionTest` BUILD SUCCESS |
| `:app:assembleDebug` | 绿 | `assembleDebug` BUILD SUCCESS |
| installDebug lastUpdateTime / versionName | 绿 | `1.4.7.20-debug` · `2026-08-26 01:19:23` |

## 真机

| 场景 | 步骤 | 期望 | 状态 |
|------|------|------|------|
| TAB 岛 | 竖屏首页；拖岛对准邻 TAB 松手 | 对准即亮+统一 haptic；松手切 TAB；外条不整板按瘪；邻项文字仍可见 | |
| TAB 玻璃 C | 开液态玻璃；按岛 | 岛有 Backdrop lens；B 关液态时走 Haze；非 tint-only | |
| 横屏 Rail | 横屏导航 | Rail **不变**（无岛改造） | |
| 编辑胶囊 | 推理任务列表编辑；按住/拖 | 无按压无岛；按住出岛；松手激活邻项 | |
| HDR 静图标 | debug/范围内 HDR 静图 | 左上 HDR 标；文案走 Display | |
| 视频无 HDR 标 | 文内视频/封面 | 无 HDR 角标 | |
| Live 长按 | debug 各厂商样本长按 | 播完末帧；松手回封面；开关关仍能播 SDR | |
| Live+HDR | 开关开且 capable | 两者都在；主窗不是整窗 HDR | |
| 全屏播放钮 | 点 Live 图进 gallery | 保存左侧 Circle 播放钮有间距；播完回封面 | |
| 双角标 | Live+HDR 静图 | 左上并排，间隔 8dp；非 Popup | |
| 表内图 | 雷峰网对照文表格 | 有图、可点、hero 容器插值；非空格 | |
| Live debug 页 | 设置→Live 验证 | 各厂商内嵌样本可验；不靠资讯流 | |
| 封面缓存 | 清 Coil 后已缓存封面（mem-009 若触及 Feed 则测；本版角标不含 Feed） | 本版范围内正文图不闪错误 crossfade | |
| 版本 | 设置/关于 | 五项全绿后显示 1.4.7.20 | |
| Switch C | 设置页；开液态玻璃 | 未按/按下对齐 Catalog LiquidToggle；开态 primary；关液态回现有开关 | |
| Slider C | 播客滑条；开液态玻璃 | 未按/按下对齐 LiquidSlider；磁吸仍在；关液态回现有滑条 | |
| 胶囊/圆钮 C | 开液态玻璃按压 | 玻璃对齐 LiquidButton；按压/拖拽仍统一 chrome（与关液态同一套形变）；圆钮仍圆 | |

## 禁区自检

- 未关 Haze、未 tint-only、未拆按压形变、未砍光晕过关
- 未 MainActivity 整窗 HDR
- 未用资讯流代替 debug 样本宣称 Live 过关
- 未对红测 restore 整文件
