---
type: Review Report
title: Critic — v14804-debug-disk-log-npu-dead-cleanup
description: Phase 2 需求挑战报告（req-to-deliver）。
tags: [req-to-deliver, critic, phase-2]
timestamp: 2026-08-29T22:50:00+08:00
change: v14804-debug-disk-log-npu-dead-cleanup
---

# 需求挑战报告：Debug 会话落盘 + NPU 死路径清理

## 已锁定前提（不挑战「是否做」，只挑战假设与缺口）

- surface=`mobile-native`；更多设置 Debug「调试」分组
- 卡片：统一卡片 + **右侧**统一按钮；须有标题和副标题（**具体字未选**）
- adb 广播导出 **留着**（仍可单独拷推理 log）
- 版本 **1.4.8.04 / 14804**；README + UPGRADE
- D1–D12、D14–D15；D9/D10 拆 NPU 手续与加载死枝；D11 不关 MNN_QNN

---

### 核心假设（需验证）

- **「本进程 logcat 泵够用」**：假设 Debug 包能读到自己的 logcat，就能补上 ColorOS 丢行。无 `READ_LOGS` 时各 ROM 行为未验证；若泵是空的，会话仓只剩主动 mirror——「冷启动起一直落盘」对 UI/Perf 类 tag 是否仍成立？
- **「256MB + 只 zip 24h」**：假设用户总能在 24h 内点按钮。超过 24h 的盘内文件仍占额度但不进 zip——用户会以为「保存了全部」；缺「用户一定理解时间窗」的证据。
- **「成功后再清空」**：假设 MediaStore `insert`+写流成功 = 用户拿得到文件。厂商 Downloads 可见性、0 字节、只写一半失败——「成功」未定义时，清空会不会把唯一副本干掉？
- **「右侧按钮 = 已拍板 UI」**：假设统一卡片右侧放按钮即可交付。同页 OpenCL 调试卡是标题+副标题+**下方**胶囊按钮；「右侧」与现网调试组不一致。标题/副标题/按钮上的字都还没选——假设「实现时再编」是否把产品决策偷换成文案自由发挥？
- **「再拆一层 JNI 仍正交」**：假设删 `setUseQnn*` / `npuHealthCheck` / `qnn_probe` 不影响 OpenCL/CPU（mem-135）。1.4.7.17 已深删一轮仍留死枝，说明「可控深删」上次未兑现——这次为何默认还能一次拆干净，而不是半拆导致 UnsatisfiedLinkError？
- **「两条导出互不添乱」**：假设留 adb 拷推理 log + 设置页 zip 24h 并存没问题。两套文件名、两套范围（仅推理 vs 全会话），用户/脚本会不会继续拉已经停更的 Download 镜像？

### 缺失场景

- **标题/副标题/按钮字为空**：设置页无法验收；失败/进行中/无近 24h 文件时副标题怎么变？
- **打包当中推理仍在 mirror**：zip 读到半截分片，或清空时仍有写入——空窗、损坏 zip、清不干净。
- **系统时间被改**：24h 窗按墙钟还是文件 mtime？回拨时钟导致「近 24h」变成整盘或空包。
- **升级删 `qnn_*.log`**：Debug 与 Release 是否都删？删失败是否重试？老文件在 `mnn_data/` 与 tmp 两处。
- **adb 广播仍走旧 `exportToDownload`**：停持续镜像后，广播是拷内部推理文件还是会话仓？与「留着」的用户预期是否同一份东西？
- **Autotest L1–3 仍写 NPU 档**：自动化会不会继续走已拆 JNI，表现为假失败或静默 coerce？
- **Release 用户**：无按钮、无全量落盘，但升级删 qnn、PerfLog 改为只 Debug——Release 打开文章是否少了 `LSPerf`，影响既有抓 log 习惯？
- **存储将满 / 256MB 滚动删到正在 zip 的文件**。
- **无障碍/窄屏**：右侧按钮 + 长标题是否挤爆（现网调试卡用下方按钮正是躲这个问题）。

### 优先级疑问

- **JNI 再深删是不是和「能拿走 log」绑死的 P0**：用户原痛点是丢 logcat。拆 NPU 空写文件是减噪音；再拆 health/probe 把发布风险抬到落盘之上——是否伪紧急、该不该同包？
- **变体收口（PerfLog/HomeTabTrace）**：改 Release 行为却几乎不服务「带走 log」故事——是否被高估进 P0？
- **文案与右侧布局**：用户刚指定 UI 形态，却未给字——立项若跳过，Phase 5 会代写，违反「不取默认」。是否被低估为「实现细节」？
- **文档三主题**（落盘 / 变体 / NPU 拆除）同条 UPGRADE：mem-083 禁薄摘要——是否单列，还是并进一句？

### 用户故事矛盾

- **故事 A**：「我点设置，拿走近 24 小时，成功后盘干净。」  
  **故事 B**：「电脑还能广播，单独拷推理 log。」  
  B 若仍写公共 Download 且不清会话仓，A 的「清空」并不包含 B 刚拷走的那份；两套「近期 log」不是同一对象。
- **故事 C**：「拆 NPU 手续，别再写没用的说明书。」  
  **故事 D**：「拆 NPU 不得碰 CPU/OpenCL」（mem-135）。深删加载死枝时 D 优先，C 的「拆干净」可能做不到。
- **故事 E**：「调试组和现有卡长得一样、好认。」  
  **故事 F**：「必须右侧按钮。」  
  同组 OpenCL 卡按钮在下，新卡按钮在右——「统一」只统一组件名，不统一版式。
- **故事 G**：Release 少刷 Perf/HomeTab。  
  **故事 H**：线上仍靠少量 `Log.i` 排障（C3）。G 若切得过狠，H 少一条对账通道。

### 待解决清单（可写入 PRD 遗留问题）

- [ ] **T1** 卡片**标题、副标题、按钮字**（含进行中/失败/无文件）必须在立项前选定，还是允许 Propose 再 Ask？
- [ ] **T2** 「右侧统一按钮」与同组 OpenCL 卡「下方胶囊」不一致：跟用户「右侧」还是跟现网调试组版式？`UnifiedButton` 还是 `UnifiedCapsuleButton`？
- [ ] **T3** 留着的 adb 广播：导出对象是旧推理文件、还是新会话仓？成功后清不清理会话？还写不写公共 Download？
- [ ] **T4** logcat 泵读不到时：会话落盘是否仍算达标（只靠 mirror）？
- [ ] **T5** 「成功」与清空：MediaStore 可见、非 0 字节、用户能点开，缺哪条不算成功、不得清空？
- [ ] **T6** JNI/Kotlin 加载死枝：失败是停发布、留 stub、还是只停写文件（D9）不深删（D10 降级）？
- [ ] **T7** `AutotestConfigurator` L1–3→NPU：本 change 必须改映射，还是接受自动测试仍碰 NPU 常量？
- [ ] **T8** UPGRADE/README 是否必须分开写清：会话落盘、logcat 变体、NPU 手续/死枝（mem-083）？
- [ ] **T9** 打包中仍写入、时钟回拨、滚动删到 zip 源：未定义时是否禁止进入 Propose？

### 记忆回归检查

| mem | 本需求是否可能再犯 | 建议门禁 |
|-----|-------------------|----------|
| mem-135 拆 NPU 正交 | JNI 再深删误伤 OpenCL/CPU | must-fix-before-propose |
| mem-142 不得再走 NPU 尝试 | Autotest 仍灌 NPU 档；加载序漏删 | must-fix-before-propose |
| mem-034 争用单一来源 | 拆 NPU 开关时旁路 Policy | must-fix-before-propose |
| mem-076 / mem-141 | 借落盘/ANR 砍玻璃或改驻留 | must-fix-before-propose（任务写明不碰视觉/驻留） |
| mem-010 禁缩短 prompt | 无直接关系 | defer-to-prd |
| mem-132 / mem-062 | 不改 mmap/watchdog 则不犯 | defer-to-prd |
| mem-083 文档全主题 | 薄摘要 | must-fix-before-propose |
| mem-042 禁擅自回滚 | 半拆失败时 restore | must-fix-before-propose |
| mem-181 矛盾须 Ask | 标题文案未选就代写 | must-fix-before-propose |
