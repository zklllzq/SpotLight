# STOP_2 全文 · v14804-debug-disk-log-npu-dead-cleanup

## 四维挑战（摘要）

- **假设**：logcat 泵一定能读到；「成功」就能清空；右侧按钮即可交付（字还没选）；JNI 再深删仍正交；adb 与设置 zip 两套导出不添乱。
- **场景**：无文案、打包中写入、时钟回拨、升级删 qnn、adb 仍拷旧推理文件、Autotest 灌 NPU、窄屏右侧挤爆。
- **优先级**：深删 JNI / 改 Release Perf 是否绑死「拿走 log」；文案未选被当成实现细节。
- **故事**：清空 vs 广播留 Download；拆干净 vs mem-135；右侧按钮 vs 同组下方胶囊。

## 遗留项（Ask 映射）

| ID | 项 | 门禁题 |
|----|-----|--------|
| T1 | 标题/副标题/按钮字未选 | stop2-d-1 |
| T2 | 右侧按钮 vs 同组下方胶囊；哪种统一按钮 | stop2-d-2 |
| T3 | adb 广播导出对象/是否清空/是否写 Download | stop2-d-3 |
| T4 | 泵失败是否仍算落盘达标 | stop2-d-4 |
| T5 | 「成功」定义 vs 清空 | stop2-d-5 |
| T6 | JNI 深删失败门槛 | stop2-d-6 |
| T7 | Autotest NPU 映射 | stop2-d-7 |
| T8 | README/UPGRADE 三主题 | stop2-d-8 |
| T9 | 打包中写入 / 时钟 / 滚动删源 | stop2-d-9 |

每项选项：`accept-risk` / `must-fix-before-propose` / `defer-to-prd`。

## 门禁

关闭或接受风险后才能 Propose。critic-report：`openspec/changes/v14804-debug-disk-log-npu-dead-cleanup/critic-report.md`
