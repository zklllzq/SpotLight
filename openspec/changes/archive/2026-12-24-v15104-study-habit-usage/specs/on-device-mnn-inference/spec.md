## ADDED Requirements

### Requirement: 端侧校验按真实加载结果提示，成功时不附加未完成检测句

端侧设置里点 Embedding 或 Main 的「校验」MUST 按该槽位能否真正加载并推理来判定。后台让路 MUST NOT 把 Embedding 校验报成模型加载失败。可用内存不够改走 CPU 时，仍能推理的 Main MUST NOT 被报成加载失败。Main 校验通过但动态形状检测未完成时，成功提示 MUST NOT 再附加「动态形状检测未完成」。

#### Scenario: Embedding 后台让路不误报失败

- **WHEN** 用户在端侧设置点 Embedding 的「校验」，且后台正在让路
- **THEN** 校验 MUST NOT 仅因让路被报成模型加载失败

#### Scenario: Main 走 CPU 仍能推理不报失败

- **WHEN** 用户点 Main 的「校验」，可用内存不够因而走 CPU，但模型仍能推理
- **THEN** 校验 MUST NOT 把该模型报成加载失败

#### Scenario: 动态形状未完成时成功提示不加那一句

- **WHEN** Main 校验通过，但动态形状检测未完成
- **THEN** 成功提示 MUST NOT 附加「动态形状检测未完成」
