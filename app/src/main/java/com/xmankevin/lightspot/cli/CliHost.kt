package com.xmankevin.lightspot.cli

import android.view.View
import androidx.compose.foundation.lazy.LazyListState
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineScope

/**
 * 页面把已有完整手势链挂到这里。命令适配器只调这些入口，禁止自己改页码或瞬移滚动。
 */
object CliHost {
    @Volatile
    var selectTab: ((Int) -> Unit)? = null

    @Volatile
    var selectSettingsPage: ((String) -> Unit)? = null

    @Volatile
    var closeArticle: (() -> Unit)? = null

    @Volatile
    var dismissPanel: (() -> Unit)? = null

    @Volatile
    var scheduleHomeInsight: (() -> Unit)? = null

    /** 习惯页周期命令直切；页面挂上后由适配器调用，禁止改路由。 */
    @Volatile
    var selectInsightPeriod: ((String) -> Unit)? = null

    /** 排队栏：只读快照，禁止为观察改任务。 */
    @Volatile
    var observeQueue: (() -> CliQueueObserve)? = null

    @Volatile
    var currentRoute: (() -> String)? = null

    /** 当前已打开文章的链接；只读，禁止当开文入口。 */
    @Volatile
    var currentArticleLink: (() -> String?)? = null

    /** 首页是否已在 AI 分流列表；只读，禁止当切模式入口。 */
    @Volatile
    var homeFeedAiMode: (() -> Boolean)? = null

    /** 首页下拉松手后真正发起刷新的累计次数；只读，用来核对下拉有没有拉出刷新。 */
    @Volatile
    var homePullRefreshes: (() -> Int)? = null

    /** 首页资讯列表本身的滚动状态；只读。滚动登记表里同名列表可能不止一个，量首页位置只认这一份。 */
    @Volatile
    var homeFeedList: LazyListState? = null

    /** 首页资讯是否正在刷新；只读。刷新中下拉不会再发起一次。 */
    @Volatile
    var homeRefreshing: (() -> Boolean)? = null

    @Volatile
    var uiVisible: (() -> Boolean)? = null

    @Volatile
    var moveTaskToBack: (() -> Unit)? = null

    @Volatile
    var bringToFront: (() -> Unit)? = null

    @Volatile
    var openArticleByLink: ((String) -> Boolean)? = null

    @Volatile
    var interruptFlag: (() -> Boolean)? = null

    @Volatile
    var windowView: View? = null

    @Volatile
    var windowHasFocus: Boolean = false

    @Volatile
    var activityResumed: Boolean = false

    @Volatile
    var preferredHitLayer: String? = null

    /** 当前窗口是否直板机；平板 / 折叠大屏为 false。只读，禁止当开横屏入口。 */
    @Volatile
    var isCandybarPhone: (() -> Boolean)? = null

    @Volatile
    var uiScope: CoroutineScope? = null

    /** 六角色玻璃是否已挂上 Backdrop；只读，禁止为观察关掉采样。 */
    @Volatile
    var glassRoles: (() -> Map<String, Boolean>)? = null

    /** 文章全屏画廊 LayerBackdrop 是否在采。只读标志，禁止为观察关采样。 */
    @Volatile
    var galleryAttached: Boolean = false

    /** 画廊无产品关闭钮，关闭走系统返回同一条宿主链。 */
    @Volatile
    var dismissGallery: (() -> Unit)? = null

    private val bound = ConcurrentHashMap<String, (Map<String, String>) -> String?>()

    fun bind(id: String, handler: (Map<String, String>) -> String?) {
        bound[id] = handler
    }

    fun unbind(id: String) {
        bound.remove(id)
    }

    fun isBound(id: String): Boolean = bound.containsKey(id)

    fun invokeBound(id: String, args: Map<String, String>): String? {
        val fn = bound[id] ?: return "未接线"
        return fn(args)
    }

    fun pageLogicBound(): Boolean =
        selectTab != null && closeArticle != null && currentRoute != null
}
