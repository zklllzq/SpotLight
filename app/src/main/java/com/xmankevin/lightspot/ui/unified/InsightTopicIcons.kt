package com.xmankevin.lightspot.ui.unified

import androidx.compose.ui.graphics.vector.ImageVector
import com.xmankevin.lightspot.ui.unified.icon.AppIconStore as Icons

/** 默认 50 个主题的名单映射；自定义主题回落 Category。 */
internal fun insightTopicIcon(topic: String): ImageVector = when (topic.trim()) {
    "社会" -> Icons.Default.Groups
    "科技" -> Icons.Default.Memory
    "财经" -> Icons.Default.AccountBalance
    "娱乐" -> Icons.Default.Celebration
    "体育" -> Icons.Default.SportsSoccer
    "健康" -> Icons.Default.HealthAndSafety
    "教育" -> Icons.Default.School
    "数码" -> Icons.Default.Devices
    "汽车" -> Icons.Default.DirectionsCar
    "美食" -> Icons.Default.Restaurant
    "旅游" -> Icons.Default.Flight
    "时尚" -> Icons.Default.Checkroom
    "家居" -> Icons.Default.Chair
    "职场" -> Icons.Default.Work
    "房产" -> Icons.Default.Apartment
    "母婴" -> Icons.Default.ChildCare
    "文化" -> Icons.Default.Museum
    "历史" -> Icons.Default.HistoryEdu
    "游戏" -> Icons.Default.SportsEsports
    "影视" -> Icons.Default.Movie
    "军事" -> Icons.Default.Shield
    "国际" -> Icons.Default.Public
    "政务" -> Icons.Default.Policy
    "互联网" -> Icons.Default.Language
    "新能源" -> Icons.Default.Bolt
    "医疗" -> Icons.Default.LocalHospital
    "美妆" -> Icons.Default.Face
    "宠物" -> Icons.Default.Pets
    "三农" -> Icons.Default.Agriculture
    "环保" -> Icons.Default.Eco
    "情感" -> Icons.Default.Favorite
    "法律" -> Icons.Default.Gavel
    "健身" -> Icons.Default.FitnessCenter
    "动漫" -> Icons.Default.Animation
    "音乐" -> Icons.Default.MusicNote
    "电竞" -> Icons.Default.VideogameAsset
    "理财" -> Icons.Default.Savings
    "创业" -> Icons.Default.Lightbulb
    "航天" -> Icons.Default.Rocket
    "通信" -> Icons.Default.CellTower
    "读书" -> Icons.Default.MenuBook
    "戏曲" -> Icons.Default.TheaterComedy
    "非遗" -> Icons.Default.TempleBuddhist
    "养老" -> Icons.Default.Elderly
    "摄影" -> Icons.Default.PhotoCamera
    "家装" -> Icons.Default.Handyman
    "育儿" -> Icons.Default.ChildFriendly
    "科普" -> Icons.Default.Science
    "人文" -> Icons.Default.AutoStories
    "消费" -> Icons.Default.ShoppingBag
    else -> Icons.Default.Category
}
