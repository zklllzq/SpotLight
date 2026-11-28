package com.xmankevin.lightspot.core.architecture

/**
 * LightSpot 应用架构分层（1.4.9.03 snapshot）。
 *
 * 分层：Screen → ViewModel → data/core；unified 不依赖 data。
 * 装配只经 *Dependencies / Factory；data/util/service 禁直读 AppContainer。
 * 详见 [docs/architecture/constraints.md]。
 */
object LightSpotArchitecture {
    const val SNAPSHOT_VERSION = "1.4.9.03"
}
