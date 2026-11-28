package com.xmankevin.lightspot.data.source

/**
 * 资讯数据源类型，供下版本接入服务端爬虫时使用。
 * - RSS：当前实现，从 RSS 订阅源抓取
 * - SERVER：从指定服务端 API 获取爬虫数据（预留）
 */
enum class FeedDataSource {
    RSS,
    SERVER
}
