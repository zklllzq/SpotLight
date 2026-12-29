# Manual QA — v14718-agp-compose-coil-bump

## 自动化证据（Phase 5）

| 项 | 结果 | 证据 |
|----|------|------|
| 钉点守卫 `V14718ToolchainPinGuardTest` | PASS | `/tmp/v14718-b-pins.log` / testDebugUnitTest |
| `:app:assembleDebug`（批次 A 后、批次 B 后） | PASS | `/tmp/v14718-a-assemble.log`、`/tmp/v14718-b-assemble.log` |
| `:app:assembleRelease`（R8） | PASS | `/tmp/v14718-b-assemble.log` |
| 五件套回归（Release unit） | PASS | `/tmp/v14718-glass-tests.log` |
| Haze / Backdrop 未升 | PASS | `gradle/libs.versions.toml` 仍为 alpha03 / 2.0.0 |

## 真机冒烟（STOP_5 设备项）

| 场景 | 步骤 | 期望 | 状态 |
|------|------|------|------|
| 方案 B 玻璃 | 关液态玻璃；顶栏/底栏/弹窗/按压；话题播客首开 | Haze 模糊正常；按压形变在；非 tint-only；话题播客首开底板有毛玻璃 | **PASS**（用户 2026-08-22 确认；含 Dialog Overlay `ModulateAlpha` 修复后复测） |
| 方案 C 玻璃 | 开液态玻璃；同上 | Backdrop 液态玻璃正常；禁降级 | **PASS**（用户 2026-08-22 确认） |
| 图片加载 | 信息流封面 + 正文图 | Coil 3.5 正常；「已缓存」仍以 Repository 为准 | **PASS**（STOP_6 `user-verified-ok`） |
| 版本 | 设置/关于 | 显示 1.4.7.18 | **PASS**（STOP_6 `user-verified-ok`） |

## Phase 6 自动化复跑（2026-08-22）

| 项 | 结果 | 证据 |
|----|------|------|
| 五件套 + DialogWidth + `V14718ToolchainPinGuardTest`（Release unit） | PASS | `/tmp/v14718-phase6-qa.log` |
| `installDebug` → `com.xmankevin.lightspot.debug` | PASS | `versionName=1.4.7.18-debug`；`lastUpdateTime=2026-08-22 09:51:11` |

## 禁区自检

- 未关 Haze、未 tint-only、未拆按压形变（源码 diff 仅工具链/文档/守卫测 + Dialog Overlay `ModulateAlpha`）
