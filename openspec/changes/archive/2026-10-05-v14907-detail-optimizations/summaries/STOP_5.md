# STOP_5 全文

## 阶段状态

phase 5 / v14907-detail-optimizations / `openspec/changes/v14907-detail-optimizations/.req-deliver-state.json`。`stop-5` 仍是 pending。

## 查阅包 lite

| 项 | 值 |
|---|---|
| 进度 | 实现已装到手机，等你亲自看过才能收尾 |
| 完成任务 | tasks.md 1–14 已勾 |
| 测试 | 约束相关 1676 条，0 失败（2026-10-05 强制重跑） |
| manual-qa | 你还没看这版刚装上的两个包 |
| 调试构建错误 | 0 |
| 调试构建警告 | Kotlin/Java 0。CMake 配置打出 1 条环境警告（见下），发布构建这次没重配 native，日志里没有 |
| 发布构建错误 | 0 |
| 发布构建警告 | 0（本次日志） |
| 缓清风险项 | 1 条，还没问你 |
| 未关闭缺陷 | 无你新报的缺陷。面板高度跟随、渐隐和底板是否融合、目录能否滑到底、切模式组序，要你在这版上再看 |
| 门禁三项 | 构建未完全清零（环境警告未处理）；真机还没由你确认；无新增需求 |
| 真机环 | 更换分组、落盘、组序、冷启动对照已闭环。冷启动对照结论：同一天交替测，1.4.9.07 不比 1.4.9.06 慢 |
| retrospective | 已写现象 / 根因 / 勿再犯，不是空壳 |

## 安装证据

调试包 `com.xmankevin.lightspot.debug`：`installDebug` 输出 `Installed on 1 device`，`versionName=1.4.9.07-debug`，`lastUpdateTime=2026-10-05 15:40:50`。

正式包 `com.xmankevin.lightspot`：`scripts/install-release.sh --build` 输出 `Success`，`.dm` 为同一次构建的 `baselineProfiles/0/app-release.dm`（SDK 37），`versionName=1.4.9.07`，`lastUpdateTime=2026-10-05 15:42:00`，`status=speed-profile`，`reason=install-dm`。

## 环境警告（不能当成 0）

调试构建配置 native 时出现两次：

`[CXX5304] Observed package id 'platforms;android-37.0' in inconsistent location '.../platforms/android-37' (Expected '.../platforms/android-37.0')`

这是本机 SDK 目录名和 AGP 预期不一致，不是这版代码的编译警告。提示可以把 `android.sync.suppressAgpWarnings=EXTERNAL_NATIVE_BUILD_CONFIGURATION` 写进 `gradle.properties` 来压掉。改 SDK 目录或改仓库 gradle 配置都有副作用，本轮没有擅自改。过关前要先问你怎么处理。

## 为什么这轮还不能问「可以收尾吗」

构建警告没处理完，而且你还没在 15:40 / 15:42 这版上看过。两件都齐了，下一轮才能问收尾。

## 建议你在手机上看的几件事

分流排队文案、议题目录排序和筛选、右滑更换分组并且杀掉重开仍在新组、切 AI / 普通列表时组序不变、组内现在读在可跳过前面、亮色按压光、播客非高亮模糊、摘要变高时下面的列表跟着动、面板高度和上下左右渐隐。
