# STOP_3 — 1.4.8.07 数据升级与播客体验

## Proposal 要点

本 change 用两套单一事实源同时根治升级与播客状态问题：

- 版本迁移：release manifest + registry + 数据探针 + checkpoint + validate/cleanup + 最终版本提交。
- 冷启动：连续 LightSpot 品牌启动壳承载检查、升级、失败与首页放行，移除首页升级 Dialog。
- 播客播放：后台 Service 统一 position、duration、进度记忆、字幕 seek、手动/自动/系统切歌。
- 播客音频：14807+ 新系统 TTS 播客写明确来源、分类片头；播放期动态 BGM 由同一 Service 管理。
- 设置：BGM 0%～30%，默认15%，人声100%，实时预览、松手保存。
- 资产：本机原创生成，禁止复制第三方音频，必须通过扬声器/耳机/长循环试听。

## Specs

- 新 capability 4 个：
  - `version-aware-data-migration`
  - `cold-start-brand-shell`
  - `podcast-playback-state`
  - `podcast-dynamic-audio`
- 修改 capability 3 个：
  - `podcast-audio-encoding`
  - `config-import-export`
  - `display-copy-system`
- 规格文件：7
- Requirement：38
- `skip_specs=false`

## Design 核心决策

1. `UpgradeMigrationManager` 变为 façade，固定历史清单迁入 registry。
2. app version 选择候选步骤，storage format/fingerprint/row count 决定是否实际执行。
3. 14807 遗留桥只按设备数据事实运行；14806→14807 的未变化 DCS/packed 必须跳过。
4. 计划阶段保持0%，计划冻结后按真实单位推进到99%，所有提交成功后才到100%。
5. Application只构造核心 store；应用启动壳首帧后运行迁移；成功才创建 HomeViewModel/首页和后台任务。
6. 播客拆低频 transport 与单条高频 progress，根列表不订阅 position。
7. 播放 Service 统一记忆和 transition；字幕 seek变成一条可排队命令。
8. 旧播客 provenance=null，不加BGM；仅14807+明确系统 TTS eligibility。
9. Service内主 Player保留唯一MediaSession；BGM Player不申请独立焦点或通知。
10. 分类片头写入新音频，BGM播放期动态叠加。
11. 原创资源由可复现本地脚本生成并记录SHA/来源。

## Tasks

- 12 组、55 条可追踪任务。
- 每项含 RED/GREEN、测试、构建、QA或交付物完成证据。
- 包含独立视觉定稿、版本更新、README/UPGRADE和最终发版门禁。
- 构建与Kotlin测试全部串行，禁止connectedAndroidTest。

## 视觉预览

- enabled=true
- platform=android
- screen：`startup-normal`（普通冷启动画面）
- 升级/失败画面与播客设置卡不出图，按文字规格实现。
- Phase 4 必须采集 baseline、生成候选并由用户定稿；approved前不得开实现。

## 版本变更

| 字段 | 当前 | 目标 |
|---|---|---|
| versionName | 1.4.8.06 | 1.4.8.07 |
| versionCode | 14806 | 14807 |
| CONFIG_VERSION | 1 | 1（不变） |

## 文档

- `README.md`：同步版本感知升级、启动体验、播客进度与动态音频。
- `UPGRADE.md`：新建1.4.8.07完整版本块，禁止薄摘要。
- `docs/podcast-audio-assets.md`：原创生成参数、版本、SHA和来源。

## 规格机器检查

第一次检查发现 `display-copy-system` 的 MODIFIED requirement 改了旧 scenario 名，工具拒绝潜在场景丢失。已恢复原 scenario 名并保留新增场景。

最终：

```text
valid: true
passed: 1
failed: 0
issues: []
```

## 待决策

方案、规格、设计和任务已齐。待用户决定是否进入统一方案审计。

## 产出路径

- `proposal.md`
- `design.md`
- `tasks.md`
- `manual-qa.md`
- `specs/*/spec.md`（7份）
- `visual-preview/manifest.json`
- `summaries/STOP_3.md`
