## ADDED Requirements

### Requirement: At most one running on-device inference

同一时刻端侧推理（含主 LLM generate 与预向量化 encode）MUST 最多只有一个处于**正在运行**。排队中、已暂停的端侧任务 MUST 允许同时存在。系统 MUST 遵循既有推理任务队列与端侧车道租约，MUST NOT 另起第二套并行端侧运行。云端车道与端侧车道仍可各有一个运行中任务。

#### Scenario: Second on-device stays queued

- **WHEN** 一个端侧推理正在运行且用户或系统再入队另一端侧推理（LLM 或预向量化）
- **THEN** 后者 MUST 保持排队或暂停
- **AND** MUST NOT 进入运行中/真正 JNI generate 或 encode

#### Scenario: Queued and paused may coexist

- **WHEN** 已有一个端侧任务运行中
- **THEN** 队列 MUST 仍可展示其他排队或已暂停的端侧任务
- **AND** 那些任务 MUST NOT 被当成「不能存在」而删除

## MODIFIED Requirements

### Requirement: Unified foreground mutual exclusion

Foreground tasks MUST be mutually exclusive **per backend lane** rather than globally across all foreground tasks. The cloud lane (cloud and cloud-hybrid backends) MUST allow at most one running foreground task, and the on-device lane MUST allow at most one **running** foreground task (including on-device LLM and pre-vectorization encode counted as on-device inference). Queued and paused on-device tasks MAY exist while one on-device task is running. The cloud lane and on-device lane MUST be able to run concurrently (one cloud or cloud-hybrid task plus one on-device task). Background-batch tasks remain in a separate group only insofar as they still obey the single **running** on-device inference rule when they perform on-device encode/generate.

#### Scenario: Cloud daily summary waits for cloud AI insight batch lease

- **WHEN** a cloud daily summary is queued while a cloud AI insight batch holds the cloud lane foreground lease
- **THEN** the daily summary MUST NOT start cloud HTTP until the cloud lane lease is released
- **AND** the coordinator MUST NOT show the daily summary as generating before the cloud lane lease is granted

#### Scenario: Cloud task and on-device task run concurrently

- **WHEN** a cloud or cloud-hybrid foreground task holds the cloud lane lease and an on-device foreground task holds the on-device lane lease
- **THEN** both tasks MUST remain in the running group simultaneously
- **AND** neither task MUST block the other from real execution
- **AND** the UI MUST show both running cards at the same time

#### Scenario: Same lane second task waits

- **WHEN** a second cloud foreground task is queued while another cloud foreground task is running
- **THEN** the second task MUST wait in the queued group until the cloud lane lease is released
- **AND** the on-device lane MUST NOT be blocked by the cloud lane occupancy

#### Scenario: On-device LLM and prevec not both running

- **WHEN** on-device LLM generate is running
- **THEN** pre-vectorization encode MUST NOT also be running
- **AND** pre-vectorization MAY be queued or paused
