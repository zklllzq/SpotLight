package com.xmankevin.lightspot.ui.article

import android.content.res.Configuration

/**
 * 正文块级图最后一次的视口带（near / inViewport），按横竖方向分开记。
 *
 * 转屏时正文在另一棵子树重挂，新子树第一帧还按旧方向的像素偏移排版，读到的视口带是另一段内容；
 * 等阅读位置纠正后再翻成 near，读者正在看的那几张图会先画一帧灰占位。挂载时沿用**来的那个方向**
 * 最后的视口带，读者正在看的图第一帧就挂真实内容，之后仍以本方向的布局回调为准。
 *
 * 只在主线程读写，不写 Compose 状态。关页或换篇清空，下次进来照常从视口外起步。
 */
internal object ArticleImageViewportBandStore {
    private const val NEAR = 1
    private const val IN_VIEWPORT = 2

    private var link: String? = null
    private val portrait = HashMap<String, Int>()
    private val landscape = HashMap<String, Int>()

    private fun bands(orientation: Int) =
        if (orientation == Configuration.ORIENTATION_LANDSCAPE) landscape else portrait

    private fun ensure(articleLink: String?) {
        if (articleLink == link) return
        link = articleLink
        portrait.clear()
        landscape.clear()
    }

    fun record(articleLink: String?, url: String, orientation: Int, near: Boolean, inViewport: Boolean) {
        ensure(articleLink)
        val map = bands(orientation)
        if (near) map[url] = NEAR or (if (inViewport) IN_VIEWPORT else 0) else map.remove(url)
    }

    /** 在 [orientation] 挂载时，按另一方向最后的视口带起步；没有记录返回 (false, false)。 */
    fun recallOnMount(articleLink: String?, url: String, orientation: Int): Pair<Boolean, Boolean> {
        if (articleLink != link) return false to false
        val other = if (orientation == Configuration.ORIENTATION_LANDSCAPE) {
            Configuration.ORIENTATION_PORTRAIT
        } else {
            Configuration.ORIENTATION_LANDSCAPE
        }
        val flags = bands(other)[url] ?: return false to false
        seededSinceTaken += 1
        return (flags and NEAR != 0) to (flags and IN_VIEWPORT != 0)
    }

    /** 转屏时新旧两棵子树各持一个令牌，任一仍在遮罩期即视为暂停。 */
    private val holders = java.util.IdentityHashMap<Any, String>()

    /**
     * 转屏恢复遮罩期间正文还按旧偏移排版、且不画，这时的视口带是另一段内容，不得据此卸下沿用来的图。
     * 遮罩撤掉后的那次布局（位置已纠正）再判。
     */
    fun hold(owner: Any, articleLink: String?, held: Boolean) {
        if (held && articleLink != null) holders[owner] = articleLink else holders.remove(owner)
    }

    fun isHeld(articleLink: String?): Boolean = articleLink != null && holders.containsValue(articleLink)

    private var seededSinceTaken = 0

    /** 上次取数以来按另一方向起步的图片张数（转屏恢复日志用），取后归零。 */
    fun takeSeededCount(): Int = seededSinceTaken.also { seededSinceTaken = 0 }

    fun forget(articleLink: String?) {
        if (articleLink != link) return
        link = null
        portrait.clear()
        landscape.clear()
    }
}
