# podcast-audio-encoding

## Purpose

播客 TTS 音频编码器链：xHE-AAC 优先、固定 128 kbps、失败时回退 QTI 硬件 AAC 与 software AAC。

## Requirements

### Requirement: Podcast encoding prefers xHE-AAC at fixed 128 kbps

Podcast TTS audio encoding MUST attempt `c2.android.xheaac.encoder` first at **128000 bps**. The encoder selection MUST log the chosen codec name for diagnostics. Bitrate MUST NOT be reduced below 128 kbps in this change.

#### Scenario: xHE-AAC selected when available

- **WHEN** `AudioEncoder` runs on a device where `c2.android.xheaac.encoder` is listed and creatable
- **THEN** encoding MUST use that codec
- **AND** `KEY_BIT_RATE` MUST be `128000`

#### Scenario: Fallback when xHE-AAC unavailable

- **WHEN** xHE-AAC encoder creation fails
- **THEN** the encoder MUST fall back to the existing QTI hardware AAC path when available
- **AND** if hardware AAC fails, MUST fall back to `c2.android.aac.encoder` software AAC at 128 kbps

#### Scenario: Unit test locks encoder order

- **WHEN** `AudioEncoderTest` runs without a device encoder
- **THEN** tests MUST assert the documented preference order and fixed bitrate constant
- **AND** MUST NOT require connected Android tests

### Requirement: New system-TTS podcasts use type-specific intros

从 1.4.8.07 起新生成的端侧系统 TTS 播客 MUST 按 ARTICLE、DAILY、TOPIC 使用不同的原创片头。片头 MUST 写入生成的播客音频且不可由 BGM 音量设置关闭。历史播客 MUST NOT 为更换片头而重新编码。

#### Scenario: Generate daily podcast
- **WHEN** 14807+ 生成 DAILY 类型的端侧系统 TTS 播客
- **THEN** 输出音频 MUST 使用每日类型片头

#### Scenario: Existing podcast after upgrade
- **WHEN** 用户升级到14807且已有旧播客音频
- **THEN** 旧音频 MUST 保持原片头与文件内容

### Requirement: Generated podcast records audio provenance

14807+ 新生成播客 MUST 分别记录脚本生成来源 `scriptOrigin` 和语音合成来源 `synthesisOrigin`，并记录生成版本和片头资产版本。动态BGM资格 MUST 只依据语音合成来源、生成版本和字段完整性判断，不得根据脚本来源、文件扩展名或风格猜测。

#### Scenario: New on-device system-TTS entry
- **WHEN** Android系统TTS在本机完成播客语音合成
- **THEN** 条目 MUST 记录 `synthesisOrigin=ANDROID_SYSTEM_TTS_ON_DEVICE`
- **AND** MUST 独立记录脚本来自端侧或云端
- **AND** MUST 记录生成应用版本与片头资产版本

#### Scenario: Cloud synthesized entry
- **WHEN** 云端语音服务完成单人或双人播客音频合成
- **THEN** 条目 MUST 记录对应的云端 `synthesisOrigin`
- **AND** 播放层 MUST 能据此排除本地 BGM

#### Scenario: Cloud script with local system TTS
- **WHEN** 脚本由云端生成但语音由本机Android系统TTS合成
- **THEN** `scriptOrigin` MUST 记录云端脚本
- **AND** `synthesisOrigin` MUST 记录本机系统TTS
- **AND** 播放层 MUST 按语音合成来源判断BGM资格

### Requirement: Intro offset remains accurate

分类片头的实际音频长度 MUST 写入正文前偏移，使全页面字幕定位、字幕高亮和 BGM正文起点与真实音频一致。

#### Scenario: Intro lengths differ by type
- **WHEN** 三类片头长度不同
- **THEN** 每个播客条目 MUST 保存该次实际片头偏移
- **AND** 第一段字幕 MUST 从片头结束后的正确位置开始

### Requirement: Intro assets are original and verified

三类片头 MUST 为本机原创生成或拥有明确商业授权，并记录来源与资产版本。交付前 MUST 通过手机扬声器和耳机试听，MUST NOT 复制行业参考节目的旋律或音频。

#### Scenario: Intro asset review
- **WHEN** 1.4.8.07 准备交付
- **THEN** ARTICLE、DAILY、TOPIC 三类片头 MUST 均有来源记录和试听结论
