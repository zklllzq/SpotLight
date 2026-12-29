# debug-session-disk-log

## Purpose

Debug-only in-app session log store from cold start, mandatory in-process logcat pump, and SHA-verified zip export to system Downloads.

## Requirements

### Requirement: Debug session store from cold start

Debug builds MUST start writing a session log store under the app private directory during `AppContainer.init` on a background thread. Release builds MUST NOT write this store. Total stored session bytes MUST NOT exceed 256MB; the oldest shards MUST be deleted to stay under the cap. The store MUST NOT continuously mirror to public Downloads.

#### Scenario: Debug cold start writes privately

- **WHEN** a Debug app process starts `AppContainer.init`
- **THEN** the session store MUST begin appending on a non-main thread under `filesDir`
- **AND** MUST NOT keep appending a public Download mirror file

#### Scenario: Release does not create the store

- **WHEN** a Release app process starts
- **THEN** the session store MUST NOT be created or appended

### Requirement: In-process logcat pump is mandatory

Debug session capture MUST include an in-process logcat pump that reads this process's logcat lines into the session store. If the pump cannot attach or produces no lines under a ship-gate check, the change MUST NOT be released.

#### Scenario: Pump failure blocks release

- **WHEN** the Debug logcat pump cannot read this process's logs
- **THEN** ship-gate verification MUST fail
- **AND** inference-only mirror MUST NOT be treated as sufficient

### Requirement: Save recent log zip with SHA then clear

Debug 调试页 MUST show a Unified card with title `保存近期日志`, subtitle `把近 24 小时的日志打包到系统下载目录。保存成功后，清空本机会话。`, and a Unified button labeled `保存`. Activating save or the kept debug broadcast MUST zip session shards whose file mtime is within the last 24 hours into MediaStore Downloads. Writes to the store MUST pause during zip. Shards being zipped MUST NOT be deleted by the 256MB roller. After the zip bytes are written, the system MUST re-read the exported file and compare a SHA digest; only on match MAY it delete session store files. Task history `executionLogLines`, feed cache, and image cache MUST NOT be cleared.

#### Scenario: SHA mismatch keeps session files

- **WHEN** MediaStore write finishes but the re-read SHA does not match
- **THEN** the system MUST NOT delete session store files
- **AND** the user MUST be told that save failed via a short toast (not card body copy)

#### Scenario: Matching SHA clears only session files

- **WHEN** the exported zip re-read SHA matches the written digest
- **THEN** session store shards MUST be deleted
- **AND** inference task history lines MUST remain
- **AND** success MUST be a short toast that includes the save folder and zip file name
- **AND** MUST NOT write the result sentence into the settings card

#### Scenario: Broadcast uses the same exporter

- **WHEN** the debug export broadcast is received
- **THEN** the same 24h zip, SHA, and clear rules MUST apply as the settings button

### Requirement: High-frequency traces are Debug-only

`PerfLog` and `HomeTabTrace` MUST emit logcat only in Debug builds. Existing Debug-only diagnostics (list/feed scroll, residency debug log) MUST remain Debug-only. Failure, power, minify probe, translation reject, WAF host, and `InferencePerfLogger` `Log.i` paths that are specified as dual-variant MUST remain available in Release.

#### Scenario: Release article open does not print LSPerf

- **WHEN** a Release user opens an article that previously called `PerfLog`
- **THEN** logcat MUST NOT contain `LSPerf` start/mark/end lines from that path

### Requirement: 保存近期日志可经命令目录触发

调试包「保存近期日志」MUST 可经命令目录触发，并遵守本规格既有规则：近 24 小时分片、写入系统下载、SHA 复核后才清空会话仓、不删推理历史与资讯/图片缓存。MUST NOT 为命令通道另做一套不校验的导出。

#### Scenario: 命令保存与设置页同一套规则

- **WHEN** 调试命令触发保存近期日志
- **THEN** MUST 使用与设置页保存按钮相同的打包、SHA 与清空规则
- **AND** SHA 不匹配时 MUST NOT 删除会话文件
