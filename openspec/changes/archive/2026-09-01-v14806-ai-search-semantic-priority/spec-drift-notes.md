# Spec Drift Notes

格式：`kind: ADDED|MODIFIED|REMOVED|RENAMED | capability | 一句话`

- kind: ADDED | ai-search-semantic | 立刻调度、落盘向量检索、方案 B 排序、形态枚举、能力管理部署门、扩词错峰、native 连续扫描
- kind: MODIFIED | ai-task-orchestration | 端侧 running 例外：1 生成 + 1 AI 搜索向量；预计算仍互斥；云端搜索不插端侧队
- kind: ADDED | inference-task-list-ui | 双进行中卡片 + 双层 taskId 去重
- kind: ADDED | on-device-mnn-inference | 主动搜索向量加载豁免安静窗/保护窗/自挡
- kind: MODIFIED | pre-vectorization-runtime | 搜索向量 running 时预计算必须让路，不得第三件并行
- kind: MODIFIED | pre-vectorization-runtime | Phase6：系统亮灭屏须 EXPORTED；1px 保活浮层须保留且不得误判可交互；FULL 档只跟模式；Activity.onStop 武装；息屏续锁不得先放后拿；Hans 深链禁止回落详情冒充自启动页 | source: Phase6 QA | ref: ScreenStateMonitor / PreVecScreenOffKeepAwake / ColorOsHansExemptionHelper
