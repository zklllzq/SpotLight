# podcast-dynamic-audio Specification

## Purpose
定义 1.4.8.07 起新生成的端侧系统 TTS 播客在播放时按类型叠加原创背景音乐，并可实时调节且与主播放生命周期一致的行为。

## Requirements

### Requirement: Dynamic BGM eligibility is explicit and forward-only

动态 BGM MUST 只用于 1.4.8.07 及以后新生成、明确记录 `synthesisOrigin=ANDROID_SYSTEM_TTS_ON_DEVICE` 且正文起点有效的播客。脚本由端侧或云端生成不影响资格。14807 以前的历史播客和由云端语音服务合成的单人/双人播客 MUST 保持原播放行为，MUST NOT 通过启发式推断补加 BGM。

#### Scenario: New system-TTS podcast
- **WHEN** 14807+ 新生成播客的语音明确由本机Android系统TTS合成
- **THEN** 播放时 MUST 按 PodcastType 选择对应 BGM

#### Scenario: Cloud script with local synthesis
- **WHEN** 14807+ 播客脚本由云端生成但语音由本机Android系统TTS合成
- **THEN** 播放时 MUST 按 PodcastType 选择对应BGM

#### Scenario: Historical podcast
- **WHEN** 播客生成于14807以前、没有明确的本机系统TTS合成标记或正文起点无效
- **THEN** 播放时 MUST NOT 叠加 BGM

#### Scenario: Cloud podcast
- **WHEN** 播客语音由云端TTS或双人云播报服务合成
- **THEN** 播放时 MUST NOT 叠加本地 BGM

### Requirement: BGM type follows podcast type

ARTICLE、DAILY、TOPIC MUST 使用不同的原创 BGM 映射。后续应用版本替换某类 BGM 资源时，所有符合资格的既有 14807+ 播客 MUST 在下一次播放时使用当前版本资源，无需重编码播客文件。

#### Scenario: Switch across podcast types
- **WHEN** 播放从 DAILY 切换到 ARTICLE
- **THEN** BGM MUST 从每日类型切换到文章类型

#### Scenario: App upgrades BGM asset
- **WHEN** 新版本替换某类型 BGM 资源
- **THEN** 已存在的符合资格播客在下一次播放时 MUST 使用新资源

### Requirement: BGM begins after intro and loops through narration

BGM MUST 在分类片头结束、正文开始时进入，并在正文期间循环。循环资产 MUST 从源曲约 8 秒起到渐隐前的整段余量，循环跳回 8 秒起点；文件末尾 MUST 对开头做约 0.35 秒等功率交叉。MUST NOT 再按 4/8 小节短裁 groove。片头播放期间 MUST 不叠加 BGM。seek 回片头 MUST 停止 BGM；seek 到正文 MUST 按正文相对位置定位循环相位。

#### Scenario: Play from beginning
- **WHEN** 符合资格的播客从 0 开始播放
- **THEN** 片头期间 MUST 只播放主音频
- **AND** 正文起点到达后 MUST 开始对应类型 BGM

#### Scenario: Loop uses remainder after intro offset
- **WHEN** 符合资格的播客进入正文且 BGM 循环
- **THEN** BGM MUST 从该类型资产的 8 秒起点播到渐隐前
- **AND** 循环回到 8 秒起点
- **AND** 接点 MUST 在文件末尾对开头交叉约 0.35 秒

#### Scenario: Seek into narration
- **WHEN** 用户 seek 到正文中的位置
- **THEN** BGM MUST 按正文相对位置与 BGM 时长定位循环相位

#### Scenario: Seek back to intro
- **WHEN** 用户 seek 回片头范围
- **THEN** BGM MUST 停止并等待正文起点

### Requirement: BGM shares the main playback lifecycle

BGM MUST 由同一后台播客播放体系管理，并随主音频一起响应播放、暂停、停止、删除当前播客、音频焦点变化、来电、耳机拔出、蓝牙切换、后台播放、系统媒体控制和 Service 销毁。系统 MUST 只呈现一个播客媒体会话和通知。

#### Scenario: Audio focus is lost
- **WHEN** 主播客因来电或其它媒体失去音频焦点
- **THEN** 主音频和 BGM MUST 一起暂停或按同一焦点策略处理

#### Scenario: Headphones are unplugged
- **WHEN** 播放期间耳机被拔出
- **THEN** 主音频和 BGM MUST 一起停止发声

#### Scenario: Playback service is destroyed
- **WHEN** 播客播放服务销毁
- **THEN** 主音频和 BGM 资源 MUST 全部释放

#### Scenario: Playback service is recreated
- **WHEN** 系统回收后重建播放Service，且主音频恢复到正文中的位置
- **THEN** BGM MAY 从当前类型资源的0位置重新开始
- **AND** 主音频 MUST 正常继续且不得被BGM恢复阻塞

### Requirement: BGM transport behavior is deterministic

暂停后恢复 MUST 保留 BGM 相位。语音倍速变化时 BGM MUST 保持正常速度。手动/自动切歌时，BGM MUST 随主音频一起使用既有切歌淡化时长淡出淡入；同类型切歌也 MUST 以新播客正文位置重新定位。

#### Scenario: Resume after pause
- **WHEN** 用户暂停后继续播放
- **THEN** BGM MUST 从暂停相位继续

#### Scenario: Change speech speed
- **WHEN** 用户把播客语音速度改为非 1.0 倍
- **THEN** BGM MUST 保持正常音乐速度

#### Scenario: BGM advances by wall-clock time during speed playback
- **WHEN** 主播客以0.5倍或2倍速度连续播放且用户未主动seek或切歌
- **THEN** BGM MUST 只按实际经过的墙钟时间前进
- **AND** 系统 MUST NOT 因主播客媒体位置与BGM位置自然分离而持续seek或校正BGM

#### Scenario: User seek reanchors BGM
- **WHEN** 用户主动seek或切换播客
- **THEN** BGM MAY 按新的正文相对位置重新定位一次
- **AND** 后续正常播放 MUST 回到墙钟时钟

#### Scenario: Track crossfade
- **WHEN** 用户手动切歌或系统自动续播
- **THEN** 当前 BGM MUST 随旧主音频淡出
- **AND** 新播客 BGM MUST 在其正文阶段随新主音频淡入

### Requirement: BGM volume is globally adjustable in real time

播客个性化设置 MUST 提供一个全局 BGM 百分比，范围 0%～30%，默认15%。人声播放增益 MUST 保持100%；BGM播放增益 MUST 等于该百分比，不额外自动 ducking，也 MUST NOT 增加会压低人声的运行时limiter。0% MUST 只关闭 BGM，MUST NOT 关闭分类片头。削波保护 MUST 通过原创BGM源文件峰值余量和最大30%下的离线合成峰值测试完成。

#### Scenario: Set BGM to zero
- **WHEN** 用户把 BGM 比例调为0%
- **THEN** 正文 BGM MUST 静音
- **AND** 新播客分类片头 MUST 继续播放

#### Scenario: Change volume during playback
- **WHEN** 用户播放符合资格的播客时拖动 BGM 比例
- **THEN** BGM音量 MUST 平滑实时变化
- **AND** 人声音量 MUST 保持100%

### Requirement: Slider preview does not cause write or command storms

音量设置 MUST 使用统一卡片和统一 Slider。拖动期间 MUST 实时预览音量，但持久化 MUST 在拖动结束时提交；连续拖动 MUST NOT 对存储或后台播放产生无界高频写入/命令。每段预览会话 MUST 携带owner token、递增revision和开始时的committed base；Service MUST 拒绝失效owner或旧revision。离页、旋转、取消拖动或Service重连时 MUST 回到当时最新的已提交值。

#### Scenario: Drag volume slider
- **WHEN** 用户连续拖动 BGM 滑块
- **THEN** 正在播放的 BGM MUST 平滑预览
- **AND** 持久化值 MUST 在拖动结束时写入

#### Scenario: Page leaves while dragging
- **WHEN** 用户拖动期间返回、旋转或页面被销毁
- **THEN** 当前preview owner MUST 失效
- **AND** Service MUST 恢复最新已提交值

#### Scenario: Imported value races with old preview
- **WHEN** 配置导入提交新值后旧页面preview命令迟到
- **THEN** Service MUST 拒绝旧revision
- **AND** 导入后的已提交值 MUST 保持生效

#### Scenario: Service reconnects during preview
- **WHEN** Service在预览期间重建或重连
- **THEN** 临时preview MUST NOT 被当作持久值
- **AND** Service MUST 先应用最新已提交值

### Requirement: BGM failure never blocks speech

BGM资源缺失、损坏、解码失败或同步失败时，主播客语音 MUST 继续播放。系统 MUST 停止故障 BGM并保留可诊断信息，MUST NOT 产生第二个通知或崩溃。

#### Scenario: BGM asset cannot decode
- **WHEN** 当前类型 BGM 无法解码
- **THEN** 主播客 MUST 正常继续
- **AND** BGM MUST 静默停用且记录失败

### Requirement: Dynamic BGM stays within the strict runtime budget

动态BGM MUST 在同一真机、同一播客和同一测量窗口下相对单主音轨基线，额外CPU使用不超过3个百分点、PSS不超过16MB；连续30分钟播放 MUST 为0次音频underrun。超过任一门槛 MUST 阻止交付，MUST NOT 通过关闭可见效果、降低人声或缩短播客内容使测试通过。

#### Scenario: Thirty-minute dual-track benchmark
- **WHEN** 符合资格的播客以主音轨+BGM连续播放30分钟
- **THEN** 相对单主音轨基线的CPU增量 MUST 不超过3个百分点
- **AND** PSS增量 MUST 不超过16MB
- **AND** 音频underrun MUST 为0

#### Scenario: Runtime budget is exceeded
- **WHEN** 任一严格性能门槛超限
- **THEN** 1.4.8.07 MUST NOT 被标记为可交付
- **AND** 修复 MUST 面向状态隔离、播放器生命周期或资源管理

### Requirement: Original assets meet audio quality and provenance gates

三类 BGM MUST 为 LightSpot 本机原创生成或具有明确商业授权，MUST 记录资产来源与版本，MUST NOT 复制第三方播客旋律、采样或节目音频。BGM源资产 MUST 保留量化峰值余量；以30%增益叠加代表性系统TTS语音的离线测试 MUST 无削波样本且true peak不高于-1 dBTP。交付前 MUST 通过手机扬声器、耳机和长时间循环试听；循环点 MUST 无爆音或明显断裂。

#### Scenario: Asset provenance is audited
- **WHEN** 版本准备交付
- **THEN** 每个 BGM资产 MUST 有来源和版本记录

#### Scenario: Listening QA fails
- **WHEN** 任一类型在扬声器、耳机或长循环试听中出现抢人声、爆音或明显疲劳
- **THEN** 1.4.8.07 MUST NOT 被标记为可交付

#### Scenario: Maximum configured mix clips
- **WHEN** 任一类型BGM以30%增益叠加代表性系统TTS语音后出现削波样本或true peak高于-1 dBTP
- **THEN** 对应BGM源资产 MUST 降低峰值并重新生成
- **AND** MUST NOT 通过压低人声或增加运行时limiter使测试通过
