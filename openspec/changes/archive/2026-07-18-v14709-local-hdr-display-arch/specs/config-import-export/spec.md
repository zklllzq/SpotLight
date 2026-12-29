## ADDED Requirements

### Requirement: HDR 显示开关字段导入导出

`ExportedConfig` SHALL 新增可空字段 `@SerializedName("hdr_display_enabled") val hdrDisplayEnabled: Boolean? = null`。导出时 SHALL 收集 `HdrDisplaySettingsDataStore.hdrDisplayEnabled.first()` 写入该字段；导入时 SHALL `config.hdrDisplayEnabled?.let { hdrDisplaySettingsDataStore?.setHdrDisplayEnabled(it) }` 写回。所有透传 `liquidGlassSettingsDataStore` 的函数签名 SHALL 同步透传 `hdrDisplaySettingsDataStore: HdrDisplaySettingsDataStore? = null`。`CONFIG_VERSION` 保持不变（可空字段无需 bump）。

#### Scenario: 导出含 HDR 开关值

- **WHEN** 用户导出配置且 HDR 开关为开启
- **THEN** 导出 JSON SHALL 含 `hdr_display_enabled: true`

#### Scenario: 导入写回 HDR 开关值

- **WHEN** 用户导入含 `hdr_display_enabled: false` 的配置
- **THEN** `HdrDisplaySettingsDataStore` SHALL 写入 `false`

#### Scenario: 导入缺字段保持现有值

- **WHEN** 用户导入不含 `hdr_display_enabled` 的旧配置
- **THEN** `HdrDisplaySettingsDataStore` SHALL 保持现有值不变（`?.let` 不触发）
