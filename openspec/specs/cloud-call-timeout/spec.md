# cloud-call-timeout Specification

## Purpose
所有走 DeepSeek 云端的请求，整次等待统一为 60 秒。播客写稿和短请求用同一个上限。

## Requirements

### Requirement: Every cloud call waits at most 60 seconds

默认云端客户端和速览云端客户端的整次调用上限 MUST 为 60 秒。MUST NOT 再使用 25 秒整次上限。播客写稿、速览和其它云端请求 MUST 共用这一个秒数。到达 60 秒时请求 MUST 结束并记为超时。

#### Scenario: Podcast script uses the shared limit

- **WHEN** 端云协同为文章播客、话题播客或每日播客向云端要口播稿
- **THEN** 该次云端调用的整次上限 MUST 为 60 秒

#### Scenario: A short cloud call uses the same limit

- **WHEN** 一次非播客的云端请求开始
- **THEN** 它的整次上限 MUST 也是 60 秒
- **AND** MUST NOT 仍是 25 秒
