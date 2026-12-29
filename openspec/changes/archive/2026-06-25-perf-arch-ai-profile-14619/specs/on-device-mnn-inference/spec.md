# on-device-mnn-inference — delta (1.4.6.19)

## ADDED Requirements

### Requirement: Release advanced NPU OP_ENCODER first-load tuning

Release builds MUST expose an advanced setting to allow NPU OP_ENCODER tuning on first load when no cached value exists, default OFF.

#### Scenario: Default OFF in release

- **WHEN** release build loads Main on NPU without cached OP_ENCODER_NUMBER
- **THEN** tuning MUST NOT run unless user enabled the advanced setting

#### Scenario: Safe window for tuning

- **WHEN** advanced setting is ON and no cache exists
- **THEN** tuning MUST run only when UI performance is not protected and app is background OR user initiated load from on-device settings

#### Scenario: Cached encoder always used

- **WHEN** cached OP_ENCODER_NUMBER exists for slot/backend
- **THEN** tuning MUST be skipped regardless of advanced setting

### Requirement: Debug NPU OP_ENCODER toggle retained

Debug builds MUST retain the existing NPU OP_ENCODER auto-tuning toggle in on-device settings.

#### Scenario: Debug toggle controls tuning

- **WHEN** debug build has tuning toggle OFF
- **THEN** NPU tuning MUST be skipped when no cache exists

## REMOVED Requirements

### Requirement: Attention mode 9 debug toggle

**Reason**: Superseded by automatic `inferAttentionMode` per backend/model; experimental mode conflicts with NPU/GPU stability on MNN 3.6.

**Migration**: Config import MUST ignore `debug_attention_mode_9`; export MUST omit the key.
