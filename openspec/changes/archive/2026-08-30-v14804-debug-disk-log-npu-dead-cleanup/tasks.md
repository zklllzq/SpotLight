## 1. NPU 清单与死枝

- [x] 1.1 列出 Kotlin/JNI/CMake/Autotest/写文件点与 CPU/OpenCL 影响（mem-135）
- [x] 1.2 **RED** 守卫：冷启动不得写 `qnn_*.log`；Autotest 0/1/2 不得落 `ForcedBackendTier.NPU`；加载路径不得 `setUseQnnNpu(true)` / `setUseMtkNpu(true)`
- [x] 1.3 **GREEN** 停 `QnnEnv.prepare` 空跑；停 `qnn_probe`；升级删旧 qnn 文件（两包）
- [x] 1.4 **GREEN** 拆除 JNI/Kotlin NPU 加载/health/probe 死枝；加载序仅 OpenCL→CPU；保留 coerce/导入剥离；不关 `MNN_QNN`
- [x] 1.5 **BUILD** `:app:assembleDebug`；CPU/OpenCL 加载单测绿。清单未清完或误伤 → **不得发版**
- [x] 1.6 本 task 完成

## 2. 变体收口

- [x] 2.1 **RED** `PerfLog`/`HomeTabTrace` Release 不得出 `LSPerf` / `LightSpot/HomeTab`
- [x] 2.2 **GREEN** 加 DEBUG 门；C3 两包路径保持
- [x] 2.3 **BUILD** 相关 unitTest
- [x] 2.4 本 task 完成

## 3. Debug 会话仓与泵

- [x] 3.1 **RED** Debug 冷启动有私有仓；Release 无仓；无持续 Download 镜像；泵无行则门禁失败
- [x] 3.2 **GREEN** 256MB 滚动；后台线程；推理 mirror 并入仓；泵写入本进程 logcat
- [x] 3.3 **BUILD** 守卫单测
- [x] 3.4 本 task 完成（泵读不到 → 不发版）

## 4. zip、SHA、设置与广播

- [x] 4.1 **RED** SHA 不一致不清空；清空不含 `executionLogLines`；24h 按 mtime；打包中暂停写且不滚删源
- [x] 4.2 **GREEN** 更多设置调试卡：标题「保存近期 log」、副标题「打包近 24 小时到系统下载，成功后清空本机会话」、按钮「保存」（Unified 卡+按钮；左右/上下 defer）
- [x] 4.3 **GREEN** 同一导出器：MediaStore Downloads + SHA 复核后清空；广播走同一套
- [x] 4.4 **BUILD** 单测 + **QA** installDebug 点按钮（mem-076：不改玻璃）
- [x] 4.5 本 task 完成

## 5. 版本号更新

- [x] 5.1 核对当前 1.4.8.03 / 14803
- [x] 5.2 写入 1.4.8.04 / 14804（只改授权字段）
- [x] 5.3 **BUILD** 产物版本一致
- [x] 5.4 本 task 完成

## 6. README 与 UPGRADE 刷新

- [x] 6.1 UPGRADE 新开 1.4.8.04 块，分写：会话落盘、logcat 变体、NPU 手续/死枝（mem-083）
- [x] 6.2 README 对齐本 change
- [x] 6.3 自检无重复、与实现一致
- [x] 6.4 本 task 完成

## 7. 视觉定稿（Phase 4 交付）

- [x] 7.1 本 change 跳过视觉 mockup 审阅（`visual-review-no`）
