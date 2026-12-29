## ADDED Requirements

### Requirement: 14904 declares home feed date-filter storage

版本 14904（1.4.9.04）MUST 在迁移清单中声明本版持久化变化：既有 `selected_source_filter` 增加 `selected_date_labels`。升级计划 MUST 登记 `home_feed_date_filter_v14904`。inspect MUST 认定缺日期键为合法空集，MUST NOT 改写已有 `selected_sources`，MUST NOT 为补空日期整表刷库。该 store 仍在配置导入忽略名单时，本步 MUST NOT 把它变成可导入键。

#### Scenario: Adjacent upgrade 14903 to 14904

- **WHEN** 用户从 14903 覆盖安装到 14904
- **THEN** 计划 MUST 合并 14904 的日期筛选存储步骤
- **AND** 已有来源筛选 MUST 原样保留
- **AND** 磁盘上没有日期键时 MUST 当作空集（与 14903 进程内日期、杀进程丢日期一致）

#### Scenario: Fresh 14904 install

- **WHEN** 新安装直接进入 14904 且无遗留筛选
- **THEN** 系统 MUST 建立 14904 基线
- **AND** 来源与日期 MUST 都按空集对待，直到用户改筛选后落盘
