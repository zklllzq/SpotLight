## ADDED Requirements

### Requirement: CPU backend tag uses a distinct icon

Inference task backend tags MUST distinguish CPU from the generic on-device tag. CPU / `mnn_cpu` MUST use `Icons.Outlined.DeveloperBoard`. The generic on-device tag MUST keep Memory. GPU / OpenCL MUST keep Speed.

#### Scenario: CPU task is not the Memory icon

- **WHEN** a history or running card shows a CPU or `mnn_cpu` backend tag
- **THEN** the icon MUST be `DeveloperBoard`
- **AND** MUST NOT reuse the on-device Memory icon
